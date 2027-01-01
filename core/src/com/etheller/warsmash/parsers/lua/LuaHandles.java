package com.etheller.warsmash.parsers.lua;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.parsers.jass.triggers.BoolExprCondition;
import com.etheller.warsmash.parsers.jass.triggers.TriggerAction;
import com.etheller.warsmash.parsers.jass.triggers.TriggerCondition;
import com.etheller.warsmash.parsers.jass.triggers.TriggerEventHandle;
import com.etheller.warsmash.parsers.jass.triggers.TriggerPart;

/**
 * The engine objects a Lua script holds. A script sees one value per object (a light userdata carrying the number
 * given here), so handles compare equal and work as table keys, as in the game. The numbers follow the order the
 * script first met the objects, which is the same on every run, and a number is never given to a second object.
 *
 * The script holds an object until the game destroys it. The number then stays with the script, which may still hold
 * it, but names no object any more: natives take it as a null handle, and GetHandleId still gives the id the object
 * had.
 *
 * A script that holds an object holds it for good, so its id is never given to another one, unless the script is
 * transpiled JASS: its variables count the handles they point at, as the interpreter's do, so the id of a destroyed
 * handle goes back to the handle table at the end of the step once nothing points at it. The next object made may
 * take it and gets a number of its own.
 */
final class LuaHandles {
	private final LuaHandleNumbers numbers = new LuaHandleNumbers();
	private final Map<Object, Integer> ids = new IdentityHashMap<>();
	/**
	 * The numbers of constants the script has under a second type that has nothing to do with the first: an event's
	 * number is an event of the game, of a player and of a unit alike.
	 */
	private final Map<HandleJassType, Map<Object, Integer>> otherTypes = new IdentityHashMap<>();
	/**
	 * What the script got of each trigger it has: such a part is never destroyed itself, and goes with the trigger, or it
	 * would be held, with the unit it was for, as long as the game lasts.
	 */
	private final Map<Trigger, List<TriggerPart>> triggerParts = new IdentityHashMap<>();
	/** The number a destroyed object had, by its handle id, until nothing holds the object any more. */
	private final Map<Integer, Released> releasedByHandleId = new HashMap<>();
	/** An object that nothing holds cannot be given to the script again, so it does not matter when its entry goes. */
	private final ReferenceQueue<Object> goneForGood = new ReferenceQueue<>();
	private int live;
	private boolean reuseIds;
	/** How many numbers the loaded save had; the released ones among them come into the map above when asked for. */
	private int loadedNumbers;

	/** The script counts its own references to handles (transpiled JASS), so destroyed handles give their ids back. */
	void setReuseIds(final boolean reuseIds) {
		this.reuseIds = reuseIds;
	}

	/** The number of the object, given on first use; the object is kept until the game destroys it. */
	long idOf(final HandleJassValue handle) {
		final Object javaValue = handle.getJavaValue();
		Integer id = this.ids.get(javaValue);
		if (id == null) {
			if (javaValue instanceof CHandle) {
				// A destroyed object the game still hands out (a corpse in a group) keeps the number it had.
				final int handleId = ((CHandle) javaValue).getScriptHandleId();
				final Released before = releasedWith(handleId, javaValue);
				if (before != null) {
					if (before.names(javaValue)) {
						return before.number;
					}
					// A thread may still be told of a destroyed object whose id went to another one, which keeps its entry.
					if (!isDestroyed(javaValue)) {
						this.releasedByHandleId.remove(handleId);
					}
				}
			}
			id = this.numbers.add(handle);
			this.live++;
			if (!this.reuseIds && (javaValue instanceof CAllocatedHandle)) {
				HandleReferences.keepId((CAllocatedHandle) javaValue);
			}
			this.ids.put(javaValue, id);
			return id;
		}
		final HandleJassType held = this.numbers.held(id).getType();
		return held == handle.getType() ? id : idAsWell(handle, id, held);
	}

	/** The number {@link #idOf} gives for the object as a value of the type if it has it already, else 0. */
	long knownIdOf(final Object javaValue, final HandleJassType type) {
		final Integer id = this.ids.get(javaValue);
		return (id != null) && (this.numbers.held(id).getType() == type) ? id : 0;
	}

	private static boolean isDestroyed(final Object javaValue) {
		return (javaValue instanceof CAllocatedHandle) && ((CAllocatedHandle) javaValue).isHandleReleased();
	}

	/**
	 * The number of an object the script got as a value of another type before. The more exact type counts from then on:
	 * a unit a trigger told of as a widget is a unit to every native.
	 */
	private int idAsWell(final HandleJassValue handle, final int id, final HandleJassType held) {
		final HandleJassType type = handle.getType();
		if (held.isAssignableFrom(type)) {
			this.numbers.set(id, handle);
			return id;
		}
		if (type.isAssignableFrom(held) || !(handle.getJavaValue() instanceof Enum)) {
			return id;
		}
		final Map<Object, Integer> ofType = this.otherTypes.computeIfAbsent(type, key -> new IdentityHashMap<>());
		Integer other = ofType.get(handle.getJavaValue());
		if (other == null) {
			other = this.numbers.add(handle);
			this.live++;
			ofType.put(handle.getJavaValue(), other);
		}
		return other;
	}

	/** The script got this event, action or condition of the trigger. */
	void partOf(final Trigger trigger, final TriggerPart part) {
		this.triggerParts.computeIfAbsent(trigger, key -> new ArrayList<>(2)).add(part);
	}

	/** An object the script destroyed was given to it once more: its number names it again. */
	void giveAgain(final HandleJassValue handle) {
		final Object javaValue = handle.getJavaValue();
		if (!(javaValue instanceof CHandle) || this.ids.containsKey(javaValue)) {
			return;
		}
		final int handleId = ((CHandle) javaValue).getScriptHandleId();
		final Released before = releasedWith(handleId, javaValue);
		if ((before != null) && before.names(javaValue)) {
			this.releasedByHandleId.remove(handleId);
			this.numbers.revive(before.number, handle);
			this.ids.put(javaValue, before.number);
			this.live++;
		}
	}

	/** The handle with this number, or null for none (a number whose object was destroyed has none). */
	HandleJassValue get(final long id) {
		return this.numbers.held(id);
	}

	/** The handle with this number, a null handle of its type once the object is destroyed; null for no such number. */
	HandleJassValue valueOf(final long id) {
		return this.numbers.handleOf(id);
	}

	/** The game object of the number, a destroyed one while the game still holds it; null for none. */
	Object objectOf(final long id) {
		final HandleJassValue held = this.numbers.held(id);
		if (held != null) {
			return held.getJavaValue();
		}
		final int handleId = releasedHandleId(id);
		final Released released = handleId > 0 ? this.releasedByHandleId.get(handleId) : null;
		return (released != null) && (released.number == id) ? released.get() : null;
	}

	/**
	 * The destroyed object of the number while the game waits with its id for the script's variables to let go of it, else
	 * null. Only then is it sure to be there: what nothing waits for goes when the garbage collector comes.
	 */
	HandleJassValue destroyedButHeld(final long id, final HandleJassType type) {
		final HandleJassValue place = valueOf(id);
		if ((place == null) || !type.isAssignableFrom(place.getType())) {
			return null;
		}
		final Object object = objectOf(id);
		if (!isDestroyed(object)) {
			return null;
		}
		final CAllocatedHandle handle = (CAllocatedHandle) object;
		return (handle.getScriptHandleId() > 0) && !handle.isHandleIdKept() && (handle.getReferenceCount() >= 0)
				? new HandleJassValue(place.getType(), object) : null;
	}

	/** The same object as a value of the type, if the type accepts it. */
	HandleJassValue as(final long id, final HandleJassType type) {
		final HandleJassValue handle = get(id);
		if ((handle == null) || type.isAssignableFrom(handle.getType())) {
			return handle;
		}
		// Condition and Filter of one function give the same handle, which is a value of both their types.
		return (handle.getJavaValue() instanceof BoolExprCondition) && (type.getSuperType() != null)
				&& (type.getSuperType() == handle.getType().getSuperType())
						? new HandleJassValue(type, handle.getJavaValue()) : null;
	}

	/** True for a number that was given to an object the game has destroyed since. */
	boolean isReleased(final long id) {
		return (id >= 1) && (id <= this.numbers.size()) && (get(id) == null);
	}

	/** The handle id the destroyed object of the number had, 0 if unknown. */
	int releasedHandleId(final long id) {
		return this.numbers.destroyedId(id);
	}

	/**
	 * The game destroyed the object: the script no longer holds it. Its number stays taken.
	 *
	 * @return true if the script held the object
	 */
	boolean release(final Object javaValue) {
		return release(javaValue, object -> object instanceof CHandle ? ((CHandle) object).getScriptHandleId() : 0);
	}

	/** What the script got of the trigger that is destroyed, once; each lets go of it. */
	List<TriggerPart> takeParts(final Object trigger) {
		final List<TriggerPart> parts = this.triggerParts.remove(trigger);
		if (parts == null) {
			return Collections.emptyList();
		}
		parts.forEach(TriggerPart::triggerGone);
		return parts;
	}

	/** @param handleIds gives the id a script reads of the object */
	boolean release(final Object javaValue, final ToIntFunction<Object> handleIds) {
		final Integer id = this.ids.remove(javaValue);
		if (id == null) {
			return false;
		}
		takeParts(javaValue);
		final int handleId = handleIds.applyAsInt(javaValue);
		// The type stays, so a saved game and the natives still know what the number was.
		this.numbers.destroy(id, handleId);
		if (handleId > 0) {
			this.releasedByHandleId.put(handleId, new Released(id, handleId, javaValue, this.goneForGood));
			Released gone = (Released) this.goneForGood.poll();
			while (gone != null) {
				this.releasedByHandleId.remove(gone.handleId, gone);
				gone = (Released) this.goneForGood.poll();
			}
		}
		this.live--;
		return true;
	}

	/** What a save keeps of the numbers. */
	LuaHandleNumbers numbers() {
		return this.numbers;
	}

	/** After the numbers of a saved game were put into {@link #numbers}. */
	void restored() {
		this.ids.clear();
		this.otherTypes.clear();
		this.triggerParts.clear();
		this.releasedByHandleId.clear();
		this.live = 0;
		this.numbers.forEachHeld((handle, number) -> {
			if (this.ids.putIfAbsent(handle.getJavaValue(), number) != null) {
				this.otherTypes.computeIfAbsent(handle.getType(), key -> new IdentityHashMap<>())
						.put(handle.getJavaValue(), number);
			}
			this.live++;
		});
		findTriggerParts();
		this.loadedNumbers = this.numbers.size();
	}

	/**
	 * The number a destroyed object with the id had. Of those in the save, hundreds of thousands in a long game, one is
	 * looked for when the game still hands out its object.
	 */
	private Released releasedWith(final int handleId, final Object javaValue) {
		final Released released = this.releasedByHandleId.get(handleId);
		if ((released != null) || (this.loadedNumbers == 0) || (handleId <= 0) || !isDestroyed(javaValue)) {
			return released;
		}
		final int number = this.numbers.lastDestroyedWith(handleId);
		if ((number == 0) || (number > this.loadedNumbers)) {
			return null;
		}
		final Released found = new Released(number, handleId, javaValue, this.goneForGood);
		this.releasedByHandleId.put(handleId, found);
		return found;
	}

	private void findTriggerParts() {
		final Map<RemovableTriggerEvent, TriggerEventHandle> handleOfEvent = new IdentityHashMap<>();
		this.numbers.forEachHeld((handle, number) -> {
			final Object javaValue = handle.getJavaValue();
			if (javaValue instanceof TriggerEventHandle) {
				handleOfEvent.put(TriggerEventHandle.eventOf(javaValue), (TriggerEventHandle) javaValue);
			}
		});
		this.numbers.forEachHeld((handle, number) -> {
			final Object javaValue = handle.getJavaValue();
			if (javaValue instanceof Trigger) {
				for (final RemovableTriggerEvent event : ((Trigger) javaValue).getEvents()) {
					final TriggerEventHandle part = handleOfEvent.get(event);
					if (part != null) {
						partOf((Trigger) javaValue, part);
					}
				}
			}
			else if ((javaValue instanceof TriggerAction) && holds(((TriggerAction) javaValue).getTrigger())) {
				partOf(((TriggerAction) javaValue).getTrigger(), (TriggerAction) javaValue);
			}
			else if ((javaValue instanceof TriggerCondition) && holds(((TriggerCondition) javaValue).getTrigger())) {
				partOf(((TriggerCondition) javaValue).getTrigger(), (TriggerCondition) javaValue);
			}
		});
	}

	private boolean holds(final Trigger trigger) {
		return (trigger != null) && this.ids.containsKey(trigger);
	}

	/** After a load: the objects whose id was not given back yet; the script may hold the numbers of destroyed ones. */
	void notReturned(final List<CHandle> handles) {
		final Map<Integer, CHandle> byId = new HashMap<>();
		handles.forEach(handle -> byId.put(handle.getScriptHandleId(), handle));
		this.numbers.forEachDestroyed((number, handleId) -> {
			final CHandle handle = handleId > 0 ? byId.get(handleId) : null;
			if (handle != null) {
				this.releasedByHandleId.put(handleId, new Released(number, handleId, handle, this.goneForGood));
			}
		});
	}

	/** A destroyed object's number; the object is not kept alive. */
	private static final class Released extends WeakReference<Object> {
		final int number;
		final int handleId;

		Released(final int number, final int handleId, final Object object, final ReferenceQueue<Object> goneForGood) {
			super(object, goneForGood);
			this.number = number;
			this.handleId = handleId;
		}

		boolean names(final Object candidate) {
			return get() == candidate;
		}
	}

	/** The numbers given so far, destroyed objects included. */
	int size() {
		return this.numbers.size();
	}

	/** The held objects by handle type, the largest groups first; for the memory log. */
	String heldByType() {
		final Map<String, Integer> counts = new HashMap<>();
		this.numbers.forEachHeld((handle, number) -> counts.merge(handle.getType().getName(), 1, Integer::sum));
		final List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
		sorted.sort((a, b) -> b.getValue() - a.getValue());
		final StringBuilder text = new StringBuilder();
		for (int i = 0; (i < sorted.size()) && (i < 6); i++) {
			text.append(i == 0 ? "" : ", ").append(sorted.get(i).getKey()).append(' ').append(sorted.get(i).getValue());
		}
		return text.toString();
	}

	/** The objects the script holds now. */
	int liveSize() {
		return this.live;
	}
}

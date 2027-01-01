package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/**
 * Gets a program ready for its first save, which else stands the game still for several times as long as the next ones:
 * everything about the classes is looked up and linked in it. Between steps the game's own thread looks at a few
 * objects at a time, only for their classes; a thread of low priority then writes empty objects of these classes to
 * nowhere, with long breaks, and never sees the game.
 */
public final class SavePreparation {
	/** The first steps of a map have more than enough to do. */
	private static final int FIRST_STEP = 100;
	/** What a look takes of a step, whose time is 50 milliseconds. */
	private static final long LOOK_NANOS = 250_000L;
	/** So many objects of a class are followed to what they refer to. */
	private static final int LOOKED_AT = 24;
	/** The same for arrays, lists and maps, which say nothing of what is in the next one. */
	private static final int LISTS_LOOKED_AT = 4000;
	/** So many elements of an array or collection are looked at, spread over the whole of an array. */
	private static final int ELEMENTS = 64;
	/** A desktop's Java makes a field's reader anew once it was used so often. */
	static final int COPIES = 160;
	/** A phone's program is compiled before it runs. */
	static final int COPIES_ANDROID = 8;
	private static final int OBJECTS_AT_ONCE = 1000;
	private static final int LARGE_ARRAY = 1 << 14;
	/** The breaks are so many times as long as what was done before them. */
	private static final int BREAKS = 8;
	private static final long LEAST_BREAK_MILLIS = 20;
	private static final int IDLE_SECONDS = 5;
	/** The dialogs of scripts, which another thread may change between two steps. */
	private static final String INTERFACE = "com.etheller.warsmash.viewer5.handlers.w3x.ui.";

	private final int copies;
	/** Its thread ends when the game is paused for long, or over. */
	private final ThreadPoolExecutor background = new ThreadPoolExecutor(1, 1, IDLE_SECONDS, TimeUnit.SECONDS,
			new LinkedBlockingQueue<>(), work -> {
				final Thread thread = new Thread(work, "Save preparation");
				thread.setDaemon(true);
				thread.setPriority(Thread.MIN_PRIORITY);
				return thread;
			});
	private final Queue<Looked> read = new ConcurrentLinkedQueue<>();
	private Future<?> rehearsal;
	private ArrayDeque<Object> next = new ArrayDeque<>();
	private Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
	private Map<Class<?>, Looked> looked = new HashMap<>();
	private Set<Class<?>> enumSets = new HashSet<>();
	private int unread;
	private SavedGameRules rules;
	/** The object whose fields are being looked at, and the next of them. */
	private Object current;
	private List<Field> fields = Collections.emptyList();
	private int nextField;
	private int steps;

	/** @param copies objects written of each class */
	public SavePreparation(final War3MapViewer viewer, final boolean android) {
		this(viewer, android ? COPIES_ANDROID : COPIES);
	}

	SavePreparation(final War3MapViewer viewer, final int copies) {
		this.copies = copies;
		this.rules = new SavedGameRules(viewer, Collections.emptyList(), Collections.emptyList());
		this.background.allowCoreThreadTimeOut(true);
		add(viewer.simulation);
		add(SavedGame.ScopeThreads.of(viewer.simulation.getGlobalScope()));
	}

	/**
	 * The thread that makes the steps, between two of them.
	 *
	 * @return whether there is nothing left for that thread to do
	 */
	public boolean afterStep() {
		return (++this.steps >= FIRST_STEP) && look(System.nanoTime() + LOOK_NANOS);
	}

	boolean look(final long end) {
		if (this.rehearsal != null) {
			return true;
		}
		while ((this.nextField < this.fields.size()) || !this.next.isEmpty() || !this.read.isEmpty()) {
			if (this.nextField < this.fields.size()) {
				followField(this.fields.get(this.nextField++));
			}
			else if (!this.read.isEmpty()) {
				final Looked type = this.read.remove();
				this.unread--;
				// It starts their classes, which belongs to the thread that would do it in a save.
				SavedGameRules.readConstantsOf(type.type);
				type.read = true;
				this.next.addAll(type.waiting);
				type.waiting = null;
			}
			else {
				follow(this.next.removeFirst());
			}
			if (System.nanoTime() >= end) {
				return false;
			}
		}
		if (this.unread > 0) {
			return false;
		}
		final List<Class<?>> classes = new ArrayList<>(this.looked.keySet());
		final Set<Class<?>> enums = this.enumSets;
		this.next = null;
		this.seen = null;
		this.looked = null;
		this.enumSets = null;
		this.current = null;
		this.rules = null;
		this.rehearsal = this.background.submit(() -> prepare(classes, enums));
		this.background.shutdown();
		return true;
	}

	/** The game is over: its thread ends with the class or the thousand objects it is at. No step may follow. */
	public void end() {
		this.background.shutdownNow();
	}

	/** Waits for the thread, which {@link #look} said has all it needs. */
	void finish() throws InterruptedException, ExecutionException {
		this.rehearsal.get();
	}

	private static final class Looked {
		private final Class<?> type;
		private List<Object> waiting = new ArrayList<>();
		private int left;
		private boolean read;

		Looked(final Class<?> type) {
			this.type = type;
			this.left = type.getName().startsWith("java.") || type.isArray() ? LISTS_LOOKED_AT : LOOKED_AT;
		}

		/** The slow first look at the class; it does not start the class. */
		private void read() {
			for (Class<?> each = this.type; each != null; each = each.getSuperclass()) {
				each.getDeclaredFields();
			}
			if (!SavedObjectGraph.isPlain(this.type)) {
				SavedObjectGraph.fieldsOf(this.type);
			}
		}
	}

	private void add(final Object object) {
		if (object == null) {
			return;
		}
		final Class<?> type = object.getClass();
		Looked known = this.looked.get(type);
		if (known == null) {
			known = new Looked(type);
			this.looked.put(type, known);
			this.unread++;
			final Looked unread = known;
			this.background.execute(() -> {
				unread.read();
				this.read.add(unread);
			});
		}
		if ((known.left > 0) && this.seen.add(object)) {
			known.left--;
			if (known.read) {
				this.next.addLast(object);
			}
			else {
				known.waiting.add(object);
			}
		}
	}

	private void follow(final Object object) {
		if (this.rules.isOnlyNamed(object)) {
			return;
		}
		final Class<?> type = object.getClass();
		if (type.isArray()) {
			if (!type.getComponentType().isPrimitive()) {
				final Object[] array = (Object[]) object;
				final int step = Math.max(1, array.length / ELEMENTS);
				for (int i = 0; i < array.length; i += step) {
					add(array[i]);
				}
			}
			return;
		}
		if (object instanceof Map) {
			int count = 0;
			for (final Map.Entry<?, ?> entry : ((Map<?, ?>) object).entrySet()) {
				add(entry.getKey());
				add(entry.getValue());
				if (++count == ELEMENTS) {
					break;
				}
			}
		}
		else if (object instanceof EnumSet) {
			final Class<?> elements = SavedObjectGraph.typeOf((EnumSet<?>) object);
			if (elements != null) {
				this.enumSets.add(elements);
			}
		}
		else if (object instanceof Collection) {
			int count = 0;
			for (final Object element : (Collection<?>) object) {
				add(element);
				if (++count == ELEMENTS) {
					break;
				}
			}
		}
		if (type.getName().startsWith("java.") || (object instanceof Enum) || SavedGameRules.isNameable(type)
				|| SavedGameRules.isReplaceable(type) || SavedGameRules.isDroppedClass(type)
				|| type.getName().startsWith(INTERFACE) || SavedObjectGraph.isUnstorable(object)) {
			return;
		}
		this.current = object;
		this.fields = SavedObjectGraph.fieldsOf(type);
		this.nextField = 0;
	}

	private void followField(final Field field) {
		if (field.getType().isPrimitive()) {
			return;
		}
		try {
			add(field.get(this.current));
		}
		catch (final IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private void prepare(final List<Class<?>> classes, final Set<Class<?>> enums) {
		try {
			final List<Object> blanks = new ArrayList<>();
			for (final Class<?> type : enums) {
				blanks.add(emptySet(type));
			}
			final Map<Class<?>, Object> known = new HashMap<>();
			long start = System.nanoTime();
			for (final Class<?> type : classes) {
				if (Thread.interrupted()) {
					return;
				}
				if (!SavedObjectGraph.isBlankUseful(type)) {
					if (SavedObjectGraph.isDescribed(type)) {
						SavedObjectGraph.describe(type);
					}
					continue;
				}
				for (int i = 0; i < this.copies; i++) {
					blanks.add(SavedObjectGraph.blank(type));
				}
				known.put(type, blanks.get(blanks.size() - 1));
				if (blanks.size() >= OBJECTS_AT_ONCE) {
					rehearse(blanks, known);
					rest(System.nanoTime() - start);
					start = System.nanoTime();
				}
			}
			rehearse(blanks, known);
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		catch (final IOException | ReflectiveOperationException | RuntimeException e) {
			// The save itself says it to the player if it fails of the same.
			Log.error("Preparing the first save failed", e);
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static Object emptySet(final Class<?> type) {
		return EnumSet.noneOf((Class) type);
	}

	private static void rest(final long worked) throws InterruptedException {
		Thread.sleep(Math.max(LEAST_BREAK_MILLIS, (worked * BREAKS) / 1_000_000L));
	}

	/**
	 * What is compiled for objects of one kind is thrown away again at the first of another, in the middle of the save:
	 * so there is some of everything a game holds.
	 */
	private void rehearse(final List<Object> blanks, final Map<Class<?>, Object> known)
			throws IOException, IllegalAccessException {
		final SavedGameRules rules = SavedGameRules.ofNoGame();
		for (int i = 0; i < blanks.size(); i += 2) {
			fill(blanks.get(i), known);
		}
		final List<Object> root = new ArrayList<>(blanks);
		blanks.clear();
		root.add(rules.constants());
		for (int i = 0; i < 50; i++) {
			final Map<Object, Object> map = new HashMap<>();
			map.put("key " + i, i);
			map.put(i * 0.5f, new int[] { i });
			map.put(Thread.State.NEW, null);
			root.add(map);
			root.add(new IdentityHashMap<>(map));
			root.add(new LinkedHashMap<>(map));
			root.add(new HashMap<>());
			root.add(new LinkedList<>(Arrays.asList("text", null)));
			root.add(new ArrayDeque<>(Arrays.asList(i, i * 0.5, (long) i, (i & 1) == 0, (short) i, (byte) i, 'c')));
			root.add(new LinkedHashSet<>(Arrays.asList("set " + i, Thread.State.NEW)));
			root.add(new HashSet<>(Arrays.asList(Thread.State.NEW, Thread.State.BLOCKED)));
			root.add(EnumSet.of(Thread.State.NEW));
			root.add(new EnumMap<>(Collections.singletonMap(Thread.State.NEW, new ArrayList<>())));
			root.add(new Object[] { new int[i], new float[i], new boolean[i], new long[i], new byte[i], new double[i],
					new short[i], new char[i], null, new String[] { "a" }, new int[i][2] });
		}
		root.add(new int[LARGE_ARRAY]);
		root.add(new float[LARGE_ARRAY]);
		SavedObjectGraph.rehearse(root, rules);
	}

	/** Lets the fields refer to something, as those of a game do. */
	private static void fill(final Object blank, final Map<Class<?>, Object> known) throws IllegalAccessException {
		for (final Field field : SavedObjectGraph.fieldsOf(blank.getClass())) {
			final Class<?> type = field.getType();
			if (type.isPrimitive()) {
				continue;
			}
			final Object value = type.isAssignableFrom(ArrayList.class) && (type != Object.class)
					? new ArrayList<>(Collections.singletonList(blank))
					: type.isAssignableFrom(HashMap.class) && (type != Object.class) ? new HashMap<>()
							: type == String.class ? "text" : known.get(type);
			if (value != null) {
				field.set(blank, value);
			}
		}
	}
}

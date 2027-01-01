package com.etheller.warsmash.testing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * How many objects of each kind can be reached from some others, to see what is kept that should be gone. Texts and
 * numbers are left out: whether two that are the same are one object says nothing.
 */
public final class HeldObjects {
	private final Map<String, Integer> counts = new TreeMap<>();
	/** The way to the one found last of each kind: each object with the one it was found in. */
	private final Map<String, Object> last = new TreeMap<>();
	private final Map<Object, Object> foundIn = new IdentityHashMap<>();

	public HeldObjects(final Object... from) {
		final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		final ArrayDeque<Object> open = new ArrayDeque<>();
		for (final Object start : from) {
			if (seen.add(start)) {
				open.add(start);
			}
		}
		while (!open.isEmpty()) {
			final Object next = open.poll();
			this.counts.merge(next.getClass().getName(), 1, Integer::sum);
			this.last.put(next.getClass().getName(), next);
			for (final Object value : values(next)) {
				if ((value != null) && !(value instanceof Class) && !(value instanceof Enum) && !(value instanceof String)
						&& !(value instanceof Number) && seen.add(value)) {
					this.foundIn.put(value, next);
					open.add(value);
				}
			}
		}
	}

	/** The kinds there are more of than before, one in a line, each with the way to one of them. Caches may empty. */
	public String moreThan(final HeldObjects before) {
		final StringBuilder text = new StringBuilder();
		for (final Map.Entry<String, Integer> kind : this.counts.entrySet()) {
			final int was = before.counts.getOrDefault(kind.getKey(), 0);
			if (kind.getValue() > was) {
				text.append(kind.getKey()).append(' ').append(was).append(" -> ").append(kind.getValue()).append(" in");
				for (Object at = this.foundIn.get(this.last.get(kind.getKey())); at != null; at = this.foundIn.get(at)) {
					text.append(' ').append(at.getClass().getSimpleName());
				}
				text.append('\n');
			}
		}
		return text.toString();
	}

	private static List<Object> values(final Object owner) {
		final List<Object> values = new ArrayList<>();
		if (owner instanceof Object[]) {
			for (int i = 0; i < Array.getLength(owner); i++) {
				values.add(Array.get(owner, i));
			}
		}
		else if (owner instanceof Collection) {
			values.addAll((Collection<?>) owner);
		}
		else if (owner instanceof Map) {
			values.addAll(((Map<?, ?>) owner).keySet());
			values.addAll(((Map<?, ?>) owner).values());
		}
		else if (!owner.getClass().isArray()) {
			for (Class<?> type = owner.getClass(); (type != null) && !type.getName().startsWith("java"); type = type
					.getSuperclass()) {
				for (final Field field : type.getDeclaredFields()) {
					if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
						field.setAccessible(true);
						try {
							values.add(field.get(owner));
						}
						catch (final IllegalAccessException exc) {
							throw new IllegalStateException(exc);
						}
					}
				}
			}
		}
		return values;
	}
}

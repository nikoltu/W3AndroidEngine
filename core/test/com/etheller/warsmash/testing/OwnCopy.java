package com.etheller.warsmash.testing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Copies an object with everything it holds, so that nothing done to the copy is seen in the original. Only what
 * nobody can change is the same object in both. A class of the libraries it does not know is refused.
 */
public final class OwnCopy {
	private static final ClassValue<Field[]> FIELDS = new ClassValue<>() {
		@Override
		protected Field[] computeValue(final Class<?> start) {
			if (start.isHidden() || start.isRecord()) {
				throw new IllegalArgumentException("no copy of " + start);
			}
			final List<Field> fields = new ArrayList<>();
			for (Class<?> type = start; type != Object.class; type = type.getSuperclass()) {
				if (type == AbstractMap.class) {
					// keeps only the views of it that were asked for
					break;
				}
				if (type.getClassLoader() == null) {
					throw new IllegalArgumentException("no copy of " + start);
				}
				for (final Field field : type.getDeclaredFields()) {
					if (!Modifier.isStatic(field.getModifiers())) {
						field.setAccessible(true);
						fields.add(field);
					}
				}
			}
			return fields.toArray(new Field[0]);
		}
	};

	private final Map<Object, Object> made = new IdentityHashMap<>();

	private OwnCopy() {
	}

	@SuppressWarnings("unchecked")
	public static <T> T of(final T object) {
		try {
			return (T) new OwnCopy().copy(object);
		}
		catch (final IllegalAccessException exc) {
			throw new IllegalStateException(exc);
		}
	}

	/** Whether nobody can change it. */
	static boolean isFixed(final Object object) {
		return (object == null) || FIXED.get(object.getClass());
	}

	private static final ClassValue<Boolean> FIXED = new ClassValue<>() {
		@Override
		protected Boolean computeValue(final Class<?> type) {
			return (type == String.class) || (type == Boolean.class) || (type == Character.class) || (type == Class.class)
					|| (Number.class.isAssignableFrom(type) && (type.getPackage() == Number.class.getPackage()))
					|| Enum.class.isAssignableFrom(type) || (type == War3ID.class) || (type == JsonPrimitive.class)
					|| (type == JsonNull.class)
					// a function that keeps nothing
					|| (type.isHidden() && (type.getDeclaredFields().length == 0));
		}
	};

	private Object copy(final Object object) throws IllegalAccessException {
		if (isFixed(object)) {
			return object;
		}
		final Object known = this.made.get(object);
		if (known != null) {
			return known;
		}
		final Class<?> type = object.getClass();
		if (type.isArray()) {
			final int length = Array.getLength(object);
			final Object copy = Array.newInstance(type.getComponentType(), length);
			this.made.put(object, copy);
			if (type.getComponentType().isPrimitive()) {
				System.arraycopy(object, 0, copy, 0, length);
			}
			else {
				for (int i = 0; i < length; i++) {
					((Object[]) copy)[i] = copy(((Object[]) object)[i]);
				}
			}
			return copy;
		}
		if (object instanceof JsonElement) {
			final Object copy = ((JsonElement) object).deepCopy();
			this.made.put(object, copy);
			return copy;
		}
		if (object instanceof EnumSet) {
			final Object copy = ((EnumSet<?>) object).clone();
			this.made.put(object, copy);
			return copy;
		}
		if (type.getClassLoader() == null) {
			return copyOfCollection(object, type);
		}
		final Field[] fields = FIELDS.get(type);
		final Object copy = TestObjects.allocate(type);
		this.made.put(object, copy);
		for (final Field field : fields) {
			field.set(copy, copy(field.get(object)));
		}
		return copy;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private Object copyOfCollection(final Object object, final Class<?> type) throws IllegalAccessException {
		if (type == ArrayList.class) {
			final List<Object> copy = new ArrayList<>(((List<?>) object).size());
			this.made.put(object, copy);
			for (final Object element : (List<?>) object) {
				copy.add(copy(element));
			}
			return copy;
		}
		if ((type == HashSet.class) || (type == LinkedHashSet.class)) {
			final Set<Object> copy = type == HashSet.class ? new HashSet<>() : new LinkedHashSet<>();
			this.made.put(object, copy);
			for (final Object element : (Set<?>) object) {
				copy.add(copy(element));
			}
			return copy;
		}
		final Map<Object, Object> copy;
		if (type == HashMap.class) {
			copy = new HashMap<>();
		}
		else if (type == LinkedHashMap.class) {
			copy = new LinkedHashMap<>();
		}
		else if (type == EnumMap.class) {
			copy = ((EnumMap) object).clone();
		}
		else {
			throw new IllegalArgumentException("no copy of " + type);
		}
		this.made.put(object, copy);
		for (final Map.Entry<?, ?> entry : ((Map<?, ?>) object).entrySet()) {
			copy.put(copy(entry.getKey()), copy(entry.getValue()));
		}
		return copy;
	}

	/** Everything the object holds that can be changed, itself included, each once and in the order it is met. */
	static List<Object> changeable(final Object root) {
		final Map<Object, Object> met = new IdentityHashMap<>();
		final List<Object> all = new ArrayList<>();
		all.add(root);
		met.put(root, root);
		for (int i = 0; i < all.size(); i++) {
			for (final Object held : heldBy(all.get(i))) {
				if (!isFixed(held) && (met.put(held, held) == null)) {
					all.add(held);
				}
			}
		}
		return all;
	}

	static List<Object> heldBy(final Object object) {
		final List<Object> held = new ArrayList<>();
		final boolean library = object.getClass().getClassLoader() == null;
		if (library && (object instanceof Map)) {
			((Map<?, ?>) object).forEach((key, value) -> {
				held.add(key);
				held.add(value);
			});
		}
		else if (object instanceof JsonObject) {
			((JsonObject) object).entrySet().forEach(entry -> held.add(entry.getValue()));
		}
		else if ((library || (object instanceof JsonElement)) && (object instanceof Iterable)) {
			((Iterable<?>) object).forEach(held::add);
		}
		else if (object.getClass().isArray()) {
			for (int i = 0; i < Array.getLength(object); i++) {
				held.add(Array.get(object, i));
			}
		}
		else {
			for (final Field field : FIELDS.get(object.getClass())) {
				try {
					held.add(field.get(object));
				}
				catch (final IllegalAccessException exc) {
					throw new IllegalStateException(exc);
				}
			}
		}
		return held;
	}
}

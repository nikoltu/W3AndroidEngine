package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.etheller.warsmash.testing.TestObjects;

/**
 * The game's interface without its constructor, which needs the graphics, but with everything its class makes together
 * with each object: the parts that know the interface, and its empty lists and maps. So a test sets only what it is
 * about, and a part added to the interface is there in every test.
 */
public final class MadeInterface {
	/** More numbers than any point or rectangle the interface works in has; how long its own is cannot be read. */
	private static final int PLACE_SIZE = 16;

	private MadeInterface() {
	}

	public static MeleeUI ui() {
		return ui(MeleeUI.class);
	}

	public static <T extends MeleeUI> T ui(final Class<T> type) {
		final T ui = TestObjects.allocate(type);
		makeFinalFields(ui, MeleeUI.class, ui);
		return ui;
	}

	static MeleeUIInfoPanel.Portrait portrait() {
		final MeleeUIInfoPanel.Portrait portrait = TestObjects.allocate(MeleeUIInfoPanel.Portrait.class);
		makeFinalFields(portrait, MeleeUIInfoPanel.Portrait.class, null);
		return portrait;
	}

	/** Fields of types that can be made from nothing or from the interface alone; the others stay empty. */
	private static void makeFinalFields(final Object object, final Class<?> type, final MeleeUI ui) {
		try {
			for (final Field field : type.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()) || !Modifier.isFinal(field.getModifiers())
						|| field.getType().isPrimitive()) {
					continue;
				}
				final Object value = make(field, ui);
				if (value != null) {
					TestObjects.set(object, field.getName(), value);
				}
			}
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static Object make(final Field field, final MeleeUI ui) throws ReflectiveOperationException {
		final Class<?> type = field.getType();
		if (type == float[].class) {
			return new float[PLACE_SIZE];
		}
		if (type == EnumSet.class) {
			return noneOf(((ParameterizedType) field.getGenericType()).getActualTypeArguments()[0]);
		}
		if ((type == List.class) || (type == Collection.class)) {
			return new ArrayList<>();
		}
		if (type == Map.class) {
			return new HashMap<>();
		}
		if (type == Set.class) {
			return new HashSet<>();
		}
		if (type == Queue.class) {
			return new ConcurrentLinkedQueue<>();
		}
		if (type == Deque.class) {
			return new ArrayDeque<>();
		}
		if (Modifier.isAbstract(type.getModifiers()) || type.isArray() || (type == String.class) || (type == ShapeRenderer.class)) {
			return null;
		}
		for (final Constructor<?> constructor : type.getDeclaredConstructors()) {
			final Class<?>[] parameters = constructor.getParameterTypes();
			if ((parameters.length == 0) || ((parameters.length == 1) && (parameters[0] == MeleeUI.class) && (ui != null))) {
				constructor.setAccessible(true);
				return parameters.length == 0 ? constructor.newInstance() : constructor.newInstance(ui);
			}
		}
		return null;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static EnumSet<?> noneOf(final java.lang.reflect.Type constants) {
		return EnumSet.noneOf((Class) constants);
	}
}

package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;

/** A script reads from a field of an ability what it set there, of each kind, by level and by place in a level's list. */
class AbilityFieldReadBackTest {
	private final NativeTestWorld world = new NativeTestWorld();
	private final AbstractCAbility ability = new CAbilityGenericDoNothing(War3ID.fromString("AHtb"),
			War3ID.fromString("AHtb"), 1);

	AbilityFieldReadBackTest() throws Exception {
	}

	private JassValue call(final String name, final Object... arguments) {
		final JassValue[] values = new JassValue[arguments.length];
		for (int i = 0; i < arguments.length; i++) {
			final Object value = arguments[i];
			values[i] = value instanceof Integer ? IntegerJassValue.of((Integer) value)
					: value instanceof Double ? RealJassValue.of((Double) value)
							: value instanceof Boolean ? BooleanJassValue.of((Boolean) value)
									: value instanceof String ? new StringJassValue((String) value)
											: new HandleJassValue(null, value);
		}
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(values),
				this.world.program.getGlobalScope(), null);
	}

	private void field(final Object natives, final String id, final String column, final String slk) {
		final Element row = new Element(id, new DataTable(null));
		row.setField("field", column);
		row.setField("slk", slk);
		row.setField("index", "0");
		row.setField("repeat", "4");
		try {
			final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass.AbilityFieldNatives$Meta");
			final java.lang.reflect.Constructor<?> made = type.getDeclaredConstructor(Element.class);
			made.setAccessible(true);
			@SuppressWarnings("unchecked")
			final Map<String, Object> known = (Map<String, Object>) TestObjects.get(natives, "metaById");
			known.put(id, made.newInstance(row));
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private Object get(final String kind, final String name, final Object... arguments) {
		final JassValue value = call(name, arguments);
		switch (kind) {
		case "Integer":
			return value.visit(IntegerJassValueVisitor.getInstance());
		case "Real":
			return value.visit(RealJassValueVisitor.getInstance());
		case "Boolean":
			return value.visit(BooleanJassValueVisitor.getInstance());
		default:
			return value.visit(StringJassValueVisitor.getInstance());
		}
	}

	@Test
	void whatWasSetIsRead() throws Exception {
		final java.lang.reflect.Constructor<?> made = AbilityFieldNatives.class.getDeclaredConstructors()[0];
		made.setAccessible(true);
		final Object natives = made.newInstance(this.world.program, this.world.viewer);
		TestObjects.set(natives, "metaById", new HashMap<>());
		TestObjects.call(natives, "registerLevel", new Class<?>[0]);
		TestObjects.call(natives, "registerLevelArray", new Class<?>[0]);
		final Map<String, Object[]> values = new HashMap<>();
		values.put("Integer", new Object[] { 7, 0, -3 });
		values.put("Real", new Object[] { 2.5, 0.0, -0.25 });
		values.put("Boolean", new Object[] { true, false, true });
		values.put("String", new Object[] { "hfoo", "hkni", "hrif" });
		for (final String kind : new String[] { "Integer", "Real", "Boolean", "String" }) {
			final String type = "ability" + kind.toLowerCase(java.util.Locale.ROOT);
			field(natives, kind.substring(0, 3) + "1", kind + "One", "AbilityData");
			field(natives, kind.substring(0, 3) + "2", kind + "List", "AbilityData");
			final Object one = new ConvertedConstant(type + "levelfield",
					War3ID.fromString(kind.substring(0, 3) + "1").getValue());
			final Object list = new ConvertedConstant(type + "levelarrayfield",
					War3ID.fromString(kind.substring(0, 3) + "2").getValue());
			final Object[] set = values.get(kind);
			this.ability.setScriptField(kind + "List2#list", "");
			for (int i = 0; i < set.length; i++) {
				assertTrue(call("BlzSetAbility" + kind + "LevelField", this.ability, one, i, set[i])
						.visit(BooleanJassValueVisitor.getInstance()), kind);
				assertTrue(call("BlzSetAbility" + kind + "LevelArrayField", this.ability, list, 1, i, set[i])
						.visit(BooleanJassValueVisitor.getInstance()), kind);
			}
			for (int i = 0; i < set.length; i++) {
				assertEquals(set[i], get(kind, "BlzGetAbility" + kind + "LevelField", this.ability, one, i));
				assertEquals(set[i], get(kind, "BlzGetAbility" + kind + "LevelArrayField", this.ability, list, 1, i));
			}
		}
	}
}

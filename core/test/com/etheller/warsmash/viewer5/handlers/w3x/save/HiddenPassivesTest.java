package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * Passives and auras a script gives as custom maps do, in a spell book its player may not have, and raises far up: they
 * do to their carrier and the units around it what the same ability with those numbers at its only level does.
 */
class HiddenPassivesTest {
	private static final int SECOND = ScriptedGame.SECOND;
	private static final int LEVELS = 30;
	private static final String BOOK = "x0bk";
	private static final String MANY = "x0m0";
	private static final String ONE = "x0n0";

	private static final String[] CODES = { "AHab", "AHad", "AOae", "AOac", "AUau", "AUav", "AEar", "AEah", "AIde",
			"AImm", "AIat", "AIab", "AImr", "AIms", "AIas", "AIva", "Aamk", "AOcr", "AEev", "AUts", "AIcb",
			"Arel", "AIrm", "ANde", "ANbr", "Aoar", "Aabr", "Aarm", "Aasl", "AIsr", "Assk", "Aakb", "Apxf", "Aspi" };

	private static void row(final List<String> lines, final String id, final String code, final int from, final int to,
			final int shift, final float scale) {
		lines.addAll(List.of("[" + id + "]", "code=" + code, "levels=" + (shift == 0 ? LEVELS : 1), "checkDep=0"));
		for (int level = from; level <= to; level++) {
			for (char field = 'A'; field <= 'F'; field++) {
				lines.add("Data" + field + (level - shift) + "=" + (level * scale));
			}
			lines.addAll(List.of("Area" + (level - shift) + "=600", "BuffID" + (level - shift) + "=B0hp",
					"targs" + (level - shift) + "=ground,air,friend,self,enemy,neutral,vuln,invu"));
		}
	}

	private static Map<String, Float> numbers(final CUnit unit) {
		final Map<String, Float> numbers = new TreeMap<>();
		numbers.put("life", (float) unit.getMaximumLife());
		numbers.put("mana", (float) unit.getMaximumMana());
		numbers.put("life back", unit.getLifeRegenBonus());
		numbers.put("mana back", unit.getManaRegen());
		numbers.put("speed", (float) unit.getSpeed());
		numbers.put("armour", unit.getCurrentDefenseDisplay() + unit.getTotalTemporaryDefenseBonus());
		numbers.put("damage", (float) unit.getUnitSpecificAttacks().get(0).getTotalTemporaryDamageBonus());
		numbers.put("attacks", unit.getUnitSpecificAttacks().get(0).getTotalAttackSpeedPercent());
		return numbers;
	}

	private static void compare(final StringBuilder wrong, final String code, final int level, final float scale)
			throws IOException {
		final List<String> abilities = new ArrayList<>(List.of("[" + BOOK + "]", "code=Aspb", "levels=1", "DataA1=" + MANY,
				"DataC1=1", "DataD1=1", "checkDep=0"));
		row(abilities, MANY, code, 1, LEVELS, 0, scale);
		row(abilities, ONE, code, level, level, level - 1, scale);
		final String[] plain = { ScriptedGame.FIGHTER, "acquire=0", "manaN=500", "mana0=300", "regenMana=1",
				"type=_" };
		final List<String> units = new ArrayList<>();
		for (final String id : new String[] { "[x001]", "[x002]" }) {
			units.add(id);
			units.addAll(List.of(plain));
		}
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data().units(units.toArray(new String[0]))
				.abilities(abilities.toArray(new String[0]))
				.script("native SetUnitAbilityLevel takes unit u, integer a, integer l returns integer",
						"native UnitAddAbility takes unit u, integer a returns boolean",
						"native SetPlayerAbilityAvailable takes player p, integer a, boolean b returns nothing"));
		try {
			game.playTo(1);
			final CUnit hidden = game.unit("x001", 0, 1000, 1000);
			final CUnit besideHidden = game.unit("x001", 0, 1100, 1000);
			final CUnit known = game.unit("x002", 0, 3500, 3500);
			final CUnit besideKnown = game.unit("x002", 0, 3600, 3500);
			game.step(2);
			final int book = War3ID.fromString(BOOK).getValue();
			game.call("SetPlayerAbilityAvailable", game.simulation.getPlayer(0), book, false);
			game.call("UnitAddAbility", hidden, book);
			game.call("UnitAddAbility", known, War3ID.fromString(ONE).getValue());
			game.step(SECOND);
			assertEquals(level, game.call("SetUnitAbilityLevel", hidden, War3ID.fromString(MANY).getValue(), level)
					.visit(IntegerJassValueVisitor.getInstance()), code);
			game.step(6 * SECOND);
			final Map<String, Float> expected = numbers(known);
			final Map<String, Float> is = numbers(hidden);
			if (!expected.equals(is)) {
				wrong.append(code + " " + level + " x" + scale + " carrier " + expected + "\n  is " + is + "\n");
			}
			final Map<String, Float> around = numbers(besideKnown);
			final Map<String, Float> isAround = numbers(besideHidden);
			if (!around.equals(isAround)) {
				wrong.append(code + " " + level + " x" + scale + " beside " + around + "\n  is " + isAround + "\n");
			}
		}
		finally {
			game.close();
		}
	}

	@Test
	void aPassiveInAHiddenBookGivesWhatItsLevelSays() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final String code : CODES) {
			for (final int level : new int[] { 17, LEVELS }) {
				for (final float scale : new float[] { 1, 0.01f }) {
					compare(wrong, code, level, scale);
				}
			}
		}
		assertEquals("", wrong.toString());
	}
}

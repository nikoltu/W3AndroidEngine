package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Abilities of a map whose data lead back to themselves. */
class AbilitiesInARingTest {
	private static final String BOOK = "\ncode=Aspb\nlevels=1\nDataC1=3\nDataD1=3\nDataE1=spellbook\nDataA1=";
	private static final String SPELL = "\ncode=ANcl\nlevels=1\nDataB1=0\nDataC1=1\nDataF1=berserk";
	private static final String UPGRADE = "\ncode=ANeg\nlevels=1\nDataA1=0.1\nDataB1=5\nDataC1=";

	/** The abilities in the order of their names, then those left when the first of the list is removed. */
	private static String abilities(final String list, final String... rows) throws IOException {
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data()
				.units("[x002]", ScriptedGame.FIGHTER, "abilList=" + list).abilities(rows)
				.script("native UnitRemoveAbility takes unit u, integer a returns boolean"));
		try {
			game.playTo(1);
			final CUnit unit = game.unit("x002", 0, 1000, 1000);
			game.step(5);
			final String all = sorted(unit);
			game.call("UnitRemoveAbility", unit, War3ID.fromString(list.substring(0, 4)).getValue());
			game.step(5);
			return all + "| " + sorted(unit);
		}
		finally {
			game.close();
		}
	}

	private static String sorted(final CUnit unit) {
		final StringBuilder text = new StringBuilder();
		unit.getAbilities().stream().map(ability -> ability.getAlias().toString()).filter(alias -> alias.startsWith("x0"))
				.sorted().forEach(alias -> text.append(alias).append(' '));
		return text.toString();
	}

	@Test
	void aBookInItselfOpensOnce() throws IOException {
		assertEquals("x0b1 x0s1 | ", abilities("x0b1", "[x0b1]" + BOOK + "x0b1,x0s1", "[x0s1]" + SPELL));
	}

	@Test
	void booksInEachOtherOpenOnce() throws IOException {
		assertEquals("x0b1 x0b2 x0s1 x0s2 | ", abilities("x0b1", "[x0b1]" + BOOK + "x0b2,x0s1",
				"[x0b2]" + BOOK + "x0b1,x0s2", "[x0s1]" + SPELL, "[x0s2]" + SPELL));
	}

	@Test
	void anUpgradeThatReplacesItselfStays() throws IOException {
		assertEquals("x0e1 x0s1 | x0s1 ", abilities("x0e1,x0s1", "[x0e1]" + UPGRADE + "x0e1,x0s1\nDataD1=x0s1,x0e1",
				"[x0s1]" + SPELL));
	}

	@Test
	void upgradesThatUndoEachOtherEnd() throws IOException {
		assertEquals("x0e1 x0e2 x0s1 | x0e2 x0s1 ", abilities("x0e1,x0e2,x0s1", "[x0e1]" + UPGRADE + "x0s1,x0s2",
				"[x0e2]" + UPGRADE + "x0s2,x0s1", "[x0s1]" + SPELL, "[x0s2]" + SPELL));
	}
}

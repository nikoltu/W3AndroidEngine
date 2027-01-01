package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The same ability of a unit and of items it carries: whichever goes, the others stay as they were alone. */
class SameAbilityTwiceTest {
	private static final int SPELL = War3ID.fromString("Q000").getValue();
	private static final int ITEM = War3ID.fromString("xi01").getValue();
	/** What no item has: a unit has one inventory, roots are its walking, and a pit has its rally point. */
	private static final String OF_UNITS_ONLY = "AInv|Aroo|Asac";
	/** One or two of each family, or those of the environment's ODD_ONLY. */
	private static final String USUAL = "AIde|AIab|AHad|AHab|AIml|AIms|AIsx|AHbh|AEev|AIev|Afbk|AIll|ANcl|AImb|AHds|AIcb|Apoi|AUau";

	private final List<String> wrong = new ArrayList<>();

	private static ScriptedGame game(final String id) throws IOException {
		return new ScriptedGame(new ScriptedGame.Data()
				.units("[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "abilList=AInv", "manaN=500", "mana0=500",
						"[x003]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0")
				.items("[xi01]", "HP=75", "droppable=1", "usable=1", "class=Permanent", "abilList=Q000")
				.abilities(new BehaviorSpells(id).abilities(), "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1",
						"DataC1=1", "DataD1=1", "DataE1=1",
						CustomSpellDataTest.Told.row(id).replaceFirst("\\[" + id + "\\]", "[Q000]"))
				.script("native UnitAddAbility takes unit u, integer a returns boolean",
						"native UnitRemoveAbility takes unit u, integer a returns boolean",
						"native UnitAddItemById takes unit u, integer i returns item",
						"native UnitRemoveItem takes unit u, item i returns nothing"));
	}

	private static Map<String, String> state(final ScriptedGame game, final CUnit unit) {
		game.step(110);
		final Map<String, String> state = new TreeMap<>(BehaviorSpells.state(unit));
		state.keySet().removeIf(key -> key.matches("(?i).*inventory.*|production\\..*|vertexColor"));
		return state;
	}

	/** The order they stand in does not matter, nor whether an empty table was ever made. */
	private static List<String> sorted(final String value) {
		final List<String> parts = new ArrayList<>(Arrays.asList(value.replace("size 0", "null").split("[\\[\\], ]+")));
		Collections.sort(parts);
		return parts;
	}

	private void same(final String id, final String when, final Map<String, String> expected, final Map<String, String> actual) {
		expected.forEach((key, value) -> {
			if (!sorted(value).equals(sorted(String.valueOf(actual.get(key))))) {
				this.wrong.add(id + " " + when + ": " + key + " " + value + " -> " + actual.get(key));
			}
		});
	}

	private static CItem take(final ScriptedGame game, final CUnit unit) {
		return game.call("UnitAddItemById", unit, ITEM).visit(ObjectJassValueVisitor.getInstance());
	}

	private void play(final String id) throws IOException {
		final ScriptedGame game = game(id);
		try {
			game.playTo(1);
			final CUnit unit = game.unit("x002", 0, 1000, 1000);
			game.unit("x003", 0, 1100, 1000);
			final Map<String, String> bare = state(game, unit);
			final CItem first = take(game, unit);
			final Map<String, String> oneItem = state(game, unit);
			final CItem second = take(game, unit);
			state(game, unit);
			game.call("UnitRemoveItem", unit, first);
			same(id, "one of two items dropped", oneItem, state(game, unit));
			game.call("UnitRemoveItem", unit, second);
			same(id, "both items dropped", bare, state(game, unit));
			game.call("UnitAddAbility", unit, SPELL);
			final Map<String, String> own = state(game, unit);
			final CItem third = take(game, unit);
			state(game, unit);
			game.call("UnitRemoveItem", unit, third);
			same(id, "its item dropped beside its own", own, state(game, unit));
			final CItem fourth = take(game, unit);
			state(game, unit);
			game.call("UnitRemoveAbility", unit, SPELL);
			same(id, "its own removed beside its item", oneItem, state(game, unit));
			game.call("UnitRemoveItem", unit, fourth);
			same(id, "all gone", bare, state(game, unit));
		}
		catch (final RuntimeException exc) {
			this.wrong.add(id + " " + OddAbilityDataTest.stack(exc));
		}
		finally {
			game.close();
		}
	}

	@Test
	void whatGoesTakesOnlyItsOwn() throws IOException {
		final String only = System.getenv("ODD_ONLY");
		for (final String id : CustomSpellDataTest.ids()) {
			if (id.matches(only != null ? only : USUAL) && !id.matches(OF_UNITS_ONLY)) {
				play(id);
			}
		}
		assertEquals("", String.join("\n", this.wrong));
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedGame;

/** What the natives tell of a player's food and units while heroes and soldiers die and come back. */
class ReturnedUnitCountsTest {
	private static final int SECOND = ScriptedGame.SECOND;
	private static final int REINCARNATION_SECONDS = 3;
	private static final String SOLDIER = "x001";
	private static final String CASTER = "x002";
	private static final String[] HEROES = { "Xh0A", "Xh0B", "Xh0C", "Xh0D", "Xh0E" };
	private static final int A = 0;
	private static final int B = 1;
	private static final int C = 2;

	private ScriptedGame scripted;
	private CSimulation game;

	private static ScriptedGame.Data data() {
		final List<String> units = new ArrayList<>(Arrays.asList("[x001]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0",
				"[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "fused=0", "manaN=500", "mana0=500",
				"abilList=AHre"));
		for (final String hero : HEROES) {
			units.addAll(Arrays.asList("[" + hero + "]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "STR=22", "AGI=13",
					"INT=17", "Primary=STR", "fused=5", "Propernames=First", "nameCount=1"));
			if (hero.equals(HEROES[C])) {
				units.add("abilList=AOre");
			}
		}
		return new ScriptedGame.Data().units(units.toArray(new String[0]))
				.abilities("[AOre]", "code=AOre", "levels=1", "Cool1=240", "DataA1=" + REINCARNATION_SECONDS, //
						"[AHre]", "code=AHre", "levels=1", "Area1=900", "DataA1=6", "Cast1=0",
						"targs1=ground,dead,friend,self,organic,mechanical,nonhero")
				.script("native GetPlayerTechCount takes player p, integer id, boolean specific returns integer",
						"native GetPlayerTypedUnitCount takes player p, string name, boolean incomplete, boolean upgrades returns integer",
						"native GetPlayerUnitCount takes player p, boolean incomplete returns integer",
						"native ReviveHero takes unit u, real x, real y, boolean show returns boolean",
						"native IssueImmediateOrder takes unit u, string order returns boolean");
	}

	private int number(final String nativeName, final Object... arguments) {
		return this.scripted.call(nativeName, arguments).visit(IntegerJassValueVisitor.getInstance());
	}

	private int techCount(final String type) {
		return number("GetPlayerTechCount", this.game.getPlayer(0), War3ID.fromString(type).getValue(), true);
	}

	private void assertCounts(final String when, final int food, final int heroes, final int units, final int soldiers,
			final int... eachHero) {
		assertEquals(food, this.game.getPlayer(0).getFoodUsed(), when + ": food");
		assertEquals(heroes, techCount("HERO"), when + ": heroes");
		assertEquals(soldiers, techCount(SOLDIER), when + ": soldiers");
		assertEquals(units, number("GetPlayerUnitCount", this.game.getPlayer(0), true), when + ": units");
		assertEquals(units, number("GetPlayerUnitCount", this.game.getPlayer(0), false), when + ": finished units");
		for (int i = 0; i < HEROES.length; i++) {
			assertEquals(eachHero[i], techCount(HEROES[i]), when + ": " + HEROES[i]);
		}
	}

	private int typedCount(final String name) {
		return number("GetPlayerTypedUnitCount", this.game.getPlayer(0),
				StringJassValue.of(name), true, true);
	}

	@Test
	void foodAndCountsFollowEveryDeathAndReturn() throws IOException {
		this.scripted = new ScriptedGame(data());
		try {
			this.game = this.scripted.simulation;
			// its name in the unit tables of the game, which made-up data has not
			TestObjects.set(this.game.getUnitData().getUnitType(War3ID.fromString(SOLDIER)), "legacyName", "soldier");
			this.scripted.playTo(1);
			final CUnit[] heroes = new CUnit[HEROES.length];
			for (int i = 0; i < HEROES.length; i++) {
				heroes[i] = this.scripted.unit(HEROES[i], 0, 1000 + (i * 200), 1000);
			}
			final CUnit soldier = this.scripted.unit(SOLDIER, 0, 1000, 1500);
			this.scripted.unit(SOLDIER, 0, 1200, 1500);
			final CUnit caster = this.scripted.unit(CASTER, 0, 1100, 1700);
			this.scripted.step(2);
			assertCounts("start", 29, 5, 8, 2, 1, 1, 1, 1, 1);
			assertEquals(2, typedCount("soldier"));

			soldier.kill(this.game);
			heroes[A].kill(this.game);
			heroes[B].kill(this.game);
			heroes[C].kill(this.game);
			this.scripted.step(SECOND);
			assertTrue(heroes[C].isDead() && heroes[C].isFalseDeath());
			assertCounts("three dead, one to reincarnate", 29 - 12, 3, 5, 1, 0, 0, 1, 1, 1);
			assertEquals(1, typedCount("soldier"));

			assertTrue(this.scripted.call("ReviveHero", heroes[B], 1200f, 1000f, false)
					.visit(BooleanJassValueVisitor.getInstance()));
			assertCounts("a hero revived", 29 - 7, 4, 6, 1, 0, 1, 1, 1, 1);
			this.scripted.step(1);
			assertCounts("a hero revived, a step on", 29 - 7, 4, 6, 1, 0, 1, 1, 1, 1);

			this.scripted.step((REINCARNATION_SECONDS + 1) * SECOND);
			assertFalse(heroes[C].isDead());
			assertCounts("one reincarnated", 29 - 7, 4, 6, 1, 0, 1, 1, 1, 1);

			assertTrue(this.scripted.call("IssueImmediateOrder", caster,
					StringJassValue.of("resurrection"))
					.visit(BooleanJassValueVisitor.getInstance()));
			this.scripted.step(2 * SECOND);
			assertFalse(soldier.isDead());
			assertCounts("a soldier resurrected", 29 - 5, 4, 7, 2, 0, 1, 1, 1, 1);
			assertEquals(2, typedCount("soldier"));
		}
		finally {
			this.scripted.close();
		}
	}
}

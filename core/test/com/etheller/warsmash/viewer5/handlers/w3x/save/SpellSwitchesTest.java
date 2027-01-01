package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;

/** The fields of a few spells that are off in the original's own data and that custom maps switch on. */
class SpellSwitchesTest {
	private static final int SECOND = ScriptedGame.SECOND;

	private static ScriptedGame game(final String... ability) throws IOException {
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data()
				.units("[x001]", ScriptedGame.FIGHTER, "acquire=0", "goldcost=100", "bountyplus=30", "bountydice=0",
						"bountysides=0", //
						"[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "castpt=0", "abilList=Aspl") //
				.abilities(ability));
		game.playTo(1);
		return game;
	}

	@Test
	void transmuteAlsoPaysTheBountyWhenItsDataSaySo() throws IOException {
		for (final int allowed : new int[] { 0, 1 }) {
			final ScriptedGame game = game("[Aspl]", "code=ANtm", "levels=1", "Rng1=900", "DataA1=0.5", "DataC1=9",
					"DataD1=" + allowed, "Missilespeed=2000", "MissileHoming=1", "targs1=ground,enemy");
			try {
				game.simulation.getPlayer(1).setPlayerState(game.simulation, CPlayerState.GIVES_BOUNTY, 1);
				final CUnit caster = game.unit("x002", 0, 1000, 1000);
				final CUnit victim = game.unit("x001", 1, 1200, 1000);
				game.step(2);
				final int before = game.simulation.getPlayer(0).getGold();
				assertTrue(caster.order(game.simulation, OrderIds.transmute, victim));
				game.step(2 * SECOND);
				assertTrue(victim.isDead());
				assertEquals(50 + (allowed * 30), game.simulation.getPlayer(0).getGold() - before);
			}
			finally {
				game.close();
			}
		}
	}

	@Test
	void drunkenHazeStopsTheAttacksItsDataName() throws IOException {
		for (final int prevented : new int[] { 0, 1, 2 }) {
			final ScriptedGame game = game("[Aspl]", "code=ANdh", "levels=1", "Rng1=900", "Area1=200",
					"DataA1=" + prevented, "DataC1=0.1", "Dur1=3", "HeroDur1=3", "BuffID1=BNdh", "Missilespeed=2000",
					"MissileHoming=1", "targs1=ground,enemy");
			try {
				final CUnit caster = game.unit("x002", 0, 1000, 1000);
				final CUnit fighter = game.unit("x001", 1, 1200, 1000);
				final CUnit foe = game.unit("x001", 0, 1260, 1000);
				game.step(2);
				assertTrue(caster.order(game.simulation, OrderIds.drunkenhaze, fighter));
				game.step(SECOND);
				fighter.order(game.simulation, OrderIds.attack, foe);
				game.step(SECOND);
				assertEquals(prevented == 1, foe.getLife() == foe.getMaximumLife(), "prevented " + prevented);
				game.step(2 * SECOND);
				foe.setLife(game.simulation, foe.getMaximumLife());
				fighter.order(game.simulation, OrderIds.attack, foe);
				game.step(2 * SECOND);
				assertTrue(foe.getLife() < foe.getMaximumLife(), "after the haze of " + prevented);
			}
			finally {
				game.close();
			}
		}
	}

	@Test
	void resurrectionRaisesInvulnerableUnitsWhenItsDataSaySo() throws IOException {
		for (final int invulnerable : new int[] { 0, 1 }) {
			final ScriptedGame game = game("[Aspl]", "code=AHre", "levels=1", "Area1=900", "DataA1=6",
					"DataB1=" + invulnerable, "targs1=ground,dead,friend,self,organic,mechanical,nonhero");
			try {
				final CUnit caster = game.unit("x002", 0, 1000, 1000);
				final CUnit fallen = game.unit("x001", 0, 1200, 1000);
				game.step(2);
				fallen.kill(game.simulation);
				game.step(4 * SECOND);
				assertTrue(caster.order(game.simulation, OrderIds.resurrection, null));
				game.step(SECOND);
				assertFalse(fallen.isDead());
				assertEquals(invulnerable == 1, fallen.isInvulnerable());
			}
			finally {
				game.close();
			}
		}
	}

	@Test
	void theSpellsOfABookShareTheirCooldownWhenItsDataSaySo() throws IOException {
		for (final int shared : new int[] { 0, 1 }) {
			final ScriptedGame game = game("[Aspl]", "code=Aspb", "levels=1", "DataA1=x0s1,x0s2", "DataB1=" + shared,
					"DataC1=2", "DataD1=2", //
					"[x0s1]", "code=ANcl", "levels=1", "DataB1=0", "DataC1=1", "DataF1=berserk", "Cool1=3", //
					"[x0s2]", "code=ANcl", "levels=1", "DataB1=0", "DataC1=1", "DataF1=channel", "Cool1=8");
			try {
				final CUnit caster = game.unit("x002", 0, 1000, 1000);
				game.step(2);
				assertTrue(caster.order(game.simulation, OrderIds.berserk, null));
				game.step(SECOND);
				assertTrue(ticksLeft(game, caster, "x0s1") > 0);
				assertEquals(shared * ticksLeft(game, caster, "x0s1"), ticksLeft(game, caster, "x0s2"));
				game.step(3 * SECOND);
				assertEquals(0, ticksLeft(game, caster, "x0s2"));
				assertTrue(caster.order(game.simulation, OrderIds.channel, null));
				game.step(SECOND);
				assertEquals(shared * ticksLeft(game, caster, "x0s2"), ticksLeft(game, caster, "x0s1"));
			}
			finally {
				game.close();
			}
		}
	}

	@Test
	void aSpellOfABookWaitsUnseenByScriptsAndTakesNoOrderOfOne() throws IOException {
		final String[] natives = {
				"native BlzGetUnitAbilityCooldownRemaining takes unit u, integer a returns real",
				"native IssueImmediateOrder takes unit u, string o returns boolean",
				"native IssueImmediateOrderById takes unit u, integer o returns boolean",
				"native IssueTargetOrder takes unit u, string o, widget w returns boolean",
				"native IssueTargetOrderById takes unit u, integer o, widget w returns boolean",
				"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
				"native IssuePointOrderById takes unit u, integer o, real x, real y returns boolean" };
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data()
				.units("[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "castpt=0", "abilList=Aspl")
				.abilities("[Aspl]", "code=Aspb", "levels=1", "DataA1=x0s1,x0s2,x0s3", "DataB1=1", "DataC1=3", "DataD1=3",
						"[x0s1]", "code=ANcl", "levels=1", "DataB1=0", "DataC1=1", "DataF1=berserk", "Cool1=12", //
						"[x0s2]", "code=ANcl", "levels=1", "DataB1=1", "DataC1=1", "DataF1=acidbomb", "Cool1=6", "Rng1=900",
						"[x0s3]", "code=ANcl", "levels=1", "DataB1=2", "DataC1=1", "DataF1=blizzard", "Cool1=6", "Rng1=900")
				.script(natives));
		try {
			game.playTo(1);
			final CUnit caster = game.unit("x002", 0, 1000, 1000);
			final CUnit other = game.unit("x002", 1, 1200, 1000);
			game.step(2);
			assertFalse(answer(game, "IssueImmediateOrder", caster, StringJassValue.of("berserk")));
			assertFalse(answer(game, "IssueImmediateOrderById", caster, OrderIds.berserk));
			assertFalse(answer(game, "IssueTargetOrder", caster, StringJassValue.of("acidbomb"), other));
			assertFalse(answer(game, "IssueTargetOrderById", caster, OrderIds.acidbomb, other));
			assertFalse(answer(game, "IssuePointOrder", caster, StringJassValue.of("blizzard"), 1100f, 1100f));
			assertFalse(answer(game, "IssuePointOrderById", caster, OrderIds.blizzard, 1100f, 1100f));
			assertEquals(0, ticksLeft(game, caster, "x0s1"));
			assertTrue(caster.order(game.simulation, OrderIds.berserk, null));
			game.step(SECOND);
			assertEquals(11, seen(game, caster, "x0s1"), 0.2);
			assertEquals(0, seen(game, caster, "x0s2"));
			assertTrue(ticksLeft(game, caster, "x0s2") > 10 * SECOND);
			game.step(12 * SECOND);
			assertTrue(caster.order(game.simulation, OrderIds.acidbomb, other));
			game.step(SECOND);
			assertEquals(5, seen(game, caster, "x0s2"), 0.2);
			assertEquals(0, seen(game, caster, "x0s1"));
		}
		finally {
			game.close();
		}
	}

	private static boolean answer(final ScriptedGame game, final String name, final Object... arguments) {
		return game.call(name, arguments).visit(BooleanJassValueVisitor.getInstance());
	}

	private static double seen(final ScriptedGame game, final CUnit unit, final String spell) {
		return game.call("BlzGetUnitAbilityCooldownRemaining", unit, War3ID.fromString(spell).getValue())
				.visit(RealJassValueVisitor.getInstance());
	}

	private static int ticksLeft(final ScriptedGame game, final CUnit unit, final String spell) {
		return unit.getCooldownRemainingTicks(game.simulation, War3ID.fromString(spell));
	}
}

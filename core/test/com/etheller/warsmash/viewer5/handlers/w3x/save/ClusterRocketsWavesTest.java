package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** Measured on 1.29 with the bottles of Bloody Pirates, which are Cluster Rockets of 2.5 damage each 0.25 s. */
class ClusterRocketsWavesTest {
	private static final class Bottles extends ContinuedGame.Story {
		private final String duration;
		/** Where each bottle flies to. */
		private final List<AbilityTarget> flights = new ArrayList<>();

		private Bottles(final String duration) {
			this.duration = duration;
		}

		@Override
		String script() {
			return "native IssuePointOrderById takes unit u, integer o, real x, real y returns boolean\n"
					+ "function main takes nothing returns nothing\nendfunction\nfunction config takes nothing returns nothing\nendfunction\n";
		}

		@Override
		String units() {
			return "[x006]\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nacquire=0\nmanaN=400\nmana0=400\nregenMana=0\nabilList=Xcs1\n"
					+ "[x005]\n" + OldSaveWorld.FIGHTER + "\nregenHP=0\nweapsOn=0\ncanFlee=0\n";
		}

		@Override
		String abilities() {
			return "[Xcs1]\ncode=ANcs\nlevels=1\nRng1=900\nArea1=200\nCost1=10\nDur1=1\nHeroDur1=1\ntargs1=ground,enemies\n"
					+ "DataA1=2.5\nDataB1=0.25\nDataC1=6\nDataD1=500\nDataE1=1\nDataF1=" + this.duration
					+ "\nBuffID1=BNcs\nMissilespeed=900\n";
		}

		@Override
		void shown(final String method, final Object[] args) {
			if (method.equals("spawnProjectileArt") && (args[0] instanceof CProjectile)) {
				this.flights.add(((CProjectile) args[0]).getTarget());
			}
		}
	}

	private static boolean stunned(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getAlias().equals(War3ID.fromString("BNcs"))) {
				return true;
			}
		}
		return false;
	}

	/** The steps from the cast to each hit: 0.8 s to the first, and the step in which the cast ended. */
	private static List<Integer> hits(final String duration, final float distance) throws IOException {
		final Bottles story = new Bottles(duration);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		final CUnit caster = game.place("x006", 0, 600, 1000);
		final CUnit target = game.place("x005", 1, 600 + distance, 1000);
		assertTrue(ItemsInTheirEventsTest.flag(
				game.call("IssuePointOrderById", caster, OrderIds.clusterrockets, target.getX(), target.getY())));
		final int[] events = new int[1];
		final List<Integer> told = new ArrayList<>();
		target.addEvent(new CWidgetEvent(null, target, null, JassGameEventsWar3.EVENT_UNIT_DAMAGED, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				if (((CommonTriggerExecutionScope) scope).getDamageEvent().getDamage() == 0) {
					told.add(game.game.getGameTurnTick());
				}
				else {
					events[0]++;
				}
			}
		});
		final List<Integer> hits = new ArrayList<>();
		int cast = -1;
		int stunEnd = -1;
		float life = target.getLife();
		for (int i = 0; i < 100; i++) {
			game.playTo(game.game.getGameTurnTick() + 1);
			if ((cast < 0) && !story.flights.isEmpty()) {
				cast = game.game.getGameTurnTick();
			}
			if (!hits.isEmpty() && (stunEnd < 0) && !stunned(target)) {
				stunEnd = game.game.getGameTurnTick();
			}
			if (target.getLife() < life) {
				assertEquals(2.5f, life - target.getLife(), 0.01f);
				// the stun lasts its own second, however long the waves go on
				assertTrue((hits.size() >= 4) || stunned(target), "stunned by hit " + hits.size());
				life = target.getLife();
				hits.add(game.game.getGameTurnTick() - cast);
			}
		}
		assertEquals(hits.size(), events[0], "one event for each hit");
		assertEquals(1, told.size(), "one of no damage");
		assertEquals(stunEnd, told.get(0), 1, "when the stun is over");
		assertEquals(6, story.flights.size());
		final Set<String> sides = new HashSet<>();
		for (final AbilityTarget flight : story.flights) {
			sides.add((flight.getX() < target.getX()) + " " + (flight.getY() < target.getY()));
		}
		assertTrue(sides.size() >= 3, "they come down all around, not on one spot: " + sides);
		game.close();
		return hits;
	}

	@Test
	void withoutADurationTheOneWaveHits() throws IOException {
		assertEquals(List.of(17), hits("0", 600));
		assertEquals(List.of(17), hits("0", 750));
	}

	@Test
	void withASecondThereAreFourWaves() throws IOException {
		assertEquals(List.of(17, 22, 27, 32), hits("1", 630));
	}

	/** The game's own data: no fifth wave for the hundredth over. */
	@Test
	void theLengthOfTheGamesDataGivesFourWavesToo() throws IOException {
		assertEquals(List.of(17, 22, 27, 32), hits("1.01", 630));
		assertEquals(List.of(17, 22), hits("0.5", 630));
		assertEquals(List.of(17, 22, 27, 32, 37, 42), hits("1.5", 630));
	}
}

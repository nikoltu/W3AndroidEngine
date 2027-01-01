package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** An order to attack a unit given to one that has no weapon, or that stands too near to use it. */
class AttackOrderByUnfitUnitTest {
	private static final int POINT_ORDER = 39;
	private static final int TARGET_ORDER = 40;
	private static final String UNITS = BehaviorSpells.type("x0a1", "weapsOn=0")
			+ BehaviorSpells.type("x0a2", "rangeN1=1000", "minRange=250", "weapTp1=artillery", "Missilespeed=900",
					"MissileHoming=0", "Farea1=60", "Harea1=100", "Qarea1=150", "Hfact1=0.5", "Qfact1=0.25",
					"splashTargs1=ground,enemy");

	private static ContinuedGame begun() throws IOException {
		final ContinuedGame game = new ContinuedGame(new MeasuredEventsTest.Heard(UNITS, "", "AHds"));
		game.playTo(2);
		return game;
	}

	private static boolean attack(final ContinuedGame game, final CUnit unit, final CUnit target) {
		game.said.clear();
		return ((BooleanJassValue) game.call("IssueTargetOrderById", unit, OrderIds.attack, target)).getValue();
	}

	private static boolean told(final ContinuedGame game, final int event) {
		return game.said.stream().anyMatch(line -> line.split(" ")[1].equals("event")
				&& line.split(" ")[2].equals(String.valueOf(event)));
	}

	@Test
	void aUnitWithoutAWeaponWalksToWhereTheTargetStands() throws IOException {
		final ContinuedGame game = begun();
		final CUnit unit = game.place("x0a1", 0, 1000, 1000);
		final CUnit foe = game.place("x0a1", 1, 1600, 1000);
		game.playTo(4);
		assertTrue(attack(game, unit, foe));
		assertTrue(told(game, POINT_ORDER));
		assertFalse(told(game, TARGET_ORDER));
		game.playTo(100);
		assertTrue(unit.getX() > 1450, "it stands at " + unit.getX());
		game.close();
	}

	@Test
	void aSiegeUnitBacksOffFromATargetThatIsTooNearAndShoots() throws IOException {
		final ContinuedGame game = begun();
		final CUnit unit = game.place("x0a2", 0, 1000, 1000);
		final CUnit foe = game.place("x0a1", 1, 1230, 1000);
		game.playTo(4);
		final float life = foe.getLife();
		assertTrue(attack(game, unit, foe));
		assertTrue(told(game, POINT_ORDER));
		assertFalse(told(game, TARGET_ORDER));
		game.playTo(200);
		assertTrue(unit.distance(foe) >= 250, "it stands " + unit.distance(foe) + " away");
		assertTrue(unit.distance(foe) < 400, "it stands " + unit.distance(foe) + " away");
		assertTrue(foe.getLife() < life, "it does not shoot");
		foe.setX(unit.getX() + 150, game.game.getWorldCollision(), game.game.getRegionManager());
		foe.setY(unit.getY(), game.game.getWorldCollision(), game.game.getRegionManager());
		final float again = foe.getLife();
		game.playTo(400);
		assertTrue(unit.distance(foe) >= 250, "followed, it stands " + unit.distance(foe) + " away");
		assertTrue(foe.getLife() < again, "it does not shoot what has followed");
		game.close();
	}

	@Test
	void aSiegeUnitStaysWhereItCanShoot() throws IOException {
		final ContinuedGame game = begun();
		final CUnit unit = game.place("x0a2", 0, 1000, 1000);
		final CUnit foe = game.place("x0a1", 1, 1600, 1000);
		game.playTo(4);
		final float life = foe.getLife();
		assertTrue(attack(game, unit, foe));
		assertTrue(told(game, TARGET_ORDER));
		assertFalse(told(game, POINT_ORDER));
		game.playTo(150);
		assertEquals(1000, unit.getX(), 1);
		assertTrue(foe.getLife() < life);
		game.close();
	}

	/** Shut in by buildings, or at the edge of the map: it keeps the order and shoots once the target has gone. */
	@Test
	void aSiegeUnitThatCannotBackOffKeepsItsOrder() throws IOException {
		for (final boolean edge : new boolean[] { false, true }) {
			final ContinuedGame game = begun();
			final float x = edge ? 160 : 1024;
			final CUnit unit = game.place("x0a2", 0, x, 1024);
			if (!edge) {
				for (int i = 0; i < 9; i++) {
					if ((i != 4) && (i != 5)) {
						game.place("x0b1", 0, 1024 + (((i % 3) - 1) * 128), 1024 + (((i / 3) - 1) * 128));
					}
				}
			}
			final CUnit foe = game.place("x0a1", 1, x + 100, 1024);
			game.playTo(4);
			final float life = foe.getLife();
			assertTrue(attack(game, unit, foe));
			for (int step = 5; step <= 150; step++) {
				game.playTo(step);
				assertTrue((foe.getLife() == life) || (unit.distance(foe) >= 250), "it shoots at " + unit.distance(foe));
			}
			assertTrue(unit.getCurrentOrder() != null, "it gives up its order, edge " + edge);
			foe.setX(x + 600, game.game.getWorldCollision(), game.game.getRegionManager());
			final float before = foe.getLife();
			game.playTo(300);
			assertTrue(foe.getLife() < before, "it does not go on, edge " + edge);
			game.close();
		}
	}

	/** Hunted by what it is to attack, and saved on the way. */
	private static final class Hunted extends MeasuredEventsTest.Heard {
		Hunted() {
			super(UNITS, "", "AHds");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0a2", 0, 1000, 1000);
				game.place("x0a1", 1, 1150, 1000);
			}
			if (step == 5) {
				game.order(game.unit("x0a2", 0, 0), "CAbilityAttack", OrderIds.attack,
						game.unit("x0a1", 1, 0).getHandleId(), false);
				game.order(game.unit("x0a1", 1, 0), "CAbilityMove", OrderIds.move, 300, 1000, false);
			}
		}
	}

	@Test
	void aSaveWhileItBacksOffChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differences(new Hunted(), 8, 120, 8, 200));
	}
}

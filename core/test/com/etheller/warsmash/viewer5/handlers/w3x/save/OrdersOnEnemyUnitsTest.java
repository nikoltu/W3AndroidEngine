package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Script orders to attack a unit that nothing can hit, and to move to a unit of an enemy player. */
class OrdersOnEnemyUnitsTest {
	/** The steps of one second. */
	private static final int SECOND = 20;
	private static final String GUARD = "x0g1";
	private static final String STILL = "x0g2";
	private static final String ONLY_MECHANICAL = "x0m1";
	private static final String ALSO_GROUND = "x0m2";
	private static final String THROWER = "x0t1";
	private static final String FLYER = "x0f1";

	private static class Scene extends BehaviorSpells {
		@Override
		String units() {
			final String footman = "collision=31";
			return super.units() + type(GUARD, footman).replace("acquire=0", "acquire=500").replace("collision=16\n", "")
					+ type(STILL, footman).replace("collision=16\n", "")
					+ type(ONLY_MECHANICAL).replace("targType=ground", "targType=mechanical").replace("weapsOn=1", "weapsOn=0")
					+ type(ALSO_GROUND).replace("targType=ground", "targType=ground,mechanical").replace("weapsOn=1", "weapsOn=0")
					+ type(FLYER).replace("targType=ground", "targType=air").replace("movetp=foot", "movetp=fly")
							.replace("weapsOn=1", "weapsOn=0")
					+ type(THROWER, "abilList=AHtb");
		}

		@Override
		String abilities() {
			return super.abilities() + "\n[AHtb]\ncode=AHtb\nlevels=1\nRng1=600\nDur1=2\nHeroDur1=2\nBuffID1=BPSE\nDataA1=10\n"
					+ "targs1=ground,air,enemy,neutral\nMissilespeed=900\nMissileHoming=1\n";
		}

		@Override
		String script() {
			return "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n"
					+ "native SetUnitInvulnerable takes unit u, boolean b returns nothing\n";
		}
	}

	private final ContinuedGame game;

	OrdersOnEnemyUnitsTest() throws IOException {
		this.game = new ContinuedGame(new Scene());
		this.game.playTo(2);
	}

	@AfterEach
	void close() {
		this.game.close();
	}

	private boolean order(final CUnit unit, final int order, final CUnit target) {
		return ((BooleanJassValue) this.game.call("IssueTargetOrderById", unit, order, target)).getValue();
	}

	private void live(final int steps) {
		this.game.playTo(this.game.game.getGameTurnTick() + steps);
	}

	private static double between(final CUnit a, final CUnit b) {
		return Math.hypot(a.getX() - b.getX(), a.getY() - b.getY());
	}

	@Test
	void aUnitOnlyTargetedAsMechanicalIsWalkedUpToAndNotAttacked() {
		final CUnit footman = this.game.place(STILL, 0, 1000, 1000);
		final CUnit target = this.game.place(ONLY_MECHANICAL, 1, 1500, 1000);
		live(4);
		final float life = target.getLife();
		assertTrue(order(footman, OrderIds.attack, target));
		live(SECOND / 2);
		assertEquals(OrderIds.attack, footman.getCurrentOrderId());
		live(4 * SECOND);
		assertEquals(0, footman.getCurrentOrderId());
		assertTrue(between(footman, target) < 90, "" + between(footman, target));
		assertEquals(life, target.getLife());
		target.kill(this.game.game);
		assertFalse(order(footman, OrderIds.attack, target));
	}

	@Test
	void aUnitTargetedAsMoreThanMechanicalIsAttacked() {
		final CUnit footman = this.game.place(STILL, 0, 1000, 1000);
		final CUnit target = this.game.place(ALSO_GROUND, 1, 1500, 1000);
		live(4);
		final float life = target.getLife();
		assertTrue(order(footman, OrderIds.attack, target));
		live(5 * SECOND);
		assertTrue(target.getLife() < life);
		assertEquals(OrderIds.attack, footman.getCurrentOrderId());
	}

	@Test
	void otherOrdersOnAUnitOnlyTargetedAsMechanicalAreAsBefore() {
		final CUnit thrower = this.game.place(THROWER, 0, 1000, 1000);
		final CUnit target = this.game.place(ONLY_MECHANICAL, 1, 1300, 1000);
		live(4);
		assertFalse(order(thrower, OrderIds.thunderbolt, target));
		thrower.setMoveBehavior(null);
		assertFalse(order(thrower, OrderIds.attack, target));
		final CUnit footman = this.game.place(STILL, 0, 1000, 1200);
		final CUnit flyer = this.game.place(FLYER, 1, 1400, 1200);
		live(4);
		assertTrue(order(footman, OrderIds.attack, flyer));
	}

	@Test
	void aMoveOrderOnAnEnemyKeepsFollowRangeAway() {
		for (final String type : new String[] { GUARD, STILL }) {
			for (final boolean invulnerable : new boolean[] { false, true }) {
				final String when = type + " " + invulnerable;
				final CUnit footman = this.game.place(type, 0, 1000, 1000);
				final CUnit target = this.game.place(STILL, 1, 1800, 1000);
				this.game.call("SetUnitInvulnerable", target, invulnerable);
				live(4);
				assertTrue(order(footman, OrderIds.move, target), when);
				for (int i = 0; i < (5 * SECOND); i++) {
					live(1);
					assertEquals(OrderIds.move, footman.getCurrentOrderId(), when);
				}
				assertEquals(357.5, between(footman, target), 7.5, when);
				footman.kill(this.game.game);
				target.kill(this.game.game);
				live(2);
			}
		}
	}

	@Test
	void aMoveOrderOnAWalkingEnemyStaysAMoveOrder() {
		final float[][] ways = { { 1500, 3400 }, { 1500, 2300 }, { 1500, 200 }, { 1050, 3400 }, { 1300, 1700 } };
		for (final String type : new String[] { GUARD, STILL }) {
			for (final String targetType : new String[] { GUARD, STILL }) {
				for (final float[] way : ways) {
					final String when = type + " after " + targetType + " from " + way[0] + " to " + way[1];
					final CUnit footman = this.game.place(type, 0, 1000, 1000);
					final CUnit target = this.game.place(targetType, 1, way[0], 1000);
					this.game.call("IssuePointOrderById", target, OrderIds.move, way[1], 1000f);
					assertTrue(order(footman, OrderIds.move, target), when);
					for (int i = 0; i < (10 * SECOND); i++) {
						live(1);
						assertEquals(OrderIds.move, footman.getCurrentOrderId(), when + ", step " + i);
					}
					footman.kill(this.game.game);
					target.kill(this.game.game);
					live(2);
				}
			}
		}
	}
}

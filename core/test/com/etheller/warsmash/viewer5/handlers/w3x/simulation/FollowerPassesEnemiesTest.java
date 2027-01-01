package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Measured on 1.29: a unit told to follow a friend walks past the enemies beside its way, also while one runs after it and
 * hits it, and turns on them once it has come up.
 */
class FollowerPassesEnemiesTest extends SimulationTestWorld {
	private static final War3ID MAN = War3ID.fromString("hfoo");
	private static final War3ID CHASER = War3ID.fromString("hkni");
	private static final float X = 2000;
	private static final float Y = 4000;
	private static final float REACH = 200;
	private static final float FOLLOW_RANGE = 300;

	private CUnit follower;
	private CUnit friend;
	private CUnit enemy;

	@BeforeEach
	void makeTypes() throws Exception {
		TestObjects.set(type(MAN, false, 2, 500, 90), "collisionSize", 31f);
		TestObjects.set(type(CHASER, false, 2, 500, 128), "collisionSize", 31f);
		TestObjects.set(this.types.get(CHASER), "speed", 330);
		TestObjects.set(this.game.getGameplayConstants(), "followRange", FOLLOW_RANGE);
	}

	private void place(final float friendX, final float enemyX, final float enemyY) {
		this.follower = create(MAN, 0, X, Y);
		this.friend = create(FLYER, 0, X + friendX, Y);
		this.enemy = create(CHASER, 1, X + enemyX, Y - enemyY);
		assertTrue(this.follower.order(this.game, OrderIds.smart, this.friend));
	}

	private boolean fights() {
		return this.follower.getCurrentBehavior() instanceof CBehaviorAttack;
	}

	private void hit() {
		this.follower.damage(this.game, this.enemy, new CGenericDamageFlags(true, false), CAttackType.NORMAL,
				CDamageType.NORMAL, null, 1);
	}

	/** Runs the steps with a hit in every second in which the enemy is near; the hits there were. */
	private int runUnderHits(final int seconds) {
		int hits = 0;
		for (int second = 0; second < seconds; second++) {
			run(SECOND);
			if (this.follower.distance(this.enemy) < REACH) {
				hit();
				hits++;
			}
		}
		return hits;
	}

	@ParameterizedTest
	@CsvSource({ "500, 100", "900, 100", "500, 350", "900, 350" })
	void itPassesAnEnemyThatHitsIt(final float enemyX, final float enemyY) {
		place(2000, enemyX, enemyY);
		int hits = 0;
		float x = X;
		while (this.follower.distance(this.friend) > FOLLOW_RANGE) {
			hits += runUnderHits(1);
			if (this.follower.distance(this.friend) <= FOLLOW_RANGE) {
				break;
			}
			assertFalse(fights(), "it stopped to fight at " + (this.follower.getX() - X));
			assertTrue(this.follower.getX() > x, "it stood at " + (x - X));
			x = this.follower.getX();
		}
		assertTrue(hits > 0, "it was never hit");
		run(3 * SECOND);
		assertTrue(fights(), "it does not turn on the enemy once it has come up: " + describe(this.follower));
		assertEquals(OrderIds.smart, this.follower.getCurrentOrderId());
	}

	@Test
	void itPassesOnACallForHelp() {
		place(2000, 900, 700);
		final CUnit neighbour = create(MAN, 0, X + 500, Y - 200);
		for (int second = 0; second < 5; second++) {
			run(SECOND);
			neighbour.damage(this.game, this.enemy, new CGenericDamageFlags(true, false), CAttackType.NORMAL,
					CDamageType.NORMAL, null, 1);
			run(2);
			assertFalse(fights(), "it stopped to help at " + (this.follower.getX() - X));
		}
	}

	@Test
	void itGoesBackForAnEnemyBehindItAndThenToItsPlace() {
		place(500, -250, 0);
		while (this.follower.distance(this.friend) > (FOLLOW_RANGE + 60)) {
			run(1);
			assertFalse(fights(), "it turned back at " + (this.follower.getX() - X));
		}
		runUnderHits(5);
		assertTrue(fights(), describe(this.follower));
		this.enemy.kill(this.game);
		run(5 * SECOND);
		assertFalse(fights());
		assertEquals(OrderIds.smart, this.follower.getCurrentOrderId());
		final float x = this.follower.getX();
		assertTrue(this.friend.order(this.game, OrderIds.move, new AbilityPointTarget(X + 2500, Y)));
		run(2 * SECOND);
		assertTrue(this.follower.getX() > (x + 200), "it did not follow at once");
	}

	/** Shut in by units that do nothing to it, it sees to them while it finds no way on. */
	@Test
	void oneWithNoWayOnTakesUpEnemies() {
		place(2000, 3000, 3000);
		final War3ID idle = War3ID.fromString("nalb");
		TestObjects.set(type(idle, false, 2, 0, 0), "collisionSize", 31f);
		for (int side = -1; side <= 1; side++) {
			for (int up = -1; up <= 1; up++) {
				if ((side != 0) || (up != 0)) {
					create(idle, 1, X + (side * 68), Y + (up * 68));
				}
			}
		}
		run(40 * SECOND);
		assertTrue(fights(), describe(this.follower));
	}
}

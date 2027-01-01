package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit sent to follow another one that others hold up for a while goes on with it as soon as they leave it a way. */
class FollowGoesOnTest extends SimulationTestWorld {
	private static final float X = 3008;
	private static final float Y = 3008;
	/** How long units that a unit cannot come past stand round it. */
	private static final int HELD = 60 * SECOND;

	private CUnit follower;
	private CUnit leader;
	private final List<CUnit> ring = new ArrayList<>();

	@BeforeEach
	void makeWorld() throws Exception {
		setUp();
		this.follower = create(MURLOC, 0, X, Y);
		this.leader = create(FLYER, 0, X + 1500, Y);
	}

	private void closeRing(final int player) {
		for (int side = -1; side <= 1; side++) {
			for (int up = -1; up <= 1; up++) {
				if ((side != 0) || (up != 0)) {
					this.ring.add(create(GIANT, player, X + (side * 64), Y + (up * 64)));
				}
			}
		}
		run(5);
	}

	private void openRing() {
		for (final CUnit unit : this.ring) {
			unit.kill(this.game);
		}
	}

	private void assertComesUp() {
		openRing();
		for (int step = 0; step < (20 * SECOND); step++) {
			run(1);
			if (this.follower.distance(this.leader) < 700) {
				return;
			}
		}
		assertTrue(false, "it does not come: " + describe(this.follower) + " behind " + describe(this.leader));
	}

	/** Measured on 1.29: once its enemy is dead a follower walks on to the one it follows. */
	@Test
	void oneThatFoughtOnTheWayWalksOn() {
		closeRing(1);
		assertTrue(this.follower.order(this.game, OrderIds.move, this.leader));
		run(HELD);
		assertTrue(this.follower.getCurrentBehavior() instanceof CBehaviorAttack, describe(this.follower));
		assertComesUp();
	}

	/** Measured on 1.29: also one that had already come up walks after the other when that one leaves later. */
	@Test
	void oneThatFoughtBesideItsLeaderWalksAfterIt() {
		assertTrue(this.follower.order(this.game, OrderIds.smart, this.leader));
		run(20 * SECOND);
		assertTrue(this.follower.distance(this.leader) < 700, describe(this.follower));
		final CUnit enemy = create(GIANT, 1, this.follower.getX() - 200, this.follower.getY());
		run(3 * SECOND);
		assertTrue(this.follower.getCurrentBehavior() instanceof CBehaviorAttack, describe(this.follower));
		enemy.kill(this.game);
		run(2 * SECOND);
		assertTrue(this.leader.order(this.game, OrderIds.move, new AbilityPointTarget(X + 3500, Y)));
		run(20 * SECOND);
		assertTrue(this.follower.distance(this.leader) < 700, "it stayed: " + describe(this.follower));
		assertTrue(this.follower.getCurrentOrderId() == OrderIds.smart, "its order is over");
	}

	@Test
	void itGoesOnAfterAUnitThatStands() {
		closeRing(0);
		assertTrue(this.follower.order(this.game, OrderIds.move, this.leader));
		run(HELD);
		assertFalse(this.follower.distance(X, Y) > 64, "the units round it do not hold it");
		assertComesUp();
	}

	@Test
	void itGoesOnAfterAUnitThatWalks() {
		closeRing(0);
		assertTrue(this.follower.order(this.game, OrderIds.move, this.leader));
		walkLeader(HELD);
		assertFalse(this.follower.distance(X, Y) > 64, "the units round it do not hold it");
		openRing();
		// before the wait of its last search is over it need not go
		walkLeader(7 * SECOND);
		assertTrue(this.follower.distance(X, Y) > 128, "it still stands: " + describe(this.follower));
	}

	/** The unit followed flies to and fro all the while, always out of reach. */
	private void walkLeader(final int steps) {
		for (int step = 0; step < steps; step++) {
			if ((step % (5 * SECOND)) == 0) {
				final boolean up = ((step / (5 * SECOND)) % 2) == 0;
				assertTrue(this.leader.order(this.game, OrderIds.move,
						new AbilityPointTarget(X + 1500, up ? Y + 1500 : Y - 1500)));
			}
			run(1);
		}
	}
}

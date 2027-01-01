package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit ordered to attack one that keeps walking, held up by others for a while. */
class ChaseGoesOnTest extends SimulationTestWorld {
	private static final float X = 3008;
	private static final float Y = 3008;

	private CUnit attacker;
	private CUnit target;

	@BeforeEach
	void makeWorld() throws Exception {
		setUp();
		this.attacker = create(MURLOC, 0, X, Y);
		this.target = create(MURLOC, 1, X + 1500, Y);
	}

	private void walkTarget(final int steps) {
		for (int step = 0; step < steps; step++) {
			if ((step % (5 * SECOND)) == 0) {
				final boolean up = ((step / (5 * SECOND)) % 2) == 0;
				this.target.order(this.game, OrderIds.move, new AbilityPointTarget(X + 1500, up ? Y + 3500 : 300));
			}
			run(1);
		}
	}

	@Test
	void itGoesOnAsSoonAsTheWayIsFree() {
		final List<CUnit> ring = new ArrayList<>();
		for (int side = -1; side <= 1; side++) {
			for (int up = -1; up <= 1; up++) {
				if ((side != 0) || (up != 0)) {
					ring.add(create(GIANT, 0, X + (side * 64), Y + (up * 64)));
				}
			}
		}
		run(5);
		assertTrue(this.attacker.order(this.game, OrderIds.attack, this.target));
		walkTarget(10 * SECOND);
		assertFalse(this.attacker.distance(X, Y) > 64, "the units round it do not hold it");
		assertTrue(this.attacker.getCurrentBehavior() == this.attacker.getMoveBehavior(), describe(this.attacker));
		for (final CUnit unit : ring) {
			unit.kill(this.game);
		}
		// before the wait of its last search is over it need not go
		walkTarget(7 * SECOND);
		assertTrue(this.attacker.distance(X, Y) > 256, "it still stands: " + describe(this.attacker));
	}
}

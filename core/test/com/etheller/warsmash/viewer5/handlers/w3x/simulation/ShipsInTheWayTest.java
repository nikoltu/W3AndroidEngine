package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Ships that keep each other from sailing on, as units on land do. */
class ShipsInTheWayTest extends SimulationTestWorld {
	private static final War3ID SHIP = War3ID.fromString("xshp");
	private static final short WATER = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;
	private static final float X = 3008;
	private static final float Y = 3008;

	private short[] cells;

	@BeforeEach
	void makeWorld() throws Exception {
		setUp();
		final CUnitType ship = type(SHIP, false, 1, 0, 100);
		TestObjects.set(ship, "movementType", MovementType.FLOAT);
		TestObjects.set(ship, "collisionSize", 48f);
		this.cells = (short[]) TestObjects.get(this.grid, "pathingGrid");
		Arrays.fill(this.cells, PathingFlags.UNSWIMABLE);
	}

	private void water(final int minX, final int minY, final int maxX, final int maxY) {
		for (int y = minY; y < maxY; y++) {
			Arrays.fill(this.cells, (y * CELLS) + minX, (y * CELLS) + maxX, WATER);
		}
	}

	private void sails(final CUnit ship, final float x, final float y) {
		assertTrue(ship.order(this.game, OrderIds.move, new AbilityPointTarget(x, y)));
	}

	@Test
	void theOrderOfAShipThatOthersCloseInEnds() {
		water(60, 60, 200, 200);
		final CUnit ship = create(SHIP, 0, X, Y);
		for (int side = -1; side <= 1; side++) {
			for (int up = -1; up <= 1; up++) {
				if ((side != 0) || (up != 0)) {
					create(SHIP, 0, X + (side * 112), Y + (up * 112));
				}
			}
		}
		sails(ship, X + 2000, Y);
		run(60 * SECOND);
		assertTrue(ship.getCurrentBehavior() == ship.getStopBehavior(), describe(ship));
	}
}

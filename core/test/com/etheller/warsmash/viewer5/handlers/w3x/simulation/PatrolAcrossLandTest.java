package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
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

/** Ships that are to patrol to a point in other water, with land from cell 110 to 130 in between. */
class PatrolAcrossLandTest extends SimulationTestWorld {
	private static final War3ID SHIP = War3ID.fromString("xshp");
	private static final short WATER = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;

	@BeforeEach
	void makeWorld() throws Exception {
		setUp();
		final CUnitType ship = type(SHIP, false, 1, 0, 100);
		TestObjects.set(ship, "movementType", MovementType.FLOAT);
		TestObjects.set(ship, "collisionSize", 48f);
		final short[] cells = (short[]) TestObjects.get(this.grid, "pathingGrid");
		Arrays.fill(cells, PathingFlags.UNSWIMABLE);
		for (int y = 60; y < 200; y++) {
			Arrays.fill(cells, (y * CELLS) + 60, (y * CELLS) + 110, WATER);
			Arrays.fill(cells, (y * CELLS) + 130, (y * CELLS) + 200, WATER);
		}
	}

	private CUnit patrols(final int cellX) {
		final float y = this.grid.getWorldY(120);
		final CUnit ship = create(SHIP, 0, this.grid.getWorldX(cellX), y);
		assertTrue(ship.order(this.game, OrderIds.patrol, new AbilityPointTarget(this.grid.getWorldX(160), y)));
		return ship;
	}

	@Test
	void thePatrolOfAShipAtTheShoreEnds() {
		final CUnit ship = patrols(107);
		run(30 * SECOND);
		assertTrue(ship.getCurrentBehavior() == ship.getStopBehavior(), describe(ship));
	}

	@Test
	void oneThatComesFromFurtherAwaySailsToTheShoreAndBack() {
		final CUnit ship = patrols(80);
		final float fromX = ship.getX();
		for (int way = 0; way < 3; way++) {
			for (int i = 0; (i < (30 * SECOND)) && (ship.getX() < (fromX + 600)); i++) {
				run(1);
			}
			assertTrue(ship.getX() >= (fromX + 600), describe(ship));
			for (int i = 0; (i < (30 * SECOND)) && (ship.getX() > (fromX + 64)); i++) {
				run(1);
			}
			assertTrue(ship.getX() <= (fromX + 64), describe(ship));
		}
	}

	@Test
	void oneThatOtherShipsShutInAtTheShoreKeepsItsOrder() {
		final float x = this.grid.getWorldX(106);
		final float y = this.grid.getWorldY(120);
		create(SHIP, 0, x - 112, y - 112);
		create(SHIP, 0, x - 112, y);
		create(SHIP, 0, x - 112, y + 112);
		create(SHIP, 0, x, y - 112);
		create(SHIP, 0, x, y + 112);
		final CUnit ship = patrols(106);
		run(60 * SECOND);
		assertFalse(ship.getCurrentBehavior() == ship.getStopBehavior(), describe(ship));
	}
}

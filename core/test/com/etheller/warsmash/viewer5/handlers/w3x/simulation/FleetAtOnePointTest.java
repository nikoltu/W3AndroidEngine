package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Large ships ordered to one point of the open sea, twelve at a time as a player does. */
class FleetAtOnePointTest extends SimulationTestWorld {
	private static final War3ID SHIP = War3ID.fromString("xshp");
	private static final float X = 4600;
	private static final float Y = 4096;
	private static final int SHIPS = 60;

	@Test
	void shipsThatMeetDoNotWaitForEachOtherWithoutEnd() throws Exception {
		setUp();
		final CUnitType type = type(SHIP, false, 1, 0, 100);
		TestObjects.set(type, "movementType", MovementType.FLOAT);
		TestObjects.set(type, "collisionSize", 48f);
		for (int x = 0; x < CELLS; x++) {
			for (int y = 0; y < CELLS; y++) {
				this.grid.setCellPathing(x, y, (short) PathingFlags.UNWALKABLE);
			}
		}
		final List<CUnit> ships = new ArrayList<>();
		for (int i = 0; i < SHIPS; i++) {
			ships.add(create(SHIP, OWNER, 900 + ((i % 12) * 130), Y + (((i / 12) - 2) * 130)));
		}
		run(3);
		for (int first = 0; first < SHIPS; first += 12) {
			final List<CUnit> group = new ArrayList<>(ships.subList(first, first + 12));
			final float[] places = CGroupMove.slots(this.game, group, X, Y);
			for (int i = 0; i < group.size(); i++) {
				group.get(i).order(this.game, OrderIds.move,
						new AbilityPointTarget(places[2 * i], places[(2 * i) + 1]));
			}
			CGroupMove.linkMoving(group, false);
			run(10);
		}
		run(100 * SECOND);
		for (final CUnit ship : ships) {
			assertTrue(ship.getCurrentBehavior() == ship.getStopBehavior(), describe(ship));
		}
	}
}

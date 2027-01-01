package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Attacks on a building from water: the west of the map is sea up to the shore, the rest is land. */
class BuildingOutOfReachTest extends SimulationTestWorld {
	private static final War3ID SHIP = War3ID.fromString("xshp");
	private static final int SHORE = 128;
	private static final float SHORE_X = SHORE * 32f;
	private static final int LIFE = 100000;
	private static final float RANGE = 500;

	@BeforeEach
	void makeSea() {
		TestObjects.set(this.types.get(HALL), "maxLife", LIFE);
		TestObjects.set(type(SHIP, false, 1, 0, (int) RANGE), "movementType", MovementType.FLOAT);
		// the ground of the map itself: what setCellPathing changes counts as changed by a script
		final short[] cells = (short[]) TestObjects.get(this.grid, "pathingGrid");
		for (int cell = 0; cell < cells.length; cell++) {
			cells[cell] = (cell % CELLS) < SHORE ? PathingFlags.UNWALKABLE : PathingFlags.UNSWIMABLE;
		}
	}

	private CUnit hall(final float inland) {
		final CUnit hall = create(HALL, OWNER + 1, SHORE_X + inland, 4096);
		hall.setLife(this.game, LIFE);
		return hall;
	}

	private CUnit sent(final CUnit hall, final float x, final float y) {
		final CUnit ship = create(SHIP, OWNER, x, y);
		assertTrue(ship.order(this.game, OrderIds.attack, hall));
		return ship;
	}

	private void staysAtTheShore(final float inland) {
		final CUnit hall = hall(inland);
		final CUnit ship = sent(hall, 2000, 3000);
		run(30 * SECOND);
		assertSame(ship.getStopBehavior(), ship.getCurrentBehavior(), describe(ship));
		assertTrue((ship.getX() > (SHORE_X - 100)) && (Math.abs(ship.getY() - 4096) < 200), describe(ship));
		final float x = ship.getX();
		final float y = ship.getY();
		run(10 * SECOND);
		assertEquals(x, ship.getX());
		assertEquals(y, ship.getY());
	}

	@Test
	void aShipStaysAtTheShoreBeforeABuildingFarInland() {
		staysAtTheShore(1536);
	}

	@Test
	void andBeforeOneOnlyJustOutOfItsRange() {
		staysAtTheShore(768);
	}

	@Test
	void itShootsAtOneItsRangeReaches() {
		final CUnit hall = hall(512);
		sent(hall, 2000, 3000);
		run(30 * SECOND);
		assertTrue(hall.getLife() < LIFE);
	}

	@Test
	void aFleetFindsTheShoreItCanShootFrom() {
		final CUnit hall = hall(544);
		final List<CUnit> ships = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			ships.add(sent(hall, 2000 + ((i % 5) * 80), 3000 + ((i / 5) * 80)));
		}
		run(60 * SECOND);
		int shooting = 0;
		for (final CUnit ship : ships) {
			shooting += ship.getCurrentBehavior() instanceof CBehaviorAttack ? 1 : 0;
		}
		assertTrue(shooting > 4, describe(ships));
	}

	/** Units in the way are not ground in the way: there is room round the building for some of them only. */
	@Test
	void walkersThatCrowdRoundABuildingGoOnTrying() {
		final CUnit hall = hall(1536);
		final List<CUnit> walkers = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			final CUnit walker = create(MURLOC, OWNER, 4500 + ((i % 5) * 80), 2500 + ((i / 5) * 80));
			assertTrue(walker.order(this.game, OrderIds.attack, hall));
			walkers.add(walker);
		}
		run(60 * SECOND);
		int waiting = 0;
		for (final CUnit walker : walkers) {
			assertTrue(walker.getCurrentBehavior() != walker.getStopBehavior(), describe(walker));
			waiting += walker.getCurrentBehavior() == walker.getMoveBehavior() ? 1 : 0;
		}
		assertTrue(waiting > 0);
	}
}

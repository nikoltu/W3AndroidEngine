package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** Orders to a free spot in the middle of a crowd so wide that its rim is far from the spot. */
class WalkToGreatCrowdTest extends SimulationTestWorld {
	private static final int CELL = 150;
	private static final float X = (CELL * 32) + 16;
	private static final float Y = (128 * 32) + 16;
	private static final float APART = 48;
	private static final int ROWS = 10;
	private static final short WALL = (short) PathingFlags.UNWALKABLE;
	private static final float RIM = ROWS * APART;

	@BeforeEach
	void makeWorld() throws Exception {
		setUp();
		for (int column = -ROWS; column <= ROWS; column++) {
			for (int row = -ROWS; row <= ROWS; row++) {
				if (Math.max(Math.abs(column), Math.abs(row)) > 1) {
					create(WISP, OWNER, X + (column * APART), Y + (row * APART));
				}
			}
		}
		run(3);
	}

	private CUnit walker(final float x, final float y) {
		final CUnit unit = create(WISP, OWNER, x, y);
		run(3);
		unit.order(this.game, OrderIds.move, new AbilityPointTarget(X, Y));
		return unit;
	}

	private int mostPointsLookedAt(final int steps) throws Exception {
		final Field points = CPathfindingProcessor.class.getDeclaredField("totalIterations");
		points.setAccessible(true);
		int most = 0;
		for (int step = 0; step < steps; step++) {
			run(1);
			most = Math.max(most, points.getInt(this.game.getPathfindingProcessors()[OWNER]));
		}
		return most;
	}

	private void assertAtRim(final CUnit unit) {
		assertTrue(Math.max(Math.abs(unit.getX() - X), Math.abs(unit.getY() - Y)) < (RIM + 64), describe(unit));
	}

	/** Two walls deep, open to the east, between the walker in the west and the crowd. */
	private void cup(final short flags) {
		for (int cell = 100; cell <= 180; cell++) {
			setWall(cell, 100, flags);
			setWall(cell, 156, flags);
		}
		for (int cell = 100; cell <= 156; cell++) {
			setWall(100, cell, flags);
		}
	}

	private void setWall(final int x, final int y, final short flags) {
		for (int i = 0; i < 2; i++) {
			this.grid.setCellPathing(x + i, y, flags);
			this.grid.setCellPathing(x, y + i, flags);
			this.grid.setCellPathing(x + i, y + i, flags);
		}
	}

	@Test
	void theSearchEndsAtTheRim() throws Exception {
		final CUnit unit = walker(X - 2400, Y);
		final int most = mostPointsLookedAt(20 * SECOND);
		assertAtRim(unit);
		assertTrue(most < 16000, most + " points");
	}

	@Test
	void aWallBeforeTheCrowdIsWalkedRound() {
		cup(WALL);
		final CUnit unit = walker((100 * 32) - 200, Y);
		run(50 * SECOND);
		assertAtRim(unit);
	}

	@Test
	void aWalkerGoesOnThroughAGateThatOpens() {
		cup(WALL);
		for (int cell = 100; cell <= 156; cell++) {
			setWall(180, cell, WALL);
		}
		final CUnit unit = walker((100 * 32) - 1000, Y);
		run(2 * SECOND);
		for (int cell = 124; cell <= 133; cell++) {
			setWall(100, cell, (short) 0);
		}
		run(25 * SECOND);
		assertAtRim(unit);
	}

	@Test
	void aWalkerShutInStops() throws Exception {
		for (int cell = 20; cell <= 40; cell++) {
			setWall(cell, 118, WALL);
			setWall(cell, 138, WALL);
			setWall(20, 98 + cell, WALL);
			setWall(40, 98 + cell, WALL);
		}
		final CUnit unit = walker(30 * 32, Y);
		run(20 * SECOND);
		assertEquals(unit.getStopBehavior(), unit.getCurrentBehavior(), describe(unit));
		assertTrue(unit.getX() < (40 * 32), describe(unit));
	}
}

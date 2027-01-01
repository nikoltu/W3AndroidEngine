package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** A unit sent behind buildings that stand wall to wall walks round them, and not much further than it has to. */
class WalledWaysTest {
	private static void getsThere(final String name, final int before, final int behind, final int startAlong,
			final int goalAlong) throws IOException {
		final WalledWays ways = new WalledWays(name, before, behind, startAlong, goalAlong, 16f);
		ways.run();
		assertTrue(ways.isThere(), ways.row());
		assertTrue(ways.walked() < (1.1 * ways.shortest()), ways.row());
	}

	@Test
	void aLongRowRightBeforeTheGoalIsWalkedRound() throws IOException {
		getsThere("wall32", 17, 7, 12, 12);
		getsThere("wall32", 2, 22, 2, 3);
		getsThere("wall32", 3, 3, 7, 6);
		getsThere("wall32", 4, 23, -3, -3);
	}

	@Test
	void everyOtherShapeIsWalkedRound() throws IOException {
		for (final String name : WalledWays.CASES) {
			getsThere(name, 6, 4, 0, 0);
			getsThere(name, 14, 6, 0, 0);
			getsThere(name, 40, 20, 0, 0);
		}
	}
}

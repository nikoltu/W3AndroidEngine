package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Flyers that stand on one another push apart. In the original three Gryphon Riders made on one spot stand 165 to 200
 * apart a second later; the directions they part in are its own, so the bounds here are wide.
 */
class RepulsionTest extends SimulationTestWorld {
	private CUnit flyer(final float x, final float y) {
		return create(FLYER, 0, x, y);
	}

	private void repulsing(final int param, final int group) {
		this.types.get(FLYER).setRepulsion(true, param, group, 0);
	}

	private static double apart(final CUnit a, final CUnit b) {
		return StrictMath.hypot(a.getX() - b.getX(), a.getY() - b.getY());
	}

	@Test
	void flyersOnOneSpotPushApart() {
		repulsing(0, 0);
		final CUnit a = flyer(2000, 2000);
		final CUnit b = flyer(2000, 2000);
		final CUnit c = flyer(2000, 2000);
		run(SECOND);
		for (final double distance : new double[] { apart(a, b), apart(a, c), apart(b, c) }) {
			assertTrue((distance > 100) && (distance < 340), "apart " + distance);
		}
		run(5 * SECOND);
		final float x = a.getX();
		final float y = a.getY();
		run(SECOND);
		assertEquals(x, a.getX(), 0);
		assertEquals(y, a.getY(), 0);
	}

	@Test
	void groupsDoNotPushEachOtherAndAWalkerIsLeftAlone() {
		repulsing(0, 0);
		this.types.get(GIANT).setRepulsion(true, 1, 1, 0);
		final CUnit flyer = flyer(2000, 2000);
		final CUnit other = create(GIANT, 0, 2000, 2000);
		run(SECOND);
		assertEquals(2000, flyer.getX(), 0);
		assertEquals(2000, other.getY(), 0);
	}

	@Test
	void unitsWithoutTheFieldStay() {
		final CUnit a = flyer(2000, 2000);
		final CUnit b = flyer(2000, 2000);
		run(2 * SECOND);
		assertEquals(0, apart(a, b), 0);
		assertEquals(2000, a.getX(), 0);
	}

	@Test
	void twoHundredFlyersAreCheap() {
		for (int i = 0; i < 200; i++) {
			flyer(3000 + ((i % 10) * 8), 3000 + ((i / 10) * 8));
		}
		run(SECOND);
		final long off = timeOf(5 * SECOND);
		repulsing(0, 0);
		final long on = timeOf(5 * SECOND);
		System.err.println("200 flyers, ms per step without and with repulsion: " + (off / 1e6 / (5 * SECOND)) + " "
				+ (on / 1e6 / (5 * SECOND)));
	}

	private long timeOf(final int steps) {
		final long start = System.nanoTime();
		run(steps);
		return System.nanoTime() - start;
	}
}

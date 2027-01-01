package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** Every blow calls the healers near it; where nobody casts by itself, that leaves no garbage. */
class BlowWithoutHealersTest {
	private static final int BLOWS = 300;

	private static long allocated() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	@Test
	void theCallAllocatesNothing() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "autocasters", new LinkedHashSet<CUnit>());
		final CUnit hit = TestObjects.allocate(CUnit.class);
		TestObjects.set(hit, "life", 50f);
		final CUnitStatsState stats = new CUnitStatsState();
		stats.maximumLife = 100;
		TestObjects.set(hit, "stats", stats);
		CUnitAcquisition.callHealers(hit, game, hit);
		allocated();
		final long before = allocated();
		for (int i = 0; i < BLOWS; i++) {
			CUnitAcquisition.callHealers(hit, game, hit);
		}
		final long bytes = allocated() - before;
		assertTrue(bytes < (BLOWS * 8), bytes + " bytes");
	}
}

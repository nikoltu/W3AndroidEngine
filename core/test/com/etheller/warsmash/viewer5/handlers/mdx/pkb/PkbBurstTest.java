package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class PkbBurstTest {
	private static final float ENDLESS = Float.POSITIVE_INFINITY;

	private static List<PkbBurst> every(final float gap, final int times, final float amount) {
		final List<PkbBurst> bursts = new ArrayList<>();
		for (int i = 0; i < times; i++) {
			bursts.add(new PkbBurst(i * gap, 0, amount));
		}
		return bursts;
	}

	private static void assertBurst(final float time, final float duration, final float amount, final PkbBurst burst) {
		assertEquals(time, burst.time, 1e-3f);
		assertEquals(duration, burst.duration, 1e-3f);
		assertEquals(amount, burst.amount, 1e-2f);
	}

	@Test
	void closeBurstsAreAStreamThatStops() {
		final List<PkbBurst> gathered = PkbBurst.gather(every(0.1f, 10, 5), 4, ENDLESS);
		assertEquals(1, gathered.size());
		assertBurst(0, 1, 50, gathered.get(0));
	}

	@Test
	void aStreamThatHasNotStoppedGoesOn() {
		assertBurst(0, ENDLESS, 50, PkbBurst.gather(every(0.1f, 10, 5), 1, ENDLESS).get(0));
	}

	@Test
	void singleParticlesThatComeEvenlyAreAStream() {
		assertBurst(0, ENDLESS, 2, PkbBurst.gather(every(0.5f, 8, 1), 4, ENDLESS).get(0));
	}

	@Test
	void burstsFarFromEachOtherStay() {
		final List<PkbBurst> gathered = PkbBurst.gather(every(1, 5, 20), 5, ENDLESS);
		assertEquals(5, gathered.size());
		assertBurst(3, 0, 20, gathered.get(3));
	}

	private static PkbBurst combined(final PkbBurst parent, final PkbBurst start) {
		return PkbBurst.combine(Arrays.asList(parent), Arrays.asList(start)).get(0);
	}

	@Test
	void theChildrenComeAsTheirParentsDo() {
		assertBurst(3, 0, 6, combined(new PkbBurst(1, 0, 2), new PkbBurst(2, 0, 3)));
		assertBurst(3, 5, 6, combined(new PkbBurst(1, 5, 2), new PkbBurst(2, 0, 3)));
		assertBurst(3, 4, 6, combined(new PkbBurst(1, 0, 2), new PkbBurst(2, 4, 3)));
		assertBurst(5, ENDLESS, 24, combined(new PkbBurst(1, ENDLESS, 2), new PkbBurst(2, 4, 3)));
	}

	@Test
	void parentsWithoutEndThatKeepComingStartEverMore() {
		assertNull(PkbBurst.combine(Arrays.asList(new PkbBurst(0, ENDLESS, 1)),
				Arrays.asList(new PkbBurst(0, ENDLESS, 1))));
	}

	@Test
	void tooManyBurstsAreOneStream() {
		final List<PkbBurst> bursts = PkbBurst.combine(every(0, 1, 1), every(1, 40, 3));
		assertEquals(1, bursts.size());
		assertBurst(0, 39, 120 / 39f, bursts.get(0));
	}

	@Test
	void theMostAliveAreThoseOfOneLife() {
		assertEquals(40, PkbBurst.mostAlive(every(1, 5, 20), 1.5f));
		assertEquals(30, PkbBurst.mostAlive(Arrays.asList(new PkbBurst(0, ENDLESS, 10)), 3));
		assertEquals(25, PkbBurst.mostAlive(Arrays.asList(new PkbBurst(0, 2, 10), new PkbBurst(2, 0, 5)), 3));
	}
}

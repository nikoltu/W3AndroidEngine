package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The time left of work whose steps are counted. */
class StepsLeftTest {
	private static final long SECOND = 1_000_000_000L;

	@Test
	void itIsToldOnceEnoughIsMeasured() {
		final StepsLeft left = new StepsLeft(0);
		for (int i = 1; i <= 4; i++) {
			assertEquals(-1, left.after(i, 10, i * SECOND), "too few steps");
		}
		assertEquals(5, left.after(5, 10, 5 * SECOND));
		assertEquals(-1, left.after(10, 10, 6 * SECOND), "nothing left");
		final StepsLeft quick = new StepsLeft(0);
		for (int i = 1; i <= 9; i++) {
			assertEquals(-1, quick.after(i, 1000, (i * SECOND) / 10), "too short a time");
		}
	}

	@Test
	void theStepsOfAnEarlierStartDoNotMakeItLookFast() {
		final StepsLeft left = new StepsLeft(0);
		for (int i = 1; i <= 100; i++) {
			assertEquals(-1, left.after(i, 200, i * 1000));
		}
		long seconds = 0;
		for (int i = 1; i <= 10; i++) {
			seconds = left.after(100 + i, 200, i * SECOND);
		}
		assertEquals(90, seconds);
	}
}

package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SliderStepsTest {
	/** As a slider of whole values reads its place: every step is another value, up to the end and back. */
	@Test
	void everyStepIsAnotherValueAndBothEndsAreReached() {
		for (int places = 2; places <= 101; places++) {
			for (final boolean up : new boolean[] { true, false }) {
				int at = up ? 0 : 100;
				int steps = 0;
				while (at != (up ? 100 : 0)) {
					final int next = SliderSteps.next(at, places, up);
					assertTrue(Math.round(((places - 1) * next) / 100f) != Math.round(((places - 1) * at) / 100f),
							places + " values: stuck at " + at);
					at = next;
					steps++;
				}
				assertTrue(steps <= 30, places + " values take " + steps + " steps");
				assertEquals(at, SliderSteps.next(at, places, up));
			}
		}
	}

	@Test
	void aFreeSliderMovesATwentieth() {
		assertEquals(55, SliderSteps.next(50, 0, true));
		assertEquals(45, SliderSteps.next(50, 0, false));
		assertEquals(0, SliderSteps.next(2, 0, false));
	}
}

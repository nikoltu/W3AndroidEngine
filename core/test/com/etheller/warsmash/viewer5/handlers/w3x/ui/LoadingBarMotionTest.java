package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The bar of the loading screen moves on evenly, whatever the loading does. */
class LoadingBarMotionTest {
	private static final float FRAME = 1 / 30f;
	/** The least a bar of 400 pixels shows. */
	private static final float PIXEL = 1 / 400f;

	private final LoadingBarMotion motion = new LoadingBarMotion();

	@Test
	void aLongStepDoesNotStopIt() {
		this.motion.begin(0.2f);
		float before = this.motion.next(0.25f, FRAME);
		for (int half = 0; half < 16; half++) {
			float after = before;
			for (int i = 0; i < 15; i++) {
				after = this.motion.next(0.25f, FRAME);
			}
			assertTrue((after - before) >= PIXEL, "it stood in the half second " + half);
			before = after;
		}
		assertTrue(before < 0.37f, "far ahead of the loading: " + before);
	}

	@Test
	void whatIsDoneInOneGoFillsItOverAMoment() {
		this.motion.begin(0);
		float before = 0;
		for (int i = 0; i < 45; i++) {
			final float after = this.motion.next(0.8f, FRAME);
			assertTrue((after - before) < 0.1f, "a jump of " + (after - before));
			before = after;
		}
		assertTrue(before > 0.78f, "behind the loading: " + before);
	}

	@Test
	void itNeverGoesBackAndNeverPassesTheEnd() {
		this.motion.begin(0.1f);
		float before = 0.1f;
		for (int i = 0; i < 3000; i++) {
			final float after = this.motion.next(i < 300 ? ((i % 60) / 60f) : 1, (i % 7) == 0 ? 2 : FRAME);
			assertTrue((after >= before) && (after <= 1), before + " then " + after);
			before = after;
		}
		assertEquals(1, before, 1e-3f);
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Measured on 1.29.2 (vanilla test 4): black to grey and grey to seen are two fades of the same length. */
class FogFadeTest {
	private static final int GREY = War3MapViewer.FOGGED_SHADE & 0xFF;
	private static final int BLACK = War3MapViewer.MASKED_PARTIALLY_VISIBLE_SHADE & 0xFF;

	private static int fade(final int from, final int to, final int seenStep, final int blackStep) {
		return MapViewerVision.fadeLineOfSightColor((byte) from, (byte) to, seenStep, blackStep) & 0xFF;
	}

	@Test
	void eachPartMovesByItsOwnStep() {
		assertEquals(BLACK - 2, fade(BLACK, 0, 5, 2));
		assertEquals(GREY - 5, fade(GREY, 0, 5, 2));
		assertEquals(GREY + 2, fade(GREY, BLACK, 5, 2));
		assertEquals(5, fade(0, GREY, 5, 2));
	}

	@Test
	void aFadeStopsAtGreyBeforeItGoesOnAndAtItsEnd() {
		assertEquals(GREY, fade(GREY + 1, 0, 5, 2));
		assertEquals(GREY, fade(GREY - 1, BLACK, 5, 2));
		assertEquals(0, fade(3, 0, 5, 2));
		assertEquals(BLACK, fade(BLACK - 1, BLACK, 5, 2));
		assertEquals(GREY, fade(GREY, GREY, 5, 2));
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrassPictureTest {
	private static final int SIZE = GrassPicture.SIZE;
	private final byte[] pixels = GrassPicture.pixels();

	private int value(final int x, final int y, final int channel) {
		return this.pixels[((((y % SIZE) * SIZE) + (x % SIZE)) * 4) + channel] & 0xFF;
	}

	/** The picture repeats for the gusts, so a blade at an edge would show at the other one. */
	@Test
	void theBladesStandAtTheBottomAndTouchNoOtherEdge() {
		int bottom = 0;
		for (int i = 0; i < SIZE; i++) {
			bottom += value(i, 0, 3) > 127 ? 1 : 0;
			assertEquals(0, value(i, SIZE - 1, 3), "top at " + i);
			assertEquals(0, value(0, i, 3), "left at " + i);
			assertEquals(0, value(SIZE - 1, i, 3), "right at " + i);
		}
		assertTrue((bottom > (SIZE / 4)) && (bottom < SIZE), bottom + " pixels of blades");
	}

	@Test
	void theGustsGoOnOverTheEdges() {
		for (int channel = 1; channel <= 2; channel++) {
			int least = 255;
			int most = 0;
			for (int y = 0; y < SIZE; y++) {
				for (int x = 0; x < SIZE; x++) {
					final int here = value(x, y, channel);
					least = Math.min(least, here);
					most = Math.max(most, here);
					// Eight points of noise along a side: a step of an eighth, at most 1.5 times as steep in its middle.
					assertTrue(Math.abs(here - value(x + 1, y, channel)) <= 49, "across at " + x + ", " + y);
					assertTrue(Math.abs(here - value(x, y + 1, channel)) <= 49, "up at " + x + ", " + y);
				}
			}
			assertTrue((least < 64) && (most > 191), least + " to " + most);
		}
	}
}

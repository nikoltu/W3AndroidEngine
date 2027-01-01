package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WindowFrameRateTest {
	@Test
	void theWindowNeverHoldsBackAScreenOrALimitThatIsFaster() {
		for (final int screen : new int[] { 60, 90, 120, 144 }) {
			assertTrue(WindowFrameRate.of(60, true, true, screen, 0) > screen, screen + " Hz");
			assertEquals(WindowFrameRate.of(60, true, true, screen, 0), WindowFrameRate.of(60, true, true, screen, 30));
		}
		assertEquals(120, WindowFrameRate.of(60, true, false, 144, 120));
		// the menus of a window without sync are drawn as often as before
		assertEquals(60, WindowFrameRate.of(60, true, false, 144, 0));
		assertEquals(60, WindowFrameRate.of(60, true, false, 144, 30));
		assertEquals(60, WindowFrameRate.of(60, true, true, 0, 0));
	}

	@Test
	void aWindowNobodySeesIsDrawnSeldom() {
		assertEquals(30, WindowFrameRate.of(60, false, false, 0, 0));
		assertEquals(60, WindowFrameRate.of(60, true, false, 0, 0));
		assertEquals(-1, WindowFrameRate.of(-1, false, false, 0, 0));
	}
}

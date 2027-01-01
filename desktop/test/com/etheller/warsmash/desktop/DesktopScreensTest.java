package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Insets;
import java.awt.Rectangle;

import org.junit.jupiter.api.Test;

class DesktopScreensTest {
	@Test
	void aWindowWithoutAnAreaIsNoSizeToLayOut() {
		assertTrue(DesktopScreens.isResized(false, 1280, 720, 1920, 1080));
		assertTrue(DesktopScreens.isResized(true, 1280, 720, 1280, 720));
		assertFalse(DesktopScreens.isResized(false, 1280, 720, 1280, 720));
		assertFalse(DesktopScreens.isResized(true, 1280, 0, 1280, 720));
		assertFalse(DesktopScreens.isResized(true, 0, 0, 1280, 720));
	}

	/** A 3840x2160 screen right of a 1920x1080 one, with a taskbar 40 units high at every scale. */
	@Test
	void theScreensAreMeasuredInPixelsAtEveryScale() {
		for (final int percent : new int[] { 100, 125, 150, 175, 200, 225, 250, 300 }) {
			final double scale = percent / 100d;
			final Rectangle units = new Rectangle(1920, -300, (int) Math.round(3840 / scale),
					(int) Math.round(2160 / scale));
			final int[] area = DesktopScreens.workArea(units, new Insets(0, 0, 40, 0), scale, scale);
			assertArrayEquals(new int[] { 1920, -300 }, new int[] { area[0], area[1] }, percent + " %");
			// the units are whole ones
			assertEquals(1920 + 3840, area[2], scale, percent + " %");
			assertEquals((-300 + 2160) - (40 * scale), area[3], scale, percent + " %");
		}
	}
}

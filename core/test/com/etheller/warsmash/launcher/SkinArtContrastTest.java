package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Small text on a panel stays readable whatever picture is behind it: the worst one is white. */
class SkinArtContrastTest {
	/** The half-transparent ground of a panel: the classic skin, Reforged, Forsaken Kingdom. */
	private static final int[] PANELS = { 0xC7000000, 0xDB0E0C0A, 0xDB07100D };

	private static double light(final int rgb) {
		return (0.2126 * linear((rgb >> 16) & 0xFF)) + (0.7152 * linear((rgb >> 8) & 0xFF))
				+ (0.0722 * linear(rgb & 0xFF));
	}

	private static double linear(final int part) {
		final double v = part / 255.0;
		return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	private static int overWhite(final int argb) {
		final int alpha = argb >>> 24;
		int rgb = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			rgb |= ((((argb >> shift) & 0xFF) * alpha) + (255 * (255 - alpha))) / 255 << shift;
		}
		return rgb;
	}

	private static void readable(final String what, final int text, final int panel) {
		final double ratio = (light(text) + 0.05) / (light(overWhite(panel)) + 0.05);
		assertTrue(ratio >= 4.5, what + " has a contrast of " + ratio);
	}

	@Test
	void theTextOfAPanelIsReadableOverAWhitePicture() {
		for (int skin = 0; skin < PANELS.length; skin++) {
			final SkinArt.Palette palette = SkinArt.Palette.of(skin == 1, skin == 2);
			readable("gold " + skin, palette.gold, PANELS[skin]);
			readable("text " + skin, palette.text, PANELS[skin]);
			readable("second text " + skin, palette.text2, PANELS[skin]);
			readable("error " + skin, SkinArt.Palette.ERROR, PANELS[skin]);
			readable("danger " + skin, SkinArt.Palette.DANGER_TEXT, PANELS[skin]);
		}
	}
}

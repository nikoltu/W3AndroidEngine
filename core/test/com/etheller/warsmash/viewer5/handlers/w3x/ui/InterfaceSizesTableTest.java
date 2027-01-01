package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.ScreenEdges;

/**
 * The whole interface of a game at thirty sizes of the screen, as a table in {@code core/build/interface-sizes.txt}: for
 * each interface size, kind of interface files and console how many parts leave the screen, are pressed under another
 * one or lie under a cut-out, and how small the smallest thing to press is.
 */
class InterfaceSizesTableTest {
	/** Width, height, the radius of the corners, and the cut-out by its left, top, right and bottom edge. */
	private static final int[][] SCREENS = {
			// 4:3, 16:10, 3:2, 16:9, 18:9, 19.5:9, 20:9, 21:9, 22:9, 32:9
			{ 640, 480, 0, 0, 0, 0, 0 }, { 2048, 1536, 40, 0, 0, 0, 0 }, { 1280, 800, 0, 0, 0, 0, 0 }, { 2160, 1440, 50, 0, 0, 0, 0 },
			{ 1280, 720, 0, 0, 0, 0, 0 }, { 1920, 1080, 0, 0, 0, 0, 0 }, { 2160, 1080, 60, 0, 0, 0, 0 }, { 2340, 1080, 90, 0, 0, 0, 0 },
			{ 2400, 1080, 90, 0, 0, 0, 0 }, { 2520, 1080, 90, 0, 0, 0, 0 }, { 2640, 1080, 120, 0, 0, 0, 0 },
			{ 3440, 1440, 0, 0, 0, 0, 0 }, { 5120, 1440, 0, 0, 0, 0, 0 },
			// 4K
			{ 3840, 2160, 0, 0, 0, 0, 0 }, { 3840, 1644, 120, 0, 0, 0, 0 },
			// folded open, closed, upright
			{ 2208, 1840, 80, 2090, 40, 2160, 110 }, { 2316, 904, 60, 0, 0, 0, 0 }, { 1840, 2208, 80, 0, 0, 0, 0 },
			{ 1080, 1080, 0, 0, 0, 0, 0 },
			// a window of 400 points of a phone, beside and under another app
			{ 1050, 1080, 0, 0, 0, 0, 0 }, { 1050, 2208, 0, 0, 0, 0, 0 }, { 1080, 1050, 0, 0, 0, 0, 0 },
			// a system bar along the top or the bottom, or a side
			{ 2400, 1017, 0, 0, 0, 0, 0 }, { 2274, 1080, 0, 0, 0, 0, 0 },
			// a camera hole on each side, and in a corner
			{ 2400, 1080, 90, 0, 490, 100, 590 }, { 2400, 1080, 90, 2300, 490, 2400, 590 }, { 2400, 1080, 90, 1150, 0, 1250, 22 },
			{ 2400, 1080, 90, 1150, 1058, 1250, 1080 }, { 2400, 1080, 90, 0, 30, 100, 130 }, { 2340, 1080, 0, 2240, 300, 2340, 780 } };
	private static final int[] SIZES = { 80, 90, 100, 110, 120, 130, 140, 150 };
	/** The frame round the console and the bars, all of which a cut-out may hide. */
	private static final float FRAME = 0.02f;

	@AfterEach
	void close() {
		ScreenEdges.show(ScreenEdges.NONE);
	}

	@Test
	void thePartsOfEverySize() throws IOException {
		assertEquals(30, SCREENS.length);
		final StringBuilder table = new StringBuilder(String.format("%-28s%-10s%-7s%5s%5s%5s%5s  %s%n", "screen", "files",
				"arena", "size", "out", "over", "hole", "smallest"));
		final Set<String> faults = new TreeSet<>();
		for (final int[] s : SCREENS) {
			ScreenEdges.show(ScreenEdges.of(s[0], s[1], s[2], s[3], s[4], s[5], s[6]));
			final String screen = s[0] + "x" + s[1] + (s[5] > 0 ? " hole " + s[3] + "," + s[4] : "");
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final boolean arena : new boolean[] { false, true }) {
					for (final int size : SIZES) {
						try (HudStage hud = new HudStage(s[0], s[1], size, data, arena, 7)) {
							table.append(line(hud, s, String.format("%-28s%-10s%-7s%5d", screen, data, arena, size), faults));
						}
					}
				}
			}
		}
		final Path file = Paths.get("build", "interface-sizes.txt");
		Files.createDirectories(file.getParent());
		Files.write(file, table.toString().getBytes(StandardCharsets.UTF_8));
		HudPartsTest.none(faults);
	}

	private static String line(final HudStage hud, final int[] s, final String at, final Set<String> faults) {
		int out = 0;
		int over = 0;
		int hole = 0;
		HudStage.Part smallest = null;
		final List<HudStage.Part> parts = hud.parts();
		for (int i = 0; i < parts.size(); i++) {
			final HudStage.Part part = parts.get(i);
			if (HudPartsTest.outside(hud.screen(), part.at) > HudPartsTest.SLACK) {
				out++;
				faults.add(part.name + " outside: " + at);
			}
			if (isUnderHole(hud, s, part)) {
				hole++;
				faults.add(part.name + " under the cut-out: " + at);
			}
			if (!part.touchable) {
				continue;
			}
			if ((smallest == null) || (part.at.height < smallest.at.height)) {
				smallest = part;
			}
			for (int k = 0; k < i; k++) {
				if (parts.get(k).touchable && (hud.overlap(part, parts.get(k)) > HudPartsTest.SLACK)) {
					over++;
					faults.add(part.name + " over " + parts.get(k).name + ": " + at);
				}
			}
		}
		return String.format("%s%5d%5d%5d  %s %.1f %%%n", at, out, over, hole, smallest.name,
				(100 * smallest.at.height) / hud.screen().height);
	}

	private static boolean isUnderHole(final HudStage hud, final int[] s, final HudStage.Part part) {
		if (s[5] <= s[3]) {
			return false;
		}
		final Rectangle screen = hud.screen();
		final float across = s[0] / screen.width;
		final float up = s[1] / screen.height;
		final float in = part.round ? 0.1465f : 0;
		final float left = ((part.at.x + (in * part.at.width)) - screen.x) * across;
		final float right = left + (part.at.width * (1 - (2 * in)) * across);
		final float bottom = ((part.at.y + (in * part.at.height)) - screen.y) * up;
		final float top = bottom + (part.at.height * (1 - (2 * in)) * up);
		final float rim = part.touchable && !part.name.startsWith("menu button") ? 0 : FRAME * s[1];
		final float slack = 0.6f;
		return ((left + slack) < s[5]) && ((right - slack) > s[3]) && (((s[1] - top) + rim + slack) < s[6])
				&& (((s[1] - bottom) - rim - slack) > s[4]);
	}
}

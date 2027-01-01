package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.BitmapFontCache;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.parsers.fdf.FontGeneratorHolder;
import com.etheller.warsmash.testing.TestObjects;

/** Where the texts and the players of the Reforged loading screen stand, whatever a map writes and the screen's shape. */
class LoadingScreenLayoutTest {
	private static final int[][] SCREENS = { { 1920, 1080 }, { 2400, 1080 }, { 1600, 1200 }, { 1280, 800 }, { 2208, 1840 },
			{ 1080, 1200 } };

	/** Letters six tenths of the size wide, capitals seven tenths high. */
	private static final class Letters extends BitmapFont.BitmapFontData {
		private final int size;

		private Letters(final int size) {
			this.size = size;
			this.capHeight = 0.7f * size;
		}

		@Override
		public BitmapFont.Glyph getGlyph(final char ch) {
			final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
			glyph.id = ch;
			glyph.xadvance = Math.round(0.6f * this.size);
			glyph.width = ch == ' ' ? 0 : glyph.xadvance;
			glyph.height = ch == ' ' ? 0 : Math.round(0.7f * this.size);
			glyph.yoffset = -glyph.height;
			return glyph;
		}
	}

	private static ReforgedLoadingScreen screen() {
		final ReforgedLoadingScreen screen = TestObjects.allocate(ReforgedLoadingScreen.class);
		final FontGeneratorHolder holder = TestObjects.allocate(FontGeneratorHolder.class);
		TestObjects.set(screen, "fonts", holder.new Lease() {
			@Override
			public BitmapFont generateFont(final FreeTypeFontParameter parameter) {
				return new BitmapFont(new Letters(parameter.size), Array.with(new TextureRegion()), true);
			}
		});
		for (final String caches : new String[] { "detailsCaches", "teamCaches", "barTextCaches", "playerRows",
				"rowPlayers" }) {
			TestObjects.set(screen, caches, new ArrayList<>());
		}
		TestObjects.set(screen, "previewBox", new float[3]);
		TestObjects.set(screen, "teams", Collections.emptyList());
		TestObjects.set(screen, "detailsBottom", Float.POSITIVE_INFINITY);
		for (final String text : new String[] { "chapter", "name", "text", "mapName", "author", "createdBy" }) {
			TestObjects.set(screen, text, "");
		}
		screen.setBarText("Loading...");
		return screen;
	}

	private static void layOut(final ReforgedLoadingScreen screen, final int[] size) {
		TestObjects.call(screen, "layOut", new Class<?>[] { int.class, int.class }, size[0], size[1]);
	}

	/** What the letters of these caches cover. */
	private static Rectangle covered(final ReforgedLoadingScreen screen, final String caches) {
		Rectangle all = null;
		for (final Object one : (List<?>) TestObjects.get(screen, caches)) {
			final BitmapFontCache cache = (BitmapFontCache) one;
			final float[] vertices = cache.getVertices();
			for (int i = 0; i < cache.getVertexCount(0); i += 5) {
				if (all == null) {
					all = new Rectangle(vertices[i], vertices[i + 1], 0, 0);
				}
				all.merge(vertices[i], vertices[i + 1]);
			}
		}
		return all;
	}

	private static String repeated(final String text, final int times) {
		return String.join(" ", Collections.nCopies(times, text));
	}

	@Test
	void theTextsOfAMapStayBetweenTheCrestAndTheBar() {
		final String[] titles = { "Chapter", repeated("A very long chapter of the map", 3) };
		final String[] texts = { "", "Short.", repeated("The king calls his men to the gates.", 20),
				repeated("The king calls his men to the gates.", 200),
				String.join("\n", Collections.nCopies(60, "A line")),
				String.join("", Collections.nCopies(300, "word")) };
		for (final int[] size : SCREENS) {
			final float s = size[1] / 1080f;
			for (final String title : titles) {
				for (final String text : texts) {
					final ReforgedLoadingScreen screen = screen();
					TestObjects.set(screen, "chapter", title);
					TestObjects.set(screen, "name", title);
					TestObjects.set(screen, "text", text);
					layOut(screen, size);
					final Rectangle at = covered(screen, "detailsCaches");
					final String what = at + " at " + size[0] + "x" + size[1] + ": " + text.length();
					assertTrue(at.width <= ((600 + 10) * s), what);
					assertTrue(at.y >= (150 * s), what);
				}
			}
		}
	}

	@Test
	void aTextThatFitsIsAsLargeAsThePageHasIt() {
		final ReforgedLoadingScreen screen = screen();
		TestObjects.set(screen, "text", repeated("The king calls his men to the gates.", 5));
		layOut(screen, SCREENS[0]);
		final List<?> caches = (List<?>) TestObjects.get(screen, "detailsCaches");
		assertEquals(18, ((Letters) ((BitmapFontCache) caches.get(0)).getFont().getData()).size);
	}

	/** Every player a team of its own, or all in two. */
	private static List<ReforgedLoadingScreen.Team> teams(final int players, final int teams) {
		final List<ReforgedLoadingScreen.Team> all = new ArrayList<>();
		for (int i = 0; i < teams; i++) {
			final List<ReforgedLoadingScreen.Player> own = new ArrayList<>();
			for (int k = i; k < players; k += teams) {
				own.add(new ReforgedLoadingScreen.Player("Player " + k, k, "Human", 0, k == 0, k));
			}
			all.add(new ReforgedLoadingScreen.Team("Team " + (i + 1), own));
		}
		return all;
	}

	@Test
	void thePlayersAndTheMapAreOnEveryScreen() {
		for (final int[] size : SCREENS) {
			for (final int players : new int[] { 1, 2, 4, 8, 12, 16, 24 }) {
				for (final int teams : new int[] { Math.min(2, players), players }) {
					final ReforgedLoadingScreen screen = screen();
					TestObjects.set(screen, "mapScreen", true);
					TestObjects.set(screen, "mapName", "A map");
					screen.setTeams(teams(players, teams));
					layOut(screen, size);
					final String what = players + " players in " + teams + " teams at " + size[0] + "x" + size[1];
					final List<?> rows = (List<?>) TestObjects.get(screen, "playerRows");
					assertEquals(players, rows.size());
					final float[] map = (float[]) TestObjects.get(screen, "previewBox");
					assertTrue((map[0] >= 0) && ((map[0] + map[2]) <= size[0]), what + ": map " + map[0]);
					final float bar = (150 * size[1]) / 1080f;
					for (final Object one : rows) {
						final float[] row = (float[]) one;
						assertTrue((row[0] >= 0) && ((row[0] + (390 * row[2])) <= size[0]), what + ": " + row[0]);
						assertTrue((row[1] <= size[1]) && ((row[1] - (90 * row[2])) >= bar), what + ": " + row[1]);
						assertTrue(((row[0] + (390 * row[2])) <= map[0]) || (row[0] >= (map[0] + map[2])), what);
					}
				}
			}
		}
	}

	@Test
	void theBarIsNotWiderThanTheScreen() {
		for (final int[] size : SCREENS) {
			final float scale = (float) TestObjects.call(screen(), "barScale",
					new Class<?>[] { int.class, int.class }, size[0], size[1]);
			assertTrue((1100 * scale) <= size[0]);
			assertEquals(size[0] == 1080 ? 1080 / 1140f : size[1] / 1080f, scale, 0.001f);
		}
	}
}

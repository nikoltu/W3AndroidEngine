package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.ScreenEdges;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudPicture;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;

/** Nothing of the interface lies under a cut-out or a rounded corner. */
class ScreenEdgesInGameTest {
	/** Width, height, corner radius, then a cut-out in one turn; the other turn is the same turned round. */
	private static final int[][] SCREENS = { { 2400, 1080, 90, 0, 490, 100, 590 }, { 2340, 1080, 0, 2240, 300, 2340, 780 },
			{ 2560, 1600, 60, 0, 0, 0, 0 }, { 2048, 1536, 40, 0, 0, 0, 0 }, { 2208, 1840, 80, 2090, 40, 2160, 110 },
			{ 2640, 1080, 120, 0, 480, 110, 600 }, { 2640, 1080, 120, 60, 40, 130, 110 }, { 2160, 1440, 50, 0, 0, 0, 0 } };

	@AfterEach
	void close() {
		ScreenEdges.show(ScreenEdges.NONE);
	}

	private static int[] turned(final int[] s) {
		return new int[] { s[0], s[1], s[2], s[0] - s[5], s[1] - s[6], s[0] - s[3], s[1] - s[4] };
	}

	/** Whether the rectangle, in pixels with y down, is clear of the cut-out and of the four corners. */
	private static void assertClear(final int[] s, final float x0, final float y0, final float x1, final float y1,
			final String what) {
		assertClear(s, x0, y0, x1, y1, 0, what);
	}

	/** @param rim how far from its top and bottom, in pixels, the rectangle shows nothing that a cut-out may not hide */
	private static void assertClear(final int[] s, final float x0, final float y0, final float x1, final float y1,
			final float rim, final String what) {
		final float slack = 0.6f;
		assertTrue((x0 >= -slack) && (x1 <= (s[0] + slack)), what + " leaves the screen: " + x0 + " to " + x1);
		assertFalse(((x0 + slack) < s[5]) && ((x1 - slack) > s[3]) && ((y0 + rim + slack) < s[6])
				&& ((y1 - rim - slack) > s[4]),
				what + " is under the cut-out: " + x0 + "," + y0 + " to " + x1 + "," + y1);
		for (final float x : new float[] { Math.max(0, x0), Math.max(0, s[0] - x1) }) {
			for (final float y : new float[] { Math.max(0, y0), Math.max(0, s[1] - y1) }) {
				if ((x < s[2]) && (y < s[2])) {
					assertTrue(Math.hypot(s[2] - x, s[2] - y) <= (s[2] + slack), what + " is under a corner: " + x + "," + y);
				}
			}
		}
	}

	private interface Check {
		void on(HudStage hud, int[] s, String at) throws IOException;
	}

	private static void everywhere(final boolean[] schemes, final Check check) throws IOException {
		for (final int[] screen : SCREENS) {
			for (final int[] s : new int[][] { screen, turned(screen) }) {
				for (final int percent : new int[] { 100, 125, 150 }) {
					for (final HudStage.Data data : HudStage.Data.values()) {
						for (final boolean arena : schemes) {
							show(s);
							try (HudStage hud = new HudStage(s[0], s[1], percent, data, arena, 7)) {
								check.on(hud, s, " at " + s[0] + "x" + s[1] + " from " + s[3] + ", " + percent + " %, " + data
										+ (arena ? ", Hero Arena" : ""));
							}
						}
					}
				}
			}
		}
	}

	/** Every part of both consoles, not only their outlines, and none of them pushed over another one by it. */
	@Test
	void everyPartCanBeSeenAndPressedBesideACutOut() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(new boolean[] { false, true }, (hud, s, at) -> {
			for (final HudStage.Part part : hud.parts()) {
				clear(hud, s, part, at, faults);
				for (final HudStage.Part other : hud.parts()) {
					if ((other != part) && part.touchable && other.touchable && (hud.overlap(part, other) > HudPartsTest.SLACK)) {
						faults.add(part.name + " over " + other.name + at);
					}
				}
			}
		});
		HudPartsTest.none(faults);
	}

	/** 16:9, 18:9, 20:9, 21:9, 4:3 and 3:2. */
	private static final int[][] SHAPES = { { 1920, 1080 }, { 2160, 1080 }, { 2400, 1080 }, { 2520, 1080 }, { 2048, 1536 },
			{ 2160, 1440 } };

	/**
	 * The usual console (Classic and Smart) and the Hero Arena one, for the right and the left hand, with a camera hole on
	 * each side. One size in between on a usual run, and all of them with the environment variable WARSMASH_ALL_WINDOWS.
	 */
	@Test
	void eachHandFindsEveryButtonOnEveryShape() throws IOException {
		final int[] sizes = System.getenv("WARSMASH_ALL_WINDOWS") == null ? new int[] { 100, 130, 150 }
				: new int[] { 100, 105, 110, 115, 120, 125, 130, 135, 140, 145, 150 };
		final Set<String> faults = new TreeSet<>();
		final TouchHudLayout left = new TouchHudLayout();
		left.setMirrored(true);
		for (final int[] shape : SHAPES) {
			final int w = shape[0];
			final int h = shape[1];
			final int corner = h / 12;
			for (final int[] s : new int[][] { { w, h, corner, 0, (h / 2) - 45, 100, (h / 2) + 45 },
					{ w, h, corner, w - 100, (h / 2) - 45, w, (h / 2) + 45 }, { w, h, corner, 0, 30, 100, 120 },
					{ w, h, corner, w - 100, h - 120, w, h - 30 } }) {
				for (final int percent : sizes) {
					for (final HudStage.Data data : HudStage.Data.values()) {
						for (final boolean arena : new boolean[] { false, true }) {
							for (final boolean mirrored : new boolean[] { false, true }) {
								show(s);
								try (HudStage hud = new HudStage(w, h, percent, data, arena, 7)) {
									hud.setGroupButtons(1, mirrored ? left : new TouchHudLayout());
									final String at = " at " + w + "x" + h + " from " + s[3] + "," + s[4] + ", " + percent + " %, " + data
											+ (arena ? ", Hero Arena" : "") + (mirrored ? ", left-handed" : "");
									final List<HudStage.Part> parts = hud.parts();
									for (final HudStage.Part part : parts) {
										clear(hud, s, part, at, faults);
										for (final HudStage.Part other : parts) {
											if ((other != part) && part.touchable && other.touchable
													&& (hud.overlap(part, other) > HudPartsTest.SLACK)) {
												faults.add(part.name + " over " + other.name + at);
											}
										}
									}
								}
							}
						}
					}
				}
			}
		}
		HudPartsTest.none(faults);
	}

	/** Any screen from 4:3 to 32:9 or folded, with a hole or a notch anywhere at its edges, and any size between. */
	@Test
	void everyButtonIsFoundOnAnyScreen() throws IOException {
		final Random random = new Random(29);
		final Set<String> faults = new TreeSet<>();
		for (int i = 0; i < 2500; i++) {
			final int h = 720 + (20 * random.nextInt(60));
			final int w = Math.round(h * (random.nextInt(5) == 0 ? 0.9f + (random.nextFloat() * 0.4f)
					: 1.3f + (random.nextFloat() * (random.nextInt(4) == 0 ? 2.25f : 1.05f))));
			final int hole = h / (8 + random.nextInt(10));
			final int along = random.nextBoolean() ? hole : (h / 4) + random.nextInt(h / 5);
			final int[] s = { w, h, random.nextInt(4) == 0 ? 0 : random.nextInt(h / 9), 0, 0, 0, 0 };
			final int side = random.nextInt(4);
			if (side < 2) {
				s[3] = side == 0 ? 0 : w - hole;
				s[4] = random.nextInt(h - along);
				s[5] = s[3] + hole;
				s[6] = s[4] + along;
			}
			final int percent = 80 + random.nextInt(71);
			final HudStage.Data data = HudStage.Data.values()[random.nextInt(HudStage.Data.values().length)];
			final boolean arena = random.nextBoolean();
			final TouchHudLayout layout = new TouchHudLayout();
			layout.setMirrored(random.nextBoolean());
			final int heroes = 1 + random.nextInt(7);
			show(s);
			try (HudStage hud = new HudStage(w, h, percent, data, arena, heroes)) {
				hud.setHeroes(heroes);
				hud.setGroupButtons(1, layout);
				final String at = " at " + Arrays.toString(s) + ", " + percent + " %, " + data + (arena ? ", Hero Arena" : "")
						+ (layout.isMirrored() ? ", left-handed" : "") + ", " + heroes;
				final List<HudStage.Part> parts = hud.parts();
				for (final HudStage.Part part : parts) {
					// The corner of the minimap, which no finger needs, may lose some pixels to a very round one; the lowest
					// buttons of the console as much as a hole may take of the frame under them.
					if (!part.name.equals("arena minimap") || (s[2] < (h / 12))) {
						clear(hud, s, part, part.name.startsWith("command") ? 0.01f * h : 0, at, faults);
					}
					for (final HudStage.Part other : parts) {
						if ((other != part) && part.touchable && other.touchable
								&& (hud.overlap(part, other) > HudPartsTest.SLACK)) {
							faults.add(part.name + " over " + other.name + at);
						}
					}
				}
			}
		}
		HudPartsTest.none(faults);
	}

	/** The height of the console, which the buttons at the sides stand over. */
	private static float console(final HudStage hud) {
		return TouchHudGeometry.freeBottom(hud.data.reforged);
	}

	private static void clear(final HudStage hud, final int[] s, final HudStage.Part part, final String at,
			final Set<String> faults) {
		clear(hud, s, part, 0, at, faults);
	}

	private static void clear(final HudStage hud, final int[] s, final HudStage.Part part, final float hidden,
			final String at, final Set<String> faults) {
		final Rectangle screen = hud.screen();
		final float perX = s[0] / screen.width;
		final float perY = s[1] / screen.height;
		// a round button does not reach into the corners of its box
		final float in = part.round ? 0.1465f : 0;
		final float x = ((part.at.x + (in * part.at.width)) - screen.x) * perX;
		final float y = ((part.at.y + (in * part.at.height)) - screen.y) * perY;
		final float width = part.at.width * (1 - (2 * in)) * perX;
		final float height = part.at.height * (1 - (2 * in)) * perY;
		// the bars and the console have a frame round what they show
		final float rim = part.name.equals("console") || part.name.equals("resource bar")
				|| part.name.startsWith("menu button") ? 0.02f * s[1] : hidden;
		if (HudPartsTest.outside(screen, part.at) > HudPartsTest.SLACK) {
			faults.add(part.name + " leaves the screen by " + HudPartsTest.outside(screen, part.at) + at);
		}
		try {
			assertClear(s, x, s[1] - y - height, x + width, s[1] - y, rim, part.name);
		}
		catch (final AssertionError fault) {
			faults.add(fault.getMessage().replaceAll(" ==>.*", "") + at);
		}
	}

	/** Turned round, folded or given another window while it runs, with the camera now elsewhere: as if started so. */
	@Test
	void aRunningGameFollowsTheCutOut() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final boolean arena : new boolean[] { false, true }) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int[] from : SCREENS) {
					for (final int[] screen : SCREENS) {
						final int[] to = turned(screen);
						final String at = " at " + to[0] + "x" + to[1] + " from " + from[0] + "x" + from[1] + ", " + data
								+ (arena ? ", Hero Arena" : "");
						show(to);
						final List<HudStage.Part> fresh;
						try (HudStage hud = new HudStage(to[0], to[1], 120, data, arena, 3)) {
							hud.setHeroes(3);
							fresh = new ArrayList<>(hud.parts());
						}
						show(from);
						try (HudStage hud = new HudStage(from[0], from[1], 120, data, arena, 3)) {
							hud.setHeroes(3);
							show(to);
							hud.resize(to[0], to[1]);
							HudPartsTest.compare(fresh, hud.parts(), at, faults);
						}
					}
				}
			}
		}
		HudPartsTest.none(faults);
	}

	/** Buttons the player took to the far end of one screen, and made large, are whole on every other one. */
	@Test
	void whatThePlayerMovedStaysOnTheScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final boolean mirrored : new boolean[] { false, true }) {
			for (final float x : new float[] { -2, 0, 2 }) {
				for (final float y : new float[] { -1, 0, 1 }) {
					everywhere(new boolean[] { false, true }, (hud, s, at) -> {
						final TouchHudLayout moved = new TouchHudLayout();
						moved.setMirrored(mirrored);
						for (final Element element : Element.values()) {
							moved.set(element, x, y, element.maxScale);
						}
						hud.setGroupButtons(1, moved);
						for (final HudStage.Part part : hud.parts()) {
							if (part.name.matches("(hero button|idle worker|group|shift|arena (stick|attack|deny|attribute|spell"
									+ "|minion)).*")) {
								if (!part.name.startsWith("arena") && (part.at.y < (console(hud) - HudPartsTest.SLACK))) {
									faults.add(part.name + " on the console by " + (console(hud) - part.at.y) + " moved by " + x + ", " + y + at);
								}
								clear(hud, s, part, " moved by " + x + ", " + y + (mirrored ? ", mirrored" : "") + at, faults);
							}
						}
					});
				}
			}
		}
		HudPartsTest.none(faults);
	}

	private static void show(final int[] s) {
		ScreenEdges.show(ScreenEdges.of(s[0], s[1], s[2], s[3], s[4], s[5], s[6]));
	}

	/** As the viewport does it, whose matrices need the native library; y up. */
	private static Vector2 project(final HudViewport viewport, final float x, final float y) {
		final float left = viewport.getCamera().position.x - (viewport.getWorldWidth() / 2);
		final float bottom = viewport.getCamera().position.y - (viewport.getWorldHeight() / 2);
		return new Vector2(((x - left) * viewport.getScreenWidth()) / viewport.getWorldWidth(),
				((y - bottom) * viewport.getScreenHeight()) / viewport.getWorldHeight());
	}

	private static void inPixels(final HudViewport viewport, final int[] s, final float x, final float y, final float w,
			final float h, final float rim, final String what) {
		final Vector2 low = project(viewport, x, y);
		final Vector2 high = project(viewport, x + w, y + h);
		assertClear(s, low.x, s[1] - high.y, high.x, s[1] - low.y, rim, what);
	}

	@Test
	void theConsoleTheTouchButtonsAndTheArenaAreClear() throws IOException {
		for (final int[] screen : SCREENS) {
			for (final int[] s : new int[][] { screen, turned(screen) }) {
				for (final int percent : new int[] { 100, 125, 150 }) {
					for (final HudStage.Data data : new HudStage.Data[] { HudStage.Data.WIDE, HudStage.Data.PACKAGES }) {
						show(s);
						try (HudStage hud = new HudStage(s[0], s[1], percent, data, true, 3)) {
							check(hud, s, " at " + s[0] + "x" + s[1] + " from " + s[3] + ", " + percent + " %, " + data);
						}
					}
				}
			}
		}
	}

	private static void check(final HudStage hud, final int[] s, final String where) {
		final HudViewport viewport = hud.stage.viewport;
		final float[] screen = new float[HudScreen.SIZE];
		HudScreen.bounds(viewport, false, screen);
		final float shown = Math.min(viewport.getMinWorldHeight(), viewport.getWorldHeight());
		// The frame along its top and bottom is all that a cut-out no deeper than 2 % of the screen hides.
		inPixels(viewport, s, 0, 0, viewport.getMinWorldWidth(), shown, 0.02f * s[1], "the console and the bars" + where);
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), screen[7], screen[8], screen[2], screen[3],
				screen[4]);
		for (final Element element : new Element[] { Element.HEROES, Element.GROUPS, Element.IDLE, Element.SHIFT }) {
			final float[] r = editor.rect(element);
			inPixels(viewport, s, GameUI.convertX(viewport, r[0]), GameUI.convertY(viewport, r[1]),
					GameUI.convertX(viewport, r[2]), GameUI.convertY(viewport, r[3]), 0, element + where);
		}
		final HeroArenaHud console = (HeroArenaHud) TestObjects.get(hud.stage.ui, "arenaHud");
		final ArenaHudLayout arena = console.hudLayout();
		final float[][] boxes = { arena.minimap, arena.portrait, arena.hp, arena.inventory[0], arena.inventory[5] };
		for (int i = 0; i < boxes.length; i++) {
			final float[] b = boxes[i];
			assertClear(s, b[0], s[1] - b[1] - b[3], b[0] + b[2], s[1] - b[1], "arena box " + i + where);
		}
		for (final float[] c : new float[][] { arena.attack, arena.deny, arena.abilities[0], arena.abilities[3] }) {
			// The square inside the circle: a round button does not reach into its box's corners.
			final float half = c[2] * 0.7071f;
			assertClear(s, c[0] - half, s[1] - c[1] - half, c[0] + half, s[1] - c[1] + half, "a round button" + where);
			assertTrue(((c[0] + c[2]) <= (s[0] - arena.side)) && ((c[0] - c[2]) >= arena.side), "a round button" + where);
		}
		final TouchHudPicture picture = new TouchHudPicture(s[0] / (float) s[1], viewport.getChosenScale(), false);
		final float[] inPicture = picture.visible();
		assertEquals(screen[7], inPicture[7], 0.001f, "the launcher's picture" + where);
		assertEquals(screen[0], inPicture[0], 0.001f, "the launcher's picture" + where);
	}

	@Test
	void theInterfaceIsFittedAgainWhenTheEdgesChange() {
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, 1.5f)) {
			assertFalse(stage.viewport.isOutdated());
			show(SCREENS[0]);
			assertTrue(stage.viewport.isOutdated());
			stage.viewport.update(2400, 1080);
			assertFalse(stage.viewport.isOutdated());
			assertEquals(100f / 2400, stage.viewport.getSideShare(), 0.0001f);
		}
	}

	/** The menus and the loading screen hang from the sides of the screen. */
	@Test
	void whatHangsFromTheSidesOfAMenuIsClear() {
		show(SCREENS[0]);
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, 1)) {
			stage.viewport.centerOnDesign(stage.viewport.getCamera());
			stage.root.setWideRootInset(HudScreen.corner(stage.viewport));
			stage.root.setWideRoot(true);
			final Rectangle root = stage.root.getRenderBounds();
			inPixels(stage.viewport, SCREENS[0], root.x, root.y, root.width, root.height, 0, "the menu");
		}
	}
}

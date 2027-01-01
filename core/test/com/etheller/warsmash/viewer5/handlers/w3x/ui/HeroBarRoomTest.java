package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;

/** The bar of the teams' heroes leaves the map its own choice of a hero or an item near the top of the screen. */
class HeroBarRoomTest {
	private static final int[][] SCREENS = { { 2400, 1080 }, { 1920, 1080 }, { 2048, 1536 }, { 2560, 1600 },
			{ 2160, 1080 }, { 2520, 1080 }, { 5120, 1440 }, { 2208, 1840 } };

	@TempDir
	Path saves;

	private static UIFrame make(final ScriptedScreen screen, final String type, final UIFrame owner, final double x,
			final double y, final double width, final double height) {
		final UIFrame frame = screen.frame("BlzCreateFrameByType", type, "Own", owner, "", 0);
		screen.call("BlzFrameSetSize", frame, width, height);
		screen.call("BlzFrameSetAbsPoint", frame, FramePoint.CENTER, x, y);
		return frame;
	}

	private static void look(final ScriptedScreen screen) {
		screen.flush();
		for (int i = 0; i < 8; i++) {
			TestObjects.call(screen.fingers.ui, "keepArenaBarOffMapButtons", new Class<?>[0]);
		}
	}

	private static HeroArenaBar bar(final ScriptedScreen screen) {
		return (HeroArenaBar) TestObjects.get(screen.fingers.ui, "arenaBar");
	}

	private static float size(final ScriptedScreen screen) {
		return (float) TestObjects.get(bar(screen), "icon");
	}

	private static ScriptedScreen screen(final int width, final int height, final int percent, final Path saves)
			throws IOException {
		final ScriptedScreen screen = ScriptedScreen.of(width, height, percent, true, "", saves);
		TestObjects.set(screen.fingers.ui, "arenaBarRoom", new HeroBarRoom());
		look(screen);
		return screen;
	}

	@Test
	void noButtonOfAMapIsUnderTheBar() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int smaller = 0;
		int away = 0;
		for (final int[] size : SCREENS) {
			for (int percent = 80; percent <= 150; percent += 10) {
				for (double y = 0.40; y < 0.6; y += 0.01) {
					try (ScriptedScreen screen = screen(size[0], size[1], percent, this.saves)) {
						final float before = size(screen);
						final UIFrame panel = make(screen, "BACKDROP", screen.origin(0, 0), 0.4, y, 0.4, 0.07);
						final UIFrame hero = make(screen, "BUTTON", panel, 0.3, y, 0.05, 0.05);
						look(screen);
						final HeroArenaBar bar = bar(screen);
						for (final UIFrame frame : new UIFrame[] { panel, hero }) {
							if (!bar.isAway() && bar.covers(((AbstractRenderableFrame) frame).getHudBounds(new Rectangle()))) {
								faults.add(size[0] + "x" + size[1] + " " + percent + " " + y);
							}
						}
						assertEquals(!bar.isAway(), screen.fingers.ui.arenaBarActive());
						away += bar.isAway() ? 1 : 0;
						smaller += !bar.isAway() && (size(screen) < before) ? 1 : 0;
						screen.call("BlzFrameSetVisible", panel, false);
						look(screen);
						assertTrue(screen.fingers.ui.arenaBarActive());
						assertEquals(before, size(screen), 1e-4f);
					}
				}
			}
		}
		HudPartsTest.none(faults);
		assertTrue((smaller > 20) && (away > 100), smaller + " smaller, " + away + " away");
	}

	@Test
	void whatNobodyPressesAndWhatCatchesAllClicksLeaveTheBar() throws IOException {
		try (ScriptedScreen screen = screen(2400, 1080, 150, this.saves)) {
			final UIFrame root = screen.origin(0, 0);
			make(screen, "TEXT", root, 0.3, 0.55, 0.2, 0.05);
			make(screen, "BACKDROP", root, 0.3, 0.55, 0.2, 0.05);
			make(screen, "BUTTON", root, 0.4, 0.3, 0.8, 0.6);
			make(screen, "BUTTON", root, 0.3, 0.3, 0.05, 0.05);
			final float before = size(screen);
			look(screen);
			assertTrue(screen.fingers.ui.arenaBarActive());
			assertEquals(before, size(screen));
		}
	}

	@Test
	void lookingMakesNoGarbage() throws IOException {
		try (ScriptedScreen screen = screen(2400, 1080, 150, this.saves)) {
			for (int i = 0; i < 200; i++) {
				make(screen, "BUTTON", screen.origin(0, 0), 0.02 + (0.03 * (i % 25)), 0.2 + (0.03 * (i / 25)), 0.02, 0.02);
			}
			look(screen);
			for (int i = 0; i < 2000; i++) {
				look(screen);
			}
			final HeroBarRoom room = (HeroBarRoom) TestObjects.get(screen.fingers.ui, "arenaBarRoom");
			final HeroArenaRoster roster = (HeroArenaRoster) TestObjects.get(screen.fingers.ui, "arenaRoster");
			assertEquals(0, AllocatedBytes.perRun(() -> room.update(bar(screen), roster, screen.fingers.ui.rootFrame,
					screen.fingers.ui.frameEvents, 1600, 1200)));
		}
	}
}

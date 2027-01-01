package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** A map that puts the game's own buttons elsewhere or shows only some parts of the interface. */
class MovedPartsPressedTest {
	private static final int[][] SCREENS = { { 2400, 1080 }, { 1280, 960 }, { 1920, 1080 }, { 1080, 1200 }, { 3440, 1440 } };

	@TempDir
	Path saves;

	@Test
	void theCommandCardAndTheItemsAnswerWhereAScriptPutThem() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int pressed = 0;
		for (final int[] size : SCREENS) {
			for (final boolean auto : new boolean[] { false, true }) {
				for (final boolean finger : new boolean[] { true, false }) {
					try (ScriptedScreen screen = ScriptedScreen.of(size[0], size[1], 100, false, "", this.saves)) {
						final String where = size[0] + "x" + size[1] + (auto ? " " : " no auto position ") + (finger ? "finger " : "mouse ");
						screen.call("BlzEnableUIAutoPosition", auto);
						final List<UIFrame> buttons = new ArrayList<>();
						for (int i = 0; i < 12; i++) {
							buttons.add(screen.origin(MeleeUIOriginFrames.COMMAND_BUTTON, i));
						}
						for (int i = 0; i < 6; i++) {
							buttons.add(screen.origin(MeleeUIOriginFrames.ITEM_BUTTON, i));
						}
						final List<float[]> before = new ArrayList<>();
						for (final UIFrame button : buttons) {
							before.add(screen.at(button));
						}
						for (int i = 0; i < buttons.size(); i++) {
							final UIFrame button = buttons.get(i);
							screen.call("BlzFrameSetVisible", button, true);
							screen.call("BlzFrameClearAllPoints", button);
							screen.call("BlzFrameSetAbsPoint", button, FramePoint.CENTER, 0.2 + (0.045 * (i % 6)), 0.45 - (0.045 * (i / 6)));
							screen.call("BlzFrameSetSize", button, 0.04, 0.04);
						}
						screen.flush();
						for (int i = 0; i < buttons.size(); i++) {
							for (final boolean old : new boolean[] { false, true }) {
								screen.fingers.cards.clear();
								screen.heard();
								final float[] at = old ? before.get(i) : screen.at(buttons.get(i));
								press(screen, finger, at);
								if (screen.fingers.cards.size() != (old ? 0 : 1)) {
									faults.add(where + buttons.get(i).getName() + " " + i + (old ? " where it was " : " ") + screen.fingers.cards);
								}
								pressed++;
							}
						}
					}
				}
			}
		}
		HudPartsTest.none(faults);
		assertTrue(pressed > 100, pressed + " presses");
	}

	/** Everything away at once, and the parts the map keeps shown one by one: a known way to make an interface. */
	@Test
	void whatAScriptShowsAfterItHidAllIsThereAlsoAfterACinematic() throws IOException {
		try (ScriptedScreen screen = ScriptedScreen.of(2400, 1080, 100, false, "", this.saves)) {
			final MeleeUI ui = screen.fingers.ui;
			screen.fingers.windows.cinematic();
			TestObjects.set(ui, "originFrames", new MeleeUIOriginFrames(ui));
			final SpriteFrame clock = TestObjects.allocate(SpriteFrame.class);
			TestObjects.set(clock, "childFrames", new ArrayList<>());
			TestObjects.set(ui, "timeIndicator", clock);
			ui.cinematics.enableUserUI(true);
			ui.cinematics.showInterface(true, 0);
			final UIFrame minimap = screen.origin(MeleeUIOriginFrames.MINIMAP, 0);
			final float[] at = screen.at(minimap);
			assertEquals("the minimap", screen.fingers.under(at[0], at[1]));

			screen.call("BlzHideOriginFrames", true);
			screen.flush();
			ui.originFrames.update();
			assertNull(screen.fingers.under(at[0], at[1]));

			screen.call("BlzFrameSetVisible", minimap, true);
			screen.call("BlzFrameSetVisible", ui.smashCommandButtons, true);
			screen.flush();
			for (int scene = 0; scene < 2; scene++) {
				ui.originFrames.update();
				assertEquals("the minimap", screen.fingers.under(at[0], at[1]), "after " + scene + " scenes");
				assertTrue(ui.smashCommandButtons.isVisible(), "after " + scene + " scenes");
				assertFalse(ui.consoleUI.isVisible());
				assertFalse(ui.heroBar.isVisible());
				ui.cinematics.showInterface(false, 0);
				ui.originFrames.update();
				assertNull(screen.fingers.under(at[0], at[1]), "the scene is without it");
				assertFalse(ui.smashCommandButtons.isVisible());
				ui.cinematics.showInterface(true, 0);
			}
		}
	}

	private static void press(final ScriptedScreen screen, final boolean finger, final float[] at) {
		if (finger) {
			screen.fingers.down(0, at);
			screen.fingers.pass(48);
			screen.fingers.up(0, at);
			screen.fingers.pass(600);
			return;
		}
		screen.fingers.mouse(at, 0);
		screen.fingers.mouse(at, 1);
		screen.fingers.mouse(at, 0);
		screen.fingers.pass(600);
	}
}

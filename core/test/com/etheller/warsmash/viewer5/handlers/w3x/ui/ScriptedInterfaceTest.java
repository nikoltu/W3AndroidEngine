package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.sun.management.ThreadMXBean;

/** The interface a map's script makes stands where the script put it and answers fingers, on phones and tablets. */
class ScriptedInterfaceTest {
	private static final int[][] SCREENS = { { 2400, 1080 }, { 1200, 1080 }, { 2048, 1536 }, { 800, 600 }, { 1080, 1200 } };
	private static final int GAME_UI = 0;
	private static final int COMMAND_BUTTON = 1;
	private static final int MINIMAP = 8;
	private static final int WORLD_FRAME = 17;
	/** Templates of a map's own frame file. */
	private static final String FRAMES = String.join("\n", "",
			"Frame \"GLUETEXTBUTTON\" \"OwnButton\" { Width 0.08, Height 0.03, ButtonText \"OwnButtonText\",",
			"  Frame \"TEXT\" \"OwnButtonText\" { FrameFont \"MasterFont\", 0.011, \"\", Text \"Go\", } }",
			"Frame \"SLIDER\" \"OwnSlider\" { Width 0.15, Height 0.02, SliderLayoutHorizontal, SliderMinValue 0,",
			"  SliderMaxValue 100, SliderThumbButtonFrame \"OwnThumb\",",
			"  Frame \"BUTTON\" \"OwnThumb\" { Width 0.02, Height 0.02, } }",
			"Frame \"TEXTAREA\" \"OwnList\" { Width 0.2, Height 0.1, FrameFont \"MasterFont\", 0.011, \"\",",
			"  TextAreaLineHeight 0.01, TextAreaLineGap 0.0, TextAreaInset 0.005, TextAreaMaxLines 100,",
			"  TextAreaScrollBar \"OwnBar\", Frame \"SCROLLBAR\" \"OwnBar\" { Width 0.012,",
			"    SetPoint TOPRIGHT, \"OwnList\", TOPRIGHT, 0, 0, SetPoint BOTTOMRIGHT, \"OwnList\", BOTTOMRIGHT, 0, 0,",
			"    SliderLayoutVertical, SliderMinValue 0, SliderMaxValue 100, SliderThumbButtonFrame \"OwnBarThumb\",",
			"    Frame \"BUTTON\" \"OwnBarThumb\" { Width 0.012, Height 0.012, } } }",
			"Frame \"POPUPMENU\" \"OwnPopup\" { Width 0.1, Height 0.03, PopupButtonInset 0.01,",
			"  PopupTitleFrame \"OwnPopupTitle\", PopupArrowFrame \"OwnPopupArrow\", PopupMenuFrame \"OwnPopupMenu\",",
			"  Frame \"GLUETEXTBUTTON\" \"OwnPopupTitle\" { ButtonText \"OwnPopupText\",",
			"    Frame \"TEXT\" \"OwnPopupText\" { FrameFont \"MasterFont\", 0.011, \"\", Text \"OwnPopupText\", } }",
			"  Frame \"BUTTON\" \"OwnPopupArrow\" { Width 0.01, Height 0.01, }",
			"  Frame \"MENU\" \"OwnPopupMenu\" { FrameFont \"MasterFont\", 0.011, \"\", MenuItemHeight 0.014,",
			"    MenuItem \"One\", -2, MenuItem \"Two\", -2, MenuItem \"Three\", -2, } }",
			"Frame \"EDITBOX\" \"OwnBox\" { Width 0.2, Height 0.03, EditTextFrame \"OwnBoxText\",",
			"  Frame \"TEXT\" \"OwnBoxText\" { FrameFont \"MasterFont\", 0.011, \"\", } }", "");

	@TempDir
	Path saves;

	private ScriptedScreen screen(final int[] size, final int percent, final boolean arena) throws IOException {
		return ScriptedScreen.of(size[0], size[1], percent, arena, FRAMES, this.saves);
	}

	private static UIFrame button(final ScriptedScreen screen, final UIFrame owner) {
		final UIFrame button = screen.frame("BlzCreateFrameByType", "BUTTON", "Own", owner, "", 0);
		screen.call("BlzFrameSetSize", button, 0.05, 0.03);
		return button;
	}

	private static Rectangle place(final UIFrame frame) {
		return new Rectangle(((AbstractRenderableFrame) frame).getRenderBounds());
	}

	@Test
	void whatHangsOnTheWorldFrameIsAtItsPlaceAtOnce() throws IOException {
		for (final int[] size : SCREENS) {
			try (ScriptedScreen screen = screen(size, 100, false)) {
				final UIFrame root = screen.origin(GAME_UI, 0);
				final List<Rectangle> places = new ArrayList<>();
				for (final UIFrame owner : new UIFrame[] { root, screen.origin(WORLD_FRAME, 0) }) {
					final UIFrame button = button(screen, root);
					screen.call("BlzFrameSetPoint", button, FramePoint.TOPLEFT, owner, FramePoint.TOPLEFT, 0.02, -0.02);
					screen.flush();
					places.add(place(button));
				}
				assertEquals(places.get(0), places.get(1), size[0] + "x" + size[1]);
			}
		}
	}

	private static final int FAR = 80;

	private static float[] below(final float[] at, final float pixels) {
		return new float[] { at[0], at[1] + pixels };
	}

	@Test
	void aFingerMovesTheTextOfAScriptsList() throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			for (final int[] size : SCREENS) {
				final String at = size[0] + "x" + size[1] + (arena ? ", Hero Arena" : "");
				try (ScriptedScreen screen = screen(size, 100, arena)) {
					final UIFrame list = screen.frame("BlzCreateFrame", "OwnList", screen.origin(GAME_UI, 0), 0, 0);
					screen.call("BlzFrameSetAbsPoint", list, FramePoint.CENTER, 0.4, 0.4);
					for (int i = 0; i < 40; i++) {
						screen.call("BlzFrameAddText", list, "line " + i);
					}
					screen.flush();
					final float[] from = screen.at(list);
					for (final int way : new int[] { -FAR, FAR }) {
						screen.fingers.down(0, from);
						screen.fingers.glide(0, from, below(from, way));
						screen.fingers.up(0, below(from, way));
						screen.fingers.pass(600);
						final int first = (Integer) TestObjects.get(list, "firstLine");
						assertEquals(way < 0, first > 0, at + ": the first line is " + first);
					}
					assertEquals(List.of(), screen.fingers.answered(), at + ": nothing else moved");
				}
			}
		}
	}

	@Test
	void aSliderOfAScriptHearsThePointerAndTheWheelOnItsThumbToo() throws IOException {
		try (ScriptedScreen screen = screen(SCREENS[0], 100, false)) {
			final UIFrame slider = screen.frame("BlzCreateFrame", "OwnSlider", screen.origin(GAME_UI, 0), 0, 0);
			screen.call("BlzFrameSetAbsPoint", slider, FramePoint.CENTER, 0.4, 0.4);
			screen.call("BlzFrameSetValue", slider, 50.0);
			screen.listen(slider, "slider");
			screen.flush();
			final float[] thumb = screen.at(slider);
			screen.fingers.mouse(thumb, 0);
			screen.fingers.ui.input.scrolled(0, 1);
			screen.fingers.mouse(new float[] { thumb[0] + FAR, thumb[1] }, 0);
			screen.fingers.ui.input.scrolled(0, -1);
			screen.fingers.mouse(below(thumb, 4 * FAR), 0);
			assertEquals(List.of("slider enter", "slider wheel -1.0", "slider wheel 1.0", "slider leave"), screen.heard());
		}
	}

	/** A script that turns a wheel or walks a hero while its button is held stops at the release that always comes. */
	@Test
	void aHeldButtonOfAScriptTellsThePressAtOnceAndEveryPressEnds() throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			for (final String kind : new String[] { "GLUETEXTBUTTON", "BUTTON" }) {
				try (ScriptedScreen screen = screen(SCREENS[0], 100, arena)) {
					final UIFrame root = screen.origin(GAME_UI, 0);
					final UIFrame button = kind.equals("BUTTON") ? button(screen, root)
							: screen.frame("BlzCreateFrame", "OwnButton", root, 0, 0);
					screen.call("BlzFrameSetAbsPoint", button, FramePoint.CENTER, 0.4, 0.4);
					screen.listen(button, "b");
					screen.flush();
					final float[] at = screen.at(button);
					final float[] away = below(at, 3 * FAR);

					screen.fingers.down(0, at);
					assertEquals(List.of("b enter", "b down"), screen.heard(), "the finger comes down");
					screen.fingers.up(0, at);
					assertEquals(List.of("b click", "b up", "b leave"), screen.heard(), "a tap");
					screen.fingers.pass(600);

					screen.fingers.down(0, at);
					screen.fingers.pass(1000);
					assertEquals(List.of("b enter", "b down"), screen.heard(), "the finger rests");
					screen.fingers.up(0, at);
					assertEquals(List.of("b up", "b leave"), screen.heard(), "a rest is no click");
					screen.fingers.pass(600);

					screen.fingers.down(0, at);
					screen.fingers.glide(0, at, away);
					screen.fingers.up(0, away);
					assertEquals(List.of("b enter", "b down", "b up", "b leave"), screen.heard(), "slid off");
					screen.fingers.pass(600);

					screen.fingers.down(0, at);
					screen.fingers.cancel(0);
					screen.fingers.pass(600);
					assertEquals(List.of("b enter", "b down", "b up", "b leave"), screen.heard(), "taken away");

					screen.fingers.down(0, away);
					screen.fingers.glide(0, away, at);
					screen.fingers.up(0, at);
					screen.fingers.pass(600);
					assertEquals(List.of(), screen.heard(), "a finger that comes from elsewhere");
				}
			}
		}
	}

	private static List<UIFrame> interfaceOf(final ScriptedScreen screen) {
		final UIFrame root = screen.origin(GAME_UI, 0);
		final List<UIFrame> frames = new ArrayList<>();
		for (final double[] at : new double[][] { { 0.4, 0.3 }, { 0, 0 }, { 0.8, 0.6 }, { -0.1, 0.5 }, { 0.9, 0.5 } }) {
			final UIFrame button = button(screen, root);
			screen.call("BlzFrameSetAbsPoint", button, FramePoint.CENTER, at[0], at[1]);
			frames.add(button);
		}
		for (final UIFrame owner : new UIFrame[] { root, screen.origin(WORLD_FRAME, 0), screen.origin(COMMAND_BUTTON, 0),
				screen.origin(MINIMAP, 0) }) {
			for (final FramePoint corner : new FramePoint[] { FramePoint.TOPLEFT, FramePoint.BOTTOMRIGHT }) {
				final UIFrame button = button(screen, root);
				screen.call("BlzFrameSetPoint", button, corner, owner, corner, 0.02, 0.02);
				frames.add(button);
			}
		}
		final UIFrame over = button(screen, frames.get(0));
		screen.call("BlzFrameSetAllPoints", over, frames.get(0));
		frames.add(over);
		for (final String own : new String[] { "OwnSlider", "OwnList", "OwnButton" }) {
			final UIFrame frame = screen.frame("BlzCreateFrame", own, root, 0, 0);
			screen.call("BlzFrameSetAbsPoint", frame, FramePoint.CENTER, 0.3, 0.4);
			frames.add(frame);
		}
		screen.flush();
		return frames;
	}

	private static List<String> places(final ScriptedScreen screen, final List<UIFrame> frames) {
		screen.fingers.windows.hud.look();
		final List<String> places = new ArrayList<>();
		for (final UIFrame frame : frames) {
			final int[] at = screen.fingers.windows.pixels(frame);
			final Rectangle size = place(frame);
			places.add(places.size() + ": " + at[0] + "," + at[1] + " " + Math.round(size.width) + "x" + Math.round(size.height));
		}
		return places;
	}

	@Test
	void theInterfaceOfAScriptStandsAfterATurnAsIfItWereMadeThen() throws IOException {
		for (final boolean placedByTheGame : new boolean[] { true, false }) {
			for (final boolean arena : new boolean[] { false, true }) {
				for (final int percent : new int[] { 100, 150 }) {
					for (final int[] to : SCREENS) {
						final List<String> fresh;
						try (ScriptedScreen screen = screen(to, percent, arena)) {
							fresh = places(screen, interfaceOf(screen));
						}
						for (final int[] from : SCREENS) {
							try (ScriptedScreen screen = screen(from, percent, arena)) {
								final List<UIFrame> frames = interfaceOf(screen);
								screen.call("BlzEnableUIAutoPosition", placedByTheGame);
								screen.fingers.windows.hud.resize(to[0], to[1]);
								assertEquals(fresh, places(screen, frames), from[0] + "x" + from[1] + " to " + to[0] + "x" + to[1]
										+ " at " + percent + (arena ? ", Hero Arena" : ""));
							}
						}
					}
				}
			}
		}
	}

	/** A script may make the first of a row last, and hang it on the edge of the screen. */
	@Test
	void aRowPlacedFromItsLastFrameIsInItsPlaces() throws IOException {
		for (final int[] size : SCREENS) {
			try (ScriptedScreen screen = screen(size, 100, false)) {
				final UIFrame root = screen.origin(GAME_UI, 0);
				final List<UIFrame> row = new ArrayList<>();
				for (int i = 0; i < 6; i++) {
					row.add(button(screen, root));
				}
				for (int i = 0; i < 5; i++) {
					screen.call("BlzFrameSetPoint", row.get(i), FramePoint.TOPRIGHT, row.get(i + 1), FramePoint.TOPLEFT, 0.0, 0.0);
				}
				screen.call("BlzFrameSetPoint", row.get(5), FramePoint.TOPRIGHT, root, FramePoint.TOPRIGHT, 0.0, 0.0);
				screen.flush();
				assertRow(row, root, "made");
				for (final int[] to : SCREENS) {
					screen.fingers.windows.hud.resize(to[0], to[1]);
					assertRow(row, root, size[0] + "x" + size[1] + " to " + to[0] + "x" + to[1]);
				}
			}
		}
	}

	private static void assertRow(final List<UIFrame> row, final UIFrame root, final String when) {
		float right = root.getFramePointX(FramePoint.RIGHT);
		for (int i = 5; i >= 0; i--) {
			final Rectangle at = place(row.get(i));
			assertEquals(right, at.x + at.width, 0.01f, when + ": " + i);
			assertEquals(root.getFramePointY(FramePoint.TOP), at.y + at.height, 0.01f, when + ": " + i);
			right = at.x;
		}
	}

	/** The bytes tell what the time does and are the same on every machine: each frame taken away asked all others. */
	private static long destroyed(final ScriptedScreen screen, final int count) {
		final UIFrame root = screen.origin(GAME_UI, 0);
		final List<UIFrame> row = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			row.add(button(screen, root));
			screen.call("BlzFrameSetPoint", row.get(i), FramePoint.LEFT, i == 0 ? root : row.get(i - 1), FramePoint.RIGHT, 0.0, 0.0);
		}
		screen.flush();
		final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(thread);
		for (final UIFrame frame : row) {
			screen.call("BlzDestroyFrame", frame);
		}
		return (threads.getThreadAllocatedBytes(thread) - before) / count;
	}

	@Test
	void aFrameIsTakenAwayAtTheSameCostAmongAThousand() throws IOException {
		try (ScriptedScreen screen = screen(SCREENS[0], 100, false)) {
			destroyed(screen, 100);
			final long few = destroyed(screen, 100);
			final long many = destroyed(screen, 1000);
			assertTrue(many < (2 * few), many + " bytes for each of a thousand, " + few + " for each of a hundred");
		}
	}

	@Test
	void aGameSavedOnOneScreenIsLoadedOnAnotherWithTheInterfaceOfItsScriptInPlace() throws IOException {
		for (final int percent : new int[] { 100, 150 }) {
			for (final int[] to : SCREENS) {
				final List<String> fresh;
				try (ScriptedScreen screen = screen(to, percent, false)) {
					fresh = places(screen, interfaceOf(screen));
				}
				for (final int[] from : SCREENS) {
					final byte[] saved;
					final List<Integer> numbers = new ArrayList<>();
					try (ScriptedScreen screen = screen(from, 100, false)) {
						for (final UIFrame frame : interfaceOf(screen)) {
							numbers.add(screen.state().getFrameSaver().idOf(frame));
						}
						saved = screen.state().getFrameSaver().capture();
					}
					try (ScriptedScreen screen = screen(to, percent, false)) {
						screen.state().getFrameSaver().restore(saved);
						screen.flush();
						final List<UIFrame> frames = new ArrayList<>();
						for (final int number : numbers) {
							frames.add(screen.state().getFrameSaver().frameOf(number));
						}
						assertEquals(fresh, places(screen, frames),
								from[0] + "x" + from[1] + " to " + to[0] + "x" + to[1] + " at " + percent);
					}
				}
			}
		}
	}

	private static void tap(final ScriptedScreen screen, final UIFrame frame) {
		final Rectangle bounds = place(frame);
		screen.fingers.windows.hud.look();
		final Vector2 at = screen.fingers.windows.hud.stage.viewport.project(new Vector2(
				AbstractRenderableFrame.toHudX(frame, bounds.x + (bounds.width / 2)),
				AbstractRenderableFrame.toHudY(frame, bounds.y + (bounds.height / 2))));
		final float[] finger = { at.x, com.badlogic.gdx.Gdx.graphics.getHeight() - at.y };
		screen.fingers.down(0, finger);
		screen.fingers.pass(48);
		screen.fingers.up(0, finger);
		screen.fingers.pass(500);
	}

	@Test
	void aPopupAtTheLowerEdgeOpensUpwards() throws IOException {
		for (final int[] size : SCREENS) {
			for (final boolean arena : new boolean[] { false, true }) {
				final String where = size[0] + "x" + size[1] + (arena ? " arena" : "");
				try (ScriptedScreen screen = screen(size, 150, arena)) {
					final PopupMenuFrame popup = (PopupMenuFrame) screen.frame("BlzCreateFrame", "OwnPopup",
							screen.origin(GAME_UI, 0), 0, 0);
					final MenuFrame list = (MenuFrame) popup.getPopupMenuFrame();
					screen.listen(popup, "popup");
					for (final float height : new float[] { 0.4f, 0.0f, 0.4f }) {
						screen.fingers.windows.hud.look();
						final Viewport viewport = screen.fingers.windows.hud.stage.viewport;
						final float bottom = viewport.getCamera().position.y - (viewport.getWorldHeight() / 2);
						final float lowest = GameUI.unconvertY(viewport, bottom);
						screen.call("BlzFrameSetAbsPoint", popup, FramePoint.BOTTOM, 0.4, (double) (height == 0 ? lowest : height));
						screen.flush();
						tap(screen, popup);
						assertTrue(list.isVisible(), where + " at " + height);
						final Rectangle at = list.getHudBounds(new Rectangle());
						assertTrue(at.y >= (bottom - 0.5f), where + ": " + at + " over " + bottom);
						assertEquals(height == 0, at.y > popup.getHudBounds(new Rectangle()).y, where + " at " + height);
						screen.heard();
						tap(screen, list.getItemText(2));
						assertTrue(screen.heard().contains("popup item 2.0"), where + " at " + height);
						list.setVisible(false);
					}
				}
			}
		}
	}

	/** What a player had written, chosen and scrolled to stays; a list that was open is closed. */
	@Test
	void whatThePlayerDidWithAnInterfaceStaysOverASaveOnAnotherScreen() throws IOException {
		for (final int[] to : SCREENS) {
			for (final int[] from : SCREENS) {
				final String where = from[0] + "x" + from[1] + " to " + to[0] + "x" + to[1];
				final byte[] saved;
				final int[] numbers = new int[3];
				final int scrolled;
				try (ScriptedScreen screen = screen(from, 100, false)) {
					final UIFrame root = screen.origin(GAME_UI, 0);
					final EditBoxFrame box = (EditBoxFrame) screen.frame("BlzCreateFrame", "OwnBox", root, 0, 0);
					final PopupMenuFrame popup = (PopupMenuFrame) screen.frame("BlzCreateFrame", "OwnPopup", root, 0, 0);
					final TextAreaFrame list = (TextAreaFrame) screen.frame("BlzCreateFrame", "OwnList", root, 0, 0);
					screen.call("BlzFrameSetAbsPoint", box, FramePoint.CENTER, 0.3, 0.4);
					screen.call("BlzFrameSetAbsPoint", popup, FramePoint.CENTER, 0.3, 0.35);
					screen.call("BlzFrameSetAbsPoint", list, FramePoint.CENTER, 0.55, 0.35);
					for (int i = 0; i < 40; i++) {
						screen.call("BlzFrameAddText", list, "Line " + i);
					}
					screen.flush();
					tap(screen, box);
					for (final char letter : "half a wo".toCharArray()) {
						screen.fingers.ui.input.keyTyped(letter);
					}
					tap(screen, popup);
					tap(screen, ((MenuFrame) popup.getPopupMenuFrame()).getItemText(1));
					tap(screen, popup);
					list.scrollLines(screen.fingers.ui.rootFrame, screen.fingers.windows.hud.stage.viewport, 10);
					scrolled = list.getScrollBarFrame().getValue();
					assertTrue((scrolled > 0) && (scrolled < 100), where + ": " + scrolled);
					final UIFrame[] made = { box, popup, list };
					for (int i = 0; i < 3; i++) {
						numbers[i] = screen.state().getFrameSaver().idOf(made[i]);
					}
					saved = screen.state().getFrameSaver().capture();
				}
				try (ScriptedScreen screen = screen(to, 150, false)) {
					screen.state().getFrameSaver().restore(saved);
					screen.flush();
					final EditBoxFrame box = (EditBoxFrame) screen.state().getFrameSaver().frameOf(numbers[0]);
					final PopupMenuFrame popup = (PopupMenuFrame) screen.state().getFrameSaver().frameOf(numbers[1]);
					final TextAreaFrame list = (TextAreaFrame) screen.state().getFrameSaver().frameOf(numbers[2]);
					assertEquals("half a wo", box.getText(), where);
					assertEquals(1, popup.getSelectedIndex(), where);
					assertTrue(!popup.getPopupMenuFrame().isVisible(), where);
					assertEquals(scrolled, list.getScrollBarFrame().getValue(), where);
					tap(screen, box);
					screen.fingers.ui.input.keyTyped('r');
					assertEquals(10, box.getText().length(), where);
				}
			}
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;

/** What a map hangs on another frame of its own goes with it, whatever kind of frame that is. */
class ScriptFramePlacesTest {
	private static final String[] KINDS = { "FRAME", "BACKDROP", "BUTTON", "GLUETEXTBUTTON", "TEXT", "SLIDER", "EDITBOX",
			"TEXTAREA", "SIMPLEBUTTON", "CHECKBOX", "POPUPMENU", "SPRITE", "STATUSBAR" };

	@TempDir
	Path saves;

	private static UIFrame made(final ScriptedScreen screen, final String type, final UIFrame owner, final double size) {
		final UIFrame frame = screen.frame("BlzCreateFrameByType", type, type, owner, "", 0);
		screen.call("BlzFrameSetSize", frame, size, size);
		return frame;
	}

	private static double asked(final ScriptedScreen screen, final String name, final UIFrame frame) {
		return screen.call(name, frame).visit(RealJassValueVisitor.getInstance());
	}

	/** The middle of the frame on the 0.8 by 0.6 screen of the scripts. */
	private static void assertMiddle(final ScriptedScreen screen, final double x, final double y, final UIFrame frame,
			final String what) {
		final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
		final GameUI root = (GameUI) screen.origin(0, 0);
		final float units = screen.fingers.windows.hud.stage.viewport.getMinWorldHeight() / 0.6f;
		assertEquals(x, (at.x + (at.width / 2)) / units, 0.001, what + " across, left end " + root.getFieldPointX(FramePoint.LEFT));
		assertEquals(y, (at.y + (at.height / 2)) / units, 0.001, what + " up");
	}

	@Test
	void whatIsPutInAFrameGoesWithIt() throws IOException {
		for (final int[] size : new int[][] { { 2400, 1080 }, { 640, 480 }, { 1050, 2208 } }) {
			for (final String kind : KINDS) {
				for (final boolean loaded : new boolean[] { false, true }) {
					final String what = kind + " at " + size[0] + "x" + size[1] + (loaded ? " loaded" : "");
					try (ScriptedScreen screen = ScriptedScreen.of(size[0], size[1], 100, false, "", this.saves)) {
						final UIFrame window = made(screen, "FRAME", screen.origin(0, 0), 0.2);
						screen.call("BlzFrameSetAbsPoint", window, FramePoint.CENTER, 0.4, 0.4);
						UIFrame owner = made(screen, kind, screen.origin(0, 0), 0.04);
						screen.call("BlzFrameSetPoint", owner, FramePoint.CENTER, window, FramePoint.CENTER, 0.0, 0.0);
						UIFrame inside = made(screen, "BUTTON", owner, 0.02);
						screen.call("BlzFrameSetPoint", inside, FramePoint.CENTER, owner, FramePoint.CENTER, 0.01, 0.0);
						UIFrame picture = made(screen, "BACKDROP", inside, 0.01);
						screen.call("BlzFrameSetAllPoints", picture, inside);
						screen.flush();
						UIFrame moved = window;
						if (loaded) {
							final ScriptUiState.FrameSaver saver = screen.state().getFrameSaver();
							final int[] numbers = { saver.idOf(window), saver.idOf(owner), saver.idOf(inside), saver.idOf(picture) };
							saver.restore(saver.capture());
							screen.flush();
							moved = saver.frameOf(numbers[0]);
							owner = saver.frameOf(numbers[1]);
							inside = saver.frameOf(numbers[2]);
							picture = saver.frameOf(numbers[3]);
						}
						assertMiddle(screen, 0.41, 0.4, picture, what);

						screen.call("BlzFrameSetAbsPoint", moved, FramePoint.CENTER, 0.5, 0.3);
						screen.flush();
						assertMiddle(screen, 0.51, 0.3, picture, what + " window moved");
						screen.call("BlzFrameSetVisible", owner, false);
						screen.call("BlzFrameSetAbsPoint", owner, FramePoint.CENTER, 0.2, 0.2);
						screen.flush();
						screen.call("BlzFrameSetVisible", owner, true);
						screen.flush();
						assertMiddle(screen, 0.21, 0.2, picture, what + " moved while hidden");
						assertEquals(0.02, asked(screen, "BlzFrameGetWidth", picture), 0.0001, what);
						assertEquals(0.02, asked(screen, "BlzFrameGetHeight", picture), 0.0001, what);
						screen.call("BlzFrameSetSize", inside, 0.05, 0.03);
						screen.flush();
						assertEquals(0.05, asked(screen, "BlzFrameGetWidth", picture), 0.0001, what);
						assertEquals(0.03, asked(screen, "BlzFrameGetHeight", picture), 0.0001, what);
					}
				}
			}
		}
	}

	@Test
	void levelScaleAndParentDecideWhatIsPressed() throws IOException {
		try (ScriptedScreen screen = ScriptedScreen.of(2400, 1080, 100, false, "", this.saves)) {
			final UIFrame root = screen.origin(0, 0);
			final UIFrame window = made(screen, "FRAME", root, 0.2);
			screen.call("BlzFrameSetAbsPoint", window, FramePoint.CENTER, 0.4, 0.4);
			final UIFrame first = made(screen, "BUTTON", window, 0.04);
			final UIFrame second = made(screen, "BUTTON", window, 0.04);
			for (final UIFrame button : new UIFrame[] { first, second }) {
				screen.call("BlzFrameSetPoint", button, FramePoint.CENTER, window, FramePoint.CENTER, 0.05, 0.0);
			}
			screen.flush();
			final float units = screen.fingers.windows.hud.stage.viewport.getMinWorldHeight() / 0.6f;
			final GameUI ui = (GameUI) root;
			assertSame(second, ui.getFrameChildUnderMouse(0.45f * units, 0.4f * units), "the later made");
			screen.call("BlzFrameSetLevel", first, 3);
			assertSame(first, ui.getFrameChildUnderMouse(0.45f * units, 0.4f * units), "the higher level");
			screen.call("BlzFrameSetScale", window, 2.0);
			assertSame(first, ui.getFrameChildUnderMouse(0.5f * units, 0.4f * units), "where the scale of its window draws it");
			screen.call("BlzFrameSetParent", second, root);
			screen.call("BlzFrameSetVisible", window, false);
			screen.flush();
			assertSame(second, ui.getFrameChildUnderMouse(0.45f * units, 0.4f * units), "taken out of the hidden window");
			assertTrue(second.isVisibleOnScreen());
			screen.call("BlzDestroyFrame", window);
			screen.flush();
			assertSame(second, ui.getFrameChildUnderMouse(0.45f * units, 0.4f * units), "the window it hangs on is gone");
		}
	}
}

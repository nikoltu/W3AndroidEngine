package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** A finger or a mouse on the frames of a map, through the input of a game. */
class TapOnFramesOfScriptsTest {
	private static final String FRAMES = "Frame \"EDITBOX\" \"OwnBox\" { Width 0.1, Height 0.03,"
			+ " EditTextFrame \"OwnBoxText\", Frame \"TEXT\" \"OwnBoxText\" { FrameFont \"MasterFont\", 0.011, \"\", } }\n"
			+ "Frame \"FRAME\" \"OwnArea\" { Width 0.1, Height 0.03, }\n";

	@TempDir
	Path saves;

	/** What the on-screen keyboard was told. */
	private final List<Object> keyboard = new ArrayList<>();
	/** Where the frames of the script were told the pointer is. */
	private final List<String> pointer = new ArrayList<>();

	private GameFingers fingers() throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, false, 0, FRAMES + WindowFrames.all(0.4f));
		final GameFingers fingers = new GameFingers(new GameWindows(hud, 2, this.saves), TouchLayout.SMART);
		final Input input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("setOnscreenKeyboardVisible")) {
						this.keyboard.add(arguments[0]);
						return null;
					}
					return method.invoke(input, arguments);
				});
		return fingers;
	}

	private UIFrame place(final GameFingers fingers, final String name) {
		final UIFrame frame = fingers.ui.rootFrame.createFrame(name, fingers.ui.rootFrame, 0, 0);
		frame.addSetPoint(new SetPoint(FramePoint.CENTER, fingers.ui.rootFrame, FramePoint.CENTER, 0, 0));
		fingers.ui.rootFrame.add(frame);
		fingers.ui.rootFrame.positionBounds(fingers.ui.rootFrame, fingers.ui.uiViewport);
		return frame;
	}

	private static float[] at(final GameFingers fingers, final UIFrame frame) {
		final int[] pixels = fingers.windows.pixels(frame);
		return new float[] { pixels[0], pixels[1] };
	}

	private List<Object> tap(final GameFingers fingers, final float[] at) {
		this.keyboard.clear();
		fingers.down(0, at);
		fingers.pass(64);
		fingers.up(0, at);
		fingers.pass(400);
		return this.keyboard;
	}

	@Test
	void aTapBringsTheKeyboardBackAfterEnterClosedIt() throws IOException {
		try (GameFingers fingers = fingers()) {
			final EditBoxFrame box = (EditBoxFrame) place(fingers, "OwnBox");
			assertEquals(List.of(true), tap(fingers, at(fingers, box)));
			assertSame(box, fingers.ui.scriptFocus);
			fingers.ui.input.keyTyped('a');
			this.keyboard.clear();
			fingers.ui.input.keyTyped('\n');
			assertEquals(List.of(false), this.keyboard);
			assertEquals(List.of(true), tap(fingers, at(fingers, box)));
			fingers.ui.input.keyTyped('b');
			assertEquals("ab", box.getText());

			box.setVisible(false);
			this.keyboard.clear();
			assertNull(fingers.ui.input.typingInto());
			assertEquals(List.of(false), this.keyboard, "a hidden box lets go of the keyboard");
		}
	}

	@Test
	void theFramesOfTheScriptAreToldWhereThePointerIs() throws IOException {
		try (GameFingers fingers = fingers()) {
			final UIFrame area = place(fingers, "OwnArea");
			TestObjects.set(fingers.ui, "frameEvents", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { FrameEventSink.class }, (proxy, method, arguments) -> {
						if (method.getName().startsWith("pointer")) {
							this.pointer.add(method.getName() + (arguments == null ? "" : " " + arguments[0] + " "
									+ Math.round((float) arguments[1]) + " " + Math.round((float) arguments[2])));
						}
						return null;
					}));
			fingers.ui.input.mouseMoved((int) at(fingers, area)[0], (int) at(fingers, area)[1], at(fingers, area)[1]);
			final Rectangle place = ((AbstractRenderableFrame) area)
					.getRenderBounds();
			assertEquals(List.of("pointerAt null " + Math.round(place.x + (place.width / 2)) + " "
					+ Math.round(place.y + (place.height / 2))), this.pointer);
			this.pointer.clear();
			fingers.ui.input.endTouchHover();
			assertEquals(List.of("pointerGone"), this.pointer);
		}
	}
}

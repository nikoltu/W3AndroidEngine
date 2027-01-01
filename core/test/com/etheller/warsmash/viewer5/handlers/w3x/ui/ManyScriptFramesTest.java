package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.IntConsumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.sun.management.ThreadMXBean;

/** What a map with a thousand frames costs while they stand and while some of them change. */
class ManyScriptFramesTest {
	private static final int WINDOWS = 50;
	private static final int ROWS = 5;

	@TempDir
	Path saves;

	private final List<UIFrame> windows = new ArrayList<>();
	private final List<UIFrame> buttons = new ArrayList<>();
	private final List<UIFrame> texts = new ArrayList<>();
	private final List<UIFrame> icons = new ArrayList<>();

	private UIFrame made(final ScriptedScreen screen, final String type, final UIFrame owner) {
		final UIFrame frame = screen.frame("BlzCreateFrameByType", type, type, owner, "", 0);
		screen.call("BlzFrameSetSize", frame, 0.02, 0.02);
		return frame;
	}

	/** Fifty windows of five rows, each a button with a picture, a text and a plain frame, all hung on each other. */
	private void thousand(final ScriptedScreen screen) {
		final UIFrame root = screen.origin(0, 0);
		for (int i = 0; i < WINDOWS; i++) {
			final UIFrame window = made(screen, "FRAME", root);
			screen.call("BlzFrameSetAbsPoint", window, FramePoint.TOPLEFT, 0.07 * (i % 10), 0.55 - (0.1 * (i / 10)));
			this.windows.add(window);
			for (int row = 0; row < ROWS; row++) {
				final UIFrame button = made(screen, "BUTTON", window);
				screen.call("BlzFrameSetPoint", button, FramePoint.TOPLEFT, row == 0 ? window : this.buttons.get(this.buttons.size() - 1),
						row == 0 ? FramePoint.TOPLEFT : FramePoint.BOTTOMLEFT, 0.0, 0.0);
				this.buttons.add(button);
				final UIFrame icon = made(screen, "BACKDROP", button);
				screen.call("BlzFrameSetAllPoints", icon, button);
				this.icons.add(icon);
				final UIFrame text = made(screen, "TEXT", button);
				screen.call("BlzFrameSetPoint", text, FramePoint.LEFT, button, FramePoint.RIGHT, 0.0, 0.0);
				screen.call("BlzFrameSetText", text, "0");
				this.texts.add(text);
				screen.call("BlzFrameSetPoint", made(screen, "FRAME", button), FramePoint.CENTER, button, FramePoint.CENTER, 0.0, 0.0);
			}
		}
		screen.flush();
	}

	private static long bytes(final ScriptedScreen screen, final IntConsumer frame) {
		final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		for (int i = 0; i < 300; i++) {
			frame.accept(i);
			screen.flush();
		}
		final long thread = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(thread);
		for (int i = 0; i < 100; i++) {
			frame.accept(i);
			screen.flush();
		}
		return (threads.getThreadAllocatedBytes(thread) - before) / 100;
	}

	/** The bytes tell what the time does and are the same on every machine. */
	@Test
	void whatStandsIsFreeAndAChangeCostsWhatItChanges() throws IOException {
		try (ScriptedScreen screen = ScriptedScreen.of(2400, 1080, 100, false, "", this.saves)) {
			thousand(screen);
			assertEquals(1050, this.windows.size() + this.buttons.size() + this.texts.size() + this.icons.size() + (WINDOWS * ROWS));
			final MeleeUI ui = screen.fingers.ui;
			assertEquals(0, bytes(screen, i -> ui.input.leaveHiddenFrame()), "nothing changes");
			final long pointer = bytes(screen, i -> ui.rootFrame.getFrameChildUnderMouse(i, 500));
			assertTrue(pointer < 40_000, pointer + " bytes for a pointer that moves over them");
			final long window = bytes(screen, i -> screen.call("BlzFrameSetAbsPoint", this.windows.get(0), FramePoint.TOPLEFT,
					0.001 * (i % 5), 0.5));
			assertTrue(window < 1_500, window + " bytes for a window of twenty frames that moves");
			final long all = bytes(screen, i -> {
				for (final UIFrame each : this.windows) {
					screen.call("BlzFrameClearAllPoints", each);
					screen.call("BlzFrameSetAbsPoint", each, FramePoint.TOPLEFT, 0.001 * (i % 5), 0.5);
				}
			});
			assertTrue(all < 100_000, all + " bytes for fifty windows of twenty frames that move");
			final long fifty = bytes(screen, i -> {
				for (int k = 0; k < 50; k++) {
					screen.call("BlzFrameSetText", this.texts.get(k), "" + i);
					screen.call("BlzFrameSetPoint", this.texts.get(k), FramePoint.LEFT, this.buttons.get(k), FramePoint.RIGHT,
							0.001 * (i % 5), 0.0);
					screen.call("BlzFrameSetVisible", this.icons.get(k), (i & 1) == 0);
				}
			});
			assertTrue(fifty < 300_000, fifty + " bytes for fifty rows that change in a picture");
		}
	}
	private static List<String> places(final List<UIFrame> frames) {
		final List<String> places = new ArrayList<>();
		for (final UIFrame frame : frames) {
			final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
			places.add(places.size() + ": " + Math.round(at.x) + "," + Math.round(at.y) + " " + Math.round(at.width) + "x"
					+ Math.round(at.height));
		}
		return places;
	}

	/** What is laid out again is known from the last time, unless anything but a place has changed since. */
	@Test
	void everyFrameIsInItsPlaceWhateverChangesBetweenTwoMoves() throws IOException {
		final Random random = new Random(7);
		for (int game = 0; game < 60; game++) {
			try (ScriptedScreen screen = ScriptedScreen.of(2400, 1080, 100, false, "", this.saves)) {
				final List<UIFrame> frames = new ArrayList<>();
				for (int i = 0; i < 5; i++) {
					// each hangs on an earlier one, so there is no circle
					final UIFrame frame = made(screen, i % 3 == 0 ? "FRAME" : "BUTTON", i < 3 ? screen.origin(0, 0) : frames.get(random.nextInt(i)));
					hang(screen, random, frames, frame, i);
					frames.add(frame);
				}
				screen.flush();
				for (int act = 0; act < 120; act++) {
					for (int i = random.nextInt(3); i < 3; i++) {
						final int k = random.nextInt(frames.size());
						final int kind = random.nextInt(20);
						if (kind < 9) {
							hang(screen, random, frames, frames.get(k), k);
						}
						else if (kind == 9) {
							screen.call("BlzFrameSetParent", frames.get(k), k == 0 ? screen.origin(0, 0) : frames.get(random.nextInt(k)));
						}
						else if (kind == 10) {
							screen.call("BlzFrameSetSize", frames.get(k), 0.01 + (0.01 * random.nextInt(5)), 0.02);
						}
						else {
							screen.call("BlzFrameSetAbsPoint", frames.get(0), FramePoint.CENTER, 0.1 * random.nextInt(8), 0.3);
						}
					}
					screen.flush();
					if (random.nextInt(4) != 0) {
						continue;
					}
					final List<String> places = places(frames);
					final List<UIFrame> shuffled = new ArrayList<>(frames);
					Collections.shuffle(shuffled, random);
					for (final UIFrame frame : shuffled) {
						TestObjects.call(TestObjects.get(screen.fingers.ui, "frameEvents"), "markDirty", new Class<?>[] { UIFrame.class },
								frame);
					}
					screen.flush();
					assertEquals(places(frames), places, "game " + game + " act " + act);
				}
			}
		}
	}

	private static void hang(final ScriptedScreen screen, final Random random, final List<UIFrame> frames, final UIFrame frame,
			final int index) {
		if (random.nextBoolean()) {
			screen.call("BlzFrameClearAllPoints", frame);
		}
		final FramePoint point = FramePoint.values()[random.nextInt(FramePoint.values().length)];
		if ((index == 0) || (random.nextInt(4) == 0)) {
			screen.call("BlzFrameSetAbsPoint", frame, point, 0.1 * random.nextInt(8), 0.1 * random.nextInt(6));
		}
		else {
			screen.call("BlzFrameSetPoint", frame, point, frames.get(random.nextInt(index)), FramePoint.CENTER, 0.01 * random.nextInt(5), 0.0);
		}
	}
}

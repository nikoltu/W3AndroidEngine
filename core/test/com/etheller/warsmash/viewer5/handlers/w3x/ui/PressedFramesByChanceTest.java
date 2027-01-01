package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/**
 * Buttons of a script, one over another, pressed by mouse and finger while the script moves, hides, disables and
 * destroys them: the uppermost one seen that is enabled is the one pressed, and each hears every thing once and in turn.
 */
class PressedFramesByChanceTest {
	private static final int[][] SCREENS = { { 2400, 1080 }, { 1280, 960 }, { 1920, 1080 }, { 1080, 1920 } };
	private static final int BUTTONS = 6;
	private static final float[] AWAY = { 5, 5 };

	@TempDir
	Path saves;

	private static final class Button {
		private UIFrame frame;
		private String name;
		private double x;
		private double y;
		private boolean shown = true;
		private boolean enabled = true;

		private boolean covers(final double atX, final double atY) {
			return this.shown && (Math.abs(this.x - atX) < 0.029) && (Math.abs(this.y - atY) < 0.029);
		}

		private boolean isNear(final double atX, final double atY) {
			return this.shown && (Math.abs(this.x - atX) < 0.06) && (Math.abs(this.y - atY) < 0.06);
		}
	}

	private static Button button(final ScriptedScreen screen, final Random random, final String name) {
		final Button button = new Button();
		button.name = name;
		button.frame = screen.frame("BlzCreateFrameByType", random.nextBoolean() ? "BUTTON" : "GLUETEXTBUTTON", name,
				screen.origin(0, 0), "", 0);
		screen.call("BlzFrameSetSize", button.frame, 0.06, 0.06);
		place(screen, random, button);
		screen.listen(button.frame, name);
		return button;
	}

	private static void place(final ScriptedScreen screen, final Random random, final Button button) {
		button.x = 0.3 + (random.nextInt(8) * 0.025);
		button.y = 0.3 + (random.nextInt(6) * 0.025);
		screen.call("BlzFrameClearAllPoints", button.frame);
		screen.call("BlzFrameSetAbsPoint", button.frame, FramePoint.CENTER, button.x, button.y);
	}

	private static void script(final ScriptedScreen screen, final Random random, final List<Button> buttons,
			final List<String> log) {
		final Button button = buttons.get(random.nextInt(buttons.size()));
		switch (random.nextInt(5)) {
		case 0:
			place(screen, random, button);
			log.add("move " + button.name);
			break;
		case 1:
			button.shown = !button.shown;
			screen.call("BlzFrameSetVisible", button.frame, button.shown);
			log.add("show " + button.name + " " + button.shown);
			break;
		case 2:
			button.enabled = !button.enabled;
			screen.call("BlzFrameSetEnable", button.frame, button.enabled);
			log.add("enable " + button.name + " " + button.enabled);
			break;
		case 3:
			screen.call("BlzDestroyFrame", button.frame);
			buttons.remove(button);
			buttons.add(button(screen, random, button.name + "'"));
			log.add("destroy " + button.name);
			break;
		default:
			log.add("nothing");
			break;
		}
		screen.flush();
	}

	/** In, pressed, let go and out come in turn, a click only from a press. */
	private static void check(final List<String> heard, final List<String> log) {
		final java.util.Map<String, String> state = new java.util.HashMap<>();
		for (final String event : heard) {
			final String name = event.substring(0, event.indexOf(' '));
			final String what = event.substring(event.indexOf(' ') + 1);
			final String was = state.getOrDefault(name, "");
			final String say = event + " after \"" + was + "\"\n" + String.join("\n", log);
			switch (what) {
			case "enter":
				assertTrue(!was.contains("in"), say);
				state.put(name, was + "in ");
				break;
			case "leave":
				assertTrue(was.contains("in"), say);
				state.put(name, was.replace("in ", ""));
				break;
			case "down":
				assertTrue(!was.contains("held"), say);
				state.put(name, was + "held ");
				break;
			case "up":
				assertTrue(was.contains("held"), say);
				state.put(name, was.replace("held ", ""));
				break;
			default:
				break;
			}
		}
		for (final java.util.Map.Entry<String, String> left : state.entrySet()) {
			if (log.contains("destroy " + left.getKey())) {
				// it hears nothing any more
				continue;
			}
			assertEquals("", left.getValue(), left.getKey() + "\n" + String.join("\n", log));
		}
	}

	@Test
	void theUppermostButtonSeenIsTheOnePressedAndHearsEveryThingOnce() throws IOException {
		int clicked = 0;
		for (int seed = 0; seed < 60; seed++) {
			final Random random = new Random(seed);
			final int[] size = SCREENS[seed % SCREENS.length];
			final List<String> log = new ArrayList<>();
			log.add("seed " + seed);
			try (ScriptedScreen screen = ScriptedScreen.of(size[0], size[1], 100, (seed % 8) >= 4, "", this.saves)) {
				final List<Button> buttons = new ArrayList<>();
				for (int i = 0; i < BUTTONS; i++) {
					buttons.add(button(screen, random, "b" + i));
				}
				screen.flush();
				final List<String> all = new ArrayList<>();
				for (int turn = 0; turn < 25; turn++) {
					script(screen, random, buttons, log);
					final boolean finger = random.nextBoolean();
					final Button aimed = buttons.get(random.nextInt(buttons.size()));
					final float[] at = screen.at(aimed.frame);
					Button seen = null;
					for (final Button button : buttons) {
						seen = button.enabled && button.covers(aimed.x, aimed.y) ? button : seen;
					}
					final boolean disturbed = random.nextInt(4) == 0;
					log.add((finger ? "finger" : "mouse") + " on " + aimed.name + " sees " + (seen == null ? null : seen.name)
							+ (disturbed ? " disturbed" : ""));
					screen.heard();
					press(screen, finger, at, disturbed ? () -> script(screen, random, buttons, log) : () -> {
					});
					final List<String> heard = screen.heard();
					log.add("  " + heard);
					all.addAll(heard);
					check(heard, log);
					if (!disturbed) {
						final List<String> clicks = new ArrayList<>(heard);
						clicks.removeIf(event -> !event.endsWith(" click"));
						final boolean clean = (seen != null) || buttons.stream().noneMatch(any -> any.isNear(aimed.x, aimed.y));
						if (clean) {
							assertEquals(seen == null ? List.of() : List.of(seen.name + " click"), clicks,
									String.join("\n", log));
							clicked += clicks.size();
						}
					}
				}
			}
		}
		assertTrue(clicked > 300, clicked + " clicks");
	}

	private static void press(final ScriptedScreen screen, final boolean finger, final float[] at, final Runnable between) {
		if (finger) {
			screen.fingers.down(0, at);
			between.run();
			screen.fingers.pass(48);
			screen.fingers.up(0, at);
			screen.fingers.pass(600);
			return;
		}
		screen.fingers.mouse(at, 0);
		screen.fingers.mouse(at, 1);
		between.run();
		screen.fingers.mouse(at, 0);
		screen.fingers.mouse(AWAY, 0);
		screen.fingers.ui.input.leaveHiddenFrame();
		screen.fingers.pass(600);
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** Ten interfaces as maps make them stand where their script puts them and answer fingers and the mouse everywhere. */
class CustomInterfacesTest {
	private static final int[][] SCREENS = { { 640, 480 }, { 2048, 1536 }, { 1280, 800 }, { 2160, 1440 }, { 1280, 720 }, { 1920, 1080 },
			{ 2160, 1080 }, { 2340, 1080 }, { 2400, 1080 }, { 2520, 1080 }, { 2640, 1080 }, { 3440, 1440 }, { 5120, 1440 },
			{ 3840, 2160 }, { 3840, 1644 }, { 2208, 1840 }, { 2316, 904 }, { 1840, 2208 }, { 1080, 1080 }, { 1050, 1080 },
			{ 1050, 2208 }, { 1080, 1050 }, { 2400, 1017 }, { 2274, 1080 }, { 1600, 720 }, { 1480, 720 }, { 1600, 1200 },
			{ 2560, 1600 }, { 2000, 1200 }, { 2176, 1812 } };
	private static final int[] SIZES = { 80, 90, 100, 110, 120, 130, 140, 150 };
	private static final String FRAMES = String.join("\n", "",
			"Frame \"GLUETEXTBUTTON\" \"OwnButton\" { Width 0.08, Height 0.03, ButtonText \"OwnButtonText\",",
			"  Frame \"TEXT\" \"OwnButtonText\" { FrameFont \"MasterFont\", 0.011, \"\", Text \"Go\", } }",
			"Frame \"SLIDER\" \"OwnSlider\" { Width 0.15, Height 0.02, SliderLayoutHorizontal, SliderMinValue 0,",
			"  SliderMaxValue 100, SliderThumbButtonFrame \"OwnThumb\",",
			"  Frame \"BUTTON\" \"OwnThumb\" { Width 0.02, Height 0.02, } }",
			"Frame \"SIMPLEBUTTON\" \"OwnSimple\" { Width 0.04, Height 0.04, }",
			"Frame \"CHECKBOX\" \"OwnCheck\" { Width 0.024, Height 0.024, }",
			"Frame \"SIMPLESTATUSBAR\" \"OwnBar\" { Width 0.2, Height 0.02, }",
			"Frame \"EDITBOX\" \"OwnBox\" { Width 0.2, Height 0.03, EditTextFrame \"OwnBoxText\",",
			"  Frame \"TEXT\" \"OwnBoxText\" { FrameFont \"MasterFont\", 0.011, \"\", } }", "");

	/** What is no button, or one of another kind, whose events are another test's. */
	private static final Set<String> NO_BUTTONS = new HashSet<>(
			Arrays.asList("bag", "tree", "meter", "list", "bar", "map", "box", "slider", "check", "simple"));

	@TempDir
	Path saves;

	/** An interface of a script: its frames by name, and where the script put the middle of some. */
	static final class Made {
		final ScriptedScreen screen;
		final UIFrame root;
		final Map<String, UIFrame> frames = new LinkedHashMap<>();
		final Map<String, double[]> middles = new LinkedHashMap<>();

		Made(final ScriptedScreen screen) {
			this.screen = screen;
			this.root = screen.origin(0, 0);
		}

		UIFrame byType(final String name, final String type, final UIFrame owner, final double w, final double h) {
			final UIFrame frame = this.screen.frame("BlzCreateFrameByType", type, name, owner, "", 0);
			this.screen.call("BlzFrameSetSize", frame, w, h);
			return keep(name, frame);
		}

		UIFrame keep(final String name, final UIFrame frame) {
			assertNotNull(frame, name);
			this.frames.put(name, frame);
			return frame;
		}

		UIFrame abs(final String name, final UIFrame frame, final FramePoint point, final double x, final double y, final double w,
				final double h) {
			this.screen.call("BlzFrameSetAbsPoint", frame, point, x, y);
			final String at = point.name();
			this.middles.put(name, new double[] { x + (at.contains("LEFT") ? w / 2 : at.contains("RIGHT") ? -w / 2 : 0),
					y + (at.contains("BOTTOM") ? h / 2 : at.contains("TOP") ? -h / 2 : 0) });
			return frame;
		}

		void at(final UIFrame frame, final FramePoint point, final UIFrame other, final FramePoint otherPoint, final double x,
				final double y) {
			this.screen.call("BlzFrameSetPoint", frame, point, other, otherPoint, x, y);
		}
	}

	private interface Interface {
		void make(Made made);
	}

	private static final Map<String, Interface> ALL = new LinkedHashMap<>();
	static {
		ALL.put("inventory", m -> {
			final UIFrame back = m.abs("bag", m.byType("bag", "BACKDROP", m.root, 0.28, 0.24), FramePoint.CENTER, 0.4, 0.38, 0, 0);
			for (int i = 0; i < 30; i++) {
				final UIFrame slot = m.byType("slot" + i, "BUTTON", back, 0.036, 0.036);
				m.at(slot, FramePoint.TOPLEFT, back, FramePoint.TOPLEFT, 0.02 + (0.04 * (i % 6)), -0.02 - (0.04 * (i / 6)));
				m.middles.put("slot" + i, new double[] { 0.26 + 0.02 + (0.04 * (i % 6)) + 0.018, 0.5 - 0.02 - (0.04 * (i / 6)) - 0.018 });
				final UIFrame icon = m.byType("icon" + i, "BACKDROP", slot, 0, 0);
				m.screen.call("BlzFrameSetAllPoints", icon, slot);
				m.screen.call("BlzFrameSetTexture", icon, "icon.blp", 0, true);
				final UIFrame charges = m.byType("charges" + i, "TEXT", icon, 0.01, 0.01);
				m.at(charges, FramePoint.BOTTOMRIGHT, icon, FramePoint.BOTTOMRIGHT, 0, 0);
				m.screen.call("BlzFrameSetText", charges, "" + i);
				m.screen.call("BlzFrameSetEnable", charges, false);
			}
		});
		ALL.put("talents", m -> {
			final UIFrame back = m.abs("tree", m.byType("tree", "FRAME", m.root, 0.01, 0.01), FramePoint.TOPLEFT, 0.1, 0.55, 0.01, 0.01);
			for (int row = 0; row < 5; row++) {
				for (int i = 0; i < 3; i++) {
					final UIFrame talent = m.byType("talent" + row + i, "GLUETEXTBUTTON", back, 0.04, 0.04);
					if (i == 0) {
						m.at(talent, FramePoint.TOP, row == 0 ? back : m.frames.get("talent" + (row - 1) + "0"),
								FramePoint.BOTTOM, 0, -0.015);
					}
					else {
						m.at(talent, FramePoint.LEFT, m.frames.get("talent" + row + (i - 1)), FramePoint.RIGHT, 0.03, 0);
					}
					m.middles.put("talent" + row + i, new double[] { 0.105 + (0.07 * i), 0.54 - 0.015 - 0.02 - (0.055 * row) });
				}
			}
		});
		ALL.put("shop", m -> {
			for (int page = 0; page < 3; page++) {
				final UIFrame sheet = m.byType("page" + page, "FRAME", m.root, 0.2, 0.2);
				m.screen.call("BlzFrameSetAbsPoint", sheet, FramePoint.TOPRIGHT, 0.79, 0.52);
				for (int i = 0; i < 8; i++) {
					final UIFrame ware = m.byType("ware" + page + i, "BUTTON", sheet, 0.045, 0.045);
					m.at(ware, FramePoint.TOPLEFT, sheet, FramePoint.TOPLEFT, 0.05 * (i % 4), -0.05 * (i / 4));
					if (page == 1) {
						m.middles.put("ware" + page + i, new double[] { 0.59 + (0.05 * (i % 4)) + 0.0225, 0.52 - (0.05 * (i / 4)) - 0.0225 });
					}
				}
				m.screen.call("BlzFrameSetVisible", sheet, page == 1);
			}
			m.abs("next", m.keep("next", m.screen.frame("BlzCreateFrame", "OwnButton", m.root, 0, 0)), FramePoint.CENTER, 0.69, 0.3, 0, 0);
		});
		ALL.put("meter", m -> {
			final UIFrame back = m.abs("meter", m.byType("meter", "BACKDROP", m.root, 0.15, 0.13), FramePoint.BOTTOMRIGHT, 0.8, 0.2, 0.15, 0.13);
			for (int i = 0; i < 12; i++) {
				final UIFrame row = m.byType("row" + i, "TEXT", back, 0.13, 0.01);
				m.at(row, FramePoint.TOPLEFT, back, FramePoint.TOPLEFT, 0.01, -0.005 - (0.01 * i));
				m.screen.call("BlzFrameSetText", row, "|cffff0000Player " + i + "|r 123456");
				m.screen.call("BlzFrameSetEnable", row, false);
			}
			m.abs("reset", m.byType("reset", "GLUETEXTBUTTON", back, 0.03, 0.02), FramePoint.TOPRIGHT, 0.8, 0.35, 0.03, 0.02);
		});
		ALL.put("heroes", m -> {
			for (int i = 0; i < 24; i++) {
				m.abs("hero" + i, m.byType("hero" + i, "BUTTON", m.root, 0.05, 0.05), FramePoint.CENTER, 0.1 + (0.06 * (i % 8)) + 0.09,
						0.5 - (0.06 * (i / 8)), 0, 0);
			}
			m.abs("random", m.byType("random", "GLUETEXTBUTTON", m.root, 0.1, 0.03), FramePoint.CENTER, 0.4, 0.31, 0, 0);
			m.screen.call("BlzFrameSetScale", m.frames.get("random"), 1.4);
		});
		ALL.put("bosses", m -> {
			for (int i = 0; i < 4; i++) {
				final UIFrame bar = m.keep("bar" + i, m.screen.frame("BlzCreateSimpleFrame", "OwnBar", m.root, i));
				m.abs("bar" + i, bar, FramePoint.TOP, 0.4, 0.56 - (0.025 * i), 0, 0.02);
				m.screen.call("BlzFrameSetMinMaxValue", bar, 0.0, 5000.0);
				m.screen.call("BlzFrameSetValue", bar, 1000.0 * i);
			}
		});
		ALL.put("list", m -> {
			final UIFrame back = m.abs("list", m.byType("list", "FRAME", m.root, 0.2, 0.2), FramePoint.CENTER, 0.25, 0.4, 0, 0);
			for (int i = 0; i < 20; i++) {
				final UIFrame row = m.byType("line" + i, "GLUETEXTBUTTON", back, 0.18, 0.02);
				m.at(row, FramePoint.TOPLEFT, back, FramePoint.TOPLEFT, 0, -0.02 * (i % 10));
				m.screen.call("BlzFrameSetVisible", row, i < 10);
				if (i < 10) {
					m.middles.put("line" + i, new double[] { 0.24, 0.49 - (0.02 * i) });
				}
			}
			m.abs("slider", m.keep("slider", m.screen.frame("BlzCreateFrame", "OwnSlider", back, 0, 0)), FramePoint.CENTER, 0.25, 0.27, 0, 0);
			m.screen.call("BlzFrameSetMinMaxValue", m.frames.get("slider"), 0.0, 10.0);
			m.screen.call("BlzFrameSetStepSize", m.frames.get("slider"), 1.0);
		});
		ALL.put("entry", m -> {
			m.abs("box", m.keep("box", m.screen.frame("BlzCreateFrame", "OwnBox", m.root, 0, 0)), FramePoint.CENTER, 0.4, 0.35, 0, 0);
			m.abs("check", m.keep("check", m.screen.frame("BlzCreateFrame", "OwnCheck", m.root, 0, 0)), FramePoint.CENTER, 0.4, 0.31, 0, 0);
			m.abs("send", m.keep("send", m.screen.frame("BlzCreateFrame", "OwnButton", m.root, 0, 0)), FramePoint.CENTER, 0.55, 0.35, 0, 0);
		});
		ALL.put("minimap", m -> {
			final UIFrame map = m.keep("map", m.screen.origin(8, 0));
			m.screen.call("BlzFrameSetVisible", map, true);
			m.screen.call("BlzFrameClearAllPoints", map);
			m.screen.call("BlzFrameSetAbsPoint", map, FramePoint.TOPRIGHT, 0.79, 0.56);
			m.screen.call("BlzFrameSetAbsPoint", map, FramePoint.BOTTOMLEFT, 0.65, 0.42);
			m.middles.put("map", new double[] { 0.72, 0.49 });
			m.abs("zoom", m.byType("zoom", "BUTTON", m.root, 0.02, 0.02), FramePoint.TOPRIGHT, 0.79, 0.41, 0.02, 0.02);
		});
		ALL.put("console", m -> {
			m.screen.call("BlzHideOriginFrames", true);
			m.screen.call("BlzEnableUIAutoPosition", false);
			for (int i = 0; i < 12; i++) {
				m.abs("own" + i, m.byType("own" + i, "BUTTON", m.root, 0.036, 0.036), FramePoint.BOTTOMLEFT, 0.02 + (0.04 * i), 0.005, 0.036, 0.036);
			}
			m.abs("simple", m.keep("simple", m.screen.frame("BlzCreateSimpleFrame", "OwnSimple", m.root, 0)), FramePoint.BOTTOMRIGHT, 0.79, 0.005, 0.04, 0.04);
			m.abs("wide", m.byType("wide", "BUTTON", m.root, 0.03, 0.03), FramePoint.CENTER, -0.05, 0.3, 0, 0);
		});
	}

	private static float[] middle(final UIFrame frame, final ScriptedScreen screen) {
		final Rectangle bounds = ((AbstractRenderableFrame) frame).getRenderBounds();
		final Vector2 at = screen.fingers.windows.hud.stage.viewport.project(new Vector2(
				AbstractRenderableFrame.toHudX(frame, bounds.x + (bounds.width / 2)),
				AbstractRenderableFrame.toHudY(frame, bounds.y + (bounds.height / 2))));
		return new float[] { at.x, Gdx.graphics.getHeight() - at.y };
	}

	@Test
	void everyInterfaceStandsWhereItsScriptPutItAndAnswers() throws IOException {
		assertEquals(30, SCREENS.length);
		final Set<String> faults = new TreeSet<>();
		final Map<String, String> numbers = new HashMap<>();
		int pressed = 0;
		for (final int[] size : SCREENS) {
			for (final int percent : SIZES) {
				for (final boolean arena : new boolean[] { false, true }) {
					final boolean press = ((percent == 100) || (percent == 150)) && (size[0] >= 1050);
					for (final Map.Entry<String, Interface> each : ALL.entrySet()) {
						final String where = each.getKey() + " at " + size[0] + "x" + size[1] + " " + percent
								+ (arena ? " Hero Arena: " : ": ");
						try (ScriptedScreen screen = ScriptedScreen.of(size[0], size[1], percent, arena, FRAMES, this.saves)) {
							final Made made = new Made(screen);
							each.getValue().make(made);
							screen.flush();
							places(made, where, faults);
							if (press) {
								pressed += presses(made, where, faults);
							}
							// every machine of a game knows each frame by the same number
							final String known = numbersOf(made).toString();
							assertEquals(numbers.computeIfAbsent(each.getKey(), key -> known), known, where);
						}
					}
				}
			}
		}
		HudPartsTest.none(faults);
		assertTrue(pressed > 10000, pressed + " presses");
	}

	private static Map<String, Integer> numbersOf(final Made made) {
		final Map<String, Integer> numbers = new LinkedHashMap<>();
		for (final Map.Entry<String, UIFrame> frame : made.frames.entrySet()) {
			numbers.put(frame.getKey(), made.screen.state().getFrameSaver().idOf(frame.getValue()));
		}
		return numbers;
	}

	@Test
	void everyInterfaceAnswersInAGameLoadedOnAnotherScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (int i = 0; i < SCREENS.length; i += 3) {
			final int[] from = SCREENS[i];
			final int[] to = SCREENS[(i + 7) % SCREENS.length];
			for (final Map.Entry<String, Interface> each : ALL.entrySet()) {
				final String where = each.getKey() + " from " + from[0] + "x" + from[1] + " to " + to[0] + "x" + to[1] + ": ";
				final byte[] saved;
				final Map<String, Integer> numbers;
				final Map<String, double[]> middles;
				try (ScriptedScreen screen = ScriptedScreen.of(from[0], from[1], 100, false, FRAMES, this.saves)) {
					final Made made = new Made(screen);
					each.getValue().make(made);
					screen.flush();
					numbers = numbersOf(made);
					middles = made.middles;
					saved = screen.state().getFrameSaver().capture();
				}
				try (ScriptedScreen screen = ScriptedScreen.of(to[0], to[1], 150, false, FRAMES, this.saves)) {
					screen.state().getFrameSaver().restore(saved);
					screen.flush();
					final Made made = new Made(screen);
					made.middles.putAll(middles);
					for (final Map.Entry<String, Integer> number : numbers.entrySet()) {
						made.keep(number.getKey(), screen.state().getFrameSaver().frameOf(number.getValue()));
					}
					places(made, where, faults);
					presses(made, where, faults);
				}
			}
		}
		HudPartsTest.none(faults);
	}

	private static void places(final Made made, final String where, final Set<String> faults) {
		made.screen.fingers.windows.hud.look();
		final float width = Gdx.graphics.getWidth();
		final float height = Gdx.graphics.getHeight();
		final float unit = Math.min(height / 0.6f, width / 0.8f);
		for (final Map.Entry<String, double[]> middle : made.middles.entrySet()) {
			final float[] at = middle(made.frames.get(middle.getKey()), made.screen);
			final double x = (width / 2) + ((middle.getValue()[0] - 0.4) * unit);
			final double y = (height / 2) - ((middle.getValue()[1] - 0.3) * unit);
			if ((Math.abs(at[0] - x) > 1.5) || (Math.abs(at[1] - y) > 1.5)) {
				faults.add(where + middle.getKey() + " is off by " + ((at[0] - x) / unit) + " " + ((at[1] - y) / unit));
			}
		}
	}

	/** By finger and with the mouse, except where the buttons of the groups or the controls of the Hero Arena lie over it. */
	private static int presses(final Made made, final String where, final Set<String> faults) {
		final ScriptedScreen screen = made.screen;
		final float[] stick = new float[3];
		final boolean ring = screen.fingers.ui.touchRing(stick);
		int pressed = 0;
		for (final boolean finger : new boolean[] { true, false }) {
			for (final String name : made.middles.keySet()) {
				if (NO_BUTTONS.contains(name.replaceAll("\\d", ""))) {
					continue;
				}
				final float[] at = middle(made.frames.get(name), screen);
				if ((at[0] < 0) || screen.fingers.ui.isOverArena(Math.round(at[0]), Math.round(at[1]))
						|| (screen.fingers.ui.touchOverlaySlotAt(Math.round(at[0]), Math.round(at[1])) >= 0)
						|| (ring && (Math.hypot(at[0] - stick[0], at[1] - stick[1]) <= (1.1f * stick[2])))) {
					continue;
				}
				TestObjects.set(TestObjects.get(screen.fingers.ui, "frameEvents"), "lastClicked", null);
				screen.heard();
				if (finger) {
					screen.listen(made.frames.get(name), name);
					tap(screen, at);
				}
				else {
					screen.fingers.mouse(at, 0);
					screen.fingers.mouse(at, 1);
					screen.fingers.mouse(at, 0);
					screen.fingers.mouse(new float[] { at[0], 1 }, 0);
				}
				final List<String> heard = screen.heard();
				if (!heard.equals(Arrays.asList(name + " enter", name + " down", name + " click", name + " up", name + " leave"))) {
					faults.add(where + name + (finger ? " by finger " : " by mouse ") + heard);
				}
				pressed++;
			}
		}
		return pressed;
	}

	private static void tap(final ScriptedScreen screen, final float[] at) {
		screen.fingers.down(0, at);
		screen.fingers.pass(48);
		screen.fingers.up(0, at);
		screen.fingers.pass(400);
	}
}

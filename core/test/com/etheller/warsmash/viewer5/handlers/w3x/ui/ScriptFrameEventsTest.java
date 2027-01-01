package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** What a map's script hears of its frames comes once and in order, also when it changes them meanwhile. */
class ScriptFrameEventsTest {
	private static final String FRAMES = String.join("\n", "",
			"Frame \"CHECKBOX\" \"OwnCheck\" { Width 0.03, Height 0.03, }",
			"Frame \"SLIDER\" \"OwnSlider\" { Width 0.15, Height 0.02, SliderLayoutHorizontal, SliderMinValue 0,",
			"  SliderMaxValue 100, SliderThumbButtonFrame \"OwnThumb\",",
			"  Frame \"BUTTON\" \"OwnThumb\" { Width 0.02, Height 0.02, } }",
			"Frame \"EDITBOX\" \"OwnBox\" { Width 0.2, Height 0.03, EditTextFrame \"OwnBoxText\",",
			"  Frame \"TEXT\" \"OwnBoxText\" { FrameFont \"MasterFont\", 0.011, \"\", } }", "");
	private static final float[] AWAY = { 1700, 540 };

	@TempDir
	Path saves;

	private ScriptedScreen screen() throws IOException {
		return ScriptedScreen.of(2400, 1080, 100, false, FRAMES, this.saves);
	}

	private static UIFrame made(final ScriptedScreen screen, final String type, final UIFrame owner, final double x) {
		final UIFrame frame = screen.frame("BlzCreateFrameByType", type, type, owner, "", 0);
		screen.call("BlzFrameSetSize", frame, 0.05, 0.05);
		screen.call("BlzFrameSetAbsPoint", frame, FramePoint.CENTER, x, 0.4);
		return frame;
	}

	private static UIFrame ofFile(final ScriptedScreen screen, final String name) {
		final UIFrame frame = screen.frame("BlzCreateFrame", name, screen.origin(0, 0), 0, 0);
		screen.call("BlzFrameSetAbsPoint", frame, FramePoint.CENTER, 0.4, 0.4);
		screen.listen(frame, "f");
		screen.flush();
		return frame;
	}

	private static void press(final ScriptedScreen screen, final boolean finger, final float[] at) {
		if (finger) {
			screen.fingers.down(0, at);
			screen.fingers.pass(48);
			screen.fingers.up(0, at);
			screen.fingers.pass(400);
			return;
		}
		screen.fingers.mouse(at, 0);
		screen.fingers.mouse(at, 1);
		screen.fingers.mouse(at, 0);
	}

	@Test
	void aFrameHiddenUnderARestingMouseIsLeftAtOnceAndOnce() throws IOException {
		for (final boolean owner : new boolean[] { false, true }) {
			try (ScriptedScreen screen = screen()) {
				final UIFrame window = made(screen, "FRAME", screen.origin(0, 0), 0.4);
				final UIFrame button = made(screen, "BUTTON", window, 0.4);
				final UIFrame tip = made(screen, "TEXT", screen.origin(0, 0), 0.2);
				screen.call("BlzFrameSetTooltip", button, tip);
				screen.listen(button, "b");
				screen.flush();
				final float[] at = screen.at(button);
				screen.fingers.mouse(at, 0);
				assertEquals(List.of("b enter"), screen.heard());
				screen.fingers.ui.input.leaveHiddenFrame();
				assertTrue(tip.isVisible());

				screen.call("BlzFrameSetVisible", owner ? window : button, false);
				screen.flush();
				screen.fingers.ui.input.leaveHiddenFrame();
				assertEquals(List.of("b leave"), screen.heard());
				assertFalse(tip.isVisible(), "the tip goes with its button");
				screen.fingers.ui.input.leaveHiddenFrame();
				screen.fingers.ui.input.scrolled(0, 1);
				screen.fingers.mouse(AWAY, 0);
				assertEquals(List.of(), screen.heard(), "the wheel is no longer the button's");

				screen.call("BlzFrameSetVisible", owner ? window : button, true);
				screen.flush();
				screen.fingers.mouse(at, 0);
				assertEquals(List.of("b enter"), screen.heard());
			}
		}
	}

	@Test
	void aButtonDisabledWhileItIsHeldTellsTheReleaseOnce() throws IOException {
		for (final String type : new String[] { "BUTTON", "GLUETEXTBUTTON" }) {
			for (final boolean slideOff : new boolean[] { false, true }) {
				try (ScriptedScreen screen = screen()) {
					final UIFrame button = made(screen, type, screen.origin(0, 0), 0.4);
					screen.listen(button, "b");
					screen.flush();
					final float[] at = screen.at(button);
					screen.fingers.mouse(at, 0);
					screen.fingers.mouse(at, 1);
					assertEquals(List.of("b enter", "b down"), screen.heard());
					screen.call("BlzFrameSetEnable", button, false);
					screen.fingers.mouse(slideOff ? AWAY : at, slideOff ? 1 : 0);
					screen.fingers.mouse(slideOff ? AWAY : at, 0);
					final List<String> heard = screen.heard();
					assertEquals(1, heard.stream().filter("b up"::equals).count(), type + " " + heard);
					assertFalse(heard.contains("b click"), type + " " + heard);
					press(screen, false, at);
					screen.fingers.mouse(AWAY, 0);
					assertFalse(screen.heard().contains("b up"), "a press on it while it is disabled is none");
				}
			}
		}
	}

	@Test
	void twoQuickPressesAreTwoClicksAndOneDoubleClick() throws IOException {
		for (final boolean finger : new boolean[] { true, false }) {
			try (ScriptedScreen screen = screen()) {
				final UIFrame button = made(screen, "BUTTON", screen.origin(0, 0), 0.4);
				screen.listen(button, "b");
				screen.flush();
				final float[] at = screen.at(button);
				for (int i = 0; i < 3; i++) {
					press(screen, finger, at);
				}
				final List<String> heard = screen.heard();
				assertEquals(3, heard.stream().filter("b click"::equals).count(), heard.toString());
				assertEquals(1, heard.stream().filter("b double"::equals).count(), heard.toString());
				assertTrue(heard.indexOf("b double") > heard.indexOf("b click"), heard.toString());
			}
		}
	}

	@Test
	void aCheckBoxAndASliderTellEachChangeOnce() throws IOException {
		for (final boolean finger : new boolean[] { true, false }) {
			try (ScriptedScreen screen = screen()) {
				final UIFrame box = ofFile(screen, "OwnCheck");
				press(screen, finger, screen.at(box));
				TestObjects.set(TestObjects.get(screen.fingers.ui, "frameEvents"), "lastClicked", null);
				press(screen, finger, screen.at(box));
				final List<String> heard = screen.heard();
				heard.removeAll(Arrays.asList("f enter", "f leave"));
				assertEquals(List.of("f click", "f checked", "f click", "f unchecked"), heard);
			}
			try (ScriptedScreen screen = screen()) {
				final UIFrame slider = ofFile(screen, "OwnSlider");
				screen.call("BlzFrameSetMinMaxValue", slider, 0.0, 10.0);
				screen.call("BlzFrameSetStepSize", slider, 1.0);
				screen.call("BlzFrameSetValue", slider, 5.0);
				screen.flush();
				final float[] middle = screen.at(slider);
				screen.heard();
				final float[] right = { middle[0] + 100, middle[1] };
				if (finger) {
					screen.fingers.down(0, middle);
					screen.fingers.glide(0, middle, right);
					screen.fingers.up(0, right);
				}
				else {
					screen.fingers.mouse(middle, 0);
					screen.fingers.mouse(middle, 1);
					for (int i = 0; i <= 100; i += 10) {
						screen.fingers.mouse(new float[] { middle[0] + i, middle[1] }, 1);
					}
					screen.fingers.mouse(right, 0);
				}
				final List<String> heard = screen.heard();
				heard.removeAll(Arrays.asList("f enter", "f leave"));
				assertFalse(heard.isEmpty());
				for (int i = 0; i < heard.size(); i++) {
					assertEquals("f slider " + (6f + i), heard.get(i), heard.toString());
				}
			}
		}
	}

	@Test
	void theKeysAreTheBoxsWhileItIsOpenAndTheGamesAfterwards() throws IOException {
		for (final boolean finger : new boolean[] { true, false }) {
			for (final String end : new String[] { "world", "focus", "disabled", "hidden", "destroyed" }) {
				try (ScriptedScreen screen = screen()) {
					final EditBoxFrame box = (EditBoxFrame) ofFile(screen, "OwnBox");
					final MeleeUIInput input = screen.fingers.ui.input;
					press(screen, finger, screen.at(box));
					assertEquals(box, input.typingInto());
					screen.heard();
					input.keyTyped('a');
					input.keyTyped('b');
					box.keyDown(Input.Keys.BACKSPACE);
					input.keyTyped('\n');
					assertEquals(List.of("f text a", "f text ab", "f text a", "f typed a"), screen.heard());
					switch (end) {
					case "world":
						press(screen, finger, AWAY);
						break;
					case "focus":
						screen.call("BlzFrameSetFocus", box, false);
						break;
					case "disabled":
						screen.call("BlzFrameSetEnable", box, false);
						break;
					case "hidden":
						screen.call("BlzFrameSetVisible", box, false);
						break;
					default:
						screen.call("BlzDestroyFrame", box);
						break;
					}
					screen.flush();
					assertNull(input.typingInto(), end);
					screen.heard();
					assertFalse(input.keyTyped('c'), end);
					assertEquals(List.of(), screen.heard(), end);
				}
			}
		}
	}
}

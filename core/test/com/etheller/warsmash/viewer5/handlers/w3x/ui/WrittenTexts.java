package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.outside;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** The texts shown in a window: where their letters are, and what they run over. */
final class WrittenTexts {
	static final float SLACK = 0.0008f;
	/** What the rim of a button takes at each side, in units of the 4:3 design. */
	static final float RIM = 0.006f;
	/** The same of a button in a map's dialog. */
	private static final float MAP_RIM = 0.004f;

	private WrittenTexts() {
	}

	private static float overlap(final Rectangle a, final Rectangle b) {
		return Math.min(Math.min(a.x + a.width, b.x + b.width) - Math.max(a.x, b.x),
				Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y));
	}

	/** A shown text: where its letters stand and what it is written on. */
	private static final class Written {
		final StringFrame frame;
		final Rectangle letters;
		final UIFrame button;

		Written(final StringFrame frame, final Rectangle letters, final UIFrame button) {
			this.frame = frame;
			this.letters = letters;
			this.button = button;
		}
	}

	private static void collect(final GameWindows windows, final UIFrame frame, final UIFrame button,
			final List<Written> texts, final List<UIFrame> controls) {
		if ((frame == null) || !frame.isVisible()) {
			return;
		}
		final boolean control = (frame instanceof GlueButtonFrame) || (frame instanceof ScrollBarFrame);
		if (control && (button == null)) {
			controls.add(frame);
		}
		if (frame instanceof StringFrame) {
			if (!((StringFrame) frame).getDisplayText().trim().isEmpty()) {
				texts.add(new Written((StringFrame) frame,
						windows.place((UIFrame) TestObjects.get(frame, "internalFramesContainer")), button));
			}
		}
		final UIFrame on = control && (button == null) ? frame : button;
		if (frame instanceof GlueTextButtonFrame) {
			collect(windows, ((GlueTextButtonFrame) frame).getButtonText(), on, texts, controls);
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				collect(windows, child, on, texts, controls);
			}
		}
	}

	/**
	 * What is wrong with the texts of a window.
	 *
	 * @param paper what the texts have to stay on
	 * @param cutAllowed whether a text may end with a mark, as those of players and maps
	 */
	static Set<String> faults(final GameWindows windows, final UIFrame window, final Rectangle paper,
			final boolean cutAllowed) {
		final Set<String> faults = new TreeSet<>();
		final List<Written> texts = new ArrayList<>();
		final List<UIFrame> controls = new ArrayList<>();
		collect(windows, window, null, texts, controls);
		final Set<Object> seen = new HashSet<>();
		texts.removeIf(text -> !seen.add(text.frame));
		for (int i = 0; i < texts.size(); i++) {
			final Written text = texts.get(i);
			final String shown = text.frame.getName() + " \"" + text.frame.getDisplayText() + "\"";
			final Rectangle place = windows.place(text.button != null ? text.button : text.frame);
			final float rim = shown.startsWith("ScriptDialog") ? MAP_RIM : RIM;
			final float width = place.width - (text.button != null ? 2 * rim : 0);
			if (text.letters.width > (width + SLACK)) {
				faults.add(shown + " is wider than its place by " + Math.round(1000 * (text.letters.width - width)));
			}
			if (text.letters.height > (place.height + SLACK)) {
				faults.add(shown + " is higher than its place by " + Math.round(1000 * (text.letters.height - place.height)));
			}
			if (!cutAllowed && text.frame.getDisplayText().endsWith("...")) {
				faults.add(shown + " is cut");
			}
			if (outside(paper, text.letters) > SLACK) {
				faults.add(shown + " leaves the page");
			}
			for (int k = 0; k < i; k++) {
				if (overlap(text.letters, texts.get(k).letters) > SLACK) {
					faults.add(shown + " lies over \"" + texts.get(k).frame.getDisplayText() + "\"");
				}
			}
			for (final UIFrame control : controls) {
				final Rectangle at = windows.place(control);
				// a text that is whole on a button is what is written on it
				if ((control != text.button) && (overlap(text.letters, at) > SLACK)
						&& (outside(at, text.letters) > SLACK)) {
					faults.add(shown + " lies over " + control.getName());
				}
			}
		}
		return faults;
	}
}

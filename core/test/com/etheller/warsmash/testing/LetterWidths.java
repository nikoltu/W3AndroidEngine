package com.etheller.warsmash.testing;

/**
 * How wide letters are in a serif face as the game's own, in parts of the size of the font, for texts to be laid out
 * without the font. A Chinese, Japanese or Korean sign takes the whole size.
 */
public final class LetterWidths {
	private LetterWidths() {
	}

	public static float of(final char ch) {
		if (ch >= 0x1100 && !((ch >= 0x1E00) && (ch < 0x2E80))) {
			return 1;
		}
		if ("ijl.,:;'|!".indexOf(ch) >= 0) {
			return 0.3f;
		}
		if (" ftrI()[]-/\"".indexOf(ch) >= 0) {
			return 0.38f;
		}
		if ("cszeagкгтсзeэ?".indexOf(ch) >= 0) {
			return 0.5f;
		}
		if ("mwMW%—…жшщюыфмШЩЮЫЖФМОQO@".indexOf(ch) >= 0) {
			return 0.86f;
		}
		return Character.isUpperCase(ch) ? 0.68f : 0.57f;
	}

	/** The width of a text on one line at this size, without the colors in it. */
	public static float of(final String text, final float size) {
		float width = 0;
		for (int i = 0; i < text.length(); i++) {
			width += of(text.charAt(i)) * size;
		}
		return width;
	}
}

package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;

/**
 * Texts of many scripts on lines of any width, by each of the ways the windows break them: the same lines, no letter
 * lost, none past the edge, and a break only where the language has one.
 */
class LinesOfManyLanguagesTest {
	private static final String[] LETTERS = { "abcdefghijklmnopqrstuvwxyz", "\u0430\u0431\u0432\u0433\u0434\u0435\u0436\u0437\u0438\u0439\u043A\u043B\u043C\u043D\u043E\u043F\u0440\u0441\u0442\u0443\u0444\u0445",
			"\uAC00\uB098\uB2E4\uB77C\uB9C8\uBC14\uC0AC\uC544\uC790\uCC28\uCE74\uD0C0", "\u5DE8\u9B54\u517D\u4E89\u9738\u6218\u58EB\u8FDC\u5F81\u9053\u8DEF", "\u30A2\u30AB\u3055\u305F\u306A\u306F\u307E\u6226\u58EB",
			"\u05D0\u05D1\u05D2\u05D3\u05D4\u05D5\u05D6", "\u0627\u0628\u062A\u062B\u062C\u062D\u062E" };
	private static final String WIDE_MARKS = "\uFF0C\u3002\uFF01\u300D\u300C\uFF08\uFF09";

	private static float letter(final char c) {
		return c == ' ' ? 0.5f : LineBreaks.isBreakable(c) || ((c >= 0xAC00) && (c <= 0xD7A3)) ? 2 : 1;
	}

	private static float width(final CharSequence text) {
		float width = 0;
		for (int i = 0; i < text.length(); i++) {
			width += letter(text.charAt(i));
		}
		return width;
	}

	private static final class Lines implements TextLines.Pen {
		private final List<String> lines = new ArrayList<>(Collections.singletonList(""));
		private float x;

		@Override
		public float width(final String text) {
			return LinesOfManyLanguagesTest.width(text);
		}

		@Override
		public float nextX(final char c) {
			return this.x;
		}

		@Override
		public void pass(final String text) {
			this.x += width(text);
		}

		@Override
		public void addRun(final String text, final Color color, final float at) {
			this.lines.set(this.lines.size() - 1, this.lines.get(this.lines.size() - 1) + text);
		}

		@Override
		public void newLine() {
			this.x = 0;
			this.lines.add("");
		}
	}

	private static List<String> trimmed(final List<String> lines) {
		final List<String> all = new ArrayList<>();
		for (final String line : lines) {
			all.add(line.replaceAll(" +$", ""));
		}
		return all;
	}

	private static String text(final Random random) {
		final StringBuilder text = new StringBuilder();
		for (int word = 1 + random.nextInt(8); word > 0; word--) {
			final String letters = LETTERS[random.nextInt(LETTERS.length)];
			for (int i = 1 + random.nextInt(9); i > 0; i--) {
				text.append(letters.charAt(random.nextInt(letters.length())));
			}
			if (LineBreaks.isBreakable(letters.charAt(0)) && random.nextBoolean()) {
				text.append(WIDE_MARKS.charAt(random.nextInt(WIDE_MARKS.length())));
			}
			if ((word > 1) && (random.nextInt(3) > 0)) {
				text.append(' ');
			}
		}
		return text.toString();
	}

	@Test
	void everyWayBreaksTheTextsOfEveryLanguageAlike() {
		final Random random = new Random(5);
		for (int i = 0; i < 20000; i++) {
			final String text = text(random);
			final float room = 4 + random.nextInt(20);
			final String at = "\"" + text + "\" in " + room;
			final List<String> plain = trimmed(LineBreaks.wrap(text, room, LinesOfManyLanguagesTest::width));
			assertEquals(text.replace(" ", ""), String.join("", plain).replace(" ", ""), at);
			for (int k = 0; k < plain.size(); k++) {
				assertTrue(width(plain.get(k)) <= room, at + ": " + plain);
				if (k > 0) {
					final String before = plain.get(k - 1);
					final String line = plain.get(k);
					final char last = before.charAt(before.length() - 1);
					final boolean space = text.contains(before + " " + line) || text.contains(before + " ");
					// without a space or a wide letter there only a word that no line has room for is cut
					if (!space && !LineBreaks.canBreakBetween(last, line.charAt(0))) {
						assertTrue(width(before) + 2 > (room / 2), at + ": " + plain);
					}
				}
			}
			assertEquals(plain, trimmed(TextAreaFrame.wrap(text, room, LinesOfManyLanguagesTest::width)), "a text area: " + at);
			final Lines lines = new Lines();
			final TextLines maker = new TextLines(room, lines, Color.WHITE);
			for (int k = 0; k < text.length(); k++) {
				maker.appendChar(text.charAt(k));
			}
			maker.finish();
			assertEquals(plain, trimmed(lines.lines), "a text: " + at);
		}
		assertFalse(LineBreaks.canBreakBetween('\uAC00', '\uB098'));
	}
}

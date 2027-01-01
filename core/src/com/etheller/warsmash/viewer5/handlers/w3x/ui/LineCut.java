package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;
import com.etheller.warsmash.util.LineBreaks;

/** Cuts a text of a map to one line of a board. */
final class LineCut {
	private static final Pattern LINE_BREAK = Pattern.compile("(?<!\\|)\\|[nN]|\r?\n");

	private LineCut() {
	}

	/** Each line of the text cut on its own: a map may break the text of a cell in two that fit where one would not. */
	static String cutLines(final String text, final Predicate<String> fits) {
		return eachLine(text, line -> cut(line, fits));
	}

	static String eachLine(final String text, final UnaryOperator<String> fit) {
		final StringBuilder cut = new StringBuilder();
		final Matcher breaks = LINE_BREAK.matcher(text);
		int start = 0;
		while (breaks.find()) {
			cut.append(fit.apply(text.substring(start, breaks.start()))).append(breaks.group());
			start = breaks.end();
		}
		return cut.append(fit.apply(text.substring(start))).toString();
	}

	/** The text cut where it fits: at a word when one fits, else after a letter; empty when no letter fits. */
	static String cut(final String text, final Predicate<String> fits) {
		if (fits.test(text)) {
			return text;
		}
		int fit = 0;
		int next = 0;
		while (next < text.length()) {
			final int code = ColorCodedText.codeLength(text, next);
			if (code > 0) {
				// Half a code is no code and would be measured, and drawn, as letters.
				next += code;
				continue;
			}
			next += letterLength(text, next);
			if (!fits.test(text.substring(0, next))) {
				break;
			}
			fit = next;
		}
		if ((fit > 0) && (fit < text.length()) && (text.charAt(fit) != ' ')) {
			final int space = text.lastIndexOf(' ', fit);
			if (space > 0) {
				// Chinese and Japanese have a place to end between any two letters, not at their few spaces only
				for (int end = fit; end > (space + 1); end--) {
					if (LineBreaks.canBreakBetween(text.charAt(end - 1), text.charAt(end))) {
						return text.substring(0, end);
					}
				}
				return text.substring(0, space);
			}
		}
		return text.substring(0, fit).trim();
	}

	/** How much of the text the letter there takes: "||" is one bar. */
	private static int letterLength(final String text, final int start) {
		return text.startsWith("||", start) ? 2 : Character.charCount(text.codePointAt(start));
	}

	/** Whether the text, cut there, goes on with another word. */
	static boolean endsAtWord(final String text, final String cut) {
		return !text.startsWith(cut) || (text.length() == cut.length()) || (text.charAt(cut.length()) == ' ');
	}

	static String withNextLetter(final String text, final String cut) {
		return cut + firstLetter(text.substring(cut.length()));
	}

	/** The text up to the end of its first letter, with the color it has. */
	static String firstLetter(final String text) {
		int next = 0;
		while (next < text.length()) {
			final int code = ColorCodedText.codeLength(text, next);
			if (code == 0) {
				return text.substring(0, next + letterLength(text, next));
			}
			next += code;
		}
		return "";
	}
}

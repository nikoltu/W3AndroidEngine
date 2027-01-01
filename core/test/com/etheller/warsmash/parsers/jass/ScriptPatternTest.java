package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.junit.jupiter.api.Test;

class ScriptPatternTest {
	private static final String[] PATTERNS = { "\\w+", "\\W+", "(\\d+)\\s*(\\w*)", "[\\w-]+", "[^\\W\\d]+", "\\D+", "\\S+\\s",
			"\\Q\\w\\E|x", "[\\]\\w]+", "a\\\\w", "(?i)LEVEL\\s(\\d)" };
	private static final String[] TEXTS = { "-save 12 gold", "\uB808\uBCA8 3 level 4", "\u0663x\u00A07", "a\\w]b", "\uAC00_\uAC01\u3000z",
			"" };

	private static String found(final Pattern pattern, final String text) {
		final Matcher matcher = pattern.matcher(text);
		return matcher.find() ? matcher.start() + ":" + matcher.group() : "none";
	}

	/** The flag gives the classes that Android always has. */
	@Test
	void theClassesAreThoseOfAsciiAlsoWhereTheyHoldEveryAlphabet() {
		for (final String expression : PATTERNS) {
			for (final String text : TEXTS) {
				final String expected = found(Pattern.compile(expression), text);
				final String written = ScriptPattern.written(expression);
				assertEquals(expected, found(ScriptPattern.compile(expression), text), expression + " in " + text);
				assertEquals(expected, found(Pattern.compile(written, Pattern.UNICODE_CHARACTER_CLASS), text),
						expression + " in " + text);
			}
		}
	}

	@Test
	void aWordEndsWhereNoLetterOfAsciiFollows() {
		assertEquals("0:x", found(ScriptPattern.compile("\\bx\\b"), "x\uAC00"));
		assertEquals("1:x", found(ScriptPattern.compile("\\Bx"), "ax x"));
		assertEquals("none", found(ScriptPattern.compile("\\bb"), "ab"));
	}

	private static final String[] PIECES = { "a", "K", "s", "z", "9", "-", " ", ".", "\u00E9", "\u00C9", "\uAC00", "\u0130",
			"\u212A", "\\w", "\\W", "\\d", "\\S", "\\x4B", "\\u006B", "\\x{53}", "\\.", "\\-", "\\]", "\\n", "\\Qk.S\\E", "[a-k]",
			"[^a-k]", "[K-\u00E9]", "[9-M]", "[X-c]", "[ks-]", "[-ks]", "[]k]", "[^]k]", "[\\]\\w-]", "[a-z&&[^k]]", "[\\x4B\\d]",
			"[a\\Qk-\\E]", "[\u00E0-\u00FF]", "\\p{Lower}", "\\p{Upper}", "\\P{Alpha}", "\\p{Punct}", "\\p{Alnum}", "\\p{Space}",
			"\\p{XDigit}", "\\p{Cntrl}", "\\p{Print}", "\\p{Graph}", "\\p{Blank}", "\\p{ASCII}", "[\\p{Lower}9]", "[^\\p{Upper}]",
			"(?i)", "(?-i)", "(?s)", "(?i:", "(?-i:", "(?is-m:", "(", "(?:", "(?=", "(?<!", "(?<name>", ")", "*", "+", "?", "|",
			"{1,2}", "^", "$" };
	private static final String LETTERS = "aAkKsSzZ9-._ ]^&\n\f\u000B\u00E9\u00C9\uAC00\u0130\u0131\u017F\u212A\u2028";

	/** With the two flags an expression knows every alphabet, as on Android; what is written out does not ask for it. */
	@Test
	void expressionsOfEveryKindFindTheSameWhereCasesAndClassesAreOfEveryAlphabet() {
		final Random random = new Random(20270102);
		int found = 0;
		int compiled = 0;
		for (int i = 0; i < 200000; i++) {
			final StringBuilder made = new StringBuilder();
			int open = 0;
			for (int pieces = 1 + random.nextInt(6); pieces > 0; pieces--) {
				final String piece = PIECES[random.nextInt(PIECES.length)];
				open += piece.startsWith("(") && !piece.endsWith(")") ? 1 : piece.equals(")") ? -1 : 0;
				made.append(piece);
			}
			for (; open > 0; open--) {
				made.append(')');
			}
			final String expression = made.toString();
			final Pattern plain;
			try {
				plain = Pattern.compile(expression);
			}
			catch (final PatternSyntaxException e) {
				continue;
			}
			compiled++;
			final String written = ScriptPattern.written(expression);
			final Pattern same = Pattern.compile(written);
			final Pattern elsewhere = Pattern.compile(written, Pattern.UNICODE_CHARACTER_CLASS | Pattern.UNICODE_CASE);
			for (int n = 0; n < 4; n++) {
				final StringBuilder text = new StringBuilder();
				for (int length = random.nextInt(7); length > 0; length--) {
					text.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
				}
				final String expected = found(plain, text.toString());
				found += expected.equals("none") ? 0 : 1;
				assertEquals(expected, found(same, text.toString()), expression + " as " + written + " in " + text);
				assertEquals(expected, found(elsewhere, text.toString()), expression + " as " + written + " in " + text);
			}
			assertFalse(ScriptPattern.isOfTheDevice(expression), expression);
		}
		assertTrue((compiled > 20000) && (found > 20000), compiled + " " + found);
	}

	@Test
	void whatOnlyTheDeviceKnowsIsSaid() {
		for (final String expression : new String[] { "\\p{L}", "\\pL", "[\\p{IsHangul}]", "\\p{InHangulSyllables}", "(?iu)a",
				"(?x)a b", "(?i)(a)\\1", "(?i)(?<n>a)\\k<n>", "\\X", "\\R" }) {
			assertTrue(ScriptPattern.isOfTheDevice(expression), expression);
			assertEquals(found(Pattern.compile(expression), "xaA\uAC00 \n"), found(ScriptPattern.compile(expression), "xaA\uAC00 \n"),
					expression);
		}
		for (final String expression : new String[] { "(a)\\1", "(?<n>a)\\k<n>", "(?im)^a", "\\QpL\\E\\\\p" }) {
			assertFalse(ScriptPattern.isOfTheDevice(expression), expression);
		}
	}
}

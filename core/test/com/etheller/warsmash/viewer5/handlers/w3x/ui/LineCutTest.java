package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;

/** Where a text of a board is cut when its letters are all one wide. */
class LineCutTest {
	private static String cut(final String text, final int letters) {
		return LineCut.cut(text, (part) -> ColorCodedText.withoutCodes(part).length() <= letters);
	}

	@Test
	void aLetterPastTheCutIsTakenWhole() {
		assertEquals("Words", LineCut.withNextLetter("Wordsand", "Word"));
		assertEquals("Word|cff00ff00s", LineCut.withNextLetter("Word|cff00ff00sand", "Word"));
		assertEquals(false, LineCut.endsAtWord("Wordsand", "Word"));
		assertEquals(true, LineCut.endsAtWord("Word sand", "Word"));
	}

	@Test
	void twoBarsAreOneLetter() {
		assertEquals("||||||", cut("||||||", 3));
		assertEquals("||||", cut("||||||", 2));
		assertEquals("||", LineCut.firstLetter("||r"));
		assertEquals("|cff00ff00||||", cut("|cff00ff00||||||||", 2));
	}

	@Test
	void eachLineHasTheWholeWidth() {
		final Predicate<String> five = part -> ColorCodedText.withoutCodes(part).length() <= 5;
		assertEquals("|cffffffffabcde|nfghij", LineCut.cutLines("|cffffffffabcde|nfghij", five));
		assertEquals("ab|ncd", LineCut.cutLines("ab cdef|ncd efgh", five));
		assertEquals("abcde\nf", LineCut.cutLines("abcdefg\nf", five));
	}

	@Test
	void chineseAndJapaneseAreCutWhereTheyFitAndNotAtTheLastSpace() {
		assertEquals("\u7B2C\u4E00 \u6F2B\u957F\u7684\u9053", cut("\u7B2C\u4E00 \u6F2B\u957F\u7684\u9053\u8DEF\u901A\u5411", 7));
		assertEquals("\u7B2C\u4E00 |cff00ff00\u6F2B\u957F\u7684", cut("\u7B2C\u4E00 |cff00ff00\u6F2B\u957F\u7684\u9053\u8DEF", 6));
		assertEquals("\u7B2C\u4E00 \u6F2B\u957F", cut("\u7B2C\u4E00 \u6F2B\u957F\u7684\uFF0C\u9053\u8DEF", 6), "no mark is torn off its letter");
		assertEquals("\u7B2C\u4E00", cut("\u7B2C\u4E00 Arthas", 6), "a Latin word stays whole");
		assertEquals("\uD55C\uAD6D\uC5B4", cut("\uD55C\uAD6D\uC5B4 \uC800\uC7A5\uC18C\uB294", 6), "and a Korean one");
		assertEquals("\u041F\u0443\u0442\u044C", cut("\u041F\u0443\u0442\u044C \u0434\u043E\u043C\u043E\u0439", 7), "and a Russian one");
	}
}

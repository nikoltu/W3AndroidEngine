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
}

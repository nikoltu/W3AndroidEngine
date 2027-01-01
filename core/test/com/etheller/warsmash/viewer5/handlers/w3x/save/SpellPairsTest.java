package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.PrintStream;

import org.junit.jupiter.api.Test;

/** Two spells of any two kinds on one target in the same step: see {@link SpellPairs}. */
class SpellPairsTest {
	private static final int PAIRS = 250;

	@Test
	void twoSpellsAtOnceLeaveNothingBehind() throws IOException {
		assertEquals("", SpellPairs.search(0, PAIRS, null));
	}

	/** Runs with -PrandomPairs=5000, from another number on with -PrandomGamesFrom=20000; writes build/random-pairs.txt. */
	@Test
	void searchForFaults() throws IOException {
		final int pairs = Integer.getInteger("warsmash.randomPairs", 0);
		if (pairs > 0) {
			try (PrintStream report = RandomGames.file("build/random-pairs.txt")) {
				assertEquals("", SpellPairs.search(Integer.getInteger("warsmash.randomGamesFrom", 0), pairs, report));
			}
		}
	}
}

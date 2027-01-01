package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.PrintStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Two players who press at random in worlds of every kind ({@link RandomWorld}): after every step everything is in one
 * place and the books are right ({@link GameBooks}), and the same commands make the same game, also when it is saved
 * and loaded on the way, twice in a row too.
 */
class RandomGamesTest {
	private static final int SEEDS = 3;

	@ParameterizedTest
	@EnumSource(RandomWorld.Kind.class)
	void everyGameIsRightAndTheSameAgain(final RandomWorld.Kind kind) {
		final StringBuilder faults = new StringBuilder();
		for (int seed = 0; seed < SEEDS; seed++) {
			final RandomGames.Played played = RandomGames.play(new RandomWorld(kind, seed, RandomGames.LAST_PRESS));
			if (played.fault.isEmpty()) {
				played.step++;
				played.fault = RandomGames.again(kind, played, RandomGames.saves(seed));
			}
			if (!played.fault.isEmpty()) {
				faults.append("seed ").append(seed).append(", step ").append(played.step).append(": ").append(played.fault)
						.append('\n');
			}
		}
		assertEquals("", faults.toString());
	}

	/** Runs with -PrandomGames=5000, from another number on with -PrandomGamesFrom=20000; writes build/random-games.txt. */
	@Test
	void searchForFaults() throws IOException {
		final int games = Integer.getInteger("warsmash.randomGames", 0);
		if (games > 0) {
			try (PrintStream report = RandomGames.file("build/random-games.txt")) {
				assertEquals("", RandomGames.search(Integer.getInteger("warsmash.randomGamesFrom", 0), games, report));
			}
		}
	}
}

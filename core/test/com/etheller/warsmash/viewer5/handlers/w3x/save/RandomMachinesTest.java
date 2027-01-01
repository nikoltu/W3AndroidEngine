package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.PrintStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A random game is the same on every machine that plays it: see {@link RandomMachines}. */
class RandomMachinesTest {
	@ParameterizedTest
	@CsvSource({ "SPELLS, 1, 2", "COMPUTER, 2, 2", "LUA, 3, 4", "FIELDS, 4, 4", "TOWN, 5, 12" })
	void allMachinesPlayTheSameGame(final RandomWorld.Kind kind, final int seed, final int machines) {
		assertEquals("", RandomMachines.fault(kind, seed, machines));
	}

	/** Runs with -PrandomMachines=500, from another number on with -PrandomGamesFrom=20000; writes build/random-machines.txt. */
	@Test
	void searchForFaults() throws IOException {
		final int games = Integer.getInteger("warsmash.randomMachines", 0);
		if (games > 0) {
			try (PrintStream report = RandomGames.file("build/random-machines.txt")) {
				assertEquals("", RandomMachines.search(Integer.getInteger("warsmash.randomGamesFrom", 0), games, report));
			}
		}
	}
}

package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;

/**
 * Two computer players and a player who casts every spell, buys at a dock and carries units by air and sea: the same
 * game step by step on two machines that differ in player, language, screen, graphics and clock, one of which goes on
 * with a saved game from the middle.
 */
class TwoMachinesGameTest {
	private static final int STEPS = 6000;
	private static final int SAVED_AT = 3000;

	private static void play(final Ground ground, final int seed, final Set<String> had) throws Exception {
		final LongComputerGames games = new LongComputerGames(ground, seed, 2, STEPS / 1200);
		games.playOnTwoMachines(STEPS, SAVED_AT);
		assertEquals(List.of(), games.findings);
		assertTrue(games.seen.containsAll(had), "only " + games.seen);
	}

	@Test
	void aGameOnLandIsTheSameOnBothMachines() throws Exception {
		play(Ground.OPEN, 3, Set.of("bought", "flown", "summoned", "died"));
	}

	@Test
	void aGameOnIslandsIsTheSameOnBothMachines() throws Exception {
		play(Ground.ISLANDS, 4, Set.of("bought", "flown", "sailed", "summoned"));
	}
}

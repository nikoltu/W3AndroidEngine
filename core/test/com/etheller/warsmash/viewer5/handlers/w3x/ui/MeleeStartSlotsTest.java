package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** A melee map lists its players with their own numbers, which need not start at 0 or follow each other. */
class MeleeStartSlotsTest {
	@Test
	void theStartLocationsAreShuffledAmongTheListedPlayersOnly() {
		final War3MapConfig config = new War3MapConfig(28);
		config.setPlacement(CMapPlacement.RANDOM);
		final int[] slots = { 1, 2, 5, 6 };
		for (int i = 0; i < slots.length; i++) {
			config.getPlayer(slots[i]).setStartLocationIndex(i);
		}
		for (int seed = 0; seed < 20; seed++) {
			MenuMapStart.shuffleStartLocations(config, slots, new Random(seed));
			final TreeSet<Integer> taken = new TreeSet<>();
			for (final int slot : slots) {
				taken.add(config.getPlayer(slot).getStartLocationIndex());
			}
			assertEquals("[0, 1, 2, 3]", taken.toString());
			assertEquals(0, config.getPlayer(0).getStartLocationIndex());
			assertEquals(0, config.getPlayer(3).getStartLocationIndex());
		}
	}

	@Test
	void teamsTogetherKeepsEveryListedPlayerOnALocation() {
		final War3MapConfig config = new War3MapConfig(28);
		config.setPlacement(CMapPlacement.TEAMS_TOGETHER);
		final int[] slots = { 2, 3, 7, 9 };
		for (int i = 0; i < slots.length; i++) {
			config.getPlayer(slots[i]).setStartLocationIndex(i);
			config.getPlayer(slots[i]).setTeam(i % 2);
			config.getStartLoc(i).setX(i * 100);
		}
		MenuMapStart.shuffleStartLocations(config, slots, new Random(3));
		final TreeSet<Integer> taken = new TreeSet<>();
		for (final int slot : slots) {
			taken.add(config.getPlayer(slot).getStartLocationIndex());
		}
		assertEquals("[0, 1, 2, 3]", taken.toString());
	}

	@Test
	void aLocationTheMapDoesNotHaveIsPassedOverWithTeamsTogether() {
		for (final int odd : new int[] { -1, 28, Integer.MAX_VALUE }) {
			for (int seed = 0; seed < 20; seed++) {
				final War3MapConfig config = new War3MapConfig(28);
				config.setPlacement(CMapPlacement.TEAMS_TOGETHER);
				final int[] slots = { 0, 1, 2 };
				for (int i = 0; i < slots.length; i++) {
					config.getPlayer(i).setStartLocationIndex(i == 1 ? odd : i);
					config.getStartLoc(i).setX(i * 100);
				}
				MenuMapStart.shuffleStartLocations(config, slots, new Random(seed));
				final TreeSet<Integer> taken = new TreeSet<>();
				for (final int slot : slots) {
					taken.add(config.getPlayer(slot).getStartLocationIndex());
				}
				assertEquals(new TreeSet<>(java.util.Arrays.asList(0, 2, odd)), taken);
			}
		}
	}

	/** Pairs of places far apart: with fewer players than places each team still has a pair of its own. */
	@Test
	void theFreePlacesAreNotBetweenTheAlliesOfATeam() {
		for (final int[] match : new int[][] { { 1, 4 }, { 2, 4 }, { 3, 12 }, { 6, 24 }, { 12, 24 } }) {
			final int teams = match[0];
			final int[] slots = new int[match[1]];
			for (int seed = 0; seed < 40; seed++) {
				final War3MapConfig config = new War3MapConfig(28);
				config.setPlacement(CMapPlacement.TEAMS_TOGETHER);
				for (int i = 0; i < slots.length; i++) {
					slots[i] = i;
					config.getStartLoc(i).setX(((i / 2) * 10000) + ((i % 2) * 100));
					config.getPlayer(i).setStartLocationIndex(i);
					// The players sit in the last slots, the free ones each have a team of their own.
					final int player = i - (slots.length - (2 * teams));
					config.getPlayer(i).setSlotState(player >= 0 ? CPlayerSlotState.PLAYING : CPlayerSlotState.EMPTY);
					config.getPlayer(i).setTeam(player >= 0 ? player % teams : 100 + i);
				}
				MenuMapStart.shuffleStartLocations(config, slots, new Random(seed));
				final TreeSet<Integer> taken = new TreeSet<>();
				for (int i = 0; i < slots.length; i++) {
					taken.add(config.getPlayer(i).getStartLocationIndex());
				}
				assertEquals(slots.length, taken.size());
				for (int team = 0; team < teams; team++) {
					final int first = config.getPlayer((slots.length - (2 * teams)) + team).getStartLocationIndex();
					final int second = config.getPlayer((slots.length - teams) + team).getStartLocationIndex();
					assertEquals(first / 2, second / 2, teams + " teams of " + slots.length + " places, seed " + seed);
				}
			}
		}
	}
}

package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Plan;
import com.etheller.warsmash.parsers.jass.ai.ComputerAgainstComputerTest.Match;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Ordinary games of computer players on maps and with starts that are not ordinary. JAVA_TOOL_OPTIONS=
 * -Dai.unusual.minutes=10 plays each that long and prints what each player did; -Dai.unusual.case= only one of them,
 * -Dai.unusual.seed= with the races moved on, -Dai.unusual.rows=true every minute.
 */
public class UnusualMatchesTest {
	private static final float EDGE = 384 * 32;
	private static final float MIDDLE = EDGE / 2;

	enum Case {
		TWELVE_PLAYERS(12), TWENTY_FOUR_PLAYERS(24), UNEQUAL_TEAMS(6), ALLIES_AT_ONE_MINE(4), NO_MINE(4), NO_TREES(4),
		SMALL_ISLANDS(4), SLOPE(4), EDGE_OF_THE_MAP(4), NEIGHBOURS(4), FOUR_ON_A_MAP_FOR_TWO(4), POOR_MINES(4),
		CREEPS_ON_SECOND_PLACES(4), HANDICAP(4), EASY(4), HARD(4), MIXED_DIFFICULTIES(3), ONLY_A_HALL(4), ONE_WORKER(4),
		NOTHING(4), LIMITS(4), RANDOM_RACES(4);

		private final int players;

		Case(final int players) {
			this.players = players;
		}
	}

	static final class Unusual extends Plan {
		private final Case which;

		Unusual(final Case which) {
			super(which.players);
			this.which = which;
		}

		@Override
		int scale() {
			return this.which == Case.TWENTY_FOUR_PLAYERS ? 2 : 1;
		}

		@Override
		int team(final int player) {
			switch (this.which) {
			case UNEQUAL_TEAMS:
				return player == 0 ? 0 : player < 3 ? 1 : 2;
			case ALLIES_AT_ONE_MINE:
				return player / 2;
			default:
				return player;
			}
		}

		@Override
		AIDifficulty difficulty(final int player) {
			switch (this.which) {
			case EASY:
				return AIDifficulty.NEWBIE;
			case HARD:
				return AIDifficulty.INSANE;
			case MIXED_DIFFICULTIES:
				return AIDifficulty.VALUES[player];
			default:
				return AIDifficulty.NORMAL;
			}
		}

		@Override
		boolean randomRaces() {
			return this.which == Case.RANDOM_RACES;
		}

		private boolean inPairs() {
			return (this.which == Case.ALLIES_AT_ONE_MINE) || (this.which == Case.FOUR_ON_A_MAP_FOR_TWO);
		}

		/** The pairs west and east of the middle, one north and one south of their mine. */
		@Override
		float[] start(final int player, final float[] usual) {
			final int east = player / 2;
			final int north = player % 2;
			if (inPairs()) {
				return new float[] { MIDDLE + ((east == 0 ? -1 : 1) * 4000), MIDDLE + ((north == 0 ? -1 : 1) * 700) };
			}
			if (this.which == Case.NEIGHBOURS) {
				return new float[] { MIDDLE + ((east == 0 ? -1 : 1) * 4000), MIDDLE + ((north == 0 ? -1 : 1) * 450) };
			}
			if (this.which == Case.EDGE_OF_THE_MAP) {
				return new float[] { usual[0] < MIDDLE ? 300 : EDGE - 300, usual[1] };
			}
			return usual;
		}

		@Override
		float[] mine(final int player, final float[] usual) {
			final float west = player < 2 ? -1 : 1;
			final float south = (player % 2) == 0 ? -1 : 1;
			if (inPairs()) {
				return (player % 2) == 0 ? new float[] { MIDDLE + (west * 4000), MIDDLE } : null;
			}
			switch (this.which) {
			case NEIGHBOURS:
				return new float[] { MIDDLE + (west * 4000), MIDDLE + (south * 1250) };
			case EDGE_OF_THE_MAP:
				return new float[] { usual[0] < MIDDLE ? 300 : EDGE - 300,
						usual[1] < MIDDLE ? usual[1] - 200 : usual[1] + 200 };
			case NO_MINE:
				return player < 2 ? null : usual;
			default:
				return usual;
			}
		}

		@Override
		float[] secondMine(final int player, final float[] usual) {
			return (this.which == Case.FOUR_ON_A_MAP_FOR_TWO) && ((player % 2) == 1) ? null : usual;
		}

		@Override
		boolean creepsOnSecondPlaces() {
			return this.which == Case.CREEPS_ON_SECOND_PLACES;
		}

		@Override
		int gold() {
			return this.which == Case.POOR_MINES ? 100 : super.gold();
		}

		@Override
		boolean trees(final int player, final boolean left) {
			return this.which != Case.NO_TREES;
		}

		@Override
		boolean hall() {
			return (this.which != Case.ONE_WORKER) && (this.which != Case.NOTHING);
		}

		@Override
		int workers() {
			switch (this.which) {
			case ONE_WORKER:
				return 1;
			case ONLY_A_HALL:
			case NOTHING:
				return 0;
			default:
				return super.workers();
			}
		}

		@Override
		float island() {
			return 1100;
		}

		/** Bands across the towns that nothing can be built on, as on the ramps of a map. */
		@Override
		boolean unbuildable(final float x, final float y) {
			return (this.which == Case.SLOPE) && ((((int) y / 32) % 24) >= 12);
		}

		@Override
		float height(final float x, final float y) {
			return this.which == Case.SLOPE ? Math.abs(((y + 384) % 3072) - 1536) / 3 : 0;
		}

		@Override
		void prepare(final CPlayer player) {
			if (this.which == Case.HANDICAP) {
				player.setHandicap(0.5f);
			}
			if (this.which == Case.LIMITS) {
				player.setFoodCapCeiling(24);
				for (int i = 0; i < 4; i++) {
					final String race = String.valueOf((char) ('a' + i));
					player.setTechtreeMaxAllowed(War3ID.fromString(race + "Bar"), 1);
					player.setTechtreeMaxAllowed(War3ID.fromString(race + "Tow"), 0);
					player.setTechtreeMaxAllowed(War3ID.fromString(race + "Foo"), 2);
				}
			}
		}
	}

	/** What the start leaves no way out of, and a wave that meets the enemy next door before its own. */
	private static boolean isUnavoidable(final Case which, final String finding) {
		if (finding.contains("WAVE STANDS") && finding.endsWith(", fights")) {
			return true;
		}
		switch (which) {
		case NO_TREES:
			return finding.contains("IDLE") && finding.endsWith("job wood");
		case ALLIES_AT_ONE_MINE:
		case FOUR_ON_A_MAP_FOR_TWO:
		case NO_MINE:
		case POOR_MINES:
		case ONE_WORKER:
			// One hall, or one mine another took first, used up the gold of those who have to build on their mine.
			return finding.contains("GATHERS NOTHING") || finding.contains("IDLE cWor");
		default:
			return false;
		}
	}

	@Test
	void computersPlayOnWhereverTheyAre() throws Exception {
		final Integer minutes = Integer.getInteger("ai.unusual.minutes");
		final String only = System.getProperty("ai.unusual.case");
		final int seed = Integer.getInteger("ai.unusual.seed", 0);
		final List<String> findings = new ArrayList<>();
		for (final Case each : only == null ? Case.values() : new Case[] { Case.valueOf(only) }) {
			final Match match = new Match(
					AIPlayersWorld.planned(each == Case.SMALL_ISLANDS ? Ground.ISLANDS : Ground.OPEN, seed, new Unusual(each)),
					seed);
			match.play(minutes == null ? 2 : minutes);
			if (minutes != null) {
				match.findSlowSteps();
				match.findThoseWhoNeverAttack();
				match.print(each, Boolean.getBoolean("ai.unusual.rows"));
			}
			for (final String finding : match.findings) {
				if (!isUnavoidable(each, finding)) {
					findings.add(each + " " + finding);
				}
			}
		}
		assertEquals(List.of(), findings);
	}
}

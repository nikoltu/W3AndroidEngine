package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** The scores of computer players who play by themselves are what a script would count from the events of the game. */
class ComputerPlayersScoresTest {
	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH };
	private static final CPlayerScore[] COUNTED = { CPlayerScore.UNITS_TRAINED, CPlayerScore.STRUCT_BUILT,
			CPlayerScore.UNITS_KILLED, CPlayerScore.STRUCT_RAZED, CPlayerScore.HEROES_KILLED, CPlayerScore.MERCS_HIRED,
			CPlayerScore.UNIT_TOTAL };

	private static final class Tally extends CPlayerEvent {
		private final CSimulation game;
		private final JassGameEventsWar3 event;
		private final int[][] counted;

		private Tally(final CSimulation game, final CPlayer player, final JassGameEventsWar3 event,
				final int[][] counted) {
			super(null, player, null, event, null);
			this.game = game;
			this.event = event;
			this.counted = counted;
		}

		@Override
		public void fire(final CUnit unit, final TriggerExecutionScope scope) {
			final CommonTriggerExecutionScope said = (CommonTriggerExecutionScope) scope;
			switch (this.event) {
			case EVENT_PLAYER_UNIT_TRAIN_FINISH:
				gained(said.getTrainedUnit());
				break;
			case EVENT_PLAYER_UNIT_CONSTRUCT_FINISH:
				gained(said.getConstructedStructure());
				break;
			case EVENT_PLAYER_UNIT_SELL:
				gained(said.getSoldUnit());
				if (said.getSoldUnit().getHeroData() == null) {
					this.counted[said.getSoldUnit().getPlayerIndex()][5]++;
				}
				break;
			default:
				died(said.getDyingUnit(), said.getKillingUnit());
				break;
			}
		}

		private void gained(final CUnit unit) {
			final int[] mine = this.counted[unit.getPlayerIndex()];
			mine[unit.isBuilding() ? 1 : 0]++;
			mine[6] += cost(unit);
		}

		private void died(final CUnit unit, final CUnit killer) {
			if ((killer == null) || unit.isIllusion()
					|| this.game.getPlayer(killer.getPlayerIndex()).hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
				return;
			}
			final int[] mine = this.counted[killer.getPlayerIndex()];
			mine[unit.isBuilding() ? 3 : 2]++;
			mine[4] += unit.getHeroData() != null ? 1 : 0;
			mine[6] += cost(unit);
		}

		private static int cost(final CUnit unit) {
			final CUnitType type = unit.getUnitType();
			return type.getGoldCost() + type.getLumberCost();
		}
	}

	@ParameterizedTest
	@EnumSource(value = UnusualMatchesTest.Case.class, names = { "UNEQUAL_TEAMS", "TWENTY_FOUR_PLAYERS" })
	void theScoresAreWhatTheEventsSay(final UnusualMatchesTest.Case which) throws Exception {
		final boolean many = which == UnusualMatchesTest.Case.TWENTY_FOUR_PLAYERS;
		final AIPlayersWorld world = AIPlayersWorld.planned(Ground.OPEN, 0, new UnusualMatchesTest.Unusual(which));
		final CSimulation game = world.game;
		final int slots = game.getGameData().getMaxPlayers();
		final int[][] counted = new int[slots][COUNTED.length];
		for (int i = 0; i < slots; i++) {
			final CPlayer player = game.getPlayer(i);
			for (int j = 0; j < COUNTED.length; j++) {
				counted[i][j] = player.getScore(COUNTED[j]);
			}
			for (final JassGameEventsWar3 event : EVENTS) {
				player.addEvent(new Tally(game, player, event, counted));
			}
		}
		final int steps = (many ? 6 : 14) * 60 * 20;
		for (int i = 0; i < steps; i++) {
			game.update();
		}
		final int[] sums = new int[COUNTED.length];
		for (int i = 0; i < slots; i++) {
			final CPlayer player = game.getPlayer(i);
			for (int j = 0; j < COUNTED.length; j++) {
				assertEquals(counted[i][j], player.getScore(COUNTED[j]), COUNTED[j] + " of player " + i);
				sums[j] += counted[i][j];
			}
			assertEquals(player.getScore(CPlayerScore.GOLD_MINED_TOTAL), player.getScore(CPlayerScore.GOLD_MINED_UPKEEP)
					+ player.getScore(CPlayerScore.GOLD_LOST_UPKEEP));
			if ((i < (slots - 4)) && (player.getSlotState() == CPlayerSlotState.PLAYING)) {
				assertTrue(player.getScore(CPlayerScore.GOLD_MINED_TOTAL) > 0, "player " + i);
			}
		}
		assertTrue((sums[0] > 0) && (sums[1] > 0) && (sums[2] > 0));
	}
}

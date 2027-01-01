package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Plan;
import com.etheller.warsmash.parsers.jass.ai.ComputerAgainstComputerTest.Match;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * Teams of computer players, whose allies are beaten, leave or change sides, and starts that are not ordinary; each
 * also goes on from a saved game in its middle, step for step the same. JAVA_TOOL_OPTIONS= -Dai.teams.minutes=15 plays
 * each that long and prints what each player did, -Dai.teams.case= only one, -Dai.teams.seed= with the races moved on.
 */
class TeamsAndOddStartsTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int MOST_ORDERS = 30;
	private static final float MIDDLE = 384 * 16;

	enum Case {
		TWO_AGAINST_TWO(4), THREE_AGAINST_THREE(6), A_PERSON_AND_TWO_AGAINST_THREE(6), ALLY_BEATEN(4), ALLY_LEAVES(4),
		ALLY_HANDED_OVER(4), SHARED_UNITS(4), SIDES_CHANGE(4), NO_MINE(4), TWO_AT_ONE_PLACE(4), TWO_WORKERS(4),
		HALL_LATER(4), PLACED_UNITS(4), MUCH_GOLD(4), FOOD_20(4), FOOD_300(4), FORBIDDEN(4), ONE_TREE(4);

		private final int players;

		Case(final int players) {
			this.players = players;
		}

		private boolean inTeams() {
			return ordinal() <= SIDES_CHANGE.ordinal();
		}
	}

	private static final class Odd extends Plan {
		private final Case which;

		Odd(final Case which) {
			super(which.players);
			this.which = which;
		}

		@Override
		int team(final int player) {
			if (!this.which.inTeams()) {
				return player;
			}
			// The person is the last player.
			return this.which == Case.A_PERSON_AND_TWO_AGAINST_THREE ? (player == 5) || (player < 2) ? 0 : 1
					: player / (this.players / 2);
		}

		/** Allied towns side by side, one team in the west and one in the east. */
		@Override
		float[] start(final int player, final float[] usual) {
			if (this.which == Case.TWO_AT_ONE_PLACE) {
				return player == 1 ? new float[] { 4400, 2100 } : player == 0 ? new float[] { 4000, 2100 } : usual;
			}
			if (!this.which.inTeams()) {
				return usual;
			}
			int row = 0;
			for (int other = 0; other < player; other++) {
				row += team(other) == team(player) ? 1 : 0;
			}
			final float apart = 2600;
			return new float[] { MIDDLE + ((team(player) == 0 ? -1 : 1) * 4000),
					MIDDLE + ((row - (((this.players / 2) - 1) / 2f)) * apart) };
		}

		@Override
		float[] mine(final int player, final float[] usual) {
			if (this.which.inTeams()) {
				final float[] start = start(player, usual);
				return new float[] { start[0] + (team(player) == 0 ? -800 : 800), start[1] };
			}
			return (this.which == Case.NO_MINE) && (player < 2) ? null
					: (this.which == Case.TWO_AT_ONE_PLACE) && (player == 1) ? null : usual;
		}

		@Override
		boolean trees(final int player, final boolean left) {
			return this.which != Case.ONE_TREE;
		}

		@Override
		boolean hall() {
			return this.which != Case.HALL_LATER;
		}

		@Override
		int workers() {
			return this.which == Case.TWO_WORKERS ? 2 : super.workers();
		}

		@Override
		void prepare(final CPlayer player) {
			if (this.which == Case.FOOD_20) {
				player.setFoodCapCeiling(20);
			}
			if (this.which == Case.FOOD_300) {
				player.setFoodCapCeiling(300);
			}
			if (this.which == Case.FORBIDDEN) {
				for (int race = 0; race < 4; race++) {
					for (final String name : new String[] { "Alt", "Mil", "Ha2", "Far" }) {
						player.setTechtreeMaxAllowed(War3ID.fromString((char) ('a' + race) + name), 0);
					}
				}
			}
		}
	}

	private static AIPlayersWorld world(final Case which, final int seed) throws Exception {
		return AIPlayersWorld.planned(Ground.OPEN, seed, new Odd(which),
				which == Case.A_PERSON_AND_TWO_AGAINST_THREE ? 1 : 0);
	}

	private static void ally(final CSimulation game, final int one, final int other, final boolean friends) {
		for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
				CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_VISION }) {
			game.getPlayer(one).setAlliance(game.getPlayer(other), type, friends);
			game.getPlayer(other).setAlliance(game.getPlayer(one), type, friends);
		}
	}

	private static List<CUnit> own(final CSimulation game, final int player) {
		final List<CUnit> own = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			if (!unit.isDead() && (unit.getPlayerIndex() == player)) {
				own.add(unit);
			}
		}
		return own;
	}

	/** What the map does before the step that follows this many; the same for the saved game and the one that was not. */
	private static void happens(final Case which, final AIPlayersWorld world, final int seed, final int step, final int change) {
		final CSimulation game = world.game;
		if (step == 0) {
			final Odd plan = new Odd(which);
			for (int one = 0; one < which.players; one++) {
				for (int other = one + 1; other < which.players; other++) {
					if (plan.team(one) == plan.team(other)) {
						ally(game, one, other, true);
					}
				}
			}
			for (int player = 0; player < which.players; player++) {
				if (which == Case.MUCH_GOLD) {
					game.getPlayer(player).setGold(200000);
					game.getPlayer(player).setLumber(200000);
				}
				final float[] start = plan.start(player, world.start(player));
				if (which == Case.ONE_TREE) {
					if (player == 0) {
						world.tree(start[0] + 64, start[1] + 768);
					}
				}
				if (which == Case.PLACED_UNITS) {
					for (int i = 0; i < 18; i++) {
						game.createUnit(AIPlayersWorld.id(world.raceOf(seed, player), i < 9 ? "Foo" : i < 16 ? "Sho" : i < 17 ? "Bar" : "Tow"),
								player, start[0] + (((i % 6) - 3) * 128), start[1] + 640 + ((i / 6) * 192), 270);
					}
				}
			}
		}
		if ((which == Case.HALL_LATER) && (step == (change / 2))) {
			for (int player = 0; player < which.players; player++) {
				final float[] start = world.start(player);
				game.getPlayer(player).setUnitFoodMade(game.createUnit(AIPlayersWorld.id(world.raceOf(seed, player), "Hal"), player,
						Math.round(start[0] / 64) * 64, Math.round(start[1] / 64) * 64, 270), 11);
			}
		}
		if ((which == Case.SIDES_CHANGE) && (step >= change) && (((step - change) % (2 * MINUTE)) == 0)) {
			final boolean turned = (((step - change) / (2 * MINUTE)) % 2) == 0;
			ally(game, 0, 1, !turned);
			ally(game, 2, 3, !turned);
			ally(game, 0, 2, turned);
			ally(game, 1, 3, turned);
		}
		if (step != change) {
			return;
		}
		if (which == Case.ALLY_BEATEN) {
			for (final CUnit unit : own(game, 1)) {
				unit.setLife(game, 0);
			}
		}
		if (which == Case.ALLY_LEAVES) {
			game.getPlayer(1).setSlotState(CPlayerSlotState.LEFT);
			for (final CUnit unit : own(game, 1)) {
				if (!unit.isHidden()) {
					unit.setPlayerIndex(game, AIPlayersWorld.SLOTS - 1, false);
				}
			}
		}
		if (which == Case.ALLY_HANDED_OVER) {
			for (final CUnit unit : own(game, 1)) {
				if (!unit.isHidden()) {
					unit.setPlayerIndex(game, 0, true);
				}
			}
		}
		if (which == Case.SHARED_UNITS) {
			for (int player = 0; player < 4; player++) {
				final CPlayer other = game.getPlayer(player ^ 1);
				game.getPlayer(player).setAlliance(other, CAllianceType.SHARED_CONTROL, true);
				game.getPlayer(player).setAlliance(other, CAllianceType.SHARED_ADVANCED_CONTROL, true);
			}
		}
	}

	private static final class Run {
		private final Case which;
		private final int seed;
		private final int change;
		private final int savedAt;
		private final AIPlayersWorld whole;
		private AIPlayersWorld loaded;
		private final Match match;
		private final Map<CUnit, COrder> orders = new HashMap<>();
		private final Map<CUnit, Integer> counts = new HashMap<>();
		private boolean parted;

		Run(final Case which, final int seed, final int minutes) throws Exception {
			this.which = which;
			this.seed = seed;
			this.change = (minutes * MINUTE) / 2;
			// Three seconds after the change, while everybody still answers it.
			this.savedAt = this.change + (3 * SECOND);
			this.whole = world(which, seed);
			this.match = new Match(this.whole, seed);
			this.match.beforeStep = this::beforeStep;
		}

		private void beforeStep() {
			final int step = this.whole.game.getGameTurnTick();
			if (step == this.savedAt) {
				save();
			}
			if ((this.loaded != null) && !this.parted) {
				if (((step % SECOND) == 0) && (SimulationChecksum.compute(this.whole.game) != SimulationChecksum
						.compute(this.loaded.game))) {
					final List<String> expected = ComputerPlayersSaveTest.unitsOf(this.whole.game);
					final List<String> found = ComputerPlayersSaveTest.unitsOf(this.loaded.game);
					final List<String> both = new ArrayList<>(expected);
					expected.removeAll(found);
					found.removeAll(both);
					this.match.findings.add("SAVED GAME PARTS after " + (step - this.savedAt) + " steps: " + expected
							+ " but loaded " + found);
					this.parted = true;
				}
				else {
					happens(this.which, this.loaded, this.seed, step, this.change);
					this.loaded.game.update();
				}
			}
			happens(this.which, this.whole, this.seed, step, this.change);
			countOrders(step);
		}

		private void save() {
			try {
				this.loaded = world(this.which, this.seed);
				ComputerPlayersSaveTest.load(this.whole.game, this.whole.ai.toArray(new JassAIEnvironment[0]), new Object[0],
						this.loaded.game, this.loaded.ai.toArray(new JassAIEnvironment[0]), new Object[0]);
			}
			catch (final Exception exc) {
				throw new IllegalStateException(exc);
			}
		}

		private void countOrders(final int step) {
			if ((step % MINUTE) == 0) {
				this.counts.clear();
			}
			for (final CUnit unit : this.whole.game.getUnits()) {
				final COrder order = unit.getCurrentOrder();
				if (unit.isDead() || unit.isBuilding() || (unit.getPlayerIndex() >= this.which.players) || (order == null)
						|| (order == this.orders.put(unit, order))) {
					continue;
				}
				if (this.counts.merge(unit, 1, Integer::sum) == MOST_ORDERS) {
					this.match.findings.add((step / MINUTE) + ":" + ((step / SECOND) % 60) + " ORDERS of " + unit.getTypeId() + " #"
							+ unit.getHandleId() + " of player " + unit.getPlayerIndex() + " last " + order.getOrderId());
				}
			}
		}
	}

	/** What the start or the change leaves no way out of. */
	private static boolean isUnavoidable(final Case which, final String finding) {
		switch (which) {
		case ONE_TREE:
			return finding.contains("IDLE") && finding.endsWith("job wood");
		case NO_MINE:
		case TWO_AT_ONE_PLACE:
		case HALL_LATER:
			// Those who have to build on their mine have none, or paid for a hall of their own with the gold for it.
			return finding.contains("GATHERS NOTHING") || finding.contains("IDLE cWor");
		case ALLY_LEAVES:
			return finding.contains("IDLE") && finding.contains("of player 1 ");
		case ALLY_HANDED_OVER:
			// The few who were inside the mine have no town left; those who build on their mine got one they cannot use.
			return finding.contains("IDLE") && (finding.contains("of player 1 ") || finding.contains("IDLE cWor"));
		default:
			return false;
		}
	}

	@Test
	void theyPlayOnAndSoDoesTheirSavedGame() throws Exception {
		final Integer minutes = Integer.getInteger("ai.teams.minutes");
		final String only = System.getProperty("ai.teams.case");
		final int seed = Integer.getInteger("ai.teams.seed", 0);
		final List<String> findings = new ArrayList<>();
		for (final Case each : only == null ? Case.values() : new Case[] { Case.valueOf(only) }) {
			final Run run = new Run(each, seed, minutes == null ? 4 : minutes);
			run.match.play(minutes == null ? 4 : minutes);
			SimulationChecksum.gameClosed(run.loaded.game);
			if (minutes != null) {
				run.match.findThoseWhoNeverAttack();
				run.match.print(each, false);
			}
			for (final String finding : run.match.findings) {
				if (!isUnavoidable(each, finding)) {
					findings.add(each + " " + finding);
				}
			}
		}
		assertEquals(List.of(), findings);
	}
}

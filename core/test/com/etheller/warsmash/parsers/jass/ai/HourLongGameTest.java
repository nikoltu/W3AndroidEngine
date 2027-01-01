package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * An hour of four computer players, one of each race, against each other and the creeps, with one blow after the other;
 * the seed says which race each of them hits. Nobody stands still with money, forgets units, leaves a building
 * unfinished or gives one order for ever.
 */
class HourLongGameTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int MINUTES = 60;
	private static final int PLAYERS = 4;
	private static final int CREEPS = 12;
	private static final int LOOK = SECOND;
	private static final int PATIENCE = 4 * MINUTE;
	private static final int MOST_ORDERS = 28;

	private static final class Seen {
		private COrder order;
		private int orders;
		private int minute;
		private float x;
		private float y;
		private int still;
		private int hidden;
		private int unfinished;
		private float progress;
	}

	private final Map<CUnit, Seen> seen = new IdentityHashMap<>();
	private final List<String> findings = new ArrayList<>();
	private final String[] signature = new String[PLAYERS];
	private final int[] quiet = new int[PLAYERS];
	private AIPlayersWorld world;
	private int seed;

	@ParameterizedTest
	@CsvSource({ "0,OPEN,NORMAL", "7,GAPS,INSANE", "5,CLIFF,INSANE" })
	void goesOn(final int seed, final Ground ground, final AIDifficulty difficulty) throws Exception {
		this.seed = seed;
		this.world = AIPlayersWorld.even(ground, seed, difficulty);
		for (int step = 1; step <= (MINUTES * MINUTE); step++) {
			if ((step % SECOND) == 0) {
				happens(step / SECOND);
			}
			this.world.game.update();
			countOrders(step);
			if ((step % LOOK) == 0) {
				look(step);
			}
		}
		for (int player = 0; player < PLAYERS; player++) {
			assertEquals(0, this.world.ai.get(player).errors());
		}
		assertEquals(List.of(), this.findings);
	}

	/** By the second of the game; a blow hits the player of its number, whose race the seed turns. */
	private void happens(final int second) {
		if ((second % 60) != 0) {
			return;
		}
		final int minute = second / 60;
		switch (minute) {
		case 1:
			// the first and the third help each other
			ally(0, 2);
			break;
		case 12:
			kill(own(0, "Hal", "Ha2").subList(0, Math.min(1, own(0, "Hal", "Ha2").size())));
			break;
		case 14:
			for (final AITown town : ai(1).towns) {
				if (town.getMine() != null && AITowns.townHasHall(ai(1), town.getId())) {
					town.getMine().getGoldMineData().setGold(100);
				}
			}
			break;
		case 17:
			kill(own(2, "Wor"));
			break;
		case 20:
			raid(2, 10);
			break;
		case 23:
			for (int i = 0; i < 40; i++) {
				if (player(3).getFoodUsed() < 90) {
					make(3, "Foo", i);
				}
			}
			break;
		case 30:
			player(1).setGold(8000);
			player(1).setLumber(5000);
			player(2).setGold(0);
			player(2).setLumber(0);
			break;
		case 33:
			for (int i = 0; i < 6; i++) {
				make(0, i < 3 ? "Wor" : "Sho", i);
			}
			player(0).setTechResearchedByScript(this.world.game,
					War3ID.fromString("R" + AIPlayersWorld.race(this.seed, 0) + "01"), 3);
			for (final CUnit unit : own(1, "Foo", "Tow")) {
				unit.setPlayerIndex(this.world.game, AIPlayersWorld.SLOTS - 1, true);
			}
			break;
		case 36:
			kill(own(3, "Bar", "Alt", "Mil"));
			break;
		case 40:
			for (int player = 0; player < PLAYERS; player++) {
				raid(player, 6);
			}
			break;
		case 44:
			for (final CUnit unit : new ArrayList<>(this.world.game.getUnits())) {
				if (unit.getTypeId().equals(War3ID.fromString("xMin")) && (unit.getGoldMineData() != null)) {
					unit.getGoldMineData().setGold(Math.min(unit.getGoldMineData().getGold(), 1500));
				}
			}
			break;
		case 50:
			for (int player = 0; player < PLAYERS; player++) {
				player(player).setGold(player(player).getGold() + 3000);
				player(player).setLumber(player(player).getLumber() + 1500);
			}
			break;
		default:
			break;
		}
		if ((minute >= 25) && (minute <= 35)) {
			kill(own(3, "Her"));
		}
	}

	private void ally(final int one, final int other) {
		for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
				CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_VISION }) {
			player(one).setAlliance(player(other), type, true);
			player(other).setAlliance(player(one), type, true);
		}
	}

	private void raid(final int player, final int count) {
		final float[] start = this.world.start(player);
		final float side = start[0] < 6144 ? 1 : -1;
		for (int i = 0; i < count; i++) {
			this.world.game.createUnit(War3ID.fromString((i % 2) == 0 ? "xCre" : "xCrs"), CREEPS, start[0] + (side * 700),
					start[1] + ((i - 3) * 64), 0);
		}
	}

	private void make(final int player, final String name, final int number) {
		final float[] start = this.world.start(player);
		final float side = start[0] < 6144 ? 1 : -1;
		this.world.game.createUnit(id(player, name), player, start[0] + (side * (1300 + ((number / 8) * 64))),
				start[1] + (((number % 8) - 4) * 64), 0);
	}

	private void kill(final List<CUnit> units) {
		for (final CUnit unit : new ArrayList<>(units)) {
			unit.setLife(this.world.game, 0);
		}
	}

	private void countOrders(final int step) {
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.isDead() || unit.isBuilding() || (unit.getPlayerIndex() >= PLAYERS)) {
				continue;
			}
			final Seen state = this.seen.computeIfAbsent(unit, (key) -> new Seen());
			if ((step / MINUTE) != state.minute) {
				state.minute = step / MINUTE;
				state.orders = 0;
			}
			final COrder order = unit.getCurrentOrder();
			if ((order != null) && (order != state.order) && !isSpell(order) && (++state.orders == MOST_ORDERS)
					&& !isShutIn(unit)) {
				find(step, unit, "ORDERS last " + order.getOrderId() + " " + unit.getCurrentBehavior().getClass().getSimpleName());
			}
			state.order = order;
		}
	}

	/** The spells of the made-up heroes have no cooldown from their second level on. */
	private static boolean isSpell(final COrder order) {
		return (order.getOrderId() == OrderIds.divineshield) || (order.getOrderId() == OrderIds.waterelemental);
	}

	/** Between buildings of the town that leave no way out: orders end where they are given. */
	private boolean isShutIn(final CUnit unit) {
		final float[] start = this.world.start(unit.getPlayerIndex());
		return !this.world.game.canWalkNear(unit, start[0], start[1], 700);
	}

	/**
	 * No other place is looked for once the mine is gone as well (AIBuildingSiteTest, theFirstTownsHallGoesBackToItsPlace);
	 * whether the original does is not measured.
	 */
	private boolean isStartPlaceBuiltOver(final int player) {
		final AITown town = ai(player).towns.get(0);
		if (town.getMine() != null) {
			return false;
		}
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.isBuilding() && !unit.isDead() && (Math.hypot(unit.getX() - town.getX(), unit.getY() - town.getY()) < 256)) {
				return true;
			}
		}
		return false;
	}

	private void look(final int step) {
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.isDead() || (unit.getPlayerIndex() >= PLAYERS)) {
				continue;
			}
			final Seen state = this.seen.computeIfAbsent(unit, (key) -> new Seen());
			if (unit.isBuilding()) {
				if (unit.isConstructing() && (unit.getConstructionProgress() == state.progress)) {
					state.unfinished += LOOK;
					if ((state.unfinished == PATIENCE) && !own(unit.getPlayerIndex(), "Wor").isEmpty()) {
						find(step, unit, "UNFINISHED upgrading " + unit.isUpgrading() + " paused " + unit.isConstructingPaused() + " worker " + unit.getWorker());
					}
				}
				else {
					state.unfinished = 0;
				}
				state.progress = unit.getConstructionProgress();
				continue;
			}
			final AIController ai = ai(unit.getPlayerIndex());
			state.hidden = unit.isLoaded() && !AIUnits.isWorkerType(unit) ? state.hidden + LOOK : 0;
			if (state.hidden == PATIENCE) {
				find(step, unit, "ABOARD");
			}
			final boolean idle = AIUnits.isIdle(unit) && !unit.isHidden();
			final boolean moved = Math.hypot(unit.getX() - state.x, unit.getY() - state.y) > 64;
			if (moved || !idle) {
				state.x = unit.getX();
				state.y = unit.getY();
				state.still = 0;
			}
			else {
				state.still += LOOK;
			}
			final CPlayer player = player(unit.getPlayerIndex());
			if (AIUnits.isWorkerType(unit)) {
				if ((state.still == PATIENCE) && (own(unit.getPlayerIndex(), "Wor").size() <= (5 * AITowns.getMinesOwned(ai)))) {
					find(step, unit, "IDLE WORKER of " + own(unit.getPlayerIndex(), "Wor").size() + " job " + (ai.harvestJobs.get(unit) == null ? "none" : ai.harvestJobs.get(unit)[0] + "/" + ai.harvestJobs.get(unit)[1]) + " mines " + AITowns.getMinesOwned(ai) + " gold " + player.getGold() + " wood " + player.getLumber());
				}
			}
			else if ((state.still == PATIENCE) && !unit.getTypeId().equals(War3ID.fromString("nzep")) && !nearOwnBuilding(unit)) {
				find(step, unit, "FORGOTTEN member " + ai.attackCaptain.isMember(unit) + " def " + ai.defenseCaptain.isMember(unit) + " goal " + ai.attackCaptain.hasGoal());
			}
		}
		for (int player = 0; player < PLAYERS; player++) {
			int newest = 0;
			float work = 0;
			for (final CUnit unit : this.world.game.getUnits()) {
				if (!unit.isDead() && (unit.getPlayerIndex() == player)) {
					newest = Math.max(newest, unit.getHandleId());
					work += unit.getConstructionProgress();
				}
			}
			final String now = newest + " " + work;
			if (now.equals(this.signature[player]) && (player(player).getGold() > 1000) && (player(player).getLumber() > 400)
					&& own(player, "Hal", "Ha2").isEmpty() && !own(player, "Wor").isEmpty()
					&& !isStartPlaceBuiltOver(player)) {
				this.quiet[player] += LOOK;
				if (this.quiet[player] == PATIENCE) {
					this.findings.add((step / MINUTE) + " min: STANDS STILL " + line(player));
				}
			}
			else {
				this.quiet[player] = 0;
			}
			this.signature[player] = now;
		}
	}

	/** True as well where its player has none left. */
	private boolean nearOwnBuilding(final CUnit unit) {
		boolean any = false;
		for (final CUnit other : this.world.game.getUnits()) {
			if (other.isBuilding() && !other.isDead() && (other.getPlayerIndex() == unit.getPlayerIndex())) {
				any = true;
				if (Math.hypot(other.getX() - unit.getX(), other.getY() - unit.getY()) < 1500) {
					return true;
				}
			}
		}
		return !any;
	}

	private void find(final int step, final CUnit unit, final String what) {
		this.findings.add((step / MINUTE) + "." + ((step % MINUTE) / (MINUTE / 10)) + " min: " + unit.getTypeId() + " #" + unit.getHandleId() + " of "
				+ unit.getPlayerIndex() + " at " + (int) unit.getX() + "," + (int) unit.getY() + " " + what);
	}

	private String line(final int player) {
		final Map<String, Integer> have = new TreeMap<>();
		int idle = 0;
		for (final CUnit unit : this.world.game.getUnits()) {
			if (!unit.isDead() && (unit.getPlayerIndex() == player)) {
				have.merge(unit.getTypeId().toString().substring(1) + (unit.isConstructing() ? "*" : ""), 1, Integer::sum);
				idle += AIUnits.isWorkerType(unit) && AIUnits.isIdle(unit) && !unit.isHidden() ? 1 : 0;
			}
		}
		return AIPlayersWorld.race(this.seed, player) + " p" + player + " gold " + player(player).getGold() + " wood "
				+ player(player).getLumber() + " food " + player(player).getFoodUsed() + "/" + player(player).getFoodCap() + " mines "
				+ AITowns.getMinesOwned(ai(player)) + " idle " + idle + " " + have;
	}

	private AIController ai(final int player) {
		return this.world.ai.get(player).getController();
	}

	private CPlayer player(final int player) {
		return this.world.game.getPlayer(player);
	}

	private War3ID id(final int player, final String name) {
		return AIPlayersWorld.id(AIPlayersWorld.race(this.seed, player), name);
	}

	private List<CUnit> own(final int player, final String... names) {
		final List<CUnit> units = new ArrayList<>();
		for (final CUnit unit : this.world.game.getUnits()) {
			for (final String name : names) {
				if (!unit.isDead() && (unit.getPlayerIndex() == player) && unit.getTypeId().equals(id(player, name))) {
					units.add(unit);
				}
			}
		}
		return units;
	}
}

package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;

/**
 * Four computer players of one difficulty, one of each race, against each other on made-up maps, and what each did
 * minute by minute. JAVA_TOOL_OPTIONS=-Dai.match.minutes=15 plays all maps, each four times so that every race has
 * every place; -Dai.match.ground= and -Dai.match.seed= only one of them, -Dai.match.rows=true prints every minute.
 */
public class ComputerAgainstComputerTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int STUCK = 10 * SECOND;
	private static final int STUCK_FOR_GOOD = 60 * SECOND;
	/** Longer than the Acolytes for a second mine wait until it is haunted. */
	private static final int IDLE_FOR_GOOD = 120 * SECOND;
	private static final int WAVE_UNDER_WAY = 90 * SECOND;
	private static final int LONG_AT_HOME = 5 * MINUTE;
	private static final float AT_HOME = 1500;
	private static final int REFUSED_OFTEN = 3;
	private static final int ORDERED_IN_VAIN = 20;
	private static final int MOST_AVERAGE_MILLISECONDS = 10;
	private static final int MOST_MILLISECONDS = 200;
	private static final Ground[] GROUNDS = { Ground.OPEN, Ground.TURNED, Ground.NEAR_MINES, Ground.FAR_MINES,
			Ground.NEAR_TREES, Ground.CLIFF, Ground.LAKE, Ground.GAPS };

	/** What one player did in one minute, or in the whole game. */
	static final class Row {
		int gold;
		int lumber;
		private int idle;
		private int stuck;
		int waves;
		int workers;
		int army;
		private int goldLeft;
		private int lumberLeft;
		private int neverLeft;
		private final Map<String, Integer> refused = new TreeMap<>();

		private String text() {
			return String.format("%6d %6d %5d %7.1f %5d %5d %5d %5d %6d %6d  %s", this.gold, this.lumber, this.workers,
					this.idle / 60f, this.stuck, this.army, this.neverLeft, this.waves, this.goldLeft,
					this.lumberLeft, this.refused);
		}
	}

	private static final class Seen {
		private float x;
		private float y;
		private float load;
		private int since;
		private int idleSince;
		private int born;
		private float farthest;
		private COrder order;
		private float orderX;
		private float orderY;
		private int sameOrders;
	}

	static final class Side {
		final List<Row> rows = new ArrayList<>();
		private final Map<String, Integer> lostSites = new TreeMap<>();
		private Row row = new Row();
		private int gold;
		private int lumber;
		private List<AIBuildJob> jobs = new ArrayList<>();
		private boolean hadGoal;
		private int waveStart;
		private float waveX;
		private float waveY;
	}

	static final class Match {
		private final AIPlayersWorld world;
		final CSimulation game;
		final Side[] sides;
		private final Map<CUnit, Seen> seen = new IdentityHashMap<>();
		final List<String> findings = new ArrayList<>();
		/** What happens on the map before each step; null for nothing. */
		Runnable beforeStep;
		private final int seed;
		private long time;
		private long worst;
		private int worstStep;

		private Match(final Ground ground, final int seed) throws Exception {
			this(AIPlayersWorld.even(ground, seed, AIDifficulty.NORMAL), seed);
		}

		Match(final AIPlayersWorld world, final int seed) {
			this.world = world;
			this.sides = new Side[world.ai.size()];
			this.game = this.world.game;
			this.seed = seed;
			for (int i = 0; i < this.sides.length; i++) {
				this.sides[i] = new Side();
			}
			this.world.asked = this::produced;
		}

		private AIController ai(final int player) {
			return this.world.ai.get(player).getController();
		}

		private void find(final String what) {
			final int step = this.game.getGameTurnTick();
			this.findings.add((step / MINUTE) + ":" + String.format("%02d", (step / SECOND) % 60) + " " + what);
		}

		String name(final int player) {
			return "player " + player + " (" + this.world.raceOf(this.seed, player) + ")";
		}

		private void produced(final int player, final int typeId, final boolean answer) {
			final AIController ai = ai(player);
			final CUnitType type = this.game.getUnitData().getUnitType(new War3ID(typeId));
			// A hall that grows is no worker's work, and waits while it trains.
			if (answer || !AIConstruction.canBeBuiltByUs(ai, type)) {
				return;
			}
			this.sides[player].row.refused.merge(why(ai, type), 1, Integer::sum);
		}

		private static String why(final AIController ai, final CUnitType type) {
			if (!AIProduction.requirementsMet(ai, type)) {
				return "requirements";
			}
			if (!ai.buildJobs.isEmpty()) {
				return "builder under way";
			}
			final AITown town = AITowns.getTown(ai, 0);
			if (AIConstruction.findBuilder(ai, type, town.getCenterX(), town.getCenterY(), 0, false) == null) {
				return "no free worker";
			}
			return "no place";
		}

		void play(final int minutes) {
			for (int step = 1; step <= (minutes * MINUTE); step++) {
				if (this.beforeStep != null) {
					this.beforeStep.run();
				}
				final long before = System.nanoTime();
				this.game.update();
				final long took = System.nanoTime() - before;
				this.time += took;
				// The first minute is slow because the code is not compiled yet.
				if ((took > this.worst) && (step > MINUTE)) {
					this.worst = took;
					this.worstStep = step;
				}
				if ((step % SECOND) != 0) {
					continue;
				}
				for (final CUnit unit : this.game.getUnits()) {
					if (!unit.isDead() && !unit.isBuilding() && (unit.getPlayerIndex() < this.sides.length)) {
						watch(unit, step);
					}
				}
				for (int player = 0; player < this.sides.length; player++) {
					watchSites(player);
					watchWave(player, step);
					if ((step % MINUTE) == 0) {
						endMinute(player, step);
					}
				}
			}
			for (int player = 0; player < this.sides.length; player++) {
				assertEquals(0, this.world.ai.get(player).errors(), "errors in the script of " + name(player));
				final String who = name(player);
				this.sides[player].lostSites.forEach((site, times) -> {
					if (times >= REFUSED_OFTEN) {
						find(who + " BUILDS IN VAIN " + times + " times " + site);
					}
				});
			}
			SimulationChecksum.gameClosed(this.game);
		}

		private void watch(final CUnit unit, final int step) {
			Seen state = this.seen.get(unit);
			if (state == null) {
				state = new Seen();
				state.born = step;
				state.since = step;
				state.idleSince = step;
				this.seen.put(unit, state);
			}
			final Side side = this.sides[unit.getPlayerIndex()];
			final AITown home = AITowns.getTown(ai(unit.getPlayerIndex()), 0);
			state.farthest = Math.max(state.farthest,
					AIUnits.distance(home.getX(), home.getY(), unit.getX(), unit.getY()));
			watchOrder(unit, state);
			if (!AIUnits.isWorkerType(unit)) {
				return;
			}
			final CAbilityHarvest harvest = unit.getFirstAbilityOfType(CAbilityHarvest.class);
			final float load = harvest == null ? 0 : harvest.getCarriedResourceAmount();
			final boolean idle = AIUnits.isIdle(unit) && !unit.isHidden();
			if (idle) {
				side.row.idle++;
				if ((step - state.idleSince) == IDLE_FOR_GOOD) {
					find("IDLE " + describe(unit));
				}
			}
			else {
				state.idleSince = step;
			}
			final boolean under = (unit.getCurrentBehavior() instanceof CBehaviorMove)
					|| ((harvest != null) && ((unit.getCurrentBehavior() instanceof CBehaviorHarvest)
							|| (unit.getCurrentBehavior() instanceof CBehaviorReturnResources)));
			if (!under || unit.isHidden() || (state.load != load)
					|| (AIUnits.distance(state.x, state.y, unit.getX(), unit.getY()) > 8)) {
				state.since = step;
				state.x = unit.getX();
				state.y = unit.getY();
				state.load = load;
				return;
			}
			if ((step - state.since) == STUCK) {
				side.row.stuck++;
			}
			if ((step - state.since) == STUCK_FOR_GOOD) {
				find("STUCK " + describe(unit));
			}
		}

		private void watchOrder(final CUnit unit, final Seen state) {
			final COrder order = unit.getCurrentOrder();
			if ((order == null) || (order == state.order)) {
				return;
			}
			final boolean same = (state.order != null) && (state.order.getOrderId() == order.getOrderId())
					&& (state.order.getTarget(this.game) == order.getTarget(this.game))
					&& (AIUnits.distance(state.orderX, state.orderY, unit.getX(), unit.getY()) < 16);
			state.sameOrders = same ? state.sameOrders + 1 : 0;
			state.order = order;
			state.orderX = unit.getX();
			state.orderY = unit.getY();
			if (state.sameOrders == ORDERED_IN_VAIN) {
				find("ORDERED IN VAIN " + describe(unit));
			}
		}

		private String describe(final CUnit unit) {
			final COrder order = unit.getCurrentOrder();
			final int[] job = ai(unit.getPlayerIndex()).harvestJobs.get(unit);
			return unit.getTypeId() + " #" + unit.getHandleId() + " of " + name(unit.getPlayerIndex()) + " at "
					+ (int) unit.getX() + "," + (int) unit.getY() + " with order "
					+ (order == null ? "none" : String.valueOf(order.getOrderId())) + ", "
					+ (unit.getCurrentBehavior() == null ? "nothing" : unit.getCurrentBehavior().getClass().getSimpleName())
					+ ", job " + (job == null ? "none" : job[0] == AIHarvest.GOLD ? "gold" : "wood")
					+ (ai(unit.getPlayerIndex()).attackCaptain.isMember(unit) ? ", in the attack group" : "");
		}

		private void watchSites(final int player) {
			final AIController ai = ai(player);
			final Side side = this.sides[player];
			for (final AIBuildJob job : side.jobs) {
				if (!ai.buildJobs.contains(job) && !AIConstruction.isLaidDown(ai, job)) {
					final boolean dead = !ai.isOurs(job.getWorker()) || job.getWorker().isDead();
					side.row.refused.merge(dead ? "builder died" : "gave up", 1, Integer::sum);
					if (!dead) {
						side.lostSites.merge(job.getTypeId() + " at " + (int) job.getX() + "," + (int) job.getY(), 1,
								Integer::sum);
					}
				}
			}
			side.jobs = new ArrayList<>(ai.buildJobs);
		}

		private void watchWave(final int player, final int step) {
			final AICaptain captain = ai(player).attackCaptain;
			final Side side = this.sides[player];
			if (!captain.hasGoal() || captain.getMembers().isEmpty()) {
				side.hadGoal = false;
				return;
			}
			float x = 0;
			float y = 0;
			for (final CUnit unit : captain.getMembers()) {
				x += unit.getX() / captain.getMembers().size();
				y += unit.getY() / captain.getMembers().size();
			}
			if (!side.hadGoal) {
				side.hadGoal = true;
				side.row.waves++;
				side.waveStart = step;
				side.waveX = x;
				side.waveY = y;
			}
			else if (((step - side.waveStart) == WAVE_UNDER_WAY)
					&& (AIUnits.distance(x, y, side.waveX, side.waveY) < 300)) {
				find("WAVE STANDS of " + name(player) + " with " + captain.getMembers().size() + " units at " + (int) x + ","
						+ (int) y + (captain.getFightTarget() != null ? ", fights" : ""));
			}
		}

		private void endMinute(final int player, final int step) {
			final Side side = this.sides[player];
			final CPlayer gathered = this.game.getPlayer(player);
			final int gold = gathered.getScore(CPlayerScore.GOLD_MINED_TOTAL);
			final int lumber = gathered.getScore(CPlayerScore.LUMBER_TOTAL);
			side.row.gold = gold - side.gold;
			side.row.lumber = lumber - side.lumber;
			side.gold = gold;
			side.row.goldLeft = gathered.getGold();
			side.row.lumberLeft = gathered.getLumber();
			side.lumber = lumber;
			boolean hall = false;
			for (final CUnit unit : this.game.getUnits()) {
				if (unit.isDead() || (unit.getPlayerIndex() != player)) {
					continue;
				}
				hall |= String.valueOf(unit.getTypeId()).matches(".Ha[l2]");
				if (unit.isBuilding()) {
					continue;
				}
				if (AIUnits.isWorkerType(unit)) {
					side.row.workers++;
					continue;
				}
				side.row.army++;
				final Seen state = this.seen.get(unit);
				if ((state != null) && ((step - state.born) >= LONG_AT_HOME) && (state.farthest < AT_HOME)) {
					side.row.neverLeft++;
				}
			}
			// One race first has to build on its mine.
			if ((step > MINUTE) && hall && (side.row.workers > 0) && (side.row.gold == 0) && (side.row.lumber == 0)) {
				find("GATHERS NOTHING: " + name(player));
			}
			side.rows.add(side.row);
			side.row = new Row();
		}

		void findSlowSteps() {
			final double average = this.time / 1e6 / this.game.getGameTurnTick();
			if ((average > MOST_AVERAGE_MILLISECONDS) || (this.worst > (MOST_MILLISECONDS * 1000000L))) {
				find("SLOW: " + average + " ms a step, " + (this.worst / 1000000) + " ms step " + this.worstStep);
			}
		}

		void findThoseWhoNeverAttack() {
			for (int player = 0; player < this.sides.length; player++) {
				final List<Row> rows = this.sides[player].rows;
				int waves = 0;
				for (final Row row : rows) {
					waves += row.waves;
				}
				if ((waves == 0) && (rows.get(rows.size() - 1).army >= 5)) {
					find("NEVER ATTACKS: " + name(player));
				}
			}
		}

		void print(final Object ground, final boolean minutes) {
			System.out.println("MATCH " + ground + " seed " + this.seed
					+ "\nplayer      min   gold   wood  crew idle(avg) stuck  army stays waves    has   wood  refused");
			for (int player = 0; player < this.sides.length; player++) {
				final List<Row> rows = this.sides[player].rows;
				final Row whole = new Row();
				for (int i = 0; i < rows.size(); i++) {
					final Row row = rows.get(i);
					whole.gold += row.gold;
					whole.lumber += row.lumber;
					whole.idle += row.idle;
					whole.stuck += row.stuck;
					whole.waves += row.waves;
					whole.workers = row.workers;
					whole.army = row.army;
					whole.goldLeft = row.goldLeft;
					whole.lumberLeft = row.lumberLeft;
					whole.neverLeft = row.neverLeft;
					row.refused.forEach((reason, times) -> whole.refused.merge(reason, times, Integer::sum));
					if (minutes) {
						System.out.println(name(player) + String.format("%4d ", i + 1) + row.text());
					}
				}
				whole.idle /= Math.max(rows.size(), 1);
				System.out.println(name(player) + " all " + whole.text());
			}
			final int steps = this.game.getGameTurnTick();
			System.out.println(String.format("  %.2f ms a step, the longest %d ms at %d:%02d", this.time / 1e6 / steps,
					this.worst / 1000000, this.worstStep / MINUTE, (this.worstStep / SECOND) % 60));
			this.findings.forEach(finding -> System.out.println("  " + finding));
			System.out.flush();
		}
	}

	@Test
	void everybodyGathersBuildsAndTrainsInTheFirstTwoMinutes() throws Exception {
		final Match match = new Match(Ground.OPEN, 0);
		match.play(2);
		assertEquals(List.of(), match.findings);
		for (int player = 0; player < match.sides.length; player++) {
			final Row row = match.sides[player].rows.get(1);
			assertTrue((row.gold > 0) && (row.workers >= 5), match.name(player) + " " + row.text());
			assertEquals(0, row.stuck, match.name(player));
		}
	}

	@Test
	@EnabledIfSystemProperty(named = "ai.match.minutes", matches = "\\d+")
	void longMatches() throws Exception {
		final String ground = System.getProperty("ai.match.ground");
		final Integer seed = Integer.getInteger("ai.match.seed");
		final List<String> findings = new ArrayList<>();
		for (final Ground each : ground == null ? GROUNDS : new Ground[] { Ground.valueOf(ground) }) {
			for (int i = seed == null ? 0 : seed; i <= (seed == null ? 3 : seed); i++) {
				final Match match = new Match(each, i);
				match.play(Integer.getInteger("ai.match.minutes"));
				match.print(each, Boolean.getBoolean("ai.match.rows"));
				for (final String finding : match.findings) {
					findings.add(each + " seed " + i + " " + finding);
				}
			}
		}
		assertEquals(List.of(), findings);
	}
}

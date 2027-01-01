package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Something bad happens to the economy of computer players of all four races four minutes into the game, and each goes on
 * with what it has: no script fails, no worker gets an order over and over, nothing is ordered to be built for ever in
 * vain and no building waits for its builder. Longer games: -Dtrouble.steps=20000.
 */
class ComputerEconomyInTroubleTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int BEFORE = 5000;
	private static final int STEPS = Integer.getInteger("trouble.steps", 10000);
	private static final int RACES = 4;
	private static final int UNDEAD = 2;
	private static final int NIGHT_ELF = 3;
	private static final int STRANGER = 9;
	private static final int CREEPS = 12;
	/** Rounds of its script in a minute are 30: an order in each is one that comes for ever. */
	private static final int MOST_ORDERS = 20;
	private static final int PATIENCE = 3 * MINUTE;

	interface Trouble {
		/** Before each step from the start of the game on, counted from {@link #BEFORE} steps later. */
		void at(int player, int step);
	}

	private static final class Seen {
		private COrder order;
		private int orders;
		private int minute;
	}

	private final Map<CUnit, Seen> seen = new IdentityHashMap<>();
	private final Map<AIBuildJob, Boolean> jobs = new IdentityHashMap<>();
	private final Map<CUnit, Integer> abandoned = new IdentityHashMap<>();
	private final Map<String, Integer> ordered = new TreeMap<>();
	/** By player: the walks to a site that ended without a building. */
	private final Map<Integer, Integer> inVain = new TreeMap<>();
	private final List<String> findings = new ArrayList<>();
	private AIPlayersWorld world;
	private int seed;

	private void play(final Trouble trouble) {
		for (int step = -BEFORE; step < STEPS; step++) {
			for (int player = 0; player < RACES; player++) {
				trouble.at(player, step);
			}
			this.world.game.update();
			if (step >= 0) {
				watch(step);
			}
		}
		for (int player = 0; player < RACES; player++) {
			assertEquals(0, this.world.ai.get(player).errors());
		}
		assertEquals(List.of(), this.findings);
	}

	private void watch(final int step) {
		for (int player = 0; player < RACES; player++) {
			for (final AIBuildJob job : ai(player).buildJobs) {
				if (this.jobs.put(job, true) == null) {
					this.ordered.merge(job.getTypeId().toString(), 1, Integer::sum);
				}
			}
			for (final Map.Entry<AIBuildJob, Boolean> job : this.jobs.entrySet()) {
				if (job.getValue() && ai(player).isOurs(job.getKey().getWorker())
						&& !ai(player).buildJobs.contains(job.getKey())) {
					job.setValue(false);
					if (!AIConstruction.isLaidDown(ai(player), job.getKey())) {
						this.inVain.merge(player, 1, Integer::sum);
					}
				}
			}
		}
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.isDead() || (unit.getPlayerIndex() >= RACES)) {
				continue;
			}
			if (AIUnits.isWorkerType(unit)) {
				countOrders(unit, this.seen.computeIfAbsent(unit, (key) -> new Seen()), step);
			}
			else if (unit.isConstructing() && !unit.isUpgrading() && unit.isConstructingPaused()
					&& (unit.getWorker() == null)) {
				if ((this.abandoned.merge(unit, 1, Integer::sum) == PATIENCE)) {
					this.findings.add(unit.getTypeId() + " waits for a builder in step " + step);
				}
			}
			else {
				this.abandoned.remove(unit);
			}
		}
	}

	private void countOrders(final CUnit worker, final Seen state, final int step) {
		if ((step / MINUTE) != state.minute) {
			state.minute = step / MINUTE;
			state.orders = 0;
		}
		final COrder order = worker.getCurrentOrder();
		if ((order != null) && (order != state.order) && (++state.orders == MOST_ORDERS)) {
			this.findings.add(worker.getTypeId() + " got " + MOST_ORDERS + " orders in minute " + state.minute + ", the last "
					+ order.getOrderId());
		}
		state.order = order;
	}

	private void start() throws Exception {
		start(0, AIPlayersWorld.Ground.OPEN);
	}

	private void start(final int seed, final AIPlayersWorld.Ground ground) throws Exception {
		this.seed = seed;
		this.world = AIPlayersWorld.inPeace(seed, ground);
	}

	private War3ID id(final int player, final String name) {
		return AIPlayersWorld.id(AIPlayersWorld.race(this.seed, player), name);
	}

	private AIController ai(final int player) {
		return this.world.ai.get(player).getController();
	}

	private CPlayer player(final int player) {
		return this.world.game.getPlayer(player);
	}

	private int timesOrdered(final int player, final String name) {
		return this.ordered.getOrDefault(id(player, name).toString(), 0);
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

	private void kill(final List<CUnit> units) {
		for (final CUnit unit : units) {
			unit.setLife(this.world.game, 0);
		}
	}

	private double away(final CUnit unit, final int player) {
		final float[] start = this.world.start(player);
		return Math.hypot(unit.getX() - start[0], unit.getY() - start[1]);
	}

	private List<CUnit> mines() {
		final List<CUnit> mines = new ArrayList<>();
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.getTypeId().toString().equals("xMin") && !unit.isDead()) {
				mines.add(unit);
			}
		}
		return mines;
	}

	private boolean isFirstMine(final CUnit mine) {
		for (int player = 0; player < RACES; player++) {
			if (away(mine, player) < 1000) {
				return true;
			}
		}
		return false;
	}

	private CUnit firstMine(final int player) {
		for (final CUnit mine : mines()) {
			if (away(mine, player) < 1000) {
				return mine;
			}
		}
		throw new AssertionError("no mine");
	}

	private void setMoney(final int player, final int gold, final int lumber) {
		player(player).setGold(gold);
		player(player).setLumber(lumber);
	}

	@Test
	void theFirstMineRunsDry() throws Exception {
		start();
		play((player, step) -> {
			if (step == 0) {
				firstMine(player).setGold(100);
				setMoney(player, 3000, 1500);
			}
		});
		for (final int player : new int[] { 0, 1, NIGHT_ELF }) {
			assertTrue(timesOrdered(player, "Hal") > 0, "no hall by another mine for player " + player);
		}
		// The first and the second go to the same mines, and creeps are about there.
		assertTrue((AITowns.getMinesOwned(ai(0)) + AITowns.getMinesOwned(ai(1))) > 0);
		assertTrue(AITowns.getMinesOwned(ai(NIGHT_ELF)) > 0);
	}

	@Test
	void theOnlyMineRunsDry() throws Exception {
		start();
		play((player, step) -> {
			if ((step == (1 - BEFORE)) && (player == 0)) {
				for (final CUnit mine : mines()) {
					if (!isFirstMine(mine)) {
						this.world.game.removeUnit(mine);
					}
				}
			}
			else if (step == 0) {
				firstMine(player).setGold(100);
			}
		});
		for (int player = 0; player < RACES; player++) {
			// The script asks for one hall of the first kind, and the only one is no longer that once it is upgraded.
			assertTrue(timesOrdered(player, "Hal") <= own(player, "Ha2").size(),
					"halls of player " + player);
			if (player != UNDEAD) {
				assertTrue(player(player).getLumber() > 2000, "the workers of player " + player + " stand about");
			}
		}
	}

	private void takeExpansions(final int player, final int step, final boolean byPlayer) {
		if ((player != 0) || ((step != 0) && (step != 3000))) {
			return;
		}
		for (final CUnit mine : mines()) {
			if (isFirstMine(mine)) {
				continue;
			}
			final List<CUnit> taken = new ArrayList<>();
			for (final CUnit unit : this.world.game.getUnits()) {
				if (unit.isBuilding() && (unit.getPlayerIndex() < RACES)
						&& (Math.hypot(unit.getX() - mine.getX(), unit.getY() - mine.getY()) < 1200)) {
					taken.add(unit);
				}
			}
			kill(taken);
			if ((step == 0) && byPlayer) {
				make("aHal", STRANGER, mine.getX(), mine.getY() + 640);
				for (int i = 0; i < 3; i++) {
					make("aTow", STRANGER, mine.getX() + 400, (mine.getY() - 300) + (i * 200));
				}
			}
			else if (step == 0) {
				for (int i = 0; i < 12; i++) {
					make("xCre", CREEPS, mine.getX() + 400 + ((i % 4) * 80), (mine.getY() - 300) + ((i / 4) * 80));
				}
			}
		}
	}

	private CUnit make(final String type, final int player, final float x, final float y) {
		return this.world.game.createUnit(War3ID.fromString(type), player, x, y, 270);
	}

	private void assertGoesOnFromHome() {
		for (int player = 0; player < RACES; player++) {
			assertTrue(AITowns.getMinesOwned(ai(player)) > 0, "player " + player);
			assertTrue(ai(player).attackCaptain.size() > 4, "no army of player " + player);
			assertTrue(own(player, "Foo").size() >= 3, "player " + player);
		}
	}

	@Test
	void anEnemyTakesTheExpansions() throws Exception {
		start();
		play((player, step) -> takeExpansions(player, step, true));
		assertGoesOnFromHome();
	}

	@Test
	void creepsTakeTheExpansions() throws Exception {
		start();
		play((player, step) -> takeExpansions(player, step, false));
		assertGoesOnFromHome();
	}

	@Test
	void allWorkersButOneFall() throws Exception {
		start();
		play((player, step) -> {
			if (step == 0) {
				final List<CUnit> workers = own(player, "Wor");
				kill(workers.subList(1, workers.size()));
				player(player).setGold(0);
			}
		});
		for (int player = 0; player < RACES; player++) {
			assertTrue(own(player, "Wor").size() >= (player == UNDEAD ? 5 : 12), own(player, "Wor").size() + " of " + player);
		}
	}

	@Test
	void theHallFallsWithGoldLeft() throws Exception {
		start();
		play((player, step) -> {
			if (step == 0) {
				kill(own(player, "Hal", "Ha2"));
				setMoney(player, 1000, 600);
			}
		});
		for (int player = 0; player < RACES; player++) {
			assertTrue(own(player, "Hal", "Ha2").size() > 0, "player " + player);
			assertTrue(AITowns.townHasHall(ai(player), 0), "player " + player);
		}
	}

	@Test
	void theHallFallsWithNothingLeft() throws Exception {
		start();
		play((player, step) -> {
			if (step == 0) {
				kill(own(player, "Hal", "Ha2"));
				setMoney(player, 0, 0);
			}
		});
		assertTrue(own(NIGHT_ELF, "Hal", "Ha2").size() > 0, "gold comes in without a hall");
		for (final int player : new int[] { 0, 1 }) {
			assertTrue(player(player).getLumber() > 500, "player " + player);
		}
	}

	/** Ground nobody walks on around all trees, wide enough that no axe reaches over it. */
	private void shutTreesIn() {
		final PathingGrid grid = this.world.game.getPathingGrid();
		final int[][] away = new int[grid.getHeight()][grid.getWidth()];
		for (final int[] row : away) {
			Arrays.fill(row, Integer.MAX_VALUE);
		}
		for (final CDestructable tree : this.world.game.getDestructables()) {
			final int treeX = grid.getCellX(tree.getX());
			final int treeY = grid.getCellY(tree.getY());
			for (int y = Math.max(0, treeY - 10); y < Math.min(grid.getHeight(), treeY + 11); y++) {
				for (int x = Math.max(0, treeX - 10); x < Math.min(grid.getWidth(), treeX + 11); x++) {
					away[y][x] = Math.min(away[y][x], Math.max(Math.abs(x - treeX), Math.abs(y - treeY)));
				}
			}
		}
		for (int y = 0; y < away.length; y++) {
			for (int x = 0; x < away[y].length; x++) {
				if ((away[y][x] >= 4) && (away[y][x] < 10)) {
					grid.setCellPathing(x, y, (short) (PathingGrid.PathingFlags.UNWALKABLE
							| PathingGrid.PathingFlags.UNBUILDABLE));
				}
			}
		}
	}

	/** The one tree that is free stands behind the wall: no Wisp is sent to it with each call of the script. */
	@Test
	void theOnlyFreeTreeIsBehindTheWall() throws Exception {
		start(4, AIPlayersWorld.Ground.TURNED);
		play((player, step) -> {
			if ((step == 0) && (player == 0)) {
				shutTreesIn();
			}
		});
	}

	/**
	 * The wall falls otherwise between hall, mine and buildings in each of them, and in the last one the player's own army
	 * stands in the ways that are left. Walks to a site that end without a building: a few until the player knows.
	 */
	@ParameterizedTest
	@CsvSource({ "1,OPEN,3", "2,OPEN,3", "0,TURNED,3", "3,FAR_MINES,3", "7,TURNED,7" })
	void noWayLeadsToTheTreesInOtherPlaces(final int seed, final AIPlayersWorld.Ground ground, final int most)
			throws Exception {
		start(seed, ground);
		play((player, step) -> {
			if ((step == 0) && (player == 0)) {
				shutTreesIn();
			}
		});
		for (final int walks : this.inVain.values()) {
			assertTrue(walks <= (most + (Math.max(0, STEPS - 10000) / (2 * MINUTE))), "by player: " + this.inVain);
		}
	}

	/** Sent out it would only walk against those around it. */
	@Test
	void aWorkerInACrowdThatStandsIsNotSentToBuildOnceAWalkFailed() throws Exception {
		start();
		this.world.game.update();
		final float x = this.world.start(0)[0] + 640;
		final float y = this.world.start(0)[1] + 1400;
		final CUnit worker = this.world.game.createUnit(id(0, "Wor"), 0, x, y, 0);
		for (int i = 0; i < 9; i++) {
			if (i != 4) {
				this.world.game.createUnit(id(0, "Foo"), 0, x + (((i % 3) - 1) * 64), y + (((i / 3) - 1) * 64), 0);
			}
		}
		this.world.game.update();
		assertSame(worker, AIConstruction.findBuilder(ai(0), null, x, y, -1, true));
		ai(0).givenUpWalks = new ArrayList<>(List.of(new int[] { 0, 0, ai(0).ticks, 0 }));
		assertNotSame(worker, AIConstruction.findBuilder(ai(0), null, x, y, -1, true));
	}

	@Test
	void afterWalksInVainNoHallIsBegunAtAnotherMineForAWhile() throws Exception {
		start();
		this.world.game.update();
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnits())) {
			if (unit.getTypeId().toString().startsWith("xCr")) {
				this.world.game.removeUnit(unit);
			}
		}
		assertTrue(AITowns.getNextExpansion(ai(0)) > 0);
		player(0).setGold(5000);
		player(0).setLumber(5000);
		final int now = ai(0).ticks;
		ai(0).givenUpWalks = new ArrayList<>(
				List.of(new int[] { 0, 0, now, 0 }, new int[] { 0, 0, now, 0 }, new int[] { 0, 0, now, 0 }));
		final int hall = id(0, "Hal").getValue();
		assertFalse(AITowns.setExpansion(ai(0), AITowns.getExpansionPeon(ai(0)), hall));
		ai(0).ticks += MINUTE;
		assertTrue(AITowns.setExpansion(ai(0), AITowns.getExpansionPeon(ai(0)), hall));
	}

	/** Two of the workers stay behind with the trees, and there is room for buildings and halls where nobody gets to. */
	@Test
	void noWayLeadsToTheTreesAnyMore() throws Exception {
		start();
		play((player, step) -> {
			if ((step == 0) && (player == 0)) {
				shutTreesIn();
				// Whether a Wisp is outside the wood and the mine later on is chance, and one shut in either builds nothing.
				final float[] start = this.world.start(NIGHT_ELF);
				this.world.game.createUnit(id(NIGHT_ELF, "Wor"), NIGHT_ELF, start[0] + 150, start[1] + 750, 270);
			}
		});
		for (int player = 0; player < RACES; player++) {
			assertTrue(timesOrdered(player, "Hal") <= (3 + (STEPS / 5000)), timesOrdered(player, "Hal") + " halls of " + player);
			assertTrue(timesOrdered(player, "Far") <= (3 + (STEPS / 5000)), timesOrdered(player, "Far") + " farms of " + player);
			assertTrue(player(player).getGold() > (player == UNDEAD ? 500 : 1000), "player " + player);
		}
		assertTrue(own(NIGHT_ELF, "Far").size() > 3, "a farm where a worker gets to");
	}

	@Test
	void noTreeIsLeft() throws Exception {
		start();
		play((player, step) -> {
			if ((step == 0) && (player == 0)) {
				for (final CDestructable tree : new ArrayList<>(this.world.game.getDestructables())) {
					tree.setLife(this.world.game, 0);
				}
			}
		});
		for (int player = 0; player < RACES; player++) {
			assertTrue(player(player).getGold() > (player == UNDEAD ? 200 : 1000), "player " + player);
		}
	}

	/** Without the creeps at the mines, or who has fought them down first takes the mine another one needs. */
	@ParameterizedTest
	@CsvSource({ "0,OPEN", "1,OPEN" })
	void noPlaceForAFarmIsLeft(final int seed, final AIPlayersWorld.Ground ground) throws Exception {
		start(seed, ground);
		play((player, step) -> {
			if ((step == (1 - BEFORE)) && (player == 0)) {
				for (final CUnit unit : new ArrayList<>(this.world.game.getUnits())) {
					if (unit.getTypeId().toString().startsWith("xCr")) {
						this.world.game.removeUnit(unit);
					}
				}
			}
			if (step == -3000) {
				final PathingGrid grid = this.world.game.getPathingGrid();
				final float[] start = this.world.start(player);
				for (int y = 0; y < grid.getHeight(); y++) {
					for (int x = 0; x < grid.getWidth(); x++) {
						if (Math.hypot(grid.getWorldX(x) - start[0], grid.getWorldY(y) - start[1]) < 2400) {
							grid.setCellPathing(x, y, PathingGrid.PathingFlags.UNBUILDABLE);
						}
					}
				}
			}
		});
		for (int player = 0; player < RACES; player++) {
			assertEquals(0, timesOrdered(player, "Far"));
			assertTrue(AITowns.getMinesOwned(ai(player)) > 1, "no second town of player " + player);
			assertTrue(player(player).getGold() > 1000, "player " + player);
			assertTrue(own(player, "Foo").size() >= 3, "player " + player);
		}
	}

	@Test
	void aBuildingItNeedsFallsAgainAndAgain() throws Exception {
		start();
		play((player, step) -> {
			if ((step >= 0) && ((step % 600) == 0)) {
				kill(own(player, "Bar"));
			}
		});
		for (final int player : new int[] { 0, 1, NIGHT_ELF }) {
			assertTrue(timesOrdered(player, "Bar") >= ((STEPS / 600) - 2), timesOrdered(player, "Bar") + " of " + player);
			assertTrue(own(player, "Wor").size() >= 12, "player " + player);
		}
	}

	@Test
	void theWorkersWithTheGoldAreShutInByBuildings() throws Exception {
		start();
		final int[] shut = new int[RACES];
		play((player, step) -> {
			if ((step < 0) || (step >= 200) || (player == UNDEAD) || (player == NIGHT_ELF)) {
				return;
			}
			for (final CUnit worker : own(player, "Wor")) {
				final int[] job = ai(player).harvestJobs.get(worker);
				if ((shut[player] < 5) && !worker.isHidden() && (job != null) && (job[0] == AIHarvest.GOLD)) {
					final float[] start = this.world.start(player);
					final float side = start[1] < 6144 ? -1 : 1;
					final float x = (Math.round(start[0] / 64) * 64) + ((shut[player] - 2) * 512);
					final float y = (Math.round(start[1] / 64) * 64) + (side * 1900);
					for (int i = 0; i < 9; i++) {
						if (i != 4) {
							make(id(player, "Far").toString(), player, x + (((i % 3) - 1) * 128), y + (((i / 3) - 1) * 128));
						}
					}
					worker.setPoint(x, y, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
					shut[player]++;
				}
			}
		});
		for (final int player : new int[] { 0, 1 }) {
			assertEquals(5, shut[player]);
			assertTrue(player(player).getGold() > 1000, player(player).getGold() + " gold of player " + player);
		}
	}

	@Test
	void anAllySharesControl() throws Exception {
		start();
		final List<CUnit> theirs = new ArrayList<>();
		play((player, step) -> {
			if (step == (1 - BEFORE)) {
				final int ally = RACES + player;
				for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
						CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_VISION, CAllianceType.SHARED_CONTROL,
						CAllianceType.SHARED_ADVANCED_CONTROL }) {
					player(player).setAlliance(player(ally), type, true);
					player(ally).setAlliance(player(player), type, true);
				}
				player(ally).setGold(5000);
				final float[] start = this.world.start(player);
				final float side = start[0] < 6144 ? 1 : -1;
				theirs.add(make(id(player, "Hal").toString(), ally, start[0] + (side * 1000), start[1]));
				theirs.add(make(id(player, "Bar").toString(), ally, start[0] + (side * 1000), start[1] + 600));
				for (int i = 0; i < 5; i++) {
					theirs.add(make(id(player, "Wor").toString(), ally, start[0] + (side * 700), start[1] + (i * 60)));
				}
			}
			for (final CUnit unit : theirs) {
				assertTrue((unit.getCurrentOrder() == null) && (unit.getBuildQueue()[0] == null),
						unit.getTypeId() + " of the ally got an order in step " + step);
			}
		});
		for (int player = 0; player < RACES; player++) {
			assertEquals(5000, player(RACES + player).getGold());
			assertTrue(own(player, "Wor").size() >= (player == UNDEAD ? 5 : 12), "player " + player);
		}
		assertGoesOnFromHome();
	}

	@Test
	void theMapGivesAndTakes() throws Exception {
		start();
		play((player, step) -> {
			if ((step < 0) || ((step % 1000) != 0)) {
				return;
			}
			final float[] start = this.world.start(player);
			switch ((step / 1000) % 7) {
			case 0:
				player(player).setGold(0);
				break;
			case 1:
				setMoney(player, player(player).getGold() + 5000, player(player).getLumber() + 3000);
				break;
			case 2:
				for (int i = 0; i < 6; i++) {
					make(id(player, i < 3 ? "Wor" : "Foo").toString(), player, start[0] + (i * 50), start[1] + 400);
				}
				break;
			case 3:
				own(player, "Wor").subList(0, 2).forEach(this.world.game::removeUnit);
				break;
			case 4:
				player(player).setLumber(0);
				break;
			case 5:
				own(player, "Bar", "Alt").forEach(this.world.game::removeUnit);
				break;
			default:
				for (final CUnit worker : own(player, "Wor").subList(0, 2)) {
					worker.setPoint(6144, 6800, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
				}
				break;
			}
		});
		assertGoesOnFromHome();
	}
}

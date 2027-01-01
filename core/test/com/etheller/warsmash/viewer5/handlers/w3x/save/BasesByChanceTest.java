package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.blight.CAbilityBlight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Two players of whom each may order the other's workers build, power build, repair for money, cancel, uproot and burn;
 * some of the buildings lay blight, some take it away, and a script does both too. After every step the workers a site
 * counts are those at work on it, nobody owes money, the food is that of what stands, and blight, its corners and the
 * trees on it agree. When all is gone the ground is free again. -Dbases.seeds= plays more.
 */
class BasesByChanceTest {
	private static final int LAST = 500;
	private static final int END = 620;
	private static final String[] WORKERS = { "xw01", "xw01", "xw01", "xw02", "xw03", "xw04" };
	private static final String[] SITES = { "x0b1", "x0b2", "x0b3", "x0b4", "x0b5" };

	private static class Bases extends ContinuedGame.Story {
		private final int seed;
		private final Set<String> reached = new TreeSet<>();
		/** Finished buildings that had blight under them once. */
		private final Set<CUnit> sources = Collections.newSetFromMap(new IdentityHashMap<>());
		private final List<String> done = new ArrayList<>();
		private ContinuedGame story;

		private Bases(final int seed) {
			this.seed = seed;
		}

		private static String worker(final String type, final String race, final String repair) {
			return "[" + type + "]\n" + OldSaveWorld.FIGHTER.replace("race=human", "race=" + race)
					+ "\nacquire=0\ntype=peon\nfused=1\nBuilds=" + String.join(",", SITES) + "\nabilList=" + repair + "\n";
		}

		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nrace=human\ndeath=2\npreventPlace=unbuildable\nHP=500\nreptm=8\ngoldcost=120\nlumbercost=60"
					+ "\ngoldRep=120\nlumberRep=60\ntype=mechanical\nregenHP=0\n";
			return worker("xw01", "human", "Ahrp") + worker("xw02", "orc", "Arep") + worker("xw03", "undead", "Arep")
					+ worker("xw04", "nightelf", "Arep") + "[x0b1]" + building + "bldtm=5\nfused=2\nfmade=3\n[x0b2]" + building
					+ "bldtm=3\nabilList=Abgl\nUpgrade=x0b6\n[x0b3]" + building + "bldtm=3\nabilList=Abdl\n[x0b4]" + building
					+ "bldtm=4\nrequirePlace=blighted\nabilList=Abgs\nUpgrade=x0b6\n[x0b5]" + building
					+ "type=ancient\nbldtm=2\nabilList=Aro9\nmovetp=foot\nspd=100\nturnRate=0.5\nfmade=1\n[x0b6]" + building
					+ "bldtm=2\nabilList=Abgl\n[xg01]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\nregenType=blight\nregenHP=2\n[x0h1]" + building + "bldtm=5\nfmade=40\n";
		}

		@Override
		String abilities() {
			final String repair = "levels=1\nDataA1=0.35\nDataB1=1.5\nDataC1=0.15\nDataD1=0.6\nRng1=50\n"
					+ "targs1=ground,structure,mechanical,friend,vuln,invu\n";
			return "[Ahrp]\ncode=Arep\n" + repair + "[Arep]\ncode=Arep\n" + repair
					+ "[Abgl]\ncode=Abli\nlevels=1\nDataA1=128\nDataB1=1\nArea1=768\nDur1=0.7\n"
					+ "[Abgs]\ncode=Abli\nlevels=1\nDataA1=100\nDataB1=1\nArea1=400\nDur1=0.5\n"
					+ "[Abdl]\ncode=Abli\nlevels=1\nDataA1=128\nDataB1=0\nArea1=640\nDur1=0.6\n"
					+ "[Aro9]\ncode=Aroo\nlevels=1\nDataA1=1\nDataB1=2\nDataC1=1\nDataD1=1\nDur1=0.6\nHeroDur1=0.6\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=300\ntargType=tree\npathTex=own4";
		}

		@Override
		String misc() {
			return "FoodCeiling=60\nConstructionRefundRate=0.75\nUpgradeRefundRate=0.75";
		}

		@Override
		void placed(final ContinuedGame game) {
			this.story = game;
			for (int i = 0; i < 12; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 700 + (200 * i), (i % 3) * 1250 + 250, 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame story) {
			this.story = story;
			final CSimulation game = story.game;
			if (step == 1) {
				for (int player = 0; player < 2; player++) {
					game.getPlayer(player).setGold(4000);
					game.getPlayer(player).setLumber(4000);
					game.getPlayer(player).setAlliance(1 - player, CAllianceType.PASSIVE, true);
					game.getPlayer(player).setAlliance(1 - player, CAllianceType.SHARED_CONTROL, true);
					for (int i = 0; i < WORKERS.length; i++) {
						final CUnit worker = story.place(WORKERS[i], player, 700 + (i * 150), 500 + (player * 1900));
						game.getPlayer(player).setUnitFoodUsed(worker, 1);
					}
					final CUnit hall = story.place("x0h1", player, 3200, 800 + (player * 1500));
					game.getPlayer(player).setUnitFoodMade(hall, 40);
				}
			}
			if ((step >= 4) && (step <= LAST)) {
				// Of the step alone, as a loaded game has no random numbers to go on with.
				final Random random = new Random((this.seed * 1000003L) + step);
				random.nextInt();
				if (random.nextInt(3) == 0) {
					final String did = act(random, game);
					if (did != null) {
						this.done.add(step + " " + did);
					}
				}
			}
			if (step == (LAST + 30)) {
				for (final CUnit unit : new ArrayList<>(game.getUnitsIncludingNew())) {
					game.removeUnit(unit);
				}
				for (final CDestructable tree : new ArrayList<>(game.getDestructables())) {
					game.removeDestructable(tree);
				}
			}
		}

		private CUnit any(final Random random, final int player, final String types) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (!unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending() && (unit.getPlayerIndex() == player)
						&& unit.getTypeId().toString().matches(types)) {
					found.add(unit);
				}
			}
			return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
		}

		private String act(final Random random, final CSimulation game) {
			final int player = random.nextInt(2);
			final CUnit worker = any(random, player, "xw0.");
			final CUnit building = any(random, random.nextInt(4) == 0 ? 1 - player : player, "x0b.");
			final int chance = random.nextInt(100);
			final float x = 500 + random.nextInt(2400);
			final float y = 500 + random.nextInt(2000);
			if (chance < 30) {
				final AbstractCAbilityBuild builds = worker == null ? null : worker.getFirstAbilityOfType(AbstractCAbilityBuild.class);
				if (builds == null) {
					return null;
				}
				final String type = SITES[random.nextInt(SITES.length)];
				// a third of them told by the ally
				game.getDefaultPlayerUnitOrderExecutor(random.nextInt(3) == 0 ? 1 - player : player).issuePointOrder(
						worker.getHandleId(), builds.getHandleId(), War3ID.fromString(type).getValue(),
						800 + (random.nextInt(6) * 256), 900 + (random.nextInt(4) * 256), false);
				return "build " + type;
			}
			if (chance < 55) {
				if ((worker == null) || (building == null)) {
					return null;
				}
				if (worker.order(game, OrderIds.repair, building)) {
					this.reached.add(building.isConstructing() ? "help to build" : "repair");
				}
				return "repair " + building.getHandleId() + " by " + worker.getHandleId();
			}
			if (building == null) {
				return null;
			}
			if (chance < 60) {
				building.order(game, OrderIds.cancel, null);
				return "cancel " + building.getHandleId();
			}
			if (chance < 66) {
				if (building.getTypeId().toString().equals("x0b5")) {
					if (random.nextBoolean()) {
						building.order(game, OrderIds.unroot, null);
						return "uproot";
					}
					building.order(game, OrderIds.root, new AbilityPointTarget(x, y));
					return "root";
				}
				if (building.order(game, War3ID.fromString("x0b6").getValue(), null)) {
					this.reached.add("upgrade");
				}
				return "upgrade";
			}
			if (chance < 74) {
				building.setLife(game, building.getMaximumLife() * 0.25f);
				return "hurt " + building.getHandleId();
			}
			if (chance < 78) {
				game.setBlight(x, y, 100 + random.nextInt(600), random.nextBoolean());
				return "blight";
			}
			if (chance < 80) {
				game.setBlightRect(new Rectangle(x, y, 700, 500), random.nextInt(3) == 0);
				return "blight rect";
			}
			if (chance < 82) {
				game.setBlightPoint(x, y, random.nextBoolean());
				return "blight point";
			}
			if (chance < 84) {
				final CPlayer owner = game.getPlayer(player);
				owner.setGold(random.nextInt(4) * 100);
				owner.setLumber(random.nextInt(4) * 100);
				return "money";
			}
			final CUnit who = random.nextBoolean() && (worker != null) ? worker : building;
			switch (random.nextInt(7)) {
			case 0:
				who.kill(game);
				return "kill " + who.getHandleId();
			case 1:
				game.removeUnit(who);
				return "remove " + who.getHandleId();
			case 2:
				who.changeOwner(game, 1 - who.getPlayerIndex(), true);
				return "give " + who.getHandleId();
			case 3:
				who.setPaused(!who.isPaused(), game);
				return "pause " + who.getHandleId();
			case 4:
				who.order(game, OrderIds.stop, null);
				return "stop " + who.getHandleId();
			case 5:
				if (who != worker) {
					return null;
				}
				who.setPoint(x, y, game.getWorldCollision(), game.getRegionManager());
				return "move " + who.getHandleId();
			default:
				if (worker != null) {
					worker.setTypeId(game, War3ID.fromString(WORKERS[random.nextInt(WORKERS.length)]), true);
				}
				return "change";
			}
		}

		String faults() {
			final CSimulation game = this.story.game;
			final StringBuilder faults = new StringBuilder();
			final int[] used = new int[2];
			final int[] made = new int[2];
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if (unit.isDead() || unit.isRemovedFromGame()) {
					continue;
				}
				used[unit.getPlayerIndex()] += unit.getFoodUsed();
				made[unit.getPlayerIndex()] += unit.getFoodMade();
				if (!unit.isBuilding() && !unit.getTypeId().toString().equals("x0b5")) {
					continue;
				}
				this.reached.add((unit.isConstructing() ? "site " : "stands ") + unit.getTypeId());
				if (unit.isConstructing() && unit.isConstructingPaused()) {
					int helpers = 0;
					for (final CUnit worker : game.getUnitsIncludingNew()) {
						if ((worker != unit.getWorker()) && isAtWork(worker, unit)) {
							helpers++;
						}
					}
					if (helpers > 0) {
						this.reached.add("power build");
					}
					if (helpers != unit.getPowerWorkers()) {
						faults.append(unit.getHandleId()).append(" counts ").append(unit.getPowerWorkers()).append(" helpers and not ")
								.append(helpers).append("; ");
					}
					if ((unit.getWorker() != null) && !isAtWork(unit.getWorker(), unit)) {
						faults.append(unit.getHandleId()).append(" has a builder that is not there; ");
					}
				}
				if (!(unit.getLife() <= unit.getMaximumLife())) {
					faults.append(unit.getHandleId()).append(" has too much life; ");
				}
				final CAbilityBlight blight = unit.getFirstAbilityOfType(CAbilityBlight.class);
				if ((blight == null) || !blight.isCreatesBlight() || unit.isConstructing()) {
					continue;
				}
				if (isBlighted(game.getPathingGrid(), unit.getX() + 1, unit.getY() + 1)) {
					this.sources.add(unit);
				}
				else if (this.sources.contains(unit)) {
					faults.append(unit.getHandleId()).append(" has lost its blight; ");
				}
			}
			for (int player = 0; player < 2; player++) {
				final CPlayer owner = game.getPlayer(player);
				if ((owner.getGold() < 0) || (owner.getLumber() < 0)) {
					faults.append("player ").append(player).append(" owes money; ");
				}
				if (owner.getFoodCap() != Math.min(60, made[player])) {
					faults.append("player ").append(player).append(" has room for ").append(owner.getFoodCap()).append(" and not ")
							.append(made[player]).append("; ");
				}
			}
			blight(game, faults);
			return faults.toString();
		}

		private static boolean isAtWork(final CUnit worker, final CUnit site) {
			return (worker.getCurrentBehavior() instanceof CBehaviorHumanRepair)
					&& (((AbstractCBehaviorRepair) worker.getCurrentBehavior()).getTarget() == site)
					&& !(boolean) TestObjects.get(worker.getCurrentBehavior(), "waitsForWork");
		}

		private void blight(final CSimulation game, final StringBuilder faults) {
			final PathingGrid grid = game.getPathingGrid();
			for (int x = 128; x < 3900; x += 128) {
				for (int y = 128; y < 3900; y += 128) {
					final boolean tile = isBlighted(grid, x + 16, y + 16);
					if (tile != isBlighted(grid, x + 112, y + 80)) {
						faults.append("half a tile at ").append(x).append(' ').append(y).append("; ");
					}
					final boolean all = tile && isBlighted(grid, x - 16, y + 16) && isBlighted(grid, x + 16, y - 16)
							&& isBlighted(grid, x - 16, y - 16);
					if (all == (boolean) TestObjects.call(game.getTerrainData(), "canChangeBlight",
							new Class<?>[] { float.class, float.class, boolean.class }, (float) x, (float) y, true)) {
						faults.append("the corner ").append(x).append(' ').append(y).append(all ? " lacks" : " shows").append(" blight; ");
					}
				}
			}
			for (final CDestructable tree : game.getDestructables()) {
				if (tree.isBlighted() != tree.checkIsOnBlight(game)) {
					faults.append("a tree at ").append(tree.getX()).append(tree.isBlighted() ? " is" : " is not").append(" blighted; ");
				}
				this.reached.add(tree.isBlighted() ? "blighted tree" : "green tree");
			}
		}

		private static boolean isBlighted(final PathingGrid grid, final float x, final float y) {
			return PathingGrid.PathingFlags.isPathingFlag(grid.getPathing(x, y), PathingGrid.PathingFlags.BLIGHTED);
		}

		String left() {
			final PathingGrid grid = this.story.game.getPathingGrid();
			final StringBuilder left = new StringBuilder();
			for (int x = 16; x < 4096; x += 32) {
				for (int y = 16; y < 4096; y += 32) {
					if ((grid.getPathing(x, y) & ~PathingGrid.PathingFlags.BLIGHTED) != 0) {
						left.append("ground taken at ").append(x).append(' ').append(y).append("; ");
					}
				}
			}
			return left.toString();
		}
	}

	static IntStream seeds() {
		return IntStream.range(0, Integer.getInteger("bases.seeds", 12));
	}

	private static Bases play(final int seed) throws IOException {
		final Bases bases = new Bases(seed);
		final ContinuedGame game = new ContinuedGame(bases);
		for (int step = 2; step <= END; step++) {
			game.playTo(step);
			assertEquals("", bases.faults(),
					"step " + step + " after " + bases.done.subList(Math.max(0, bases.done.size() - 12), bases.done.size()));
		}
		assertEquals("", bases.left());
		game.close();
		return bases;
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void everythingAgreesAfterEveryStep(final int seed) throws IOException {
		play(seed);
	}

	@Test
	void everythingHappens() throws IOException {
		final Set<String> reached = new TreeSet<>();
		for (int seed = 0; seed < 12; seed++) {
			reached.addAll(play(seed).reached);
		}
		assertEquals("[blighted tree, green tree, help to build, power build, repair, site x0b1, site x0b2, site x0b3, site x0b4,"
				+ " site x0b5, stands x0b1, stands x0b2, stands x0b3, stands x0b4, stands x0b5, stands x0b6, stands x0h1, upgrade]",
				reached.toString());
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void itGoesOnTheSameAfterASave(final int seed) throws IOException {
		assertEquals("", ContinuedGame.differences(new Bases(seed), 20 + (seed % 23), LAST, 97, END));
	}

	/** Nothing happens in it by itself. */
	private static ContinuedGame quiet() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Bases(0) {
			@Override
			void before(final int step, final ContinuedGame story) {
			}
		});
		game.game.getPlayer(0).setGold(1000);
		game.game.getPlayer(0).setLumber(1000);
		return game;
	}

	@Test
	void theUndeadHealOnBlightOnlyAndOnAnybodys() throws IOException {
		final ContinuedGame game = quiet();
		final CUnit ghoul = game.place("xg01", 0, 1600, 1600);
		ghoul.setLife(game.game, 10);
		game.playTo(50);
		assertEquals(10f, ghoul.getLife());
		game.game.setBlightPoint(1600, 1600, true);
		game.playTo(90);
		final float healed = ghoul.getLife();
		assertEquals(14f, healed, 0.11f);
		game.game.setBlightPoint(1600, 1600, false);
		game.playTo(130);
		assertEquals(healed, ghoul.getLife(), 0.11f);
		game.close();
	}

	@Test
	void whatNeedsBlightStandsOnlyWhereAllOfItIsOnBlight() throws IOException {
		final ContinuedGame game = quiet();
		final CUnit worker = game.place("xw03", 0, 1300, 1800);
		game.playTo(5);
		build(game, worker);
		game.playTo(60);
		assertEquals(0, buildings(game));
		// three of the four tiles under it
		game.game.setBlightPoint(1480, 1990, true);
		game.game.setBlightRect(new Rectangle(1536, 2048, 128, 128), false);
		build(game, worker);
		game.playTo(120);
		assertEquals(0, buildings(game));
		game.game.setBlightPoint(1480, 1990, true);
		game.game.setBlightPoint(1600, 2100, true);
		build(game, worker);
		game.playTo(180);
		assertEquals(1, buildings(game));
		game.close();
	}

	private static void build(final ContinuedGame game, final CUnit worker) {
		game.game.getDefaultPlayerUnitOrderExecutor(0).issuePointOrder(worker.getHandleId(),
				worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getHandleId(), War3ID.fromString("x0b4").getValue(), 1536,
				2048, false);
	}

	private static int buildings(final ContinuedGame game) {
		int count = 0;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			count += unit.getTypeId().toString().equals("x0b4") ? 1 : 0;
		}
		return count;
	}

	@Test
	void theBlightOfABuildingThatIsGoneStaysAndGrowsNoMore() throws IOException {
		for (final boolean cancelled : new boolean[] { true, false }) {
			final ContinuedGame game = quiet();
			final CUnit worker = game.place("xw03", 0, 1300, 1800);
			game.playTo(5);
			game.game.getDefaultPlayerUnitOrderExecutor(0).issuePointOrder(worker.getHandleId(),
					worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getHandleId(), War3ID.fromString("x0b2").getValue(),
					1536, 2048, false);
			game.playTo(cancelled ? 50 : 120);
			final CUnit source = last(game);
			assertEquals(cancelled, source.isConstructing());
			if (cancelled) {
				assertTrue(source.order(game.game, OrderIds.cancel, null));
			}
			else {
				source.kill(game.game);
			}
			final int left = tiles(game);
			assertTrue(left > 0);
			game.playTo(260);
			assertEquals(left, tiles(game));
			game.game.setBlightRect(new Rectangle(0, 0, 4096, 4096), false);
			assertEquals(0, tiles(game));
			game.close();
		}
	}

	private static CUnit last(final ContinuedGame game) {
		CUnit last = null;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			last = unit;
		}
		return last;
	}

	private static int tiles(final ContinuedGame game) {
		int tiles = 0;
		for (int x = 64; x < 4096; x += 128) {
			for (int y = 64; y < 4096; y += 128) {
				tiles += Bases.isBlighted(game.game.getPathingGrid(), x, y) ? 1 : 0;
			}
		}
		return tiles;
	}

	@Test
	void aBuildingKeepsItsBlightDuringAnUpgrade() throws IOException {
		final ContinuedGame game = quiet();
		final CUnit source = game.place("x0b2", 0, 1536, 1536);
		game.playTo(150);
		final PathingGrid grid = game.game.getPathingGrid();
		game.game.setBlightRect(new Rectangle(1024, 1024, 1024, 1024), false);
		assertTrue(Bases.isBlighted(grid, 1600, 1600));
		assertTrue(source.order(game.game, War3ID.fromString("x0b6").getValue(), null));
		game.playTo(160);
		assertTrue(source.isUpgrading());
		game.game.setBlightRect(new Rectangle(1024, 1024, 1024, 1024), false);
		assertTrue(Bases.isBlighted(grid, 1600, 1600));
		source.kill(game.game);
		game.game.setBlightRect(new Rectangle(1024, 1024, 1024, 1024), false);
		assertFalse(Bases.isBlighted(grid, 1600, 1600));
		game.close();
	}
}

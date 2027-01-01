package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRaceBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Builders of every race and halls that train at random on a few sites, while a script, between the steps and in the
 * middle of any event, does anything to them. What was paid is always there: as money, in an order, a queue or a building.
 */
class BuildersByChanceTest {
	private static final int SEEDS = 200;
	/** Games past the first ones in which something was lost once. */
	private static final int[] FOUND = { 416, 541, 609, 729, 998, 1107, 1120, 1215, 1217, 1400, 1444, 1605, 1615, 1652,
			1662, 1814, 1826 };
	private static final int FIRST = 4;
	private static final int LAST = 500;
	private static final int END = 700;
	private static final int MONEY = 5000;
	private static final int RESEARCH = 90;
	private static final int UPGRADE = 150;
	private static final String[] WORKERS = { "xw01", "xw02", "xw03", "xw04", "xw05" };
	private static final String[] SITES = { "x0b2", "x0b3", "x0b6" };

	private static final class Yard extends ContinuedGame.Story {
		private final int seed;
		private final Set<String> reached;
		private ContinuedGame story;
		private int step;
		private int eventOfStep;
		private int depth;
		/** What every unit or building that was paid for cost, and what was given back for it. */
		private final Map<CUnit, Integer> paid = new IdentityHashMap<>();
		private final Map<CUnit, Set<AbstractCBehaviorBuild>> orders = new IdentityHashMap<>();
		private final List<CUnit> known = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private int money = 2 * MONEY;
		private boolean paidBack;

		private Yard(final int seed, final Set<String> reached) {
			this.seed = seed;
			this.reached = reached;
		}

		private static String worker(final String type, final String race) {
			return "[" + type + "]\n" + OldSaveWorld.FIGHTER.replace("race=human", "race=" + race)
					+ "\nacquire=0\ntype=peon\nfused=1\ncargoSize=1\nBuilds=x0b2,x0b3,x0b6\nabilList=Ahrp\n";
		}

		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nrace=human\ndeath=2\npreventPlace=unbuildable\ngoldRep=0\nlumberRep=0\nreptm=6\nHP=500\n";
			return worker("xw01", "human") + worker("xw02", "orc") + worker("xw03", "undead") + worker("xw04", "nightelf")
					+ worker("xw05", "naga") + "[x0b2]" + building
					+ "type=mechanical\ngoldcost=100\nlumbercost=0\nbldtm=3\nfused=2\nfmade=3\n[x0b3]" + building
					+ "type=ancient\ngoldcost=130\nlumbercost=0\nbldtm=2\nTrains=x001\n[x0b6]" + building
					+ "type=mechanical\ngoldcost=170\nlumbercost=0\nbldtm=0\nfused=1\n[x0b1]" + building
					+ "type=mechanical\nTrains=x001,xw01,xw02\nfmade=30\nResearches=Rx01\nUpgrade=x0b4\n[x0b4]" + building
					+ "type=mechanical\ngoldcost=150\nlumbercost=0\nbldtm=2\nTrains=x001,xw01\nfmade=20\nfused=3\n[x001]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\ngoldcost=10\nlumbercost=0\nbldtm=1\nfused=2\ncargoSize=1\n[x0t1]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\nabilList=Sch3,Aloa,Adro\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[Ahrp]", "code=Arep", "levels=1", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15",
					"DataD1=0.6", "Rng1=50", "targs1=ground,structure,mechanical,friend,vuln,invu", "[Sch3]", "code=Sch3",
					"levels=1", "DataA1=4", "Rng1=200", "Area1=200", "Dur1=0.1", "targs1=ground,friend,vuln,invu", "[Aloa]",
					"code=Aloa", "levels=1", "Rng1=500", "targs1=ground,friend,vuln,invu", "[Adro]", "code=Adro", "levels=1",
					"Rng1=250", "targs1=ground,friend", "");
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=100\ngoldbase=" + RESEARCH + "\ngoldmod=0\nlumberbase=0\nlumbermod=0"
					+ "\ntimebase=1\nrace=human\neffect1=ratx\nbase1=2\nmod1=2\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=60\nConstructionRefundRate=1\nUpgradeRefundRate=1\nTrainRefundRate=1\nResearchRefundRate=1";
		}

		@Override
		void placed(final ContinuedGame game) {
			this.story = game;
			TestObjects.set(game, "said", new ArrayList<String>() {
				@Override
				public boolean add(final String line) {
					super.add(line);
					if (line.contains(": event 27 ")) {
						Yard.this.paidBack = true;
					}
					if (line.contains(": event 37 ")) {
						Yard.this.money -= RESEARCH;
						Yard.this.reached.add("researched");
					}
					inEvent();
					return true;
				}
			});
		}

		private void put(final String type, final int player, final float x, final float y) {
			final CUnit unit = this.story.place(type, player, x, y);
			final CPlayer owner = this.story.game.getPlayer(player);
			owner.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			owner.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			this.known.add(unit);
			this.paid.put(unit, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			this.story = game;
			this.step = step;
			this.eventOfStep = 0;
			if (step == 1) {
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(MONEY);
					game.game.getPlayer(player).setLumber(0);
					for (int i = 0; i < WORKERS.length; i++) {
						put(WORKERS[i], player, 700 + (i * 150), 900 + (player * 1100));
					}
					put("x0b1", player, 400 + (player * 2200), 1500);
					put("x0t1", player, 900 + (player * 900), 1500);
				}
			}
			if ((step >= FIRST) && (step <= LAST)) {
				final Random random = new Random((this.seed * 1000003L) + step);
				random.nextInt();
				if (random.nextInt(3) == 0) {
					act(random);
				}
			}
		}

		private void inEvent() {
			this.eventOfStep++;
			if ((this.depth > 0) || (this.step < FIRST) || (this.step > LAST)) {
				return;
			}
			final Random random = new Random((this.seed * 7919L) + (this.step * 131L) + (this.eventOfStep * 31L));
			random.nextInt();
			if (random.nextInt(20) == 0) {
				this.depth++;
				act(random);
				this.depth--;
			}
		}

		private static boolean isThere(final CUnit unit) {
			return !unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending();
		}

		private CUnit any(final Random random, final int player, final String types) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (isThere(unit) && (unit.getPlayerIndex() == player) && unit.getTypeId().toString().matches(types)) {
					found.add(unit);
				}
			}
			return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
		}

		private void act(final Random random) {
			register();
			final CSimulation game = this.story.game;
			final int player = random.nextInt(2);
			final int chance = random.nextInt(100);
			final CUnit worker = any(random, player, "xw0.");
			final CUnit site = any(random, player, "x0b[236]");
			String did = null;
			if (chance < 45) {
				if (worker != null) {
					final AbstractCAbilityBuild builds = worker.getFirstAbilityOfType(AbstractCAbilityBuild.class);
					if (builds != null) {
						final String type = SITES[random.nextInt(SITES.length)];
						final int x = 800 + (random.nextInt(4) * 256);
						final int y = 1200 + (random.nextInt(3) * 256);
						final boolean queued = random.nextInt(3) == 0;
						game.getDefaultPlayerUnitOrderExecutor(player).issuePointOrder(worker.getHandleId(),
								builds.getHandleId(), War3ID.fromString(type).getValue(), x, y, queued);
						did = "build " + type + (queued ? " queued" : "") + " by " + worker.getTypeId() + worker.getHandleId();
					}
				}
			}
			else if (chance < 53) {
				final CUnit hall = any(random, player, "x0b[134]");
				if ((hall != null) && (hall.getFirstAbilityOfType(CAbilityQueue.class) != null)) {
					final List<War3ID> trained = new ArrayList<>(hall.getUnitType().getUnitsTrained());
					trained.addAll(hall.getUnitType().getResearchesAvailable());
					trained.addAll(hall.getUnitType().getUpgradesTo());
					hall.order(game, trained.get(random.nextInt(trained.size())).getValue(), null);
					did = "train";
				}
			}
			else if (chance < 56) {
				final CUnit hall = any(random, player, "x0b[134]");
				if (hall != null) {
					if (hall.isUpgrading()) {
						hall.order(game, OrderIds.cancel, null);
					}
					else {
						hall.cancelBuildQueueItem(game, random.nextInt(7));
					}
					did = "cancel queue";
				}
			}
			else if (chance < 64) {
				if ((site != null) && site.isConstructing() && this.paid.containsKey(site)) {
					this.paidBack = false;
					site.order(game, OrderIds.cancel, null);
					did = "cancel " + site.getTypeId() + site.getHandleId() + (site.isDead() ? "" : " in vain");
					if (this.paidBack) {
						this.paid.put(site, 0);
						this.reached.add("cancelled");
					}
				}
			}
			else if (chance < 70) {
				if ((worker != null) && (site != null)) {
					worker.order(game, OrderIds.repair, site);
					did = "repair";
				}
			}
			else if (chance < 74) {
				if (worker != null) {
					worker.order(game, random.nextBoolean() ? OrderIds.stop : OrderIds.holdposition, null);
					did = "stop " + worker.getHandleId();
				}
			}
			else if (chance < 79) {
				final CUnit transport = any(random, player, "x0t1");
				if (transport != null) {
					if ((worker != null) && random.nextBoolean()) {
						worker.order(game, OrderIds.smart, transport);
					}
					else {
						transport.order(game, OrderIds.unloadall, new AbilityPointTarget(900 + random.nextInt(900), 1500));
					}
					did = "transport";
				}
			}
			else if (chance < 95) {
				final CUnit unit = random.nextBoolean() ? worker
						: random.nextInt(4) == 0 ? any(random, player, "x0b[14]|x001") : site;
				if (unit != null) {
					did = befall(random, unit, player) + " " + unit.getTypeId() + unit.getHandleId();
				}
			}
			else {
				final CPlayer owner = game.getPlayer(player);
				final int gold = random.nextInt(3) * 150;
				this.money += gold - owner.getGold();
				owner.setGold(gold);
				did = "money " + gold;
			}
			if (did != null) {
				this.done.add(this.step + (this.depth > 0 ? "e " : " ") + did + " p" + player);
			}
		}

		private String befall(final Random random, final CUnit unit, final int player, final CSimulation game) {
			switch (random.nextInt(9)) {
			case 0:
				lose(unit);
				unit.kill(game);
				return "kill";
			case 1:
				lose(unit);
				game.removeUnit(unit);
				return "remove";
			case 2:
				unit.changeOwner(game, 1 - player, true);
				return "give";
			case 3:
				unit.setPaused(!unit.isPaused(), game);
				return "pause";
			case 4:
				unit.setHidden(!unit.isHidden());
				return "hide";
			case 5:
				final StateModBuff stun = new StateModBuff(StateModBuffType.STUN, 1);
				unit.addStateModBuff(stun);
				unit.computeUnitState(game, StateModBuffType.STUN);
				return "stun";
			case 6:
				unit.setLife(game, unit.getMaximumLife() * 0.3f);
				return "hurt";
			case 7:
				if (unit.isBuilding()) {
					return "nothing";
				}
				unit.setTypeId(game, War3ID.fromString(random.nextInt(3) == 0 ? "x001" : WORKERS[random.nextInt(5)]), true);
				return "change";
			default:
				unit.setPointAndCheckUnstuck(random.nextInt(2000) + 400, random.nextInt(2000) + 400, game);
				return "move";
			}
		}

		/** What an upgrade cost goes with the building. */
		private void lose(final CUnit unit) {
			if ((unit.isUpgrading() && (TestObjects.get(TestObjects.get(unit, "production"), "unpaidItem") == null))
					|| unit.getTypeId().toString().equals("x0b4")) {
				this.money -= UPGRADE;
			}
		}

		private String befall(final Random random, final CUnit unit, final int player) {
			return befall(random, unit, player, this.story.game);
		}

		/** The build order of the unit, also when it has lost the ability it was given with. */
		private AbstractCBehaviorBuild order(final CUnit unit) {
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof AbstractCAbilityRaceBuild) {
					this.orders.computeIfAbsent(unit, key -> new LinkedHashSet<>())
							.add((AbstractCBehaviorBuild) TestObjects.call(ability, "buildBehavior", new Class<?>[0]));
				}
			}
			for (final AbstractCBehaviorBuild order : this.orders.getOrDefault(unit, Set.of())) {
				if ((boolean) TestObjects.get(order, "charged")) {
					return order;
				}
			}
			return null;
		}

		private static boolean isOn(final CUnit unit, final AbstractCBehaviorBuild order) {
			for (final String field : new String[] { "currentBehavior", "interruptedBehavior" }) {
				final Object work = TestObjects.get(TestObjects.get(unit, "orders"), field);
				if ((work == order)
						|| ((work instanceof CBehaviorMove) && (((CBehaviorMove) work).getRangedBehavior() == order))) {
					return true;
				}
			}
			return false;
		}

		private void register() {
			final CSimulation game = this.story.game;
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if (!this.paid.containsKey(unit)) {
					this.known.add(unit);
					this.paid.put(unit, unit.getUnitType().getGoldCost());
					this.reached.add((unit.isConstructing() ? "begun " : "made ") + unit.getTypeId());
				}
			}
		}

		String faults() {
			register();
			final CSimulation game = this.story.game;
			final StringBuilder faults = new StringBuilder();
			int worth = 0;
			final int[] food = new int[2];
			for (final CUnit unit : this.known) {
				worth += this.paid.get(unit);
				final AbstractCBehaviorBuild order = order(unit);
				if (order != null) {
					final War3ID type = (War3ID) TestObjects.get(order, "orderId");
					worth += game.getUnitData().getUnitType(type).getGoldCost();
					food[(int) TestObjects.get(order, "foodPayer")] += game.getUnitData().getUnitType(type).getFoodUsed();
					this.reached.add("on the way");
					if (!isThere(unit)) {
						faults.append(unit.getTypeId()).append(unit.getHandleId()).append(" is gone and keeps the price; ");
					}
					if (!isOn(unit, order)) {
						faults.append(unit.getTypeId()).append(unit.getHandleId()).append(" is idle and keeps the price; ");
					}
				}
				if (unit.isRemovedFromGame() || unit.isDead()) {
					continue;
				}
				food[unit.getPlayerIndex()] += unit.isUpgrading() ? 3 : unit.getFoodUsed();
				if (unit.isUpgrading()) {
					worth += UPGRADE;
				}
				if (unit.getTypeId().toString().equals("x0b4")) {
					worth += UPGRADE;
					this.reached.add("upgraded");
				}
				final War3ID[] queue = unit.getBuildQueue();
				final QueueItemType[] kinds = (QueueItemType[]) TestObjects.get(TestObjects.get(unit, "production"),
						"buildQueueTypes");
				for (int i = 0; i < queue.length; i++) {
					if (queue[i] != null) {
						worth += kinds[i] == QueueItemType.RESEARCH ? RESEARCH
								: game.getUnitData().getUnitType(queue[i]).getGoldCost();
						if ((i == 0) && (boolean) TestObjects.get(TestObjects.get(unit, "production"), "queuedUnitFoodPaid")
								&& (kinds[i] == QueueItemType.UNIT)) {
							food[unit.getPlayerIndex()] += game.getUnitData().getUnitType(queue[i]).getFoodUsed();
						}
					}
				}
			}
			final int gold = game.getPlayer(0).getGold() + game.getPlayer(1).getGold();
			if ((gold + worth) != this.money) {
				faults.append(gold + worth).append(" gold and not ").append(this.money).append("; ");
			}
			for (int player = 0; player < 2; player++) {
				if (food[player] != game.getPlayer(player).getFoodUsed()) {
					faults.append("player ").append(player).append(" has food ").append(game.getPlayer(player).getFoodUsed())
							.append(" and not ").append(food[player]).append("; ");
				}
			}
			return faults.toString();
		}

		/** What a worker that nothing keeps any more is still kept from. */
		String left() {
			final StringBuilder faults = new StringBuilder();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (isThere(unit) && unit.getTypeId().toString().startsWith("xw")
						&& !(boolean) TestObjects.get(TestObjects.get(unit, "orders"), "acceptingOrders")) {
					boolean inside = false;
					for (final CUnit building : this.story.game.getUnitsIncludingNew()) {
						inside |= isThere(building) && building.isConstructing() && (building.getWorker() == unit);
					}
					if (!inside) {
						faults.append(unit.getTypeId()).append(unit.getHandleId()).append(" takes no orders; ");
					}
				}
			}
			return faults.toString();
		}
	}

	@Test
	void whatWasPaidIsAlwaysSomewhere() throws IOException {
		final Set<String> reached = new TreeSet<>();
		final List<String> faults = new ArrayList<>();
		for (final int seed : IntStream.concat(IntStream.range(0, SEEDS), IntStream.of(FOUND)).toArray()) {
			final Yard yard = new Yard(seed, reached);
			final ContinuedGame game = new ContinuedGame(yard);
			String fault = "";
			for (int step = 2; (step <= END) && fault.isEmpty(); step++) {
				game.playTo(step);
				fault = yard.faults();
				if (fault.isEmpty() && (step == END)) {
					fault = yard.left();
				}
				if (!fault.isEmpty()) {
					faults.add(seed + ", step " + step + ": " + fault + " after "
							+ yard.done.subList(Math.max(0, yard.done.size() - 8), yard.done.size()));
				}
			}
			game.close();
		}
		assertEquals("", String.join("\n", faults));
		assertEquals(Set.of("begun x0b2", "begun x0b3", "begun x0b6", "cancelled", "made x001", "made xw01", "made xw02",
				"on the way", "researched", "upgraded"), reached);
	}
}

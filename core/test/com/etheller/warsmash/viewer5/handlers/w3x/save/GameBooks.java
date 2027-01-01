package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/** What has to be so after every step of any game: each unit and item in one place, the books of the players right. */
final class GameBooks {
	/** An order on what is gone may stand as long as a spell takes to end, not for ever. */
	private static final int LONGEST_ORDER_OF_NOTHING = 200;
	private static final int LONGEST_COOLDOWN = 200;
	/** An aura lets go of a unit every three seconds, one whose bearer is gone at the second of these. */
	private static final int LONGEST_HOLD = 130;
	private static final String[] COUNTED = { "x001", "x002", "x003", "x004", "x005", "x006", "x00c", "x0t1", "x0z1", "x0h1",
			"x0b1", "x0b2", "x0b3", "x0b4", "x0b5", "x0u1", "x0r1", "x0m2", "x0m3" };
	private static final String[] IN_WORK = { "x001", "x002", "x003", "x004", "x005", "x006", "x00c", "x0b2", "x0b3", "x0b5",
			"x0m3", "Rx01", "Rx02", "Xh01", "Xh02" };

	private final Map<COrder, Integer> ordersOfNothing = new IdentityHashMap<>();
	private static final int MOST_KEPT_BY_A_SPELL = 16;
	/** Deaths, what ends unfinished or finished, the return of heroes, new owners, sales, what the map did. */
	private static final int LOW_UPKEEP = 50;
	private static final Pattern EXPLAINS = Pattern
			.compile(": (did|event (20|27|28|30|31|34|37|4[1-6]|269|27[0-9]|280|308|315) )");
	private final int[] wealth = new int[2];
	private final Map<CUnit, ResourceType> carried = new IdentityHashMap<>();
	private final Map<CUnit, Integer> lastSeen = new IdentityHashMap<>();
	private boolean repaired;
	private boolean didBefore;
	private int said;

	/** What is wrong, each with the kind of fault before a colon, or nothing. */
	String faults(final ContinuedGame played) {
		final StringBuilder faults = new StringBuilder();
		final CSimulation game = played.game;
		final Set<CUnit> units = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			this.lastSeen.put(unit, game.getGameTurnTick());
			if (!units.add(unit)) {
				faults.append("twice in the game: ").append(unit.getTypeId()).append("; ");
			}
		}
		final StringBuilder books = new StringBuilder();
		for (int player = 0; player < 2; player++) {
			TownsByChanceTest.Town.countPlayer(books, game, player, COUNTED, IN_WORK);
		}
		if (books.length() > 0) {
			faults.append("books: ").append(books);
		}
		places(faults, units);
		orders(faults, game);
		abilities(faults, game, units);
		footprints(faults, game, units);
		cooldowns(faults, game);
		items(faults, game);
		money(faults, played);
		return faults.toString();
	}

	private static void places(final StringBuilder faults, final Set<CUnit> units) {
		final Set<CUnit> aboard = Collections.newSetFromMap(new IdentityHashMap<>());
		final Set<CUnit> inMines = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final CUnit unit : units) {
			if (unit.getCargoData() != null) {
				for (final CUnit passenger : cargo(unit)) {
					if (!aboard.add(passenger) || (passenger.getLoadedIn() != unit) || !units.contains(passenger)) {
						faults.append("aboard: ").append(passenger.getTypeId()).append(" in ").append(unit.getTypeId())
								.append("; ");
					}
				}
				if (unit.isDead() && !cargo(unit).isEmpty()) {
					faults.append("aboard the dead: ").append(unit.getTypeId()).append("; ");
				}
			}
			if (unit.getGoldMineData() instanceof CAbilityGoldMine) {
				for (final Object miner : (Collection<?>) TestObjects.get(unit.getGoldMineData(), "activeMiners")) {
					final CUnit inside = (CUnit) TestObjects.get(miner, "unit");
					if (!inMines.add(inside)) {
						faults.append("in two mines: ").append(inside.getTypeId()).append("; ");
					}
				}
			}
		}
		for (final CUnit unit : units) {
			if (unit.isLoaded() && !aboard.contains(unit)) {
				faults.append("aboard nowhere: ").append(unit.getTypeId()).append("; ");
			}
			if (inMines.contains(unit) && aboard.contains(unit)) {
				faults.append("in a mine and aboard: ").append(unit.getTypeId()).append("; ");
			}
			if (!(Math.abs(unit.getX()) < 10000) || !(Math.abs(unit.getY()) < 10000) || Float.isNaN(unit.getLife())
					|| Float.isNaN(unit.getMana())) {
				faults.append("numbers: ").append(unit.getTypeId()).append(" at ").append(unit.getX()).append("; ");
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static List<CUnit> cargo(final CUnit unit) {
		return (List<CUnit>) TestObjects.get(unit.getCargoData(), "cargoUnits");
	}

	private void orders(final StringBuilder faults, final CSimulation game) {
		final Map<COrder, Integer> before = new IdentityHashMap<>(this.ordersOfNothing);
		this.ordersOfNothing.clear();
		for (final CUnit unit : game.getUnits()) {
			// One that waits in the queue is dropped when its turn comes, which behind a harvest is never.
			final COrder order = unit.getCurrentOrder();
			if (order instanceof COrderTargetWidget) {
				final int handle = (Integer) TestObjects.get(order, "targetHandleId");
				final CWidget target = game.getWidget(handle);
				if (target == null) {
					final int steps = before.getOrDefault(order, 0) + 1;
					this.ordersOfNothing.put(order, steps);
					// One that is paused or stunned goes on with it later, one on its way finds out when it is there.
					if ((steps > LONGEST_ORDER_OF_NOTHING) && !unit.isPaused() && !unit.isDead() && !unit.isLoaded()
							&& !unit.isHidden() && !(unit.getCurrentBehavior() instanceof CBehaviorMove)) {
						faults.append("order of nothing: ").append(unit.getTypeId()).append(" ").append(order.getOrderId())
								.append(" in ").append(unit.getCurrentBehavior()).append("; ");
					}
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void abilities(final StringBuilder faults, final CSimulation game, final Set<CUnit> units) {
		final Set<CAbility> borne = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final CUnit unit : units) {
			borne.addAll(unit.getAbilities());
			borne.addAll((List<CAbility>) TestObjects.get(unit, "disabledAbilities"));
		}
		for (final CAbility ability : ((Map<Integer, CAbility>) TestObjects.get(game, "handleIdToAbility")).values()) {
			if (!borne.contains(ability)) {
				faults.append("borne by nobody: ").append(ability.getAlias()).append(" ")
						.append(ability.getClass().getSimpleName()).append("; ");
			}
		}
	}

	private static void footprints(final StringBuilder faults, final CSimulation game, final Set<CUnit> units) {
		final Set<Object> theirs = Collections.newSetFromMap(new IdentityHashMap<>());
		final Collection<?> there = (Collection<?>) TestObjects.get(game.getPathingGrid(), "dynamicPathingInstances");
		for (final CUnit unit : units) {
			if (unit.getPathingInstance() != null) {
				theirs.add(unit.getPathingInstance());
				if (!there.contains(unit.getPathingInstance())) {
					faults.append("footprint missing: ").append(unit.getTypeId()).append("; ");
				}
			}
		}
		for (final CDestructable tree : game.getDestructables()) {
			theirs.add(TestObjects.get(tree, tree.isDead() ? "pathingInstanceDeath" : "pathingInstance"));
		}
		int left = 0;
		for (final Object footprint : there) {
			if (!theirs.contains(footprint)) {
				left++;
			}
		}
		if (left > 0) {
			faults.append("footprints of nothing: ").append(left).append("; ");
		}
	}

	private static void cooldowns(final StringBuilder faults, final CSimulation game) {
		for (final CUnit unit : game.getUnits()) {
			for (final CAbility ability : unit.getAbilities()) {
				final War3ID key = ability.getAlias();
				if ((key != null) && (unit.getCooldownRemainingTicks(game, key) > LONGEST_COOLDOWN)) {
					faults.append("cooldown: ").append(unit.getTypeId()).append(" ").append(key).append("; ");
				}
			}
		}
	}

	private static void items(final StringBuilder faults, final CSimulation game) {
		final Set<CItem> held = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			final CAbilityInventory inventory = unit.getInventoryData();
			for (int slot = 0; (inventory != null) && (slot < inventory.getItemCapacity()); slot++) {
				final CItem item = inventory.getItemInSlot(slot);
				if ((item != null) && (!held.add(item) || item.isRemoved() || item.isDead() || !item.isHidden()
						|| (item.getContainedUnit() != unit))) {
					faults.append("item: ").append(item.getTypeId()).append(" is not only here; ");
				}
			}
		}
		for (final CItem item : game.getItems()) {
			if (!held.contains(item) && (item.getContainedUnit() != null) && !item.getContainedUnit().isRemovedFromGame()) {
				faults.append("item: ").append(item.getTypeId()).append(" is nowhere; ");
			}
		}
	}

	/**
	 * What the players have, what lies in the mines, what the workers carry and what is paid for work not done yet:
	 * together it changes only when something is finished, sold or lost, which the script hears. Lumber also grows.
	 */
	private void money(final StringBuilder faults, final ContinuedGame played) {
		final CSimulation game = played.game;
		final int[] now = new int[2];
		boolean repairs = false;
		boolean did = false;
		boolean explained = game.getGameTurnTick() < 3;
		// The neutral ones too: a mine may be given to them.
		for (int i = 0; i < 16; i++) {
			final CPlayer player = game.getPlayer(i);
			now[0] += player.getGold();
			now[1] += player.getLumber();
			// Of what is brought in, the upkeep keeps a part.
			explained |= player.getFoodUsed() > LOW_UPKEEP;
			if ((player.getGold() < 0) || (player.getLumber() < 0)) {
				faults.append("owes: player ").append(i).append("; ");
			}
		}
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			if (unit.isRemovedFromGame()) {
				continue;
			}
			if (!unit.isDead() && (unit.getGoldMineData() instanceof CAbilityGoldMine)) {
				now[0] += unit.getGoldMineData().getGold();
			}
			final CAbilityHarvest harvest = unit.getFirstAbilityOfType(CAbilityHarvest.class);
			if ((harvest != null) && !unit.isDead() && (harvest.getCarriedResourceAmount() > 0)) {
				// One that starts on the other resource throws away what it has.
				explained |= this.carried.put(unit, harvest.getCarriedResourceType()) != harvest.getCarriedResourceType();
				now[harvest.getCarriedResourceType() == ResourceType.GOLD ? 0 : 1] += harvest.getCarriedResourceAmount();
			}
			inWork(game, unit, now);
			repairs |= unit.getCurrentBehavior() instanceof AbstractCBehaviorRepair;
		}
		for (; this.said < played.said.size(); this.said++) {
			explained |= EXPLAINS.matcher(played.said.get(this.said)).find();
			did |= played.said.get(this.said).contains(": did");
		}
		// What is removed late in a step is gone in the next.
		explained |= this.didBefore;
		this.didBefore = did;
		if (!explained && ((now[0] > this.wealth[0])
				|| (!repairs && !this.repaired && ((now[0] < this.wealth[0]) || (now[1] < this.wealth[1]))))) {
			faults.append("money: ").append(this.wealth[0]).append(" gold are ").append(now[0]).append(", ")
					.append(this.wealth[1]).append(" lumber ").append(now[1]).append("; ");
		}
		this.repaired = repairs;
		this.wealth[0] = now[0];
		this.wealth[1] = now[1];
	}

	/** Adds what the unit's queue, its own construction and the building it is on its way to have cost. */
	private static void inWork(final CSimulation game, final CUnit unit, final int[] now) {
		final Object production = TestObjects.get(unit, "production");
		final Object unpaid = TestObjects.get(production, "unpaidItem");
		final War3ID[] queue = unit.getBuildQueue();
		final QueueItemType[] kinds = (QueueItemType[]) TestObjects.get(production, "buildQueueTypes");
		final int[] levels = (int[]) TestObjects.get(production, "buildQueueLevelPaid");
		for (int i = 0; (i < queue.length) && (queue[i] != null) && !unit.isDead(); i++) {
			if ((i == 0) && (queue[i] == unpaid)) {
				continue;
			}
			if (kinds[i] == QueueItemType.RESEARCH) {
				final CUpgradeType upgrade = game.getUpgradeData().getType(queue[i]);
				final int level = levels[i] - 1;
				now[0] += upgrade.getGoldCost(level);
				now[1] += upgrade.getLumberCost(level);
			}
			else if (kinds[i] == QueueItemType.HERO_REVIVE) {
				final CUnit hero = game.getUnit(queue[i].getValue());
				final int level = hero.getHeroData().getHeroLevel();
				now[0] += game.getGameplayConstants().getHeroReviveGoldCost(hero.getUnitType().getGoldCost(), level);
				now[1] += game.getGameplayConstants().getHeroReviveLumberCost(hero.getUnitType().getLumberCost(), level);
			}
			else if (!((boolean[]) TestObjects.get(production, "buildQueueHeroToken"))[i]) {
				add(now, game.getUnitData().getUnitType(queue[i]));
			}
		}
		if (unit.isUpgrading()) {
			final CUnitType to = game.getUnitData().getUnitType((War3ID) TestObjects.get(production, "upgradeIdType"));
			add(now, to);
			if (game.getGameplayConstants().isRelativeUpgradeCosts()) {
				now[0] -= unit.getUnitType().getGoldCost();
				now[1] -= unit.getUnitType().getLumberCost();
			}
		}
		else if (unit.isConstructing() && !unit.isDead()) {
			add(now, unit.getUnitType());
		}
		// Also of one that is stunned on its way.
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof AbstractCAbilityBuild) {
				final Object build = TestObjects.get(ability, "buildBehavior");
				if ((Boolean) TestObjects.get(build, "charged")) {
					add(now, game.getUnitData().getUnitType((War3ID) TestObjects.get(build, "orderId")));
				}
			}
		}
	}

	/** The lists that still hold units that are gone, after some rest. */
	String leftOvers(final ContinuedGame played) {
		final StringBuilder faults = new StringBuilder();
		this.lastSeen.values().removeIf(step -> step < (played.game.getGameTurnTick() - LONGEST_HOLD));
		new LongScene.Reach(played.game).goneUnits(this.lastSeen.keySet()).forEach((way, units) -> {
			// A place for one that is set anew each time does not grow; a camp keeps those it was made of.
			if (way.matches(" < [^ ]*(\\[\\]|\\{\\}|\\{key\\}).*") && !way.contains("GlobalScope")
					&& !way.contains("CreepCamp") && !way.contains("waitingHandles")
					&& !way.contains("pathfindingProcessors") && !way.contains("selectedPlayerUnit") && !way.contains("spellRangeUnits") && !way.contains("ignoredHeroes") && !way.contains("localStore{}")) {
				faults.append("still held").append(way.replaceAll(" <", " by")).append(": ").append(units).append(" units; ");
			}
		});
		for (final CUnit unit : played.game.getUnits()) {
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof AbilityBuilderAbility) {
					final Map<String, Object> store = ((AbilityBuilderAbility) ability).getLocalStore();
					// What a cast keeps for itself has its number behind a hash.
					if ((store != null)
							&& (store.keySet().stream().filter(key -> key.matches(".*#\\d+")).count() > MOST_KEPT_BY_A_SPELL)) {
						faults.append("kept by a spell: ").append(ability.getAlias()).append(" ").append(store.keySet()).append("; ");
					}
				}
			}
		}
		return faults.toString();
	}

	private static void add(final int[] now, final CUnitType type) {
		now[0] += type.getGoldCost();
		now[1] += type.getLumberCost();
	}
}

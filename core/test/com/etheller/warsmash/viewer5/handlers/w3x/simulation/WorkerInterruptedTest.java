package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/**
 * Whatever a worker does and whatever happens to it: it holds no place, no food and no gold afterwards, and it or the
 * next one can work.
 */
class WorkerInterruptedTest extends BuildingTestWorld {
	private static final War3ID MINE = War3ID.fromString("ngol");
	private static final War3ID HAUNTED = War3ID.fromString("ugol");
	private static final War3ID ACOLYTE = War3ID.fromString("uac2");
	private static final War3ID WOOD = War3ID.fromString("LTlt");
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int NEUTRAL = PLAYERS - 1;
	private static final int GOLD = 12500;
	private static final int LOAD = 10;

	private enum Job {
		WALKS_TO_ITS_SITE(Race.HUMAN), BUILDS(Race.HUMAN), BUILDS_INSIDE(Race.ORC), IS_IN_THE_TREE_IT_BECOMES(Race.NIGHT_ELF),
		HAS_SUMMONED(Race.UNDEAD), REPAIRS(null), WALKS_TO_THE_MINE(null), IS_IN_THE_MINE(null), WAITS_AT_THE_MINE(null),
		CARRIES_GOLD(null), CUTS_WOOD(null), IS_AT_THE_HAUNTED_MINE(null), IS_ON_A_TREE(null);

		private final Race builds;

		Job(final Race builds) {
			this.builds = builds;
		}
	}

	private enum Act {
		KILLED, GIVEN, TYPE_CHANGED, HIDDEN, REMOVED, PAUSED, STUNNED, LOADED, TARGET_KILLED, TARGET_REMOVED, SITE_CANCELLED
	}

	private static final EnumSet<Act> LASTING = EnumSet.of(Act.GIVEN, Act.TYPE_CHANGED, Act.HIDDEN, Act.PAUSED, Act.STUNNED,
			Act.LOADED);
	private static final EnumSet<Act> THEN = EnumSet.of(Act.KILLED, Act.REMOVED, Act.GIVEN, Act.TYPE_CHANGED);

	private CUnit worker;
	private CUnit target;
	private CUnit mine;
	private CDestructable tree;
	private CUnit zeppelin;
	/** The load of a worker that died or can no longer carry. */
	private int lost;

	@BeforeEach
	void moreTypes() {
		for (final War3ID id : new War3ID[] { MINE, HAUNTED }) {
			final CUnitType type = type(id, true, 0, 0, 0);
			TestObjects.set(type, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		type(ACOLYTE, false, 1, 0, 0);
		type(WISP, false, 1, 0, 0);
		for (final War3ID id : new War3ID[] { ACOLYTE, WISP, Race.HUMAN.worker, Race.ORC.worker, Race.NIGHT_ELF.worker,
				Race.UNDEAD.worker }) {
			TestObjects.set(this.types.get(id), "cargoSize", 1);
			TestObjects.set(this.types.get(id), "foodUsed", 1);
		}
		destructableType(WOOD, CTargetType.TREE, 500, 0, closed(2, 2), null);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		super.addAbilities(simulation, unit, typeId);
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(MINE)) {
			unit.add(simulation, new CAbilityGoldMine(id, ID, ID, GOLD, 1f, 1));
		}
		else if (typeId.equals(HAUNTED)) {
			unit.add(simulation, (CAbility) new CAbilityBlightedGoldMine(id, ID, ID, LOAD, 1f, 1, 200f));
		}
		else if (typeId.equals(HALL)) {
			unit.add(simulation, (CAbility) new CAbilityReturnResources(id, ID, ID,
					EnumSet.of(ResourceType.GOLD, ResourceType.LUMBER)));
		}
		else if (typeId.equals(Race.HUMAN.worker)) {
			unit.add(simulation, (CAbility) new CAbilityHarvest(id, ID, ID, 1, LOAD, LOAD, 100f, 1f));
		}
		else if (typeId.equals(ACOLYTE)) {
			unit.add(simulation, (CAbility) new CAbilityAcolyteHarvest(id, ID, ID, 100f, 1f));
		}
		else if (typeId.equals(WISP)) {
			unit.add(simulation, (CAbility) new CAbilityWispHarvest(id, ID, ID, 5, 0f, 100f, 1f));
		}
		else if (typeId.equals(ZEPPELIN)) {
			unit.add(simulation, new CAbilityCargoHold(id, ID, ID, 8, 0, 100, EnumSet.of(CTargetType.GROUND)));
		}
	}

	private CUnit at(final War3ID type, final float x, final float y) {
		return unit(type, OWNER, x, y);
	}

	private int load(final CUnit unit) {
		final CAbilityHarvest harvest = unit.getFirstAbilityOfType(CAbilityHarvest.class);
		return harvest == null ? 0 : harvest.getCarriedResourceAmount();
	}

	private void until(final BooleanSupplier condition, final String when) {
		for (int i = 0; !condition.getAsBoolean(); i++) {
			assertTrue(i < (20 * SECOND), when + " never came to its work");
			run(1);
		}
	}

	private void start(final Job job, final int moment) throws IOException {
		newGame();
		this.target = null;
		this.mine = null;
		this.tree = null;
		this.zeppelin = null;
		this.lost = 0;
		if (job.builds != null) {
			this.worker = at(job.builds.worker, SITE_X - 500, SITE_Y);
			if (job == Job.WALKS_TO_ITS_SITE) {
				assertTrue(this.worker.order(this.game, LODGE.getValue(), new AbilityPointTarget(SITE_X, SITE_Y)));
			}
			else {
				this.target = startSite(job.builds, this.worker);
			}
		}
		else if (job == Job.REPAIRS) {
			this.worker = at(Race.HUMAN.worker, SITE_X - 300, SITE_Y);
			this.target = at(HALL, SITE_X, SITE_Y);
			this.target.setLife(this.game, 200);
			assertTrue(this.worker.order(this.game, OrderIds.repair, this.target));
			until(() -> this.target.getLife() > 200, "the repair");
		}
		else if (job == Job.IS_ON_A_TREE) {
			this.tree = destructable(WOOD, SITE_X, SITE_Y);
			this.worker = at(WISP, SITE_X - 300, SITE_Y);
			assertTrue(this.worker.order(this.game, OrderIds.wispharvest, this.tree));
			until(() -> this.game.isTreeOwned(this.tree), "the wisp");
		}
		else if (job == Job.CUTS_WOOD) {
			at(HALL, SITE_X - 900, SITE_Y);
			this.tree = destructable(WOOD, SITE_X, SITE_Y);
			this.worker = at(Race.HUMAN.worker, SITE_X - 300, SITE_Y);
			assertTrue(this.worker.order(this.game, OrderIds.harvest, this.tree));
			until(() -> load(this.worker) > 0, "the axe");
		}
		else {
			this.mine = unit(MINE, NEUTRAL, SITE_X, SITE_Y);
			this.target = this.mine;
			at(HALL, SITE_X - 900, SITE_Y);
			if (job == Job.IS_AT_THE_HAUNTED_MINE) {
				this.target = at(HAUNTED, SITE_X, SITE_Y);
				this.target.getOverlayedGoldMineData().setParentMine(this.mine, this.mine.getGoldMineData());
				this.mine.setHidden(true);
				this.mine.setPaused(true, this.game);
				this.worker = at(ACOLYTE, SITE_X - 400, SITE_Y);
				assertTrue(this.worker.order(this.game, OrderIds.acolyteharvest, this.target));
				until(() -> hauntedPlaces() == 1, "the acolyte");
			}
			else {
				if (job == Job.WAITS_AT_THE_MINE) {
					final CUnit first = at(Race.HUMAN.worker, SITE_X - 300, SITE_Y + 100);
					TestObjects.set(this.mine.getGoldMineData(), "miningDuration", 6f);
					assertTrue(first.order(this.game, OrderIds.harvest, this.mine));
					until(first::isHidden, "the first miner");
				}
				this.worker = at(Race.HUMAN.worker, SITE_X - 400, SITE_Y);
				assertTrue(this.worker.order(this.game, OrderIds.harvest, this.mine));
				if (job == Job.WAITS_AT_THE_MINE) {
					until(() -> ((List<?>) TestObjects.get(this.mine.getGoldMineData(), "waitingMiners")).size() == 1,
							"the waiting one");
				}
				if (job == Job.IS_IN_THE_MINE) {
					until(this.worker::isHidden, "the miner");
				}
				if (job == Job.CARRIES_GOLD) {
					until(() -> load(this.worker) == LOAD, "the carrier");
				}
			}
		}
		run(moment);
	}

	private int hauntedPlaces() {
		return (Integer) TestObjects.get(this.target.getFirstAbilityOfType(CAbilityBlightedGoldMine.class),
				"currentActiveMinerCount");
	}

	private static boolean happens(final Job job, final Act act) {
		switch (act) {
		case LOADED:
			// who is inside cannot be loaded
			return (job != Job.BUILDS_INSIDE) && (job != Job.IS_IN_THE_TREE_IT_BECOMES) && (job != Job.IS_IN_THE_MINE);
		case TARGET_KILLED:
		case TARGET_REMOVED:
			return job != Job.WALKS_TO_ITS_SITE;
		case SITE_CANCELLED:
			return (job.builds != null) && (job != Job.WALKS_TO_ITS_SITE);
		default:
			return true;
		}
	}

	private void act(final Act act) {
		if ((act == Act.KILLED) || (act == Act.REMOVED) || (act == Act.TYPE_CHANGED)) {
			this.lost += load(this.worker);
		}
		switch (act) {
		case KILLED:
			this.worker.kill(this.game);
			break;
		case GIVEN:
			this.worker.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
			this.worker.setTypeId(this.game, FOOTMAN, true);
			break;
		case HIDDEN:
			script("ShowUnit", handle(this.worker), BooleanJassValue.FALSE);
			break;
		case REMOVED:
			script("RemoveUnit", handle(this.worker));
			break;
		case PAUSED:
			script("PauseUnit", handle(this.worker), BooleanJassValue.TRUE);
			break;
		case STUNNED:
			stun(this.worker);
			break;
		case LOADED:
			this.zeppelin = at(ZEPPELIN, this.worker.getX(), this.worker.getY());
			CAbilityLoad.loadUnit(this.game, this.zeppelin, this.worker, false);
			break;
		case TARGET_KILLED:
			if (this.tree != null) {
				this.tree.setLife(this.game, 0);
			}
			else {
				this.target.kill(this.game);
			}
			break;
		case TARGET_REMOVED:
			if (this.tree != null) {
				this.game.removeDestructable(this.tree);
			}
			else {
				script("RemoveUnit", handle(this.target));
			}
			break;
		case SITE_CANCELLED:
			assertTrue(this.target.order(this.game, OrderIds.cancel, null));
			break;
		}
	}

	private void undo(final Act act) {
		switch (act) {
		case HIDDEN:
			script("ShowUnit", handle(this.worker), BooleanJassValue.TRUE);
			break;
		case PAUSED:
			script("PauseUnit", handle(this.worker), BooleanJassValue.FALSE);
			break;
		case STUNNED:
			((List<?>) TestObjects.get(this.worker, "stateModBuffs")).clear();
			this.worker.computeUnitState(this.game, StateModBuffType.STUN);
			break;
		case LOADED:
			this.zeppelin.kill(this.game);
			break;
		default:
			break;
		}
	}

	private int standing() {
		int count = 0;
		for (final CUnit unit : this.game.getUnits()) {
			count += (unit.getTypeId().equals(LODGE) || unit.getTypeId().equals(TREE)) && !isGone(unit) ? 1 : 0;
		}
		return count;
	}

	private int gold() {
		return player(OWNER).getGold() + player(OWNER + 1).getGold();
	}

	private boolean isInTheMine() {
		return (this.mine != null) && ((List<?>) TestObjects.get(this.mine.getGoldMineData(), "activeMiners")).stream()
				.anyMatch(miner -> TestObjects.get(miner, "unit") == this.worker);
	}

	/** The second act, if there is one, comes while the first still holds. */
	private void play(final Job job, final Act act, final Act then, final int moment, final int pause)
			throws IOException {
		final String when = job + " " + act + (then == null ? "" : " THEN " + then) + " after " + moment + " for " + pause;
		start(job, moment);
		assertEquals("", accounts(), when + " before");
		final int sites = standing();
		act(act);
		run(pause);
		assertEquals("", accounts(), when + " at once");
		if (act == Act.LOADED) {
			assertNothingHeld(when + " in the transport");
		}
		if (then != null) {
			act(then);
			run(pause);
			assertEquals("", accounts(), when + " after the second");
		}
		if (!isGone(this.worker) || (act == Act.LOADED)) {
			undo(act);
		}
		run(2);
		final boolean changed = (act == Act.TYPE_CHANGED) || (then == Act.TYPE_CHANGED);
		if (isGone(this.worker) || changed) {
			assertNothingHeld(when);
		}
		if (isInTheMine()) {
			run(2 * SECOND);
		}
		// one inside a building that goes up comes out with its end, or is used up by it
		final boolean staysInside = ((job == Job.BUILDS_INSIDE) || (job == Job.IS_IN_THE_TREE_IT_BECOMES))
				&& !isGone(this.target);
		if (!staysInside) {
			assertEquals("", free(this.worker), when);
			run(SECOND);
			assertNothingHeld(when);
		}
		assertGold(job, act, sites, when);
		run(15 * SECOND);
		if (staysInside) {
			assertFalse(this.target.isConstructing(), when);
			assertEquals("", free(this.worker), when + " in the end");
		}
		assertEquals("", accounts(), when + " in the end");
		assertGold(job, act, sites, when + " in the end");
		assertTheNextCanWork(job, when);
	}

	/** What was paid stands there or came back once; what was mined was handed in, is carried or is lost with its bearer. */
	private void assertGold(final Job job, final Act act, final int sites, final String when) {
		if (job.builds != null) {
			final int lost = act == Act.SITE_CANCELLED ? COST / 4
					: (sites > 0) && ((act == Act.TARGET_KILLED) || (act == Act.TARGET_REMOVED)) ? COST : 0;
			assertEquals((2 * MONEY) - lost - (standing() * COST), gold(), when + " gold");
		}
		else if ((this.mine != null) && (job != Job.IS_AT_THE_HAUNTED_MINE)) {
			int carried = 0;
			for (final CUnit unit : allUnits()) {
				carried += isGone(unit) ? 0 : load(unit);
			}
			final int mined = GOLD - this.mine.getGoldMineData().getGold();
			final int missing = mined - carried - (gold() - (2 * MONEY));
			assertEquals(this.lost, missing, when + " misses gold of " + mined);
		}
	}

	private void assertNothingHeld(final String when) {
		if (this.tree != null) {
			assertFalse(this.game.isTreeOwned(this.tree), when + " holds the tree");
		}
		if ((this.target != null) && !isGone(this.target)
				&& (this.target.getFirstAbilityOfType(CAbilityBlightedGoldMine.class) != null)) {
			assertEquals(0, hauntedPlaces(), when + " holds a place");
		}
		if (this.mine != null) {
			assertFalse(isInTheMine(), when + " is still in the mine");
		}
	}

	private void assertTheNextCanWork(final Job job, final String when) {
		if (this.tree != null) {
			if (this.tree.isDead() || (job != Job.IS_ON_A_TREE)) {
				return;
			}
			final CUnit next = at(WISP, SITE_X - 300, SITE_Y);
			assertTrue(next.order(this.game, OrderIds.wispharvest, this.tree), when);
			run(5 * SECOND);
			assertTrue(this.game.isTreeOwned(this.tree), when + " the next wisp");
		}
		else if ((this.mine != null) && !isGone(this.target)) {
			final boolean haunted = job == Job.IS_AT_THE_HAUNTED_MINE;
			final CUnit next = at(haunted ? ACOLYTE : Race.HUMAN.worker, SITE_X - 400, SITE_Y);
			final int before = this.mine.getGoldMineData().getGold();
			assertTrue(next.order(this.game, haunted ? OrderIds.acolyteharvest : OrderIds.harvest, this.target), when);
			run(12 * SECOND);
			assertTrue(this.mine.getGoldMineData().getGold() < before, when + " the next miner");
		}
	}

	@ParameterizedTest
	@EnumSource(Job.class)
	void nothingStaysBehind(final Job job) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			if (!happens(job, act)) {
				continue;
			}
			for (final int moment : new int[] { 0, 7, 16 }) {
				for (final int pause : new int[] { 1, 2 * SECOND }) {
					cases.add(() -> play(job, act, null, moment, pause));
					for (final Act then : THEN) {
						if ((then != act) && LASTING.contains(act)) {
							cases.add(() -> play(job, act, then, moment, pause));
						}
					}
				}
			}
		}
		assertAll(cases);
	}
}

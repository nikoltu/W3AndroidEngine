package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Whatever happens to a building in the middle of its work leaves no food, gold, stock, occupant or ground behind. */
class BuildingInterruptedTest extends BuildingTestWorld {
	private static final War3ID REFILL = War3ID.fromString("Ambt");
	private static final War3ID CREW = War3ID.fromString("Abun");
	private static final War3ID INCOME = War3ID.fromString("Aegm");
	private static final War3ID WISPS = War3ID.fromString("Aenc");
	private static final War3ID ROOT = War3ID.fromString("Aro1");
	private static final War3ID AGES = War3ID.fromString("etoa");
	private static final War3ID WELL = War3ID.fromString("emow");
	private static final War3ID GREAT_WELL = War3ID.fromString("emo2");
	private static final War3ID CAMP = War3ID.fromString("nmer");
	private static final War3ID GREAT_CAMP = War3ID.fromString("nme2");
	private static final War3ID BURROW = War3ID.fromString("otrb");
	private static final War3ID GREAT_BURROW = War3ID.fromString("otr2");
	private static final War3ID MINE = War3ID.fromString("ngol");
	private static final War3ID ENTANGLED = War3ID.fromString("egol");
	private static final War3ID GREAT_ENTANGLED = War3ID.fromString("ego2");
	private static final int GOLD = 10000;
	private static final int STOCK = 2;
	private static final int RESTOCK = 5;

	private enum Job {
		TRAINS, RESEARCHES, UPGRADES, REFILLS, SELLS, CREW_INSIDE, WISPS_INSIDE, UPROOTS, WALKS_UPROOTED, TAKES_ROOT
	}

	private enum Act {
		KILLED, GIVEN, PAUSED, STUNNED, HIDDEN, REMOVED, TYPE_CHANGED, MADE_ANOTHER_KIND, PLAYER_LEFT, PLAYER_REMOVED, INSIDE_KILLED,
		INSIDE_GIVEN, INSIDE_REMOVED
	}

	private static final EnumSet<Act> LASTING = EnumSet.complementOf(EnumSet.of(Act.KILLED, Act.REMOVED));
	private static final EnumSet<Act> THEN = EnumSet.of(Act.KILLED, Act.GIVEN, Act.REMOVED, Act.TYPE_CHANGED, Act.PLAYER_LEFT);

	private int building;
	private int mine;
	private int patient;
	private final List<Integer> crew = new ArrayList<>();
	private final List<Integer> dead = new ArrayList<>();

	@BeforeEach
	void moreBuildings() {
		for (final War3ID id : new War3ID[] { AGES, WELL, GREAT_WELL, CAMP, GREAT_CAMP, BURROW, GREAT_BURROW, MINE, ENTANGLED,
				GREAT_ENTANGLED }) {
			final CUnitType type = type(id, true, 0, 0, 0);
			TestObjects.set(type, "maxLife", 1000);
			TestObjects.set(type, "deathTime", (float) DEATH);
			TestObjects.set(type, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		for (final War3ID id : new War3ID[] { WELL, GREAT_WELL }) {
			TestObjects.set(this.types.get(id), "abilityList", new ArrayList<>(List.of(REFILL)));
			TestObjects.set(this.types.get(id), "foodMade", id.equals(WELL) ? 10 : 11);
			TestObjects.set(this.types.get(id), "manaMaximum", id.equals(WELL) ? 200 : 300);
			TestObjects.set(this.types.get(id), "manaRegen", id.equals(WELL) ? 2f : 3f);
		}
		for (final War3ID id : new War3ID[] { BURROW, GREAT_BURROW }) {
			TestObjects.set(this.types.get(id), "abilityList", new ArrayList<>(List.of(CREW)));
			TestObjects.set(this.types.get(id), "foodMade", id.equals(BURROW) ? 10 : 11);
		}
		for (final War3ID id : new War3ID[] { CAMP, GREAT_CAMP }) {
			TestObjects.set(this.types.get(id), "unitsSold", new ArrayList<>(List.of(FOOTMAN)));
		}
		for (final War3ID id : new War3ID[] { ENTANGLED, GREAT_ENTANGLED }) {
			TestObjects.set(this.types.get(id), "abilityList", new ArrayList<>(List.of(INCOME, WISPS)));
		}
		for (final War3ID id : new War3ID[] { TREE, AGES }) {
			TestObjects.set(this.types.get(id), "speed", 270);
			TestObjects.set(this.types.get(id), "movementType", MovementType.FOOT);
			TestObjects.set(this.types.get(id), "defenseType", CDefenseType.FORT);
			TestObjects.set(this.types.get(id), "abilityList", new ArrayList<>(List.of(ROOT)));
			TestObjects.set(this.types.get(id), "classifications", EnumSet.of(CUnitClassification.ANCIENT));
		}
		TestObjects.set(this.types.get(AGES), "foodMade", 8);
		for (final War3ID id : new War3ID[] { Race.ORC.worker, Race.NIGHT_ELF.worker }) {
			TestObjects.set(this.types.get(id), "classifications", EnumSet.of(CUnitClassification.PEON));
		}
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT }) {
			TestObjects.set(this.types.get(id), "stockMax", STOCK);
			TestObjects.set(this.types.get(id), "stockInitial", STOCK);
			TestObjects.set(this.types.get(id), "stockReplenishInterval", RESTOCK);
		}
	}

	@Override
	void prepare() {
		super.prepare();
		@SuppressWarnings("unchecked")
		final Map<War3ID, CUnitType> made = (Map<War3ID, CUnitType>) TestObjects.get(this.game.getUnitData(),
				"unitIdToUnitType");
		made.putAll(this.types);
	}

	@Override
	CAbility newAbility(final War3ID ability, final int handleId) {
		if (ability.equals(REFILL)) {
			final CAbilityMoonWell well = new CAbilityMoonWell(handleId, REFILL);
			TestObjects.set(well, "targetsAllowed", EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND));
			TestObjects.set(well, "requirements", new ArrayList<>());
			TestObjects.set(well, "hitPointsGained", 0.5f);
			TestObjects.set(well, "manaGained", 0.5f);
			well.setCastRange(500);
			return well;
		}
		if (ability.equals(CREW)) {
			return (CAbility) new CAbilityCargoHoldBurrow(handleId, CREW, CREW, 4, 0, 300, EnumSet.of(CTargetType.GROUND));
		}
		if (ability.equals(INCOME)) {
			final CAbilityEntangledMine income = new CAbilityEntangledMine(handleId, INCOME, INCOME);
			TestObjects.set(income, "goldPerInterval", 10);
			TestObjects.set(income, "intervalDuration", 1f);
			return (CAbility) income;
		}
		if (ability.equals(WISPS)) {
			return (CAbility) new CAbilityCargoHoldEntangledMine(handleId, WISPS, WISPS, 5, 0.5f, 100f,
					EnumSet.of(CTargetType.GROUND));
		}
		return new CAbilityRoot(handleId, ROOT, ROOT, 0, 0, false, CDefenseType.LARGE, 2, 2);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		super.addAbilities(simulation, unit, typeId);
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(TREE) || typeId.equals(AGES)) {
			unit.add(simulation, new CAbilityMove(id));
		}
		else if (typeId.equals(CAMP)) {
			unit.add(simulation, new CAbilitySellUnits(id, List.of(FOOTMAN)));
		}
		else if (typeId.equals(MINE)) {
			unit.add(simulation, new CAbilityGoldMine(id, MINE, MINE, GOLD, 1f, 1));
		}
	}

	@Override
	void onEvent(final String name, final CUnit unit) {
		if (name.equals("death")) {
			this.dead.add(unit.getHandleId());
		}
	}

	private static War3ID typeOf(final Job job) {
		switch (job) {
		case REFILLS:
			return WELL;
		case SELLS:
			return CAMP;
		case CREW_INSIDE:
			return BURROW;
		case WISPS_INSIDE:
			return ENTANGLED;
		case UPROOTS:
		case WALKS_UPROOTED:
		case TAKES_ROOT:
			return TREE;
		default:
			return HALL;
		}
	}

	private static War3ID next(final War3ID type) {
		return type.equals(WELL) ? GREAT_WELL : type.equals(CAMP) ? GREAT_CAMP : type.equals(BURROW) ? GREAT_BURROW
				: type.equals(ENTANGLED) ? GREAT_ENTANGLED : type.equals(TREE) ? AGES : type.equals(HALL) ? CASTLE : type;
	}

	private void board(final Race race, final CUnit into) {
		for (int i = 0; i < 3; i++) {
			final CUnit worker = unit(race.worker, OWNER, SITE_X + 200, SITE_Y + (i * 64));
			this.crew.add(worker.getHandleId());
			if (race == Race.ORC) {
				into.getCargoData().checkBeforeQueue(this.game, into, OWNER, OrderIds.smart, false, worker);
			}
			else {
				into.getCargoData().addUnit(into, worker);
				worker.setHidden(true);
				worker.setPaused(true, this.game);
			}
			assertEquals(into, worker.getLoadedIn());
		}
	}

	private void start(final Job job) throws IOException {
		newGame();
		this.told.clear();
		this.dead.clear();
		this.crew.clear();
		this.mine = 0;
		this.patient = 0;
		if (job == Job.WISPS_INSIDE) {
			this.mine = unit(MINE, OWNER + 3, SITE_X, SITE_Y).getHandleId();
			at(this.mine).setHidden(true);
			at(this.mine).setPaused(true, this.game);
		}
		final CUnit unit = unit(typeOf(job), OWNER, SITE_X, SITE_Y);
		this.building = unit.getHandleId();
		switch (job) {
		case TRAINS:
			assertTrue(unit.order(this.game, FOOTMAN.getValue(), null));
			assertTrue(unit.order(this.game, KNIGHT.getValue(), null));
			break;
		case RESEARCHES:
			assertTrue(unit.order(this.game, WISH.getValue(), null));
			break;
		case UPGRADES:
			assertTrue(unit.order(this.game, KEEP.getValue(), null));
			break;
		case REFILLS: {
			unit.setMaximumMana(200);
			unit.setMana(200);
			unit.getFirstAbilityOfType(CAbilityMoonWell.class).setAutoCastOn(this.game, unit, true, true);
			final CUnit hurt = unit(FOOTMAN, OWNER, SITE_X + 250, SITE_Y);
			hurt.setLife(this.game, 100);
			this.patient = hurt.getHandleId();
			break;
		}
		case SELLS:
			run(1);
			unit.order(this.game, FOOTMAN.getValue(), null);
			assertEquals(1, unitsOf(FOOTMAN).size());
			assertEquals(STOCK - 1, unit.getFirstAbilityOfType(CAbilitySellUnits.class).getStock(FOOTMAN));
			break;
		case CREW_INSIDE:
			board(Race.ORC, unit);
			break;
		case WISPS_INSIDE:
			unit.getOverlayedGoldMineData().setParentMine(at(this.mine), at(this.mine).getGoldMineData());
			board(Race.NIGHT_ELF, unit);
			break;
		default:
			assertTrue(unit.order(this.game, OrderIds.unroot, null));
			if (job != Job.UPROOTS) {
				run((2 * SECOND) + 2);
				assertTrue(unit.isUprooted());
				if (job == Job.WALKS_UPROOTED) {
					assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(SITE_X, SITE_Y - 800)));
				}
				else {
					assertTrue(unit.order(this.game, OrderIds.root, new AbilityPointTarget(SITE_X, SITE_Y - 128)));
				}
			}
			break;
		}
	}

	private void act(final Act act) {
		if (act.name().startsWith("INSIDE") && this.crew.isEmpty()) {
			return;
		}
		final CUnit unit = at(act.name().startsWith("INSIDE") ? this.crew.get(1) : this.building);
		if (isGone(unit)) {
			return;
		}
		switch (act) {
		case KILLED:
		case INSIDE_KILLED:
			unit.kill(this.game);
			break;
		case GIVEN:
		case INSIDE_GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case REMOVED:
		case INSIDE_REMOVED:
			script("RemoveUnit", handle(unit));
			break;
		case PAUSED:
			script("PauseUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case STUNNED:
			stun(unit);
			break;
		case HIDDEN:
			script("ShowUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case TYPE_CHANGED:
		case MADE_ANOTHER_KIND:
			unit.setTypeId(this.game, act == Act.TYPE_CHANGED ? next(unit.getTypeId()) : LODGE, true);
			// as the spells that transform a unit do
			if (!isGone(unit)) {
				player(unit.getPlayerIndex()).setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			}
			break;
		case PLAYER_LEFT:
			new CPlayerUnitOrderExecutor(this.game, OWNER).leaveGame();
			break;
		default:
			defeat();
			break;
		}
	}

	private void undo(final Act act) {
		final CUnit unit = at(this.building);
		if (isGone(unit)) {
			return;
		}
		switch (act) {
		case PAUSED:
			script("PauseUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case HIDDEN:
			script("ShowUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case STUNNED:
			((List<?>) TestObjects.get(unit, "stateModBuffs")).clear();
			unit.computeUnitState(this.game, StateModBuffType.STUN);
			break;
		default:
			break;
		}
	}

	/** Nobody has more gold than was there, and who is inside is inside once. */
	private String books(final Job job, final int gold) {
		final StringBuilder wrong = new StringBuilder(accounts());
		final CUnit unit = at(this.building);
		final CAbilityCargoHold hold = isGone(unit) ? null : unit.getCargoData();
		int inside = 0;
		for (final int id : this.crew) {
			final CUnit member = at(id);
			if (!isGone(member) && member.isLoaded()) {
				inside++;
				if ((hold == null) || (member.getLoadedIn() != unit) || !hold.contains(member)) {
					wrong.append(" inside of nothing: ").append(tell(member));
				}
			}
		}
		if ((hold != null) && (hold.getCargoCount() != inside)) {
			wrong.append(" holds ").append(hold.getCargoCount()).append(" of ").append(inside);
		}
		if (job != Job.WISPS_INSIDE) {
			int most = gold;
			if ((job == Job.TRAINS) || (job == Job.SELLS)) {
				most -= UNIT_COST * (unitsOf(FOOTMAN).size() + unitsOf(KNIGHT).size());
			}
			if (allGold() > most) {
				wrong.append(" gold ").append(allGold()).append(" of ").append(most);
			}
		}
		else {
			// the mine below is there again exactly when nothing stands on it
			final boolean covered = !isGone(unit) && (unit.getOverlayedGoldMineData() != null);
			if (covered != at(this.mine).isHidden()) {
				wrong.append(" the mine below is ").append(tell(at(this.mine)));
			}
		}
		if (new HashSet<>(this.dead).size() != this.dead.size()) {
			wrong.append(" died twice ").append(this.dead);
		}
		if (!isGone(unit) && !unit.isHidden() && (isClosed(unit.getX(), unit.getY()) != !unit.isUprooted())
				&& (job != Job.TAKES_ROOT)) {
			wrong.append(" ground is ").append(isClosed(unit.getX(), unit.getY())).append(" under ").append(tell(unit));
		}
		return wrong.toString();
	}

	private int allGold() {
		int gold = 0;
		for (int i = 0; i < PLAYERS; i++) {
			gold += player(i).getGold();
		}
		return gold;
	}

	/** It does again what its kind does. */
	private String works() {
		final CUnit unit = at(this.building);
		if (isGone(unit)) {
			return "";
		}
		final War3ID type = unit.getTypeId();
		final int owner = unit.getPlayerIndex();
		if (unit.isHidden() || unit.isPaused()) {
			return " held " + tell(unit);
		}
		player(owner).setGold(5000);
		player(owner).setLumber(5000);
		if (type.equals(HALL) || type.equals(KEEP) || type.equals(CASTLE)) {
			for (int i = 0; (i < (30 * SECOND)) && unit.isConstructingOrUpgrading(); i++) {
				run(1);
			}
			for (int i = 0; (i < (30 * SECOND)) && unit.isBuildQueueActive(); i++) {
				run(1);
			}
			final int before = unitsOf(FOOTMAN).size();
			final boolean ordered = unit.order(this.game, FOOTMAN.getValue(), null);
			run((UNIT_TIME + 2) * SECOND);
			return ordered && (unitsOf(FOOTMAN).size() == (before + 1)) ? "" : " trains nobody " + tell(unit);
		}
		if (type.equals(WELL) || type.equals(GREAT_WELL)) {
			if (!isGone(at(this.patient))) {
				script("RemoveUnit", handle(at(this.patient)));
			}
			unit.setMana(100);
			run(SECOND);
			if (unit.getMana() <= 100) {
				return " gains no mana " + unit.getManaRegen();
			}
			if (Math.abs(unit.getManaRegen() - unit.getUnitType().getManaRegen()) > 0.001f) {
				return " regenerates " + unit.getManaRegen();
			}
			final CUnit hurt = unit(FOOTMAN, owner, SITE_X - 250, SITE_Y);
			hurt.setLife(this.game, 900);
			run(3 * SECOND);
			return hurt.getLife() > 999 ? "" : " heals nobody " + tell(hurt);
		}
		if (type.equals(CAMP) || type.equals(GREAT_CAMP)) {
			run((STOCK + 1) * RESTOCK * SECOND);
			final CAbilitySellUnits shop = unit.getFirstAbilityOfType(CAbilitySellUnits.class);
			final int before = unitsOf(FOOTMAN).size();
			for (int i = 0; i < 4; i++) {
				unit.order(this.game, FOOTMAN.getValue(), null);
			}
			run(2);
			return (unitsOf(FOOTMAN).size() == (before + STOCK)) && (shop.getStock(FOOTMAN) == 0) ? ""
					: " sold " + (unitsOf(FOOTMAN).size() - before) + " of " + STOCK;
		}
		if (type.equals(BURROW) || type.equals(GREAT_BURROW)) {
			final CUnit worker = unit(Race.ORC.worker, owner, SITE_X - 200, SITE_Y);
			unit.getCargoData().checkBeforeQueue(this.game, unit, owner, OrderIds.smart, false, worker);
			final boolean boarded = worker.getLoadedIn() == unit;
			unit.getCargoData().unloadAllInstant(this.game, unit);
			return boarded ? "" : " takes nobody in";
		}
		if (type.equals(ENTANGLED) || type.equals(GREAT_ENTANGLED)) {
			final int aboard = unit.getCargoData().getCargoCount();
			final int before = player(owner).getGold();
			run(5 * SECOND);
			return (player(owner).getGold() > before) == (aboard > 0) ? ""
					: aboard + " wisps bring " + (player(owner).getGold() - before);
		}
		if (type.equals(TREE) || type.equals(AGES)) {
			run(8 * SECOND);
			if (!unit.isUprooted()) {
				if (!unit.order(this.game, OrderIds.unroot, null)) {
					return " does not uproot " + tell(unit);
				}
				run((2 * SECOND) + 4);
			}
			final String free = free(unit);
			run(2 * SECOND);
			if (!unit.isUprooted() || !free.isEmpty()) {
				return " does not walk " + free;
			}
			unit.order(this.game, OrderIds.root, new AbilityPointTarget(unit.getX() + 256, unit.getY()));
			run(15 * SECOND);
			return !unit.isUprooted() && isClosed(unit.getX(), unit.getY()) ? "" : " does not take root " + tell(unit);
		}
		return "";
	}

	private String state() {
		final StringBuilder state = new StringBuilder(tell(at(this.building)));
		for (final CUnit unit : allUnits()) {
			state.append(" | ").append(tell(unit));
		}
		final CUnit unit = at(this.building);
		final CAbilitySellUnits shop = isGone(unit) ? null : unit.getFirstAbilityOfType(CAbilitySellUnits.class);
		return state.append(" gold ").append(allGold()).append(" wishes ").append(player(OWNER).getTechtreeUnlocked(WISH))
				.append(shop == null ? "" : " stock " + shop.getStock(FOOTMAN))
				.append(isGone(unit) ? "" : " mana " + unit.getMana()).append(this.told).toString();
	}

	private String play(final Job job, final Act act, final Act then, final int moment, final int saved) throws IOException {
		final String when = job + " " + act + (then == null ? "" : " THEN " + then) + " after " + moment + " saved " + saved;
		start(job);
		// what the work costs is paid; an upgrade and a queue that end early give back no more than that
		final int gold = PLAYERS * MONEY;
		run(moment);
		assertEquals("", books(job, gold), when + " before");
		if (saved == 1) {
			saveAndLoad();
		}
		act(act);
		if (saved == 2) {
			saveAndLoad();
		}
		run(1);
		assertEquals("", books(job, gold), when + " at once");
		run(SECOND);
		if (then != null) {
			act(then);
			run(1);
			assertEquals("", books(job, gold), when + " after the second");
			run(SECOND);
		}
		if ((this.patient != 0) && ((act == Act.PAUSED) || (act == Act.STUNNED))) {
			final CUnit hurt = at(this.patient);
			hurt.setLife(this.game, 500);
			run(3 * SECOND);
			assertEquals(500, hurt.getLife(), when + " heals meanwhile");
		}
		undo(act);
		for (int i = 0; i < 14; i++) {
			run(SECOND);
			assertEquals("", books(job, gold), when + " later");
		}
		final String state = state();
		assertEquals("", works(), when);
		final CUnit unit = at(this.building);
		if (!isGone(unit)) {
			unit.kill(this.game);
		}
		run((DEATH * SECOND) + 5);
		assertEquals("", accounts(), when + " in the end");
		assertEquals(job == Job.WISPS_INSIDE, isClosed(SITE_X, SITE_Y), when + " the ground in the end");
		for (int away = job == Job.WISPS_INSIDE ? 256 : 128; away <= 896; away += 128) {
			assertFalse(isClosed(SITE_X, SITE_Y - away), when + " the ground " + away + " away");
		}
		for (final int id : this.crew) {
			assertEquals("", free(at(id)), when + " in the end");
		}
		assertEquals(new HashSet<>(this.dead).size(), this.dead.size(), when + " died twice");
		return state;
	}

	@ParameterizedTest
	@EnumSource(Job.class)
	void nothingIsLeftBehind(final Job job) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			if (act.name().startsWith("INSIDE") && (job != Job.CREW_INSIDE) && (job != Job.WISPS_INSIDE)) {
				continue;
			}
			if ((act == Act.MADE_ANOTHER_KIND) && (job == Job.WISPS_INSIDE)) {
				// not known what the original does with the gold mine below it
				continue;
			}
			for (final int moment : new int[] { 0, 9, 41, 70 }) {
				cases.add(() -> {
					final String state = play(job, act, null, moment, 0);
					assertEquals(state, play(job, act, null, moment, 1), job + " " + act + " after " + moment + " saved before");
					assertEquals(state, play(job, act, null, moment, 2), job + " " + act + " after " + moment + " saved after");
				});
				for (final Act then : THEN) {
					if ((then != act) && LASTING.contains(act)) {
						cases.add(() -> play(job, act, then, moment, 0));
					}
				}
			}
		}
		assertAll(cases);
	}
}

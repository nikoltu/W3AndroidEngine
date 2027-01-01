package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Whatever happens to a unit that has only a time to live, or more than one life, it is counted and dies once. */
class SummonInterruptedTest extends BuildingTestWorld {
	private static final War3ID TIMED_LIFE = War3ID.fromString("BTLF");
	private static final War3ID WARD = War3ID.fromString("oeye");
	private static final War3ID PHOENIX = War3ID.fromString("hphx");
	private static final War3ID EGG = War3ID.fromString("hpxe");
	private static final War3ID HATCH = War3ID.fromString("Aphx");
	private static final int TIME = 6;
	private static final int HATCHING = 3;
	private static final int RISING = 3;

	private enum Job {
		SUMMONED, WARD_STANDS, RAISED, ILLUSION, PHOENIX_LIVES, EGG_LIES, REINCARNATES_LATER, IS_REINCARNATING
	}

	private enum Act {
		KILLED, GIVEN, PAUSED, STUNNED, HIDDEN, REMOVED, TYPE_CHANGED, PLAYER_LEFT, PLAYER_REMOVED
	}

	private static final EnumSet<Act> THEN = EnumSet.of(Act.KILLED, Act.GIVEN, Act.REMOVED, Act.TYPE_CHANGED);

	private int unit;
	private final List<Integer> dead = new ArrayList<>();

	@BeforeEach
	void moreUnits() {
		for (final War3ID id : new War3ID[] { WARD, PHOENIX, EGG }) {
			final CUnitType type = leavesCorpse(type(id, false, 5, 0, 0));
			TestObjects.set(type, "foodUsed", 0);
		}
		TestObjects.set(this.types.get(WARD), "speed", 0);
		TestObjects.set(this.types.get(WARD), "classifications", EnumSet.of(CUnitClassification.WARD));
		TestObjects.set(this.types.get(PHOENIX), "movementType", MovementType.FLY);
		TestObjects.set(this.types.get(EGG), "speed", 0);
		for (final War3ID id : new War3ID[] { PHOENIX, EGG }) {
			TestObjects.set(this.types.get(id), "abilityList", new ArrayList<>(List.of(HATCH)));
		}
	}

	@Override
	CAbility newAbility(final War3ID ability, final int handleId) {
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, HATCHING, 0.5f, Collections.<War3ID>emptyList(),
				Collections.<War3ID>emptyList(), 0, List.of(PHOENIX.asStringValue(), "0", "0", "0", "0", "0", "0", "0", "0"), EGG,
				Collections.emptyList());
		return (CAbility) new CAbilityTypeAbilityBuilder(HATCH, HATCH, new Element("Aphx", new DataTable(null)),
				Collections.singletonList(level), (AbilityBuilderConfiguration) AutocastRig.config("Transformations", "Aphx")[0])
						.createAbility(handleId);
	}

	@Override
	void onEvent(final String name, final CUnit dying) {
		if (name.equals("death")) {
			this.dead.add(dying.getHandleId());
		}
	}

	private void start(final Job job) throws IOException {
		newGame();
		this.told.clear();
		this.dead.clear();
		CUnit made;
		switch (job) {
		case SUMMONED:
		case WARD_STANDS:
			made = unit(job == Job.SUMMONED ? KNIGHT : WARD, OWNER, X, Y);
			made.addClassification(CUnitClassification.SUMMONED);
			made.add(this.game, new CBuffTimedLife(nextId(), TIMED_LIFE, TIME, false));
			break;
		case ILLUSION: {
			final CUnit original = unit(KNIGHT, OWNER, X - 80, Y);
			made = CIllusions.create(this.game, original, OWNER, X, Y, 0, 0, 2, TIME, TIMED_LIFE);
			break;
		}
		case RAISED: {
			final CUnit body = corpse(FOOTMAN, OWNER, X, Y, (DEATH * SECOND) + 2);
			final CUnit caster = unit(CASTER, OWNER, X + 80, Y);
			give(caster, shipped("RaiseDead", "Arai", nextId(), CORPSES, 900, 900, 0, TIME, "1", "0", "uske", "uske"));
			assertTrue(caster.order(this.game, OrderIds.raisedead, body, false));
			for (int i = 0; (i < (5 * SECOND)) && unitsOf(SKELETON).isEmpty(); i++) {
				run(1);
			}
			made = unitsOf(SKELETON).get(0);
			this.dead.clear();
			break;
		}
		case PHOENIX_LIVES:
		case EGG_LIES:
			made = unit(PHOENIX, OWNER, X, Y);
			break;
		default:
			made = unit(FOOTMAN, OWNER, X, Y);
			give(made, shipped("generalPassives", "AOre", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 240, 0, RISING + ""));
			break;
		}
		this.unit = made.getHandleId();
		run(2);
		if ((job == Job.EGG_LIES) || (job == Job.IS_REINCARNATING)) {
			made.kill(this.game);
			run(job == Job.EGG_LIES ? 12 : 1);
			assertTrue(job == Job.EGG_LIES ? made.getTypeId().equals(EGG) : made.isFalseDeath(), tell(made) + made.getTypeId());
		}
		assertEquals("", books(), job + " started");
	}

	private boolean isOver(final CUnit unit) {
		return (unit == null) || unit.isRemovedFromGame() || unit.isRemovalPending() || (unit.isDead() && !unit.isFalseDeath());
	}

	private void act(final Act act) {
		final CUnit unit = at(this.unit);
		if (act == Act.PLAYER_LEFT) {
			new CPlayerUnitOrderExecutor(this.game, OWNER).leaveGame();
			return;
		}
		if (act == Act.PLAYER_REMOVED) {
			defeat();
			return;
		}
		if (isOver(unit)) {
			return;
		}
		switch (act) {
		case KILLED:
			unit.kill(this.game);
			break;
		case GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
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
		case REMOVED:
			script("RemoveUnit", handle(unit));
			break;
		default:
			unit.setTypeId(this.game, TAUREN, true);
			// as the spells that transform a unit do
			if (!isOver(unit) && unit.isInUnitCount()) {
				player(unit.getPlayerIndex()).setUnitFoodUsed(unit,
						unit.isIllusion() ? 0 : unit.getUnitType().getFoodUsed());
			}
			break;
		}
	}

	private void undo(final Act act) {
		final CUnit unit = at(this.unit);
		if (isOver(unit)) {
			return;
		}
		if (act == Act.PAUSED) {
			script("PauseUnit", handle(unit), BooleanJassValue.FALSE);
		}
		else if (act == Act.HIDDEN) {
			script("ShowUnit", handle(unit), BooleanJassValue.TRUE);
		}
		else if (act == Act.STUNNED) {
			((List<?>) TestObjects.get(unit, "stateModBuffs")).clear();
			unit.computeUnitState(this.game, StateModBuffType.STUN);
		}
	}

	private String state() {
		final StringBuilder state = new StringBuilder();
		for (final CUnit unit : allUnits()) {
			state.append(" | ").append(tell(unit));
		}
		return state.append(this.told).toString();
	}

	private String play(final Job job, final Act act, final Act then, final int moment, final int saved) throws IOException {
		final String when = job + " " + act + (then == null ? "" : " THEN " + then) + " after " + moment + " saved " + saved;
		start(job);
		run(moment);
		assertEquals("", books(), when + " before");
		if (saved == 1) {
			saveAndLoad();
		}
		act(act);
		if (saved == 2) {
			saveAndLoad();
		}
		run(1);
		assertEquals("", books(), when + " at once");
		run(10);
		if (then != null) {
			act(then);
			run(1);
			assertEquals("", books(), when + " after the second");
			run(10);
		}
		undo(act);
		for (int i = 0; i < 12; i++) {
			run(SECOND);
			assertEquals("", books(), when + " later");
		}
		final String state = state();
		final CUnit left = at(this.unit);
		final boolean timed = job.ordinal() <= Job.ILLUSION.ordinal();
		if (timed) {
			assertTrue(isOver(left), when + " lives on " + (left == null ? "" : tell(left)));
		}
		else if ((act != Act.KILLED) && (act != Act.REMOVED) && (then != Act.KILLED) && (then != Act.REMOVED)) {
			assertTrue(!isOver(left) && !left.isDead(), when + " is not there");
			assertTrue(!left.getTypeId().equals(EGG), when + " is still an egg");
			assertEquals("", free(left), when);
		}
		for (int i = 0; (i < 8) && !isOver(at(this.unit)); i++) {
			at(this.unit).kill(this.game);
			run(1);
			assertEquals("", books(), when + " killed " + i);
			// the time a phoenix takes to become an egg
			run(14);
		}
		assertTrue(isOver(at(this.unit)), when + " cannot be killed");
		assertEquals(new HashSet<>(this.dead).size(), this.dead.size(), when + " died twice " + this.told);
		run(GONE + SECOND);
		assertEquals("", books(), when + " in the end");
		assertTrue((at(this.unit) == null) || at(this.unit).isRemovedFromGame(), when + " stays " + state());
		return state;
	}

	@ParameterizedTest
	@EnumSource(Job.class)
	void isCountedAndDiesOnce(final Job job) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			for (final int moment : new int[] { 0, 1, 27, 45 }) {
				cases.add(() -> {
					final String state = play(job, act, null, moment, 0);
					assertEquals(state, play(job, act, null, moment, 1), job + " " + act + " after " + moment + " saved before");
					assertEquals(state, play(job, act, null, moment, 2), job + " " + act + " after " + moment + " saved after");
				});
				for (final Act then : THEN) {
					if (then != act) {
						cases.add(() -> play(job, act, then, moment, 0));
					}
				}
			}
		}
		assertAll(cases);
	}
}

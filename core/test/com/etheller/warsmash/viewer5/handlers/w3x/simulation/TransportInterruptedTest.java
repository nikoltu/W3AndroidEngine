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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityStandDown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerEnter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Whatever happens to a transport or to one of its passengers: everyone is either inside or out, once. */
class TransportInterruptedTest extends BuildingTestWorld {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int ROOM = 4;

	private enum Job {
		LOADS_WITH_OTHERS_ON_THE_WAY, FULL_WITH_OTHERS_ON_THE_WAY, FLIES_TO_UNLOAD, UNLOADS_AT_A_POINT, UNLOADS_ONE_BY_ONE,
		UNLOADS_WHERE_NOBODY_CAN_STAND, CARRIES_UNITS_OF_ANOTHER_PLAYER
	}

	private enum Act {
		KILLED, GIVEN, PAUSED, STUNNED, HIDDEN, REMOVED, TYPE_CHANGED, POLYMORPHED, PLAYER_LEFT, PLAYER_LEFT_AND_ALL_GIVEN,
		PLAYER_REMOVED, PASSENGER_KILLED, PASSENGER_GIVEN, PASSENGER_REMOVED, PASSENGER_TYPE_CHANGED, PASSENGER_STUNNED, PASSENGER_PAUSED, PASSENGER_HIDDEN
	}

	private static final EnumSet<Act> LASTING = EnumSet.complementOf(EnumSet.of(Act.KILLED, Act.REMOVED));
	private static final EnumSet<Act> THEN = EnumSet.of(Act.KILLED, Act.GIVEN, Act.REMOVED, Act.TYPE_CHANGED, Act.PASSENGER_KILLED,
			Act.PASSENGER_REMOVED, Act.PASSENGER_GIVEN);

	private int zeppelin;
	private int firstOut;
	private boolean unpausedByScript;
	private final List<Integer> crew = new ArrayList<>();

	@BeforeEach
	void moreTypes() {
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT }) {
			TestObjects.set(this.types.get(id), "cargoSize", 1);
			TestObjects.set(this.types.get(id), "foodUsed", 2);
		}
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		super.addAbilities(simulation, unit, typeId);
		if (typeId.equals(ZEPPELIN)) {
			unit.add(simulation, new CAbilityCargoHold(simulation.getHandleIdAllocator().createHandleId(), ID, ID, ROOM, 0.5f,
					100f, 200f, EnumSet.of(CTargetType.GROUND)));
			unit.add(simulation, (CAbility) new CAbilityDrop(simulation.getHandleIdAllocator().createHandleId(), ID, ID, 100f));
			unit.add(simulation, (CAbility) new CAbilityLoad(simulation.getHandleIdAllocator().createHandleId(), ID, ID, 100f,
					new HashSet<>()));
		}
	}

	private CUnit member(final int owner, final float x, final float y) {
		final CUnit unit = unit(FOOTMAN, owner, x, y);
		this.crew.add(unit.getHandleId());
		return unit;
	}

	private void start(final Job job) throws IOException {
		newGame();
		this.crew.clear();
		final CUnit transport = unit(ZEPPELIN, OWNER, SITE_X, SITE_Y);
		this.zeppelin = transport.getHandleId();
		final int inside = job == Job.LOADS_WITH_OTHERS_ON_THE_WAY ? 1 : job == Job.FULL_WITH_OTHERS_ON_THE_WAY ? ROOM : 3;
		for (int i = 0; i < inside; i++) {
			final boolean foreign = (job == Job.CARRIES_UNITS_OF_ANOTHER_PLAYER) && (i > 0);
			assertTrue(CAbilityLoad.loadUnit(this.game, transport, member(foreign ? OWNER + i : OWNER, SITE_X, SITE_Y), false));
		}
		switch (job) {
		case LOADS_WITH_OTHERS_ON_THE_WAY:
		case FULL_WITH_OTHERS_ON_THE_WAY:
			for (int i = 0; i < 3; i++) {
				assertTrue(member(OWNER, SITE_X + 500 + (i * 150), SITE_Y).order(this.game, OrderIds.smart, transport));
			}
			break;
		case FLIES_TO_UNLOAD:
			assertTrue(transport.order(this.game, OrderIds.unloadall, new AbilityPointTarget(SITE_X + 900, SITE_Y)));
			break;
		case UNLOADS_AT_A_POINT:
			assertTrue(transport.order(this.game, OrderIds.unloadall, new AbilityPointTarget(SITE_X, SITE_Y)));
			break;
		case UNLOADS_ONE_BY_ONE:
			for (final int id : this.crew) {
				transport.order(this.game, OrderIds.unload, at(id));
			}
			break;
		case UNLOADS_WHERE_NOBODY_CAN_STAND: {
			final int middleX = this.grid.getCellX(SITE_X);
			final int middleY = this.grid.getCellY(SITE_Y);
			for (int y = -12; y <= 12; y++) {
				for (int x = -12; x <= 12; x++) {
					this.grid.setCellPathing(middleX + x, middleY + y, PathingFlags.UNWALKABLE);
				}
			}
			transport.order(this.game, OrderIds.unloadall, new AbilityPointTarget(SITE_X, SITE_Y));
			break;
		}
		default:
			break;
		}
	}

	private void act(final Act act) {
		final CUnit transport = at(this.zeppelin);
		final CUnit passenger = at(this.crew.get(0));
		final CUnit unit = act.name().startsWith("PASSENGER") ? passenger : transport;
		if (isGone(unit)) {
			return;
		}
		switch (act) {
		case KILLED:
		case PASSENGER_KILLED:
			unit.kill(this.game);
			break;
		case GIVEN:
		case PASSENGER_GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case REMOVED:
		case PASSENGER_REMOVED:
			script("RemoveUnit", handle(unit));
			break;
		case TYPE_CHANGED:
		case PASSENGER_TYPE_CHANGED:
			unit.setTypeId(this.game, KNIGHT, true);
			break;
		case PAUSED:
		case PASSENGER_PAUSED:
			script("PauseUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case STUNNED:
		case PASSENGER_STUNNED:
			stun(unit);
			break;
		case HIDDEN:
		case PASSENGER_HIDDEN:
			script("ShowUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case POLYMORPHED:
			unit.addStateModBuff(new StateModBuff(StateModBuffType.POLYMORPHED, 1));
			unit.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
			break;
		case PLAYER_REMOVED:
			defeat();
			break;
		case PLAYER_LEFT:
		case PLAYER_LEFT_AND_ALL_GIVEN:
			new CPlayerUnitOrderExecutor(this.game, OWNER).leaveGame();
			if (act == Act.PLAYER_LEFT_AND_ALL_GIVEN) {
				for (final CUnit other : allUnits()) {
					if (other.getPlayerIndex() == OWNER) {
						other.changeOwner(this.game, OWNER + 1, false);
					}
				}
			}
			break;
		}
	}

	private void undo(final Act act) {
		final CUnit unit = at(act.name().startsWith("PASSENGER") ? this.crew.get(0) : this.zeppelin);
		if (isGone(unit)) {
			return;
		}
		switch (act) {
		case PAUSED:
		case PASSENGER_PAUSED:
			script("PauseUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case HIDDEN:
		case PASSENGER_HIDDEN:
			if (!unit.isLoaded()) {
				script("ShowUnit", handle(unit), BooleanJassValue.TRUE);
			}
			break;
		case STUNNED:
		case PASSENGER_STUNNED:
		case POLYMORPHED:
			((List<?>) TestObjects.get(unit, "stateModBuffs")).clear();
			unit.computeUnitState(this.game, act == Act.POLYMORPHED ? StateModBuffType.POLYMORPHED : StateModBuffType.STUN);
			break;
		default:
			break;
		}
	}

	/** Everyone who is inside knows it, and so does the transport; there are no more than there is room for. */
	private String places() {
		final StringBuilder wrong = new StringBuilder(accounts());
		final CUnit transport = at(this.zeppelin);
		final CAbilityCargoHold hold = isGone(transport) ? null : transport.getCargoData();
		if ((hold != null) && (hold.getCargoSlotsUsed() > ROOM)) {
			wrong.append(" too many inside");
		}
		int inside = 0;
		for (final int id : this.crew) {
			final CUnit unit = at(id);
			if (isGone(unit)) {
				if ((unit != null) && unit.isLoaded()) {
					wrong.append(" one that is gone is inside");
				}
				continue;
			}
			if (unit.isLoaded()) {
				inside++;
				if ((hold == null) || (unit.getLoadedIn() != transport) || !hold.contains(unit)) {
					wrong.append(" inside of nothing: ").append(tell(unit));
				}
				// whether the end of a script's pause ends the transport's hold too is not known; it does nothing either way
				if (!unit.isPaused() && !this.unpausedByScript) {
					wrong.append(" acts inside: ").append(tell(unit));
				}
			}
		}
		if ((hold != null) && (hold.getCargoCount() != inside)) {
			wrong.append(" holds ").append(hold.getCargoCount()).append(" of ").append(inside);
		}
		return wrong.toString();
	}

	private String state() {
		final StringBuilder state = new StringBuilder(tell(at(this.zeppelin)));
		for (final int id : this.crew) {
			state.append(" | ").append(tell(at(id)));
		}
		return state.toString();
	}

	private String play(final Job job, final Act act, final Act then, final int moment, final int saved) throws IOException {
		final String when = job + " " + act + (then == null ? "" : " THEN " + then) + " after " + moment + " saved " + saved;
		start(job);
		this.unpausedByScript = false;
		run(moment);
		assertEquals("", places(), when + " before");
		if (saved == 1) {
			saveAndLoad();
		}
		act(act);
		if (saved == 2) {
			saveAndLoad();
		}
		run(1);
		assertEquals("", places(), when + " at once");
		run(SECOND);
		if (then != null) {
			act(then);
			run(1);
			assertEquals("", places(), when + " after the second");
			run(SECOND);
		}
		undo(act);
		this.unpausedByScript = act == Act.PASSENGER_PAUSED;
		for (int i = 0; i < 24; i++) {
			run(5);
			assertEquals("", places(), when + " later");
		}
		final String state = state();
		final CUnit transport = at(this.zeppelin);
		if (!isGone(transport)) {
			transport.kill(this.game);
		}
		run(2);
		assertEquals("", places(), when + " in the end");
		for (final int id : this.crew) {
			assertEquals("", free(at(id)), when + " in the end");
		}
		return state;
	}

	/** The end of a script's pause does not let a passenger fight out of the transport. */
	@Test
	void aPassengerAScriptUnpausesDoesNotFightFromInside() throws IOException {
		type(KNIGHT, false, 1, 600, 400);
		TestObjects.set(this.types.get(KNIGHT), "cargoSize", 1);
		newGame();
		final CUnit transport = unit(ZEPPELIN, OWNER, SITE_X, SITE_Y);
		final CUnit archer = unit(KNIGHT, OWNER, SITE_X, SITE_Y);
		assertTrue(CAbilityLoad.loadUnit(this.game, transport, archer, false));
		final CUnit enemy = unit(FOOTMAN, OWNER + 1, SITE_X + 200, SITE_Y);
		player(OWNER).setAlliance(OWNER + 1, CAllianceType.PASSIVE, false);
		player(OWNER + 1).setAlliance(OWNER, CAllianceType.PASSIVE, false);
		run(SECOND);
		script("PauseUnit", handle(archer), BooleanJassValue.TRUE);
		run(SECOND);
		script("PauseUnit", handle(archer), BooleanJassValue.FALSE);
		run(5 * SECOND);
		assertEquals(1000, enemy.getLife());
		assertTrue(archer.isLoaded());
		transport.kill(this.game);
		run(5 * SECOND);
		assertFalse(archer.isPaused());
		assertTrue(enemy.getLife() < 1000, "out of the transport it fights");
	}

	private enum AtTheExit {
		ANOTHER_IS_REMOVED, ANOTHER_IS_KILLED, ITSELF_REMOVED, ITSELF_KILLED, ITSELF_PAUSED, ITSELF_HIDDEN, TRANSPORT_KILLED, TRANSPORT_REMOVED,
		ALL_REMOVED
	}

	private enum Way {
		AT_A_POINT, ONE_BY_ONE, TRANSPORT_KILLED, TRANSPORT_REMOVED, HOLD_TAKEN, STOOD_DOWN
	}

	/** The trigger of a region acts on those who are still inside, or on the one who comes out, as that one comes out. */
	@ParameterizedTest
	@EnumSource(AtTheExit.class)
	void aScriptActsAsOneComesOut(final AtTheExit act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Way way : Way.values()) {
			cases.add(() -> comeOut(way, act));
		}
		assertAll(cases);
	}

	private void comeOut(final Way way, final AtTheExit act) throws IOException {
		final String when = way + " " + act;
		newGame();
		this.crew.clear();
		final CUnit transport = unit(ZEPPELIN, OWNER, SITE_X, SITE_Y);
		this.zeppelin = transport.getHandleId();
		for (int i = 0; i < ROOM; i++) {
			assertTrue(CAbilityLoad.loadUnit(this.game, transport, member(OWNER, 1000, 1000 + (i * 100)), false));
		}
		run(1);
		final CRegion region = new CRegion();
		final int[] left = { 1 };
		region.add(new CRegionTriggerEnter(null, null, null) {
			@Override
			public CommonTriggerExecutionScope fire(final CUnit unit, final CRegion entered,
					final CommonTriggerExecutionScope previous) {
				if ((left[0] > 0) && TransportInterruptedTest.this.crew.contains(unit.getHandleId())) {
					left[0]--;
					TransportInterruptedTest.this.firstOut = unit.getHandleId();
					atTheExit(act, unit);
				}
				return previous;
			}
		});
		region.addRect(new Rectangle(SITE_X - 400, SITE_Y - 400, 800, 800), this.game.getRegionManager());
		switch (way) {
		case AT_A_POINT:
			transport.order(this.game, OrderIds.unloadall, new AbilityPointTarget(SITE_X, SITE_Y));
			break;
		case ONE_BY_ONE:
			for (final int id : this.crew) {
				transport.order(this.game, OrderIds.unload, at(id));
			}
			break;
		case TRANSPORT_KILLED:
			transport.kill(this.game);
			break;
		case TRANSPORT_REMOVED:
			script("RemoveUnit", handle(transport));
			break;
		case STOOD_DOWN:
			new CAbilityStandDown(nextId(), ID, ID).checkBeforeQueue(this.game, transport, OWNER, OrderIds.standdown, false, null);
			break;
		default:
			transport.remove(this.game, (CAbility) transport.getCargoData());
			break;
		}
		for (int i = 0; i < 20; i++) {
			run(5);
			assertEquals("", places(), when);
		}
		assertEquals(0, left[0], when + " nobody came out");
		if (!isGone(at(this.zeppelin))) {
			at(this.zeppelin).kill(this.game);
			run(2);
		}
		if ((act == AtTheExit.ITSELF_PAUSED) || (act == AtTheExit.ITSELF_HIDDEN)) {
			final CUnit held = at(this.firstOut);
			final boolean hidden = act == AtTheExit.ITSELF_HIDDEN;
			assertTrue(hidden ? held.isHidden() : held.isPausedByScript(), when + " " + tell(held));
			script(hidden ? "ShowUnit" : "PauseUnit", handle(held), hidden ? BooleanJassValue.TRUE : BooleanJassValue.FALSE);
		}
		for (final int id : this.crew) {
			assertEquals("", free(at(id)), when);
		}
	}

	private void atTheExit(final AtTheExit act, final CUnit unit) {
		final CUnit transport = at(this.zeppelin);
		final int first = this.crew.get(0);
		final CUnit another = at(first == unit.getHandleId() ? this.crew.get(1) : first);
		switch (act) {
		case ANOTHER_IS_REMOVED:
			script("RemoveUnit", handle(another));
			break;
		case ANOTHER_IS_KILLED:
			another.kill(this.game);
			break;
		case ITSELF_REMOVED:
			script("RemoveUnit", handle(unit));
			break;
		case ITSELF_KILLED:
			unit.kill(this.game);
			break;
		case ITSELF_PAUSED:
			script("PauseUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case ITSELF_HIDDEN:
			script("ShowUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case TRANSPORT_KILLED:
			if (!isGone(transport)) {
				transport.kill(this.game);
			}
			break;
		case TRANSPORT_REMOVED:
			if (transport != null) {
				script("RemoveUnit", handle(transport));
			}
			break;
		default:
			for (final int id : this.crew) {
				if (!isGone(at(id))) {
					script("RemoveUnit", handle(at(id)));
				}
			}
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(Job.class)
	void everyoneIsInsideOrOut(final Job job) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			for (final int moment : new int[] { 0, 4, 13, 35 }) {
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

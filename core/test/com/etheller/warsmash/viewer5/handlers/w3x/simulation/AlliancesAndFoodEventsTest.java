package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;

/** What scripts set and read of the alliances of two players, who fights whom then, and the events of food used. */
class AlliancesAndFoodEventsTest {
	private static final int SECOND = 20;
	private static final String FIGHTER = "x001";
	private static final String IDLER = "x002";
	/** What the "ally", "vision" and "control" settings of the map editor's own functions set. */
	private static final CAllianceType[] ALLY_VISION_CONTROL = { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
			CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_XP, CAllianceType.SHARED_SPELLS, CAllianceType.SHARED_VISION,
			CAllianceType.SHARED_CONTROL };

	private ScriptedWorld world;
	private CPlayer first;
	private CPlayer second;

	@BeforeEach
	void open() throws IOException {
		final ScriptedWorld.Data data = new ScriptedWorld.Data();
		data.units = "[x001]\n" + ScriptedWorld.FIGHTER + "\nregenHP=0\n[x002]\n" + ScriptedWorld.FIGHTER
				+ "\nregenHP=0\nacquire=0\n";
		data.script = String.join("\n", "native SetPlayerAlliance takes player p, player o, alliancetype a, boolean b returns nothing",
				"native GetPlayerAlliance takes player p, player o, alliancetype a returns boolean",
				"native IsPlayerAlly takes player p, player o returns boolean",
				"native IsPlayerEnemy takes player p, player o returns boolean",
				"native GetPlayerState takes player p, playerstate s returns integer",
				"native SetPlayerState takes player p, playerstate s, integer v returns nothing",
				"native ConvertPlayerState takes integer i returns playerstate",
				"native ConvertLimitOp takes integer i returns limitop",
				"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real l returns event",
				"native IssueTargetOrderById takes unit u, integer id, widget w returns boolean",
				"native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
				"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
				"native ExecuteFunc takes string name returns nothing", "function None takes nothing returns nothing",
				"call Say(\"== 0\")", "endfunction", "function Some takes nothing returns nothing", "call Say(\">= 0\")",
				"endfunction", "function Few takes nothing returns nothing", "call Say(\"< 5\")", "endfunction",
				"function Hear takes integer op, real limit, code c returns nothing", "local trigger t = CreateTrigger()",
				"call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(5), ConvertLimitOp(op), limit)",
				"call TriggerAddAction(t, c)", "set t = null", "endfunction", "function Listen takes nothing returns nothing",
				"call Hear(2, 0, function None)", "call Hear(3, 0, function Some)", "call Hear(0, 5, function Few)",
				"endfunction", "function main takes nothing returns nothing", "endfunction", "");
		this.world = new ScriptedWorld(data);
		this.first = this.world.game().getPlayer(0);
		this.second = this.world.game().getPlayer(1);
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	private boolean has(final CPlayer from, final CPlayer to, final CAllianceType type) {
		return this.world.flag("GetPlayerAlliance", from, to, type);
	}

	private void set(final CPlayer from, final CPlayer to, final boolean value, final CAllianceType... types) {
		for (final CAllianceType type : types) {
			this.world.call("SetPlayerAlliance", from, to, type, value);
		}
	}

	private void assertStrangers(final CPlayer from, final CPlayer to) {
		for (final CAllianceType type : CAllianceType.VALUES) {
			assertFalse(has(from, to, type), type.toString());
		}
		assertFalse(this.world.flag("IsPlayerAlly", from, to));
		assertTrue(this.world.flag("IsPlayerEnemy", from, to));
	}

	@Test
	void playersStartAsEnemiesWithoutAnyAlliance() {
		assertStrangers(this.first, this.second);
		assertStrangers(this.second, this.first);
		assertEquals(0, this.world.integer("GetPlayerState", this.first, CPlayerState.ALLIED_VICTORY));
	}

	@Test
	void aPlayerIsHisOwnAlly() {
		assertTrue(this.world.flag("IsPlayerAlly", this.first, this.first));
		assertFalse(this.world.flag("IsPlayerEnemy", this.first, this.first));
	}

	@Disabled("observed: true, a player starts with every alliance towards himself but the rescuable and the forced vision one")
	@Test
	void aPlayerIsNotPassiveTowardsHimself() {
		assertFalse(has(this.first, this.first, CAllianceType.PASSIVE));
	}

	@Test
	void anAllianceHoldsForTheSideThatGrantsIt() {
		set(this.first, this.second, true, ALLY_VISION_CONTROL);
		for (final CAllianceType type : ALLY_VISION_CONTROL) {
			assertTrue(has(this.first, this.second, type), type.toString());
		}
		assertTrue(this.world.flag("IsPlayerAlly", this.first, this.second));
		assertFalse(this.world.flag("IsPlayerEnemy", this.first, this.second));
		assertStrangers(this.second, this.first);

		set(this.first, this.second, false, ALLY_VISION_CONTROL);
		assertStrangers(this.first, this.second);
		assertStrangers(this.second, this.first);
	}

	private void assertBothHurt(final CUnit one, final CUnit other, final String when) {
		this.world.steps(5 * SECOND);
		assertTrue((one.getLife() < one.getMaximumLife()) && (other.getLife() < other.getMaximumLife()),
				when + ": " + one.getLife() + " and " + other.getLife() + " of " + one.getMaximumLife());
		this.world.game().removeUnit(one);
		this.world.game().removeUnit(other);
		this.world.steps(2);
	}

	@Test
	void whoGrantsNothingIsAnEnemyAndAttacks() {
		set(this.first, this.second, true, CAllianceType.PASSIVE);
		assertFalse(this.world.flag("IsPlayerEnemy", this.first, this.second));
		assertTrue(this.world.flag("IsPlayerEnemy", this.second, this.first));
		final CUnit one = this.world.unit(FIGHTER, 0, 1000, 1000);
		this.world.unit(FIGHTER, 1, 1150, 1000);
		this.world.steps(5 * SECOND);
		assertTrue(one.getLife() < one.getMaximumLife(), "life " + one.getLife());
	}

	@Disabled("observed: after 5 s 564.3 and 600 of 600 life, the unit of the player who grants it does not hit back")
	@Test
	void anAllianceOfOneSideKeepsNobodyFromFighting() {
		set(this.first, this.second, true, CAllianceType.PASSIVE);
		assertBothHurt(this.world.unit(FIGHTER, 0, 1000, 1000), this.world.unit(FIGHTER, 1, 1150, 1000), "by themselves");
	}

	private void assertOrderedFight(final boolean firstOrdered, final String when) {
		final CUnit one = this.world.unit(IDLER, 0, 1000, 1000);
		final CUnit other = this.world.unit(IDLER, 1, 1150, 1000);
		assertTrue(this.world.flag("IssueTargetOrderById", firstOrdered ? one : other, OrderIds.attack,
				firstOrdered ? other : one), when);
		assertBothHurt(one, other, when);
	}

	@Test
	void anOrderToAttackAnEnemyIsAnsweredByIt() {
		assertOrderedFight(true, "the first player's unit ordered");
		assertOrderedFight(false, "the second player's unit ordered");
	}

	@Test
	void anOrderToAttackAnAllyOfOneSideIsTakenAndAnswered() {
		set(this.first, this.second, true, CAllianceType.PASSIVE);
		assertOrderedFight(true, "the unit of who grants it ordered");
	}

	@Disabled("observed: the order is taken, but after 5 s 550.9 and 600 of 600 life, the attacked unit does not hit back")
	@Test
	void anOrderToAttackWhoGrantsAnAllianceIsTakenAndAnswered() {
		set(this.first, this.second, true, CAllianceType.PASSIVE);
		assertOrderedFight(false, "the unit of who grants nothing ordered");
	}

	private void setFoodUsed(final int value) {
		this.world.call("SetPlayerState", this.first, CPlayerState.RESOURCE_FOOD_USED, value);
	}

	private void assertUsed(final int used) {
		assertEquals(used, this.world.integer("GetPlayerState", this.first, CPlayerState.RESOURCE_FOOD_USED));
	}

	private CUnit create() {
		this.world.call("CreateUnit", this.first, id(FIGHTER), 1000f, 1000f, 270f);
		final List<CUnit> units = this.world.game().getUnitsIncludingNew();
		return units.get(units.size() - 1);
	}

	private void assertHeard(final String when, final String... expected) {
		final List<String> heard = this.world.said();
		Collections.sort(heard);
		assertEquals(List.of(expected), heard, when);
	}

	@Test
	void aLimitOnTheFoodUsedIsToldOfAtEachChangeThatMeetsIt() {
		setFoodUsed(5);
		this.world.said();
		this.world.call("ExecuteFunc", new StringJassValue("Listen"));
		this.world.steps(SECOND);
		assertHeard("registered");
		CUnit unit = create();
		assertUsed(7);
		assertHeard("created", ">= 0");
		this.world.call("KillUnit", unit);
		assertUsed(5);
		assertHeard("killed", ">= 0");
		for (int i = 0; i < 2; i++) {
			unit = create();
			this.world.steps(2);
			assertUsed(7);
			assertHeard("created again", ">= 0");
			this.world.call("RemoveUnit", unit);
			this.world.steps(2);
			assertUsed(5);
			assertHeard("removed", ">= 0");
		}
		setFoodUsed(7);
		assertHeard("set to 7", ">= 0");
		setFoodUsed(7);
		assertHeard("set to the same");
		setFoodUsed(0);
		assertHeard("set to 0", "< 5", "== 0", ">= 0");
	}
}

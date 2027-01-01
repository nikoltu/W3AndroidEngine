package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

/** What an event costs in a map where two thousand triggers hear it and the condition of none of them holds. */
class TriggersByTheHundredTest {
	private static final int TRIGGERS = 2000;
	private static final int EVENTS = 20;
	private static final String THERE_AND_BACK = "call SetUnitX(one, 500)\ncall SetUnitY(one, 500)\ncall SetUnitX(one, 0)\n"
			+ "call SetUnitY(one, 0)";

	private static final String NATIVES = String.join("\n", "type region extends agent",
				"type rect extends agent", "type attacktype extends handle",
				"type damagetype extends handle", "type weapontype extends handle", "type conditionfunc extends boolexpr",
				"type triggercondition extends agent",
				"native ConvertAttackType takes integer i returns attacktype",
				"native ConvertDamageType takes integer i returns damagetype",
				"native ConvertWeaponType takes integer i returns weapontype",
				"native GetTriggeringTrigger takes nothing returns trigger",
				"native GetUnitTypeId takes unit u returns integer",
				"native IssueImmediateOrder takes unit u, string order returns boolean",
				"native Rect takes real a, real b, real c, real d returns rect", "native CreateRegion takes nothing returns region",
				"native RegionAddRect takes region r, rect a returns nothing", "native SetUnitX takes unit u, real x returns nothing",
				"native SetUnitY takes unit u, real y returns nothing",
				"native SetWidgetLife takes widget w, real life returns nothing",
				"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr b returns event",
				"native UnitDamageTarget takes unit u, widget w, real a, boolean b, boolean c, attacktype d, damagetype e, weapontype f returns boolean",
				"native Condition takes code c returns conditionfunc",
				"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
				"native DestroyTrigger takes trigger t returns nothing", "native ExecuteFunc takes string s returns nothing",
				"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
				"native CreateTimer takes nothing returns timer",
				"native TimerStart takes timer t, real timeout, boolean periodic, code func returns nothing",
				"native TriggerRegisterTimerExpireEvent takes trigger t, timer u returns event",
				"native TriggerSleepAction takes real seconds returns nothing",
				"native GetEnteringUnit takes nothing returns unit", "native GetLeavingUnit takes nothing returns unit",
				"native GetTriggeringRegion takes nothing returns region", "native GetExpiredTimer takes nothing returns timer",
				"native DisableTrigger takes trigger t returns nothing",
				"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr b returns event", "");

	private static String script(final String register, final String event) {
		return NATIVES + String.join("\n", "globals", "unit one", "region place", "timer clock", "integer held = 0",
				"integer heard = 0",
				"integer round = 0", "integer fires = 0", "endglobals",
				"function Never takes nothing returns boolean", "set heard = heard + 1",
				"return GetUnitTypeId(GetTriggerUnit()) == 'x777'", "endfunction",
				"function Act takes nothing returns nothing", "set held = held + 1", "endfunction",
				"function Add takes integer i returns nothing", "local trigger t = CreateTrigger()", register,
				"call TriggerAddCondition(t, Condition(function Never))", "call TriggerAddAction(t, function Act)",
				"set t = null", "endfunction", "function Some takes nothing returns nothing", "local integer i = 0", "loop",
				"exitwhen i == 100", "call Add(round * 100 + i)", "set i = i + 1", "endloop", "set round = round + 1",
				"endfunction", "function Fire takes nothing returns nothing", "local integer i = 0", "loop",
				"exitwhen i == " + EVENTS, event, "set i = i + 1", "endloop", "set fires = fires + 1", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 0", "local rect r = Rect(400, 400, 600, 600)",
				"set place = CreateRegion()", "call RegionAddRect(place, r)", "set clock = CreateTimer()",
				"set one = CreateUnit(Player(0), 'x001', 0, 0, 0)", "loop", "exitwhen i == " + (TRIGGERS / 100),
				"call ExecuteFunc(\"Some\")", "set i = i + 1", "endloop",
				event.isEmpty() ? "call TimerStart(clock, 0.05, true, null)"
						: "call TimerStart(CreateTimer(), 0.05, true, function Fire)",
				"endfunction", "");
	}

	/** @return the bytes made for each trigger that heard an event, in JASS */
	private static long measure(final String name, final String register, final String event) throws IOException {
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script(register, event)));
		game.playTo(20);
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final int heard = heard(game);
		final long bytes = threads.getCurrentThreadAllocatedBytes();
		final long start = System.nanoTime();
		game.playTo(40);
		final long nanos = System.nanoTime() - start;
		final long made = threads.getCurrentThreadAllocatedBytes() - bytes;
		final int events = (heard(game) - heard) / TRIGGERS;
		System.out.println(name + ": " + events + " events, us for each " + (nanos / 1000 / events)
				+ ", bytes for each trigger " + (made / events / TRIGGERS));
		assertTrue(events >= 18, events + " events of " + name);
		game.close();
		return made / events / TRIGGERS;
	}

	private static int heard(final ContinuedGame game) {
		return game.game.getGlobalScope().getGlobal("heard").visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void anEventMakesNextToNothingForEachTrigger() throws IOException {
		final String[][] events = {
				{ "damage", "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(308), null)",
						"call SetWidgetLife(one, 400)\ncall UnitDamageTarget(one, one, 1, true, false, ConvertAttackType(5), "
								+ "ConvertDamageType(26), ConvertWeaponType(0))" },
				{ "order", "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(38), null)",
						"call IssueImmediateOrder(one, \"holdposition\")" },
				{ "entering", "call TriggerRegisterEnterRegion(t, place, null)", THERE_AND_BACK },
				{ "leaving", "call TriggerRegisterLeaveRegion(t, place, null)", THERE_AND_BACK },
				{ "timer", "call TriggerRegisterTimerExpireEvent(t, clock)", "" } };
		for (final String[] event : events) {
			final long bytes = measure(event[0], event[1], event[2]);
			assertTrue(bytes < 100, event[0] + ": " + bytes + " bytes for each trigger");
		}
	}

	/** Triggers that share what they are told of one event: each finds itself, also after a wait and after the others. */
	@Test
	void eachTriggerOfARegionAndOfATimerIsToldOfItsOwnEvent() throws IOException {
		final String script = NATIVES + String.join("\n", "globals", "trigger array tell", "unit one = null", "unit two = null",
				"region place = null", "timer clock = null", "integer round = 0", "endglobals",
				"function Tell takes string what returns nothing", "local integer i = 0", "loop", "exitwhen i == 12",
				"if tell[i] == GetTriggeringTrigger() then", "set what = what + \" \" + I2S(i)", "endif", "set i = i + 1",
				"endloop", "if GetTriggeringRegion() == place then", "set what = what + \" place\"", "endif",
				"if GetEnteringUnit() == one then", "set what = what + \" one in\"", "endif",
				"if GetEnteringUnit() == two then", "set what = what + \" two in\"", "endif",
				"if GetLeavingUnit() == one then", "set what = what + \" one out\"", "endif",
				"if GetExpiredTimer() == clock then", "set what = what + \" clock\"", "endif", "call Say(what)", "endfunction",
				"function Never takes nothing returns boolean", "call Tell(\"never\")", "return false", "endfunction",
				"function Waits takes nothing returns nothing", "call Tell(\"before\")", "call TriggerSleepAction(0.3)",
				"call Tell(\"after\")", "endfunction", "function Brings takes nothing returns nothing", "if two == null then",
				"set two = CreateUnit(Player(1), 'x001', 0, 0, 0)", "call SetUnitX(two, 480)", "call SetUnitY(two, 480)",
				"endif", "call Tell(\"brings\")", "endfunction", "function Ends takes nothing returns nothing",
				"call Tell(\"ends\")", "call DestroyTrigger(GetTriggeringTrigger())", "endfunction",
				"function Register takes integer i returns nothing", "local integer kind = i / 4",
				"set tell[i] = CreateTrigger()", "if kind == 0 then", "call TriggerRegisterEnterRegion(tell[i], place, null)",
				"elseif kind == 1 then", "call TriggerRegisterLeaveRegion(tell[i], place, null)", "else",
				"call TriggerRegisterTimerExpireEvent(tell[i], clock)", "endif", "endfunction",
				"function Go takes nothing returns nothing", "set round = round + 1", "if round == 1 or round == 9 then",
				"call SetUnitX(one, 500)", "call SetUnitY(one, 500)", "elseif round == 5 then", "call SetUnitX(one, 0)",
				"endif", "endfunction", "function main takes nothing returns nothing", "local integer i = 0",
				"set place = CreateRegion()", "call RegionAddRect(place, Rect(400, 400, 600, 600))",
				"set clock = CreateTimer()", "set one = CreateUnit(Player(0), 'x001', 0, 0, 0)", "loop", "exitwhen i == 12",
				"call Register(i)", "call Register(i + 1)", "call Register(i + 2)", "call Register(i + 3)",
				"call TriggerAddAction(tell[i], function Ends)",
				"call TriggerAddCondition(tell[i + 1], Condition(function Never))",
				"call TriggerAddAction(tell[i + 2], function Waits)", "call TriggerAddAction(tell[i + 3], function Brings)",
				"set i = i + 4", "endloop", "call DisableTrigger(tell[5])",
				"call TimerStart(clock, 0.5, true, null)", "call TimerStart(CreateTimer(), 0.1, true, function Go)",
				"endfunction", "");
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), 30, 4, 12);
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script));
		game.playTo(20);
		assertEquals("2: ends 0 place one in|2: never 1 place one in|2: before 2 place one in|"
				+ "2: brings 3 place one in|3: never 1 place two in|3: before 2 place two in|"
				+ "3: brings 3 place two in|10: ends 8 clock|10: never 9 clock|10: before 10 clock|"
				+ "10: brings 11 clock|10: ends 4 place one out|10: before 6 place one out|"
				+ "10: brings 7 place one out|11: after 2 place one in|12: after 2 place two in|"
				+ "18: never 1 place one in|18: before 2 place one in|18: brings 3 place one in|"
				+ "19: after 6 place one out|19: after 10 clock|20: never 9 clock|20: before 10 clock|"
				+ "20: brings 11 clock",
				String.join("|", game.said));
		game.close();
	}
}

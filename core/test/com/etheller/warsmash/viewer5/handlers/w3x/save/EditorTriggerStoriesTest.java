package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Triggers as the editor writes them: loops over shared counters with waits inside, triggers that run, turn off and
 * destroy each other, many events on one trigger, and groups, forces and regions changed while they are gone through.
 */
class EditorTriggerStoriesTest {
	private static final String NATIVES = String.join("\n", "type event extends agent", "type triggeraction extends handle",
			"type triggercondition extends agent", "type conditionfunc extends boolexpr", "type filterfunc extends boolexpr",
			"type group extends agent", "type force extends agent", "type rect extends agent", "type region extends agent",
			"native Condition takes code c returns conditionfunc", "native Filter takes code c returns filterfunc",
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition",
			"native TriggerSleepAction takes real r returns nothing", "native TriggerExecute takes trigger t returns nothing",
			"native TriggerEvaluate takes trigger t returns boolean", "native DisableTrigger takes trigger t returns nothing",
			"native EnableTrigger takes trigger t returns nothing", "native DestroyTrigger takes trigger t returns nothing",
			"native GetTriggeringTrigger takes nothing returns trigger", "native GetTriggerExecCount takes trigger t returns integer",
			"native GetTriggerUnit takes nothing returns unit", "native GetDyingUnit takes nothing returns unit",
			"native GetEnumUnit takes nothing returns unit", "native GetFilterUnit takes nothing returns unit",
			"native GetEnumPlayer takes nothing returns player", "native GetPlayerId takes player p returns integer",
			"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
			"native TriggerRegisterDeathEvent takes trigger t, widget w returns event",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
			"native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
			"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
			"native GetUnitUserData takes unit u returns integer", "native GetUnitTypeId takes unit u returns integer",
			"native SetUnitUserData takes unit u, integer d returns nothing", "native GetWidgetLife takes widget w returns real",
			"native SetUnitPosition takes unit u, real x, real y returns nothing",
			"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
			"native CreateGroup takes nothing returns group", "native DestroyGroup takes group g returns nothing",
			"native GroupAddUnit takes group g, unit u returns nothing", "native GroupRemoveUnit takes group g, unit u returns nothing",
			"native GroupClear takes group g returns nothing", "native FirstOfGroup takes group g returns unit",
			"native IsUnitInGroup takes unit u, group g returns boolean", "native ForGroup takes group g, code c returns nothing",
			"native GroupEnumUnitsInRect takes group g, rect r, boolexpr f returns nothing",
			"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
			"native CreateForce takes nothing returns force", "native DestroyForce takes force f returns nothing",
			"native ForceAddPlayer takes force f, player p returns nothing", "native ForForce takes force f, code c returns nothing",
			"native ForceEnumPlayers takes force f, boolexpr e returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect", "native RemoveRect takes rect r returns nothing",
			"native MoveRectTo takes rect r, real x, real y returns nothing", "native CreateRegion takes nothing returns region",
			"native RemoveRegion takes region r returns nothing", "native RegionAddRect takes region r, rect s returns nothing",
			"native RegionClearRect takes region r, rect s returns nothing",
			"native IsUnitInRegion takes region r, unit u returns boolean",
			"native IsPointInRegion takes region r, real x, real y returns boolean",
			"native CreateTimer takes nothing returns timer", "native DestroyTimer takes timer t returns nothing",
			"native TimerStart takes timer t, real s, boolean b, code c returns nothing",
			"native TimerGetRemaining takes timer t returns real", "globals", "integer loopA = 0", "integer loopEnd = 0",
			"integer runs = 0", "trigger array trg", "unit array who", "group grp = null", "force people = null", "rect box = null",
			"region area = null", "string trail = \"\"", "endglobals", "function N takes unit u returns string",
			"if u == null then", "return \"none\"", "endif", "return I2S(GetUnitUserData(u))", "endfunction",
			"function New takes integer i, real x, real y returns nothing", "set who[i] = CreateUnit(Player(0), 'x001', x, y, 0.0)",
			"call SetUnitUserData(who[i], i)", "endfunction", "function Trail takes nothing returns nothing",
			"set trail = trail + \" \" + N(GetEnumUnit())", "endfunction", "function Members takes string what returns nothing",
			"set trail = what", "call ForGroup(grp, function Trail)", "call Say(trail)", "endfunction", "");

	private static SameScriptBothWays.Told story(final String... lines) {
		return new SameScriptBothWays.Told(NATIVES + String.join("\n", lines) + "\n");
	}

	private static void assertTold(final List<String> expected, final int steps, final int save, final String... lines)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(story(lines));
		game.playTo(steps);
		assertEquals(String.join("\n", expected), String.join("\n", game.said));
		game.close();
		SameScriptBothWays.assertAlike(() -> story(lines), steps, save, save + 3);
	}

	/** Two runs of a trigger share the counter of the editor's loop, so the second one takes turns from the first. */
	@Test
	void twoRunsShareTheCounterOfALoopWithWaits() throws IOException {
		assertTold(List.of("2: 1 turn 1", "13: 1 turn 2", "14: 2 turn 1", "24: 1 turn 2", "25: 2 turn 3",
				"35: 1 turn 4", "36: 2 out", "46: 1 out"), 80, 12, "function Loops takes nothing returns nothing", "local integer me = runs + 1", "set runs = me",
				"set loopA = 1", "set loopEnd = 4", "loop", "exitwhen loopA > loopEnd",
				"call Say(I2S(me) + \" turn \" + I2S(loopA))", "call TriggerSleepAction(0.4)", "set loopA = loopA + 1", "endloop",
				"call Say(I2S(me) + \" out\")", "endfunction", "function main takes nothing returns nothing",
				"set trg[1] = CreateTrigger()", "call TriggerAddAction(trg[1], function Loops)",
				"call TriggerRegisterTimerEvent(trg[1], 0.1, false)", "call TriggerRegisterTimerEvent(trg[1], 0.7, false)", "endfunction");
	}

	/** Turned off or destroyed, a trigger ends no run that already waits. */
	@Test
	void aLoopThatWaitsGoesOnWhenItsTriggerIsTurnedOffOrDestroyed() throws IOException {
		assertTold(List.of("11: turn 1 with 1", "22: turn 2 with 1", "33: turn 3 with 1"), 60, 12, "function Loops takes nothing returns nothing", "local integer i = 1", "loop", "exitwhen i > 3",
				"call TriggerSleepAction(0.4)", "if GetTriggeringTrigger() == null then", "call Say(\"turn \" + I2S(i) + \" of nothing\")",
				"else", "call Say(\"turn \" + I2S(i) + \" with \" + N(GetTriggerUnit()))", "endif",
				"if i == 1 then", "call DisableTrigger(trg[1])",
				"call KillUnit(who[2])", "elseif i == 2 then", "call DestroyTrigger(trg[1])", "endif", "set i = i + 1", "endloop",
				"endfunction", "function main takes nothing returns nothing", "call New(1, 900.0, 900.0)", "call New(2, 1100.0, 900.0)",
				"set trg[1] = CreateTrigger()", "call TriggerAddAction(trg[1], function Loops)",
				"call TriggerRegisterDeathEvent(trg[1], who[1])", "call TriggerRegisterDeathEvent(trg[1], who[2])", "call KillUnit(who[1])",
				"endfunction");
	}

	/** One death heard by triggers that were made in one order and given their events in another. */
	@Test
	void theTriggersOfOneEvent() throws IOException {
		assertTold(List.of("0: 3 asks", "0: 2 asks", "0: 2 hears 1 run 1", "0: 1 hears 1 run 1", "0: 6 asks",
				"0: 6 hears 1 run 1", "0: 4 asks", "0: 4 hears 1 run 1", "0: 1 asks", "0: 1 hears 2 run 2",
				"0: 4 asks", "0: 4 hears 2 run 2", "6: 1 asks", "6: 1 hears none run 3"), 20, 5, "function Which takes nothing returns string", "local integer i = 1", "loop",
				"exitwhen trg[i] == GetTriggeringTrigger() or i > 9", "set i = i + 1", "endloop", "return I2S(i)", "endfunction",
				"function Hears takes nothing returns nothing",
				"call Say(Which() + \" hears \" + N(GetTriggerUnit()) + \" run \" + I2S(GetTriggerExecCount(GetTriggeringTrigger())))",
				"if GetTriggeringTrigger() == trg[2] then", "call DisableTrigger(trg[1])", "call TriggerExecute(trg[1])",
				"call DestroyTrigger(trg[5])", "call EnableTrigger(trg[6])", "endif", "endfunction",
				"function Asks takes nothing returns boolean", "call Say(Which() + \" asks\")", "return GetTriggeringTrigger() != trg[3]",
				"endfunction", "function main takes nothing returns nothing", "local integer i = 1", "call New(1, 900.0, 900.0)",
				"call New(2, 1100.0, 900.0)", "loop", "exitwhen i > 6", "set trg[i] = CreateTrigger()",
				"call TriggerAddCondition(trg[i], Condition(function Asks))", "call TriggerAddAction(trg[i], function Hears)",
				"set i = i + 1", "endloop", "call TriggerRegisterPlayerUnitEvent(trg[4], Player(0), ConvertPlayerUnitEvent(20), null)",
				"call TriggerRegisterDeathEvent(trg[3], who[1])", "call TriggerRegisterDeathEvent(trg[2], who[1])",
				"call TriggerRegisterDeathEvent(trg[1], who[1])", "call TriggerRegisterDeathEvent(trg[5], who[1])",
				"call TriggerRegisterDeathEvent(trg[6], who[1])", "call TriggerRegisterDeathEvent(trg[1], who[2])",
				"call TriggerRegisterTimerEvent(trg[1], 0.3, false)", "call DisableTrigger(trg[6])", "call KillUnit(who[1])",
				"call EnableTrigger(trg[1])", "call KillUnit(who[2])", "endfunction");
	}

	/** Units that die or are removed while the group is walked, or while it is emptied from its front. */
	@Test
	void aGroupWalkedWhileItsUnitsGo() throws IOException {
		assertTold(List.of("0: walks 1", "0: walks 2", "0: walks 3", "0: walks 4", "0: walks 5", "0: after",
				"0: filled again 1 2 3 4 5", "6: later 1 3 5", "6: first 1", "6: first 3", "6: first 5"), 20, 3, "function Goes takes nothing returns nothing", "local integer i = GetUnitUserData(GetEnumUnit())",
				"call Say(\"walks \" + I2S(i))", "if i == 1 then", "call KillUnit(who[1])", "call RemoveUnit(who[2])",
				"call KillUnit(who[3])", "elseif i == 4 then", "call New(6, 1900.0, 900.0)", "call GroupAddUnit(grp, who[6])",
				"call DestroyGroup(grp)", "endif", "endfunction", "function Later takes nothing returns nothing",
				"local unit u = null", "local integer turns = 0", "call Members(\"later\")", "if IsUnitInGroup(who[2], grp) then",
				"call Say(\"the removed one is in it\")", "endif", "loop", "set u = FirstOfGroup(grp)", "exitwhen u == null or turns > 9",
				"call Say(\"first \" + N(u))", "call GroupRemoveUnit(grp, u)", "set turns = turns + 1", "endloop", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 1", "set grp = CreateGroup()", "loop", "exitwhen i > 5",
				"call New(i, 700.0 + 200.0 * i, 900.0)", "call GroupAddUnit(grp, who[i])", "set i = i + 1", "endloop",
				"call ForGroup(grp, function Goes)", "call Members(\"after\")", "set grp = CreateGroup()", "set i = 1", "loop", "exitwhen i > 5",
				"call GroupAddUnit(grp, who[i])", "set i = i + 1", "endloop", "call Members(\"filled again\")",
				"call RemoveUnit(who[4])", "call TimerStart(CreateTimer(), 0.3, false, function Later)", "endfunction");
	}

	/** A region keeps the cells it was given when the rect moves or goes, and is left without a word when it is taken away. */
	@Test
	void regionsChangedInTheirEvents() throws IOException {
		assertTold(List.of("1: enters 1", "10: moved the second", "10: enters 2", "10: moved the third",
				"10: enters 3", "10: region gone"), 60, 9, "function Enters takes nothing returns nothing", "call Say(\"enters \" + N(GetTriggerUnit()))",
				"if GetUnitUserData(GetTriggerUnit()) == 2 then", "call RemoveUnit(who[2])", "call SetUnitPosition(who[3], 2100.0, 2100.0)",
				"call Say(\"moved the third\")", "elseif GetUnitUserData(GetTriggerUnit()) == 3 then", "call RemoveRegion(area)",
				"call SetUnitPosition(who[1], 900.0, 900.0)", "call Say(\"region gone\")", "endif", "endfunction",
				"function Leaves takes nothing returns nothing", "call Say(\"leaves \" + N(GetTriggerUnit()))", "endfunction",
				"function Moves takes nothing returns nothing", "call SetUnitPosition(who[2], 2100.0, 2000.0)",
				"call Say(\"moved the second\")", "endfunction", "function main takes nothing returns nothing",
				"set box = Rect(1900.0, 1900.0, 2300.0, 2300.0)", "set area = CreateRegion()", "call RegionAddRect(area, box)",
				"call MoveRectTo(box, 500.0, 500.0)", "call RemoveRect(box)", "set trg[1] = CreateTrigger()",
				"call TriggerRegisterEnterRegion(trg[1], area, null)", "call TriggerAddAction(trg[1], function Enters)",
				"set trg[2] = CreateTrigger()", "call TriggerRegisterLeaveRegion(trg[2], area, null)",
				"call TriggerAddAction(trg[2], function Leaves)", "call New(1, 900.0, 900.0)", "call New(2, 1100.0, 900.0)",
				"call New(3, 1300.0, 900.0)", "call SetUnitPosition(who[1], 2000.0, 2100.0)",
				"call TimerStart(CreateTimer(), 0.5, false, function Moves)", "endfunction");
	}

	/** A force destroyed by its own loop, and one trigger with many events that runs itself. */
	@Test
	void aForceDestroyedInItsLoopAndATriggerThatRunsItself() throws IOException {
		assertTold(List.of("0: player 0", "0: player 1", "0: forces done", "0: run 1 of 1", "0: run 2 of 1",
				"0: run 3 of 1", "0: back in 1", "0: run 4 of 1", "0: back in 1"), 30, 4, "function Each takes nothing returns nothing", "call Say(\"player \" + I2S(GetPlayerId(GetEnumPlayer())))",
				"call DestroyForce(people)", "endfunction", "function Again takes nothing returns nothing", "set runs = runs + 1",
				"call Say(\"run \" + I2S(runs) + \" of \" + N(GetTriggerUnit()))", "if runs < 3 then",
				"call TriggerExecute(GetTriggeringTrigger())", "call Say(\"back in \" + N(GetTriggerUnit()))",
				"call SetUnitOwner(who[1], Player(1), true)", "endif", "endfunction", "function main takes nothing returns nothing",
				"set people = CreateForce()", "call ForceAddPlayer(people, Player(0))", "call ForceAddPlayer(people, Player(1))",
				"call ForForce(people, function Each)", "call ForForce(people, function Each)", "call Say(\"forces done\")",
				"call New(1, 900.0, 900.0)", "set trg[1] = CreateTrigger()", "call TriggerAddAction(trg[1], function Again)",
				"call TriggerRegisterPlayerUnitEvent(trg[1], Player(0), ConvertPlayerUnitEvent(20), null)",
				"call TriggerRegisterPlayerUnitEvent(trg[1], Player(0), ConvertPlayerUnitEvent(270), null)",
				"call TriggerRegisterPlayerUnitEvent(trg[1], Player(1), ConvertPlayerUnitEvent(270), null)",
				"call TriggerRegisterDeathEvent(trg[1], who[1])", "call KillUnit(who[1])", "endfunction");
	}
}

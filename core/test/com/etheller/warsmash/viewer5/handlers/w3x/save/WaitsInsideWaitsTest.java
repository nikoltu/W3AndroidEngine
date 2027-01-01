package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Waits of triggers inside each other, in functions run by name, in destroyed triggers and in those that do not wait. */
class WaitsInsideWaitsTest {
	private static final String SCRIPT = String.join("\n",
			"type sound extends agent", "type conditionfunc extends boolexpr", "type triggercondition extends agent",
			"native NewSound takes nothing returns sound", "native PlaySound takes sound s returns nothing",
			"native TriggerWaitForSound takes sound s, real offset returns nothing",
			"native TriggerWaitOnSleeps takes trigger t, boolean flag returns nothing",
			"native IsTriggerWaitOnSleeps takes trigger t returns boolean",
			"native TriggerSleepAction takes real r returns nothing",
			"native ExecuteFunc takes string f returns nothing",
			"native TriggerExecute takes trigger t returns nothing",
			"native TriggerEvaluate takes trigger t returns boolean",
			"native TriggerExecuteWait takes trigger t returns nothing",
			"native DestroyTrigger takes trigger t returns nothing",
			"native Condition takes code c returns conditionfunc",
			"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
			"native GetTriggeringTrigger takes nothing returns trigger",
			"native CreateTimer takes nothing returns timer", "native DestroyTimer takes timer t returns nothing",
			"native TimerGetRemaining takes timer t returns real",
			"native TimerStart takes timer t, real timeout, boolean periodic, code func returns nothing", "globals",
			"trigger inner = null", "sound voice = null", "trigger gone = null", "trigger quick = null",
			"integer deep = 0", "endglobals", "function Polled takes real duration returns nothing",
			"local timer t = null", "local real left = 0.0", "if duration > 0 then", "set t = CreateTimer()",
			"call TimerStart(t, duration, false, null)", "loop", "set left = TimerGetRemaining(t)",
			"exitwhen left <= 0", "call TriggerSleepAction(0.1)", "endloop", "call DestroyTimer(t)", "endif",
			"set t = null", "endfunction", "function Inner takes nothing returns nothing", "local integer me = deep",
			"set deep = deep + 1", "call Say(\"inner \" + I2S(me))", "if me < 3 then",
			"call TriggerExecute(GetTriggeringTrigger())", "call ExecuteFunc(\"Exec\")", "endif",
			"call Polled(0.5 - me * 0.1)", "call Say(\"inner waited \" + I2S(me))", "endfunction",
			"function Exec takes nothing returns nothing", "call Say(\"exec\")", "call TriggerSleepAction(0.1)",
			"call Say(\"exec waited\")", "call Polled(0.3)", "call Say(\"exec polled\")", "endfunction",
			"function Sounds takes nothing returns nothing", "call TriggerWaitForSound(null, 0)",
			"call Say(\"no sound\")", "call TriggerWaitForSound(voice, 0)", "call Say(\"not started\")",
			"call PlaySound(voice)", "call TriggerWaitForSound(voice, 0.2)", "call Say(\"heard but 0.2\")",
			"call TriggerWaitForSound(voice, 0)", "call Say(\"heard\")", "call TriggerWaitForSound(voice, 9)",
			"call Say(\"more than it has\")", "endfunction", "function Gone takes nothing returns nothing",
			"call DestroyTrigger(gone)", "call Polled(0.3)", "call Say(\"gone polled\")", "call TriggerExecute(gone)",
			"call TriggerWaitForSound(voice, 0)", "call Say(\"gone heard\")", "endfunction",
			"function GoneToo takes nothing returns nothing", "call Say(\"second of the gone\")", "endfunction",
			"function Quick takes nothing returns nothing", "call TriggerSleepAction(5)", "call Say(\"quick\")",
			"call TriggerWaitForSound(voice, 0)", "call ExecuteFunc(\"Short\")",
			"call TriggerWaitOnSleeps(quick, true)", "call TriggerSleepAction(0)", "call Say(\"quick waited\")",
			"endfunction", "function Short takes nothing returns nothing", "call TriggerSleepAction(5)",
			"call Say(\"short\")", "endfunction", "function Waiter takes nothing returns nothing",
			"call TriggerExecuteWait(inner)", "call Say(\"inner is done\")", "endfunction",
			"function Yes takes nothing returns boolean", "call ExecuteFunc(\"Exec\")", "call Say(\"yes\")",
			"return true", "endfunction", "function Ask takes nothing returns nothing", "if TriggerEvaluate(gone) then",
			"call Say(\"evaluated\")", "endif", "call ExecuteFunc(\"Waiter\")", "endfunction",
			"function main takes nothing returns nothing", "set voice = NewSound()", "set inner = CreateTrigger()",
			"call TriggerAddAction(inner, function Inner)", "set gone = CreateTrigger()",
			"call TriggerAddCondition(gone, Condition(function Yes))", "call TriggerAddAction(gone, function Gone)",
			"call TriggerAddAction(gone, function GoneToo)", "set quick = CreateTrigger()",
			"call TriggerAddAction(quick, function Quick)", "if IsTriggerWaitOnSleeps(quick) then",
			"call Say(\"waits\")", "endif", "call ExecuteFunc(\"Sounds\")", "call TriggerExecute(inner)",
			"call TimerStart(CreateTimer(), 0.2, false, function Ask)", "call ExecuteFunc(\"Later\")", "endfunction",
			"function Later takes nothing returns nothing", "call TriggerSleepAction(1)", "call TriggerExecute(gone)",
			"call Say(\"executed the gone\")", "call TriggerWaitOnSleeps(quick, false)", "call TriggerExecute(quick)",
			"call Say(\"executed the quick\")", "call TriggerSleepAction(1)", "endfunction", "");

	@Test
	void everyWaitEndsAtItsStepInBothLanguagesAndAcrossLoads() throws IOException {
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(SCRIPT));
		game.playTo(60);
		assertEquals(List.of("0: waits", "0: inner 0", "0: inner 1", "0: inner 2", "0: inner 3", "0: exec", "0: exec", "0: exec", "4: exec",
				"4: yes", "4: evaluated", "4: inner 4", "4: inner is done", "4: no sound", "5: inner waited 3",
				"5: exec waited", "5: exec waited", "5: exec waited", "8: not started", "9: exec waited",
				"9: inner waited 4", "10: inner waited 2", "10: inner waited 1", "10: inner waited 0", "15: exec polled",
				"15: exec polled", "15: exec polled", "19: exec polled", "23: executed the gone", "23: quick", "23: short",
				"23: executed the quick", "27: quick waited", "33: gone polled", "37: heard but 0.2", "41: gone heard",
				"41: second of the gone", "41: heard", "45: more than it has"), game.said);
		game.close();
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(SCRIPT), 60, 2, 5, 9, 25, 33);
	}
}

package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** In which order the actions of triggers that run and wait for one another go, and what they are told of their event. */
class TriggerExecutionOrderTest {
	private static final String BASE = String.join("\n", //
			"type conditionfunc extends boolexpr", //
			"native CreateTrigger takes nothing returns trigger", //
			"native DisableTrigger takes trigger t returns nothing", //
			"native TriggerAddAction takes trigger t, code c returns triggeraction", //
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition", //
			"native Condition takes code c returns conditionfunc", //
			"native TriggerExecute takes trigger t returns nothing", //
			"native TriggerEvaluate takes trigger t returns boolean", //
			"native TriggerSleepAction takes real seconds returns nothing", //
			"native ExecuteFunc takes string name returns nothing", //
			"native GetTriggeringTrigger takes nothing returns trigger", //
			"native GetTriggerEventId takes nothing returns eventid", //
			"native GetTriggerEvalCount takes trigger t returns integer", //
			"native GetTriggerExecCount takes trigger t returns integer", //
			"native GetTriggerUnit takes nothing returns unit", //
			"native GetDyingUnit takes nothing returns unit", //
			"native GetHandleId takes handle h returns integer", //
			"native KillUnit takes unit u returns nothing", //
			"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event", //
			"globals", //
			"    trigger first = null", //
			"    trigger second = null", //
			"    unit victim = null", //
			"    unit another = null", //
			"endglobals", //
			"function Yes takes nothing returns boolean", //
			"    call Say(\"y\")", //
			"    return true", //
			"endfunction", //
			"function No takes nothing returns boolean", //
			"    call Say(\"n\")", //
			"    return false", //
			"endfunction", //
			"function Act takes nothing returns nothing", //
			"    call Say(\"a\")", //
			"endfunction", //
			"function Sleeps takes nothing returns nothing", //
			"    call Say(\"b\")", //
			"    call TriggerSleepAction(0.1)", //
			"    call Say(\"c\")", //
			"endfunction", //
			"function Ask takes trigger t returns nothing", //
			"    if TriggerEvaluate(t) then", //
			"        call Say(\"+\")", //
			"    else", //
			"        call Say(\"-\")", //
			"    endif", //
			"endfunction", //
			// as the map scripts of the original game have it
			"function ConditionalTriggerExecute takes trigger t returns nothing", //
			"    if TriggerEvaluate(t) then", //
			"        call TriggerExecute(t)", //
			"    endif", //
			"endfunction", //
			"function Counts takes trigger t returns nothing", //
			"    call Number(\"evaluated\", GetTriggerEvalCount(t))", //
			"    call Number(\"executed\", GetTriggerExecCount(t))", //
			"endfunction", //
			"");

	private static TimedScript start(final String functions, final String... main) throws Exception {
		return new TimedScript(BASE, functions, "function main takes nothing returns nothing",
				"set first = CreateTrigger()", "set second = CreateTrigger()", String.join("\n", main), "endfunction");
	}

	private static void assertSaid(final TimedScript script, final String atOnce, final String later) {
		assertEquals(atOnce, script.said(), "at once");
		assertEquals(atOnce + later, script.run(3).said(), "later");
	}

	@Test
	void anExecutedTriggerRunsInsideTheCall() throws Exception {
		assertSaid(start("", "call TriggerAddAction(first, function Act)", "call Say(\"1\")",
				"call TriggerExecute(first)", "call Say(\"2\")"), "1a2", "");
	}

	@Test
	void theCallerGoesOnWhenAnExecutedTriggerSleeps() throws Exception {
		assertSaid(start("", "call TriggerAddAction(first, function Sleeps)", "call Say(\"1\")",
				"call TriggerExecute(first)", "call Say(\"2\")"), "1b2", "c");
	}

	@Test
	void executingATriggerDoesNotAskItsConditions() throws Exception {
		assertSaid(start("", "call TriggerAddCondition(first, Condition(function No))",
				"call TriggerAddAction(first, function Act)", "call TriggerExecute(first)"), "a", "");
	}

	@Test
	void evaluatingATriggerAsksItsConditionsInOrder() throws Exception {
		assertSaid(start("", "call TriggerAddCondition(first, Condition(function No))",
				"call TriggerAddAction(first, function Act)", "call Ask(first)"), "n-", "");
		assertSaid(start("", "call TriggerAddCondition(first, Condition(function Yes))",
				"call TriggerAddCondition(first, Condition(function No))", "call TriggerAddAction(first, function Act)",
				"call Ask(first)"), "yn-", "");
		assertSaid(start("", "call TriggerAddCondition(first, Condition(function No))",
				"call TriggerAddCondition(first, Condition(function Yes))", "call TriggerAddAction(first, function Act)",
				"call Ask(first)"), "ny-", "");
	}

	@Test
	void aDisabledTriggerCanBeExecutedAndEvaluated() throws Exception {
		assertSaid(start("", "call TriggerAddCondition(first, Condition(function Yes))",
				"call TriggerAddAction(first, function Act)", "call DisableTrigger(first)", "call Ask(first)",
				"call TriggerExecute(first)"), "y+a", "");
	}

	@Test
	void anActionCanExecuteAnotherTrigger() throws Exception {
		final String outer = String.join("\n", "function Outer takes nothing returns nothing", "call Say(\"(\")",
				"call TriggerExecute(second)", "call Say(\")\")", "endfunction",
				"function Inner takes nothing returns nothing", "call Say(\"x\")", "endfunction",
				"function InnerSleeps takes nothing returns nothing", "call Say(\"x\")",
				"call TriggerSleepAction(0.1)", "call Say(\"y\")", "endfunction");
		assertSaid(start(outer, "call TriggerAddAction(first, function Outer)",
				"call TriggerAddAction(second, function Inner)", "call TriggerExecute(first)"), "(x)", "");
		assertSaid(start(outer, "call TriggerAddAction(first, function Outer)",
				"call TriggerAddAction(second, function InnerSleeps)", "call TriggerExecute(first)", "call Say(\"!\")"),
				"(x)!", "y");
	}

	@Test
	void theCallerGoesOnWhenAFunctionRunByNameSleeps() throws Exception {
		assertSaid(start(String.join("\n", "function Named takes nothing returns nothing", "call Say(\"g\")",
				"call Say(\"2\")", "call TriggerSleepAction(0.1)", "call Say(\"z\")", "endfunction"), "call Say(\"1\")",
				"call ExecuteFunc(\"Named\")", "call Say(\"s\")", "call Say(\"3\")"), "1g2s3", "z");
	}

	@Test
	void theSecondActionWaitsForTheFirstToWakeUp() throws Exception {
		assertSaid(start("", "call TriggerAddAction(first, function Sleeps)", "call TriggerAddAction(first, function Act)",
				"call TriggerExecute(first)", "call Say(\"!\")"), "b!", "ca");
	}

	private static final String TELLS_TRIGGER = String.join("\n", "function Tell takes nothing returns nothing",
			"if GetTriggeringTrigger() == first then", "call Say(\"first\")",
			"elseif GetTriggeringTrigger() == null then", "call Say(\"none\")", "else", "call Say(\"other\")", "endif",
			"call Number(\"event\", GetHandleId(GetTriggerEventId()))", "endfunction");

	@Test
	void anExecutedTriggerIsTheTriggeringOneWithoutAnEvent() throws Exception {
		final TimedScript script = start(TELLS_TRIGGER, "call TriggerAddAction(first, function Tell)",
				"call TriggerExecute(first)");
		assertSaid(script, "first", "");
		assertArrayEquals(new double[] { 0 }, script.noted("event"));
	}

	@Test
	void outsideOfTriggersThereIsNoTriggeringOne() throws Exception {
		assertSaid(start(TELLS_TRIGGER, "call Tell()", "call Say(\" \")", "call ExecuteFunc(\"Tell\")"), "none none", "");
	}

	@Test
	void aFunctionRunByNameInAnActionSeesTheEventOfItsCaller() throws Exception {
		assertSaid(start(String.join("\n", "function Named takes nothing returns nothing",
				"if GetTriggeringTrigger() == first then", "call Say(\"t\")", "endif",
				"if GetTriggerUnit() == victim and victim != null then", "call Say(\"u\")", "endif", "endfunction",
				"function Calls takes nothing returns nothing", "call Say(\"(\")", "call ExecuteFunc(\"Named\")",
				"call Say(\")\")", "endfunction"),
				"set victim = Soldier()", "call TriggerRegisterUnitEvent(first, victim, UnitDeath())",
				"call TriggerAddAction(first, function Calls)", "call KillUnit(victim)"), "(tu)", "");
	}

	@Test
	void aDeathInsideAnActionRunsItsTriggerThereAndLeavesTheOuterEventAsItWas() throws Exception {
		assertSaid(start(String.join("\n", "function Check takes trigger t, unit u returns nothing",
				"if GetTriggeringTrigger() == t and GetTriggerUnit() == u and GetDyingUnit() == u"
						+ " and GetTriggerEventId() == UnitDeath() then",
				"call Say(\"=\")", "else", "call Say(\"?\")", "endif", "endfunction",
				"function Outer takes nothing returns nothing", "call Check(first, victim)", "call Say(\"[\")",
				"call KillUnit(another)", "call Say(\"]\")", "call Check(first, victim)", "endfunction",
				"function Inner takes nothing returns nothing", "call Say(\"d\")", "call Check(second, another)",
				"endfunction"),
				"set victim = Soldier()", "set another = Soldier()", "call TriggerRegisterUnitEvent(first, victim, UnitDeath())",
				"call TriggerRegisterUnitEvent(second, another, UnitDeath())", "call TriggerAddAction(first, function Outer)",
				"call TriggerAddAction(second, function Inner)", "call KillUnit(victim)", "call Say(\"!\")"),
				"=[d=]=!", "");
	}

	private static void assertConditional(final String said, final int evaluated, final int executed,
			final String... setUp) throws Exception {
		final TimedScript script = start("", String.join("\n", setUp), "call TriggerAddAction(first, function Act)",
				"call ConditionalTriggerExecute(first)", "call Counts(first)");
		assertEquals(said, script.said());
		assertArrayEquals(new double[] { evaluated }, script.noted("evaluated"), "evaluated");
		assertArrayEquals(new double[] { executed }, script.noted("executed"), "executed");
	}

	private static final String TRUE = "call TriggerAddCondition(first, Condition(function Yes))";
	private static final String FALSE = "call TriggerAddCondition(first, Condition(function No))";

	@Test
	void aTriggerRunOnItsConditionsIsCounted() throws Exception {
		assertConditional("yya", 1, 1, TRUE, TRUE);
		assertConditional("a", 1, 1);
		assertConditional("ya", 1, 1, TRUE, "call DisableTrigger(first)");
	}

	@Test
	void aTriggerWithAFalseConditionIsNotRunOnItsConditions() throws Exception {
		assertConditional("n", 0, 0, FALSE);
		assertConditional("yn", 0, 0, TRUE, FALSE);
	}

	@Test
	void aTriggerThatSleptStartsAnotherAtOnceAndGoesOn() throws Exception {
		final TimedScript script = start(String.join("\n", "function A takes nothing returns nothing",
				"call Say(\"A\")", "call TriggerSleepAction(1.8)", "call Mark(\"awake\")", "call Say(\"[\")",
				"call ConditionalTriggerExecute(second)", "call Mark(\"after\")", "call Say(\"]\")", "endfunction",
				"function B takes nothing returns nothing", "call Mark(\"started\")", "call Say(\"B\")",
				"call TriggerSleepAction(0.5)", "call Mark(\"resumed\")", "call Say(\"b\")", "endfunction"),
				"call TriggerAddAction(first, function A)", "call TriggerAddAction(second, function B)",
				"call TriggerExecute(first)", "call Say(\"!\")");
		assertSaid(script, "A!", "[B]b");
		final double awake = script.noted("awake")[0];
		assertTrue((awake >= 1.8) && (awake < 2.1), "awake at " + awake);
		assertArrayEquals(new double[] { awake }, script.noted("started"));
		assertArrayEquals(new double[] { awake }, script.noted("after"));
		final double resumed = script.noted("resumed")[0];
		assertTrue(resumed >= (awake + 0.5), "resumed at " + resumed);
	}
}

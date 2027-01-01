package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/**
 * What a script is told by events and enumerations that run inside one another, after a wait and in a timer; the same in
 * both languages and in a game saved in between.
 */
class EventsInsideEventsTest {
	private static final int END = 14;

	private static final String START = EveryEventBothWaysTest.TYPES + EveryEventBothWaysTest.NATIVES + String.join("\n",
			"native CreateGroup takes nothing returns group", "native GetEnumUnit takes nothing returns unit",
			"native GroupAddUnit takes group g, unit u returns nothing",
			"native ForGroup takes group g, code c returns nothing", "globals", "integer step = 0", "trigger outer = null",
			"trigger inner = null", "group all = null", "unit array who", "endglobals",
			"function N takes unit u returns string", "if u == null then", "return \"none\"", "endif",
			"return I2S(GetUnitUserData(u))", "endfunction", "function New takes integer i returns nothing",
			"set who[i] = CreateUnit(Player(0), 'x001', 600 + 200 * i, 900, 0)", "call SetUnitUserData(who[i], i)",
			"call GroupAddUnit(all, who[i])", "endfunction", "");

	private static String told(final String functions, final String registers, final String happens) throws IOException {
		final String script = START + String.join("\n", functions, "function Tell takes nothing returns nothing",
				"set step = step + 1", "if step == 3 then", happens, "call Say(\"goes on\")", "endif", "endfunction",
				"function main takes nothing returns nothing", "set all = CreateGroup()", "set outer = CreateTrigger()",
				"set inner = CreateTrigger()", "call New(1)", "call New(2)", registers,
				"call TimerStart(CreateTimer(), 0.05, true, function Tell)", "endfunction", "");
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), END, 2, 3, 5);
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script));
		game.playTo(END);
		final String said = String.join("\n", game.said);
		game.close();
		return said;
	}

	@Test
	void aLifeLimitCrossedSeveralTimesInOneStepIsToldEachTime() throws IOException {
		assertEquals("3: 1 has 50.000\n3: 1 has 40.000\n3: goes on", told(
				"function Low takes nothing returns nothing\n"
						+ "call Say(N(GetTriggerUnit()) + \" has \" + R2S(GetWidgetLife(GetTriggerUnit())))\nendfunction",
				"call TriggerAddAction(outer, function Low)\n"
						+ "call TriggerRegisterUnitStateEvent(outer, who[1], ConvertUnitState(0), ConvertLimitOp(0), 60)",
				"call SetUnitState(who[1], ConvertUnitState(0), 50)\ncall SetUnitState(who[1], ConvertUnitState(0), 45)\n"
						+ "call SetUnitState(who[1], ConvertUnitState(0), 100)\n"
						+ "call SetUnitState(who[1], ConvertUnitState(0), 40)"));
	}

	@Test
	void theUnitOfAnEnumerationIsThereAgainAfterOneInsideIt() throws IOException {
		assertEquals("3: 1 in\n3: 1 inside\n3: 2 inside\n3: 1 out\n3: 2 in\n3: 1 inside\n3: 2 inside\n3: 2 out\n3: none after\n"
				+ "3: goes on", told(
						"function Inside takes nothing returns nothing\ncall Say(N(GetEnumUnit()) + \" inside\")\nendfunction\n"
								+ "function Again takes nothing returns nothing\ncall ForGroup(all, function Inside)\nendfunction\n"
								+ "function Each takes nothing returns nothing\ncall Say(N(GetEnumUnit()) + \" in\")\n"
								+ "call TriggerExecute(inner)\ncall Say(N(GetEnumUnit()) + \" out\")\nendfunction",
						"call TriggerAddAction(inner, function Again)",
						"call ForGroup(all, function Each)\ncall Say(N(GetEnumUnit()) + \" after\")"));
	}

	@Test
	void aTriggerKeepsItsUnitWhileItWaitsAndAnotherOneRuns() throws IOException {
		final String[] said = told(
				"function Ordered takes nothing returns nothing\nlocal string own = N(GetTriggerUnit())\n"
						+ "call Say(own + \" ordered\")\ncall TriggerSleepAction(0.1)\n"
						+ "call Say(own + \" waited, still \" + N(GetTriggerUnit()))\nendfunction\n"
						+ "function Late takes nothing returns nothing\ncall Say(\"timer \" + N(GetTriggerUnit()))\nendfunction",
				"call TriggerAddAction(outer, function Ordered)\n"
						+ "call TriggerRegisterUnitEvent(outer, who[1], ConvertUnitEvent(75))\n"
						+ "call TriggerRegisterUnitEvent(outer, who[2], ConvertUnitEvent(75))",
				"call IssueImmediateOrder(who[1], \"stop\")\ncall IssueImmediateOrder(who[2], \"stop\")\n"
						+ "call TimerStart(CreateTimer(), 0.05, false, function Late)").split("\n");
		final StringBuilder lines = new StringBuilder();
		for (final String line : said) {
			lines.append(line.substring(line.indexOf(' ') + 1)).append('\n');
		}
		assertEquals("1 ordered\n2 ordered\ngoes on\ntimer none\n1 waited, still 1\n2 waited, still 2\n", lines.toString());
	}
}

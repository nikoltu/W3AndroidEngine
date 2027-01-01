package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.testing.TestObjects;

/**
 * What is told of a script that goes wrong again and again, as JASS and as Lua: the game goes on, the log names the
 * function and its line at the first time and at every tenfold count, and the report of the error is written once.
 */
@NoSurvivedErrors.Expected("The scripts go wrong")
class ScriptFailuresBothWaysTest {
	/** Twelve times the function runs. */
	private static final int STEPS = 25;

	private static final String[][] WRONG = { { "integer division", "set n = 1 / zero" },
			{ "real division", "set r = 1.0 / zero" }, { "local never set", "local integer q", "set n = q" },
			{ "global never set", "set n = never" }, { "wait", "call TriggerSleepAction(1)" },
			{ "wait in a condition", "call TriggerEvaluate(asks)" }, { "failing condition", "call TriggerEvaluate(fails)" },
			{ "calls itself", "call Bad()" }, { "unknown function", "call ExecuteFunc(\"NoSuch\")" } };

	private static String script(final String[] wrong) {
		final StringBuilder lines = new StringBuilder();
		for (int i = 1; i < wrong.length; i++) {
			lines.append(wrong[i]).append('\n');
		}
		return String.join("\n", "type triggercondition extends agent", "type conditionfunc extends boolexpr",
				"native ExecuteFunc takes string f returns nothing", "native TriggerSleepAction takes real r returns nothing",
				"native CreateTimer takes nothing returns timer", "native Condition takes code c returns conditionfunc",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
				"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
				"native TriggerEvaluate takes trigger t returns boolean", "globals", "integer n = 0", "integer runs = 0",
				"real r = 0", "integer zero = 0", "integer never", "trigger asks = null", "trigger fails = null", "endglobals",
				"function BadWait takes nothing returns boolean", "call TriggerSleepAction(1)", "return true", "endfunction",
				"function BadAnswer takes nothing returns boolean", "return 1 / zero == 1", "endfunction",
				"function Bad takes nothing returns nothing", lines + "endfunction", "function Run takes nothing returns nothing",
				"set runs = runs + 1", "if runs == 12 then", "call Say(\"goes on\")", "endif", "call Bad()", "endfunction",
				"function main takes nothing returns nothing", "set asks = CreateTrigger()", "set fails = CreateTrigger()",
				"call TriggerAddCondition(asks, Condition(function BadWait))",
				"call TriggerAddCondition(fails, Condition(function BadAnswer))",
				"call TimerStart(CreateTimer(), 0.1, true, function Run)", "endfunction", "");
	}

	private static void playAndRead(final String[] wrong, final boolean lua) throws Exception {
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final ByteArrayOutputStream reports = new ByteArrayOutputStream();
		final PrintStream out = System.out;
		final PrintStream err = System.err;
		final PrintStream scriptLog = JassLog.jassLogWriter;
		System.setOut(new PrintStream(log, true));
		System.setErr(System.out);
		JassLog.jassLogWriter = new PrintStream(reports, true);
		final Collection<?> waiting;
		try {
			final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script(wrong)) {
				@Override
				boolean inLua() {
					return lua;
				}
			});
			game.playTo(STEPS);
			assertEquals(1, game.said.size(), wrong[0]);
			waiting = lua ? coroutines(game) : new ArrayList<>();
			game.close();
		}
		finally {
			System.setOut(out);
			System.setErr(err);
			JassLog.jassLogWriter = scriptLog;
		}
		final List<String> told = new ArrayList<>();
		for (final String line : log.toString().split("\r?\n")) {
			if (line.contains("hread stopped") || line.contains("no such function")) {
				told.add(line);
			}
		}
		final String what = wrong[0] + (lua ? " in Lua: " : " in JASS: ") + told;
		assertEquals(2, told.size(), what);
		assertTrue(told.get(1).startsWith(told.get(0)) && told.get(1).endsWith("(stop number 10 at this place)"), what);
		final String place = lua ? "function 'Bad\\w*' at war3map\\.lua:\\d+" : "Bad\\w* \\(war3map\\.j:\\d+\\).*";
		assertTrue(Pattern.compile("in " + place + "$").matcher(told.get(0)).find(), what);
		final int written = reports.toString().split("runThreads\\(\\) encountered exception", -1).length - 1;
		assertTrue(written <= 1, what + " reports " + written);
		assertTrue(waiting.isEmpty(), what + " still held " + waiting.size());
	}

	/** What a script in Lua still has waiting, which a saved game would keep. */
	private static Collection<?> coroutines(final ContinuedGame game) throws ReflectiveOperationException {
		final Object natives = TestObjects.get(TestObjects.get(game, "viewer"), "scriptEnvironment");
		final Object environment = natives.getClass().getMethod("getLuaEnvironment").invoke(natives);
		final List<Object> waiting = new ArrayList<>();
		for (Object one = TestObjects.get(environment, "firstLive"); one != null; one = TestObjects.get(one, "later")) {
			waiting.add(one);
		}
		return waiting;
	}

	/**
	 * A condition started a function that waits; after the wait the function asks a condition that fails. The two of them
	 * do not stand on each other for ever.
	 */
	@Test
	void aFailureAfterAWaitThatAConditionStartedEndsAlone() {
		final String script = String.join("\n", "type triggercondition extends agent", "type conditionfunc extends boolexpr",
				"native ExecuteFunc takes string f returns nothing", "native TriggerSleepAction takes real r returns nothing",
				"native CreateTimer takes nothing returns timer", "native Condition takes code c returns conditionfunc",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
				"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
				"native TriggerEvaluate takes trigger t returns boolean", "globals", "integer zero = 0", "trigger first = null",
				"trigger fails = null", "endglobals", "function Fails takes nothing returns boolean", "return 1 / zero == 1",
				"endfunction", "function Waits takes nothing returns nothing", "call TriggerSleepAction(0.1)",
				"call TriggerEvaluate(fails)", "call Say(\"after\")", "endfunction", "function Asks takes nothing returns boolean",
				"call ExecuteFunc(\"Waits\")", "return true", "endfunction", "function Run takes nothing returns nothing",
				"call TriggerEvaluate(first)", "endfunction", "function main takes nothing returns nothing",
				"set first = CreateTrigger()", "set fails = CreateTrigger()",
				"call TriggerAddCondition(first, Condition(function Asks))",
				"call TriggerAddCondition(fails, Condition(function Fails))",
				"call TimerStart(CreateTimer(), 0.1, false, function Run)", "endfunction", "");
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
			for (final boolean lua : new boolean[] { false, true }) {
				final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script) {
					@Override
					boolean inLua() {
						return lua;
					}
				});
				game.playTo(12);
				assertEquals(1, game.said.size());
				game.close();
			}
		});
	}

	/** The body of the script or main fails: what began before goes on, and the script log of a report says why. */
	@Test
	void aFailureWhileAMapInLuaStartsIsInTheScriptLog() throws Exception {
		final String natives = "native CreateTimer takes nothing returns timer\n"
				+ "native TimerStart takes timer t, real r, boolean p, code c returns nothing\n";
		final String begins = "TimerStart(CreateTimer(), 0.1, false, function() Say('goes on') end)\n";
		final String[][] starts = { { "main: war3map.lua:4: ", "function main()\n" + begins + "\nlocal x = nil + 1 end" },
				{ "war3map.lua: war3map.lua:2: ", begins + "local x = nil + 1\nfunction main() end" },
				{ "war3map.lua has no main function", begins }, { "main: attempt to call", begins + "main = 5" } };
		for (final String[] start : starts) {
			final ByteArrayOutputStream reports = new ByteArrayOutputStream();
			final PrintStream scriptLog = JassLog.jassLogWriter;
			JassLog.jassLogWriter = new PrintStream(reports, true);
			try {
				final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(natives) {
					@Override
					boolean inLua() {
						return true;
					}

					@Override
					String lua() {
						return start[1];
					}
				});
				game.playTo(4);
				assertEquals(1, game.said.size(), start[0]);
				game.close();
			}
			finally {
				JassLog.jassLogWriter = scriptLog;
			}
			assertTrue(reports.toString().contains(start[0]), start[0] + " is not in: " + reports);
		}
	}

	@Test
	void eachIsToldOnceWithItsPlace() throws Exception {
		final List<String> failed = new ArrayList<>();
		for (final String[] wrong : WRONG) {
			for (final boolean lua : new boolean[] { false, true }) {
				try {
					playAndRead(wrong, lua);
				}
				catch (final AssertionError e) {
					failed.add(e.getMessage());
				}
			}
		}
		assertEquals("", String.join("\n", failed));
	}
}

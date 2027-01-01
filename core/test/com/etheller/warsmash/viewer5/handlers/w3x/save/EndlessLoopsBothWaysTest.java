package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/**
 * A loop that never ends is cut off in a JASS map written out as Lua as it is in JASS: soon, alone, and never before JASS
 * would cut it off, whatever the loop does.
 */
@NoSurvivedErrors.Expected("The loops never end")
class EndlessLoopsBothWaysTest {
	private static final String[][] LOOPS = { { "nothing" }, { "one variable", "set a = b" },
			{ "sum", "set a = a + b * 3 - 1" }, { "division", "set a = b / 7" }, { "reals", "set r = r * 0.5 + 1 / 3.0" },
			{ "comparison", "if r == 1 then", "set a = 1", "elseif a != b then", "set a = 2", "endif" },
			{ "handles", "set u = v", "set v = u" }, { "local handles", "set w = u", "set u = w" },
			{ "handle array", "set us[a] = us[b]" }, { "number array", "set ns[b] = ns[a] + 1" },
			{ "texts", "set s = p + q" }, { "text null", "set s = null + q" },
			{ "flags", "set f = not (a > b and b < 2 or f)" }, { "call", "call Nothing()" }, { "function", "set a = Same(b)" },
			{ "handle function", "set u = SameUnit(v)" }, { "locals", "call Locals()" }, { "native", "set s = I2S(b)" },
			{ "group", "call ForGroup(g, null)" }, { "of the map", "set u = null" }, { "never", "exitwhen a == 99" } };

	private static String script(final String[] loop) {
		final StringBuilder body = new StringBuilder();
		for (int i = 1; i < loop.length; i++) {
			body.append(loop[i]).append('\n');
		}
		return String.join("\n", "type group extends agent", "native ExecuteFunc takes string f returns nothing",
				"native CreateGroup takes nothing returns group", "native ForGroup takes group g, code c returns nothing",
				"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
				"native CreateTimer takes nothing returns timer",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing", "globals", "integer n = 0",
				"integer a = 0", "integer b = 5", "real r = 0", "boolean f = false", "string s = \"\"", "string p = \"p\"",
				"string q = \"q\"", "unit u = null", "unit v = null", "unit array us", "integer array ns", "group g = null",
				"endglobals", "function Nothing takes nothing returns nothing", "endfunction",
				"function Same takes integer i returns integer", "return i", "endfunction",
				"function SameUnit takes unit x returns unit", "return x", "endfunction",
				"function Locals takes nothing returns nothing", "local integer i", "local unit x", "local unit y", "local real z",
				"endfunction", "function Endless takes nothing returns nothing", "local unit w = null", "loop", "set n = n + 1",
				body + "endloop", "endfunction", "function Tell takes nothing returns nothing",
				"call Say(\"rounds \" + I2S(n))", "endfunction", "function Go takes nothing returns nothing",
				"call ExecuteFunc(\"Endless\")", "call Say(\"goes on\")", "endfunction",
				"function main takes nothing returns nothing", "set g = CreateGroup()",
				"set u = CreateUnit(Player(0), 'x001', 1000, 1000, 0)", "set v = CreateUnit(Player(0), 'x001', 1200, 1000, 0)",
				"set us[5] = v", "call TimerStart(CreateTimer(), 0.05, false, function Go)",
				"call TimerStart(CreateTimer(), 0.1, false, function Tell)", "endfunction", "");
	}

	private static int rounds(final String[] loop, final boolean lua) throws IOException {
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script(loop)) {
			@Override
			boolean inLua() {
				return lua;
			}
		});
		game.playTo(4);
		final List<String> said = new ArrayList<>(game.said);
		game.close();
		assertEquals(2, said.size(), loop[0] + said);
		assertTrue(said.get(0).endsWith("goes on"), loop[0] + said);
		return Integer.parseInt(said.get(1).substring(said.get(1).lastIndexOf(' ') + 1));
	}

	@Test
	void eachIsCutOffAndNotTooEarly() {
		assertTimeoutPreemptively(Duration.ofSeconds(120), () -> {
			final StringBuilder early = new StringBuilder();
			for (final String[] loop : LOOPS) {
				final int jass = rounds(loop, false);
				final int lua = rounds(loop, true);
				if (lua < jass) {
					early.append(loop[0]).append(": ").append(jass).append(" rounds in JASS, ").append(lua).append(" in Lua\n");
				}
			}
			assertEquals("", early.toString());
		});
	}

	/** The rest of the map goes on, also when what never ends is the value of a variable. */
	@Test
	void theStartOfAMapGoesOnAfterOne() {
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
			final String script = String.join("\n", "native ExecuteFunc takes string f returns nothing", "globals",
					"integer n = 0", "endglobals", "function Forever takes nothing returns integer", "loop", "set n = n + 1",
					"endloop", "return 1", "endfunction", "globals", "integer value = Forever()", "endglobals",
					"function Endless takes nothing returns nothing", "call Forever()", "endfunction",
					"function Work takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i == 5000",
					"set i = i + 1", "endloop", "endfunction", "function main takes nothing returns nothing", "call Work()",
					"call Say(\"main\")", "call ExecuteFunc(\"Endless\")",
					"call ExecuteFunc(\"Endless\")", "call ExecuteFunc(\"Endless\")", "call Work()", "call Say(\"after three\")",
					"call Forever()", "call Say(\"never\")", "endfunction", "");
			SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), 3);
		});
	}
}

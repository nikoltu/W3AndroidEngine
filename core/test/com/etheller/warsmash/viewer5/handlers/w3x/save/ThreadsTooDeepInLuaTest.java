package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/** Lua lets no more than 200 threads wait for one another: the log says where the script wanted one more. */
@NoSurvivedErrors.Expected("The threads are stopped at the limit")
class ThreadsTooDeepInLuaTest {
	private static String script(final String again) {
		return String.join("\n", "native CreateTimer takes nothing returns timer",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
				"native TriggerExecute takes trigger t returns nothing",
				"native ExecuteFunc takes string s returns nothing", "globals", "trigger deep = CreateTrigger()",
				"integer others = 0", "endglobals", "function Other takes nothing returns nothing",
				"set others = others + 1", "if others == 3 then", "call Say(\"the other one goes on\")", "endif",
				"endfunction", "function Again takes nothing returns nothing", again, "endfunction",
				"function main takes nothing returns nothing", "call TriggerAddAction(deep, function Again)",
				"call TimerStart(CreateTimer(), 0.05, true, function Other)",
				"call TimerStart(CreateTimer(), 0.10, false, function Again)", "endfunction", "");
	}

	private static void assertNamed(final String again) throws IOException {
		final PrintStream err = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script(again)) {
			@Override
			boolean inLua() {
				return true;
			}
		});
		System.setErr(new PrintStream(log, true));
		try {
			game.playTo(5);
		}
		finally {
			System.setErr(err);
		}
		assertTrue(String.join("\n", game.said).endsWith("the other one goes on"), game.said.toString());
		assertTrue(log.toString().contains("C stack overflow in function 'Again' at war3map.lua:"), log.toString());
		game.close();
	}

	@Test
	void theScriptThatWantedOneMoreThreadIsNamed() throws IOException {
		assertNamed("call TriggerExecute(deep)");
		assertNamed("call ExecuteFunc(\"Again\")");
	}
}

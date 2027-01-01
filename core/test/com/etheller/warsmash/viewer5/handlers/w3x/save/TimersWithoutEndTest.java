package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/** A script that starts timers or waiting threads without end is stopped before the memory is full, and named. */
@NoSurvivedErrors.Expected("The scripts are stopped at the limit")
class TimersWithoutEndTest {
	private static String script(final String more) {
		return String.join("\n", "native CreateTimer takes nothing returns timer",
				"native GetExpiredTimer takes nothing returns timer",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
				"native TriggerExecute takes trigger t returns nothing", "native TriggerSleepAction takes real r returns nothing",
				"globals", "trigger waits = CreateTrigger()", "integer others = 0", "endglobals",
				"function Nothing takes nothing returns nothing", "endfunction", "function Waits takes nothing returns nothing",
				"call TriggerSleepAction(1000)", "endfunction", "function Other takes nothing returns nothing",
				"set others = others + 1", "if others == 12 then", "call Say(\"the other one goes on\")", "endif", "endfunction",
				"function More takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i == 10000", more,
				"set i = i + 1", "endloop", "endfunction", "function main takes nothing returns nothing",
				"call TriggerAddAction(waits, function Waits)",
				"call TimerStart(CreateTimer(), 0.05, true, function Other)",
				"call TimerStart(CreateTimer(), 0.05, true, function More)", "endfunction", "");
	}

	private static void assertStopped(final String more, final boolean lua, final String place) throws IOException {
		final PrintStream err = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script(more)) {
			@Override
			boolean inLua() {
				return lua;
			}
		});
		System.setErr(new PrintStream(log, true));
		try {
			game.playTo(15);
		}
		finally {
			System.setErr(err);
		}
		assertEquals(1, Collections.frequency(game.said.stream().map(said -> said.endsWith("the other one goes on"))
				.collect(java.util.stream.Collectors.toList()), true), game.said.toString());
		assertTrue(log.toString().contains("65536 timers and waiting threads at once in " + place), log.toString());
		game.close();
	}

	@Test
	void timers() throws IOException {
		final String more = "call TimerStart(CreateTimer(), 1000, true, function Nothing)";
		assertStopped(more, false, "More (war3map.j:");
		assertStopped(more, true, "function 'More' at war3map.lua:");
	}

	@Test
	void waitingThreads() throws IOException {
		final String more = "call TriggerExecute(waits)";
		assertStopped(more, false, "Waits (war3map.j:");
		assertStopped(more, true, "function 'Waits' at war3map.lua:");
	}
}

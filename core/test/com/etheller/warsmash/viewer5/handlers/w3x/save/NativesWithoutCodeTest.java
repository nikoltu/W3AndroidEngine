package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/** A common.j of a later version declares natives the game has no code for: a script that calls them goes on. */
class NativesWithoutCodeTest {
	private static final String SCRIPT = String.join("\n", "native LaterNothing takes unit whichUnit, real value returns nothing",
			"native LaterNumber takes integer value returns integer", "native LaterReal takes nothing returns real",
			"native LaterFlag takes boolean value returns boolean", "native LaterText takes string value returns string",
			"native LaterUnit takes nothing returns unit", "native LaterCode takes code func returns nothing",
			"globals", "integer round = 0", "endglobals", "function Later takes nothing returns nothing",
			"set round = round + 1", "call LaterNothing(null, 1.5)", "call LaterCode(function Later)",
			"call Say(\"number \" + I2S(LaterNumber(3) + round))", "if LaterReal() == 0 then", "call Say(\"real\")", "endif",
			"if not LaterFlag(true) then", "call Say(\"flag\")", "endif", "if LaterText(null) == null then",
			"call Say(\"text\")", "endif", "if LaterUnit() == null then", "call Say(\"unit\")", "endif", "endfunction",
			"function main takes nothing returns nothing", "call Later()", "call Later()", "call Say(\"on\")", "endfunction",
			"");

	@Test
	void aScriptGoesOnInJassAndInLua() throws IOException {
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(SCRIPT), 5, 2);
	}

	@Test
	void theLogNamesEachOnce() throws IOException {
		for (final boolean lua : new boolean[] { false, true }) {
			final PrintStream before = System.err;
			final ByteArrayOutputStream log = new ByteArrayOutputStream();
			System.setErr(new PrintStream(log, true));
			try {
				final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(SCRIPT) {
					@Override
					boolean inLua() {
						return lua;
					}
				});
				game.playTo(2);
				assertEquals(List.of("number 1", "real", "flag", "text", "unit", "number 2", "real", "flag", "text", "unit",
						"on"), game.said.stream().map(line -> line.substring(line.indexOf(' ') + 1))
								.collect(Collectors.toList()));
				game.close();
			}
			finally {
				System.setErr(before);
			}
			final List<String> named = log.toString().lines().filter(line -> line.contains("Later"))
					.collect(Collectors.toList());
			assertEquals(7, named.size(), String.join("\n", named));
			for (final String name : new String[] { "Nothing", "Number", "Real", "Flag", "Text", "Unit", "Code" }) {
				assertEquals(1, named.stream().filter(line -> line.contains("Native Later" + name
						+ " was declared but has no code in the engine; the call is ignored")).count(), String.join("\n", named));
			}
		}
	}
}

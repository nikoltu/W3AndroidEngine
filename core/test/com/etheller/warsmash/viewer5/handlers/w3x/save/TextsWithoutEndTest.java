package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/** A script that fills its arrays and tables with long texts is stopped before the memory is full, and named. */
@NoSurvivedErrors.Expected("The scripts are stopped at the limit")
class TextsWithoutEndTest {
	private static String script(final String local, final String store) {
		return String.join("\n", "native CreateTimer takes nothing returns timer",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
				"native InitHashtable takes nothing returns hashtable", "native I2S takes integer i returns string",
				"native SaveStr takes hashtable t, integer p, integer c, string s returns boolean",
				"native SaveHashtableHandle takes hashtable t, integer p, integer c, hashtable h returns boolean",
				"globals", "string array texts", "hashtable table = InitHashtable()", "string long = \"abcdefgh\"",
				"integer number = 0", "integer others = 0", "endglobals", "function Other takes nothing returns nothing",
				"set others = others + 1", "if others == 12 then",
				"call Say(\"the other one goes on, \" + I2S(number / 100) + \" hundred\")", "endif", "endfunction",
				"function More takes nothing returns nothing", "local integer i = 0", local, "loop", "exitwhen i == 200", store,
				"set number = number + 1", "set i = i + 1", "endloop", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i == 14",
				"set long = long + long", "set i = i + 1", "endloop",
				"call TimerStart(CreateTimer(), 0.05, true, function Other)",
				"call TimerStart(CreateTimer(), 0.05, true, function More)", "endfunction", "");
	}

	/** @return what was logged */
	private static String play(final String said, final String local, final String store) throws IOException {
		final PrintStream err = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script(local, store)));
		System.setErr(new PrintStream(log, true));
		try {
			game.playTo(15);
		}
		finally {
			System.setErr(err);
		}
		assertEquals(1, game.said.size(), game.said.toString());
		assertTrue(game.said.get(0).endsWith(said), game.said.toString());
		game.close();
		return log.toString();
	}

	/** Each text has 131073 letters: they are counted at each 256th, and at the 512th they are too many. */
	private static void assertStopped(final String local, final String store) throws IOException {
		final String log = play("goes on, 5 hundred", local, store);
		assertTrue(log.contains("letters in texts of more than 4096"), log);
		assertTrue(log.contains("More (war3map.j:"), log);
	}

	@Test
	void anArrayAndATableAreNotFilledWithoutEnd() throws IOException {
		assertStopped("", "set texts[number] = I2S(number) + long");
		assertStopped("", "call SaveStr(table, number, 7, I2S(number) + long)");
		assertStopped("local hashtable inner = InitHashtable()",
				"call SaveHashtableHandle(table, number, 1, inner)\ncall SaveStr(inner, number, 7, I2S(number) + long)");
	}

	@Test
	void textsThatAreLetGoOfOrTheSameMayBeStoredForever() throws IOException {
		final String log = play("goes on, 22 hundred", "",
				"set texts[i / 2] = I2S(number) + long\nset texts[200 + number] = long");
		assertFalse(log.contains("letters in texts"), log);
	}
}

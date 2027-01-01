package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/** A map, in JASS and in Lua, that starts computer players with its own files, among them missing and broken ones. */
@NoSurvivedErrors.Expected("A file of a computer player stops one of its threads")
class AiFilesOfAMapTest {
	private static final String COMMON_AI = String.join("\n", "globals", "integer rounds = 0", "endglobals",
			"native GetAiPlayer takes nothing returns integer", "native Sleep takes real seconds returns nothing",
			"native StartThread takes code func returns nothing", "native CommandsWaiting takes nothing returns integer",
			"native GetLastCommand takes nothing returns integer", "native GetLastData takes nothing returns integer",
			"native PopLastCommand takes nothing returns nothing", "function Tell takes string what returns nothing",
			"call Say(I2S(GetAiPlayer()) + \" \" + what)", "endfunction", "function Obey takes string name returns nothing",
			"loop", "loop", "exitwhen CommandsWaiting() == 0",
			"call Tell(name + \" \" + I2S(GetLastCommand()) + \" \" + I2S(GetLastData()))", "call PopLastCommand()",
			"endloop", "set rounds = rounds + 1", "call Sleep(0.5)", "endloop", "endfunction", "");

	private static Map<String, String> files() {
		final Map<String, String> files = new HashMap<>();
		files.put("Scripts\\common.ai", COMMON_AI);
		files.put("one.ai", "function main takes nothing returns nothing\ncall Obey(\"one\")\nendfunction\n");
		files.put("Scripts\\two.ai", "function main takes nothing returns nothing\ncall Obey(\"two\")\nendfunction\n");
		files.put("syntax.ai", "function main takes nothing returns nothing\ncall Say(\"syntax\"\nset = 3\nendfunction\n");
		files.put("unknown.ai", "function main takes nothing returns nothing\ncall Tell(\"unknown\")\n"
				+ "call NoSuchFunction(1)\nendfunction\n");
		files.put("empty.ai", "");
		files.put("stops.ai", "function Stops takes nothing returns nothing\nlocal integer unset\ncall Tell(\"stops\")\n"
				+ "if unset == 1 then\nendif\ncall Tell(\"does not stop\")\nendfunction\n"
				+ "function main takes nothing returns nothing\ncall StartThread(function Stops)\ncall Obey(\"stops\")\n"
				+ "endfunction\n");
		// The names of the map's script are free to a computer player's.
		files.put("names.ai", "globals\ninteger round = 50\nendglobals\nfunction Round takes integer i returns integer\n"
				+ "set round = round + i\nreturn round\nendfunction\nfunction main takes nothing returns nothing\n"
				+ "loop\ncall Tell(\"names \" + I2S(Round(1)))\ncall Sleep(1)\nendloop\nendfunction\n");
		return files;
	}

	private static final class Map16 extends SameScriptBothWays.Told {
		Map16() {
			super(String.join("\n", "native StartMeleeAI takes player num, string script returns nothing",
					"native StartCampaignAI takes player num, string script returns nothing",
					"native CommandAI takes player num, integer command, integer data returns nothing",
					"native PauseCompAI takes player p, boolean pause returns nothing",
					"native CreateTimer takes nothing returns timer",
					"native TimerStart takes timer t, real timeout, boolean periodic, code func returns nothing",
					"globals", "integer round = 0", "timer again", "endglobals",
					"function Round takes nothing returns nothing", "local integer i = 0", "set round = round + 1",
					"loop", "exitwhen i == 10", "call CommandAI(Player(i), round, i * 100)",
					"call CommandAI(Player(i), round, i * 100 + 1)", "set i = i + 1", "endloop",
					"if round == 2 then", "call PauseCompAI(Player(4), true)", "call StartMeleeAI(Player(1), \"two.ai\")",
					"elseif round == 4 then", "call PauseCompAI(Player(4), false)", "endif",
					"call Say(\"round \" + I2S(round))", "endfunction",
					"function main takes nothing returns nothing", "local string none = null",
					"call StartMeleeAI(Player(1), \"gone.ai\")", "call StartCampaignAI(Player(1), \"one.ai\")",
					"call StartMeleeAI(Player(2), \"syntax.ai\")", "call StartMeleeAI(Player(2), \"one.ai\")",
					"call StartCampaignAI(Player(3), \"unknown.ai\")", "call StartCampaignAI(Player(3), \"two.ai\")",
					"call StartCampaignAI(Player(4), \"two.ai\")", "call StartMeleeAI(Player(4), \"one.ai\")",
					"call StartMeleeAI(Player(5), \"stops.ai\")", "call StartMeleeAI(Player(6), none)",
					"call StartMeleeAI(Player(7), \"empty.ai\")", "call StartMeleeAI(Player(8), \"names.ai\")", "call StartMeleeAI(Player(9), \"names.ai\")",
					"call StartMeleeAI(null, \"one.ai\")",
					"call CommandAI(null, 1, 1)", "call CommandAI(Player(1), 77, 1)", "call CommandAI(Player(6), 77, 6)",
					"call Say(\"started\")", "set again = CreateTimer()",
					"call TimerStart(again, 1, true, function Round)", "endfunction", ""));
		}

		@Override
		Map<String, String> files() {
			return AiFilesOfAMapTest.files();
		}
	}

	@Test
	void eachComputerPlayerRunsTheFirstFileThatIsThereAndCompiles() throws IOException {
		final PrintStream before = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final ContinuedGame game;
		System.setErr(new PrintStream(log, true));
		try {
			game = new ContinuedGame(new Map16());
			game.playTo(82);
		}
		finally {
			System.setErr(before);
		}
		assertEquals(List.of("0: started", "1: 1 one 77 1", "1: 5 stops", "1: 8 names 51", "1: 9 names 51", "20: round 1"),
				game.said.subList(0, 6));
		assertEquals(List.of("21: 1 one 1 101", "21: 1 one 1 100", "21: 2 one 1 201", "21: 2 one 1 200", "21: 3 two 1 301",
				"21: 3 two 1 300", "21: 4 two 1 401", "21: 4 two 1 400", "21: 5 stops 1 501", "21: 5 stops 1 500",
				"21: 8 names 52", "21: 9 names 52"), at(game, 21));
		// Player 4 is paused: its commands wait for it.
		assertEquals(List.of(), at(game, 41).stream().filter(line -> line.startsWith("41: 4")).collect(Collectors.toList()));
		assertEquals(List.of("81: 4 two 4 401", "81: 4 two 4 400", "81: 4 two 3 401", "81: 4 two 3 400", "81: 4 two 2 401",
				"81: 4 two 2 400"), at(game, 81).stream().filter(line -> line.startsWith("81: 4")).collect(Collectors.toList()));
		game.close();
		final List<String> lines = log.toString().lines().filter(line -> line.startsWith("AI script"))
				.collect(Collectors.toList());
		assertEquals(3, lines.size(), lines.toString());
		assertEquals("AI script gone.ai of player 1 is not there", lines.get(0));
		assertTrue(lines.get(1).startsWith("AI script syntax.ai does not compile: "), lines.get(1));
		assertTrue(lines.get(2).startsWith("AI script unknown.ai does not compile: "), lines.get(2));
	}

	private static List<String> at(final ContinuedGame game, final int step) {
		return game.said.stream().filter(line -> line.startsWith(step + ": ")).collect(Collectors.toList());
	}

	@Test
	void theComputerPlayersOfAMapGoOnAfterALoad() throws IOException {
		SameScriptBothWays.assertAlike(Map16::new, 200, 1, 45, 90);
	}
}

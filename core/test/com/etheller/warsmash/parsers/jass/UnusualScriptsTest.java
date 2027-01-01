package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;

/**
 * Map scripts as optimisers, protectors and old tools leave them. A map either plays, or the whole of it is refused
 * with the file, the line and the reason, as the original does not start a map whose script does not compile.
 */
class UnusualScriptsTest {
	private static final String[] FILES = { "Scripts\\common.j", "Scripts\\Blizzard.j", "Scripts\\war3map.j" };
	private static final String COMMON = String.join("\n", //
			"type agent extends handle", "type widget extends agent", "type unit extends widget",
			"type player extends agent", "type trigger extends agent", "type event extends agent",
			"native I2S takes integer i returns string", "native UnitId2String takes integer id returns string",
			"native SetPlayers takes integer n returns nothing", "");
	private static final String BLIZZARD = "globals\n    trigger bj_kept = null\nendglobals\n"
			+ "function KeptBJ takes nothing returns integer\n    return 3\nendfunction\n";
	private static final String FUNCTION_F = "function f takes nothing returns integer\n";

	@TempDir
	Path folder;
	private String common = COMMON;
	private String blizzard = BLIZZARD;
	private String name = "war3map.j";
	private Charset charset = StandardCharsets.UTF_8;

	/** A script whose line 2 is the first of the globals, with functions after them and what config does. */
	private static String script(final String globals, final String functions, final String config) {
		return "globals\n" + globals + "\nendglobals\n" + functions
				+ "\nfunction config takes nothing returns nothing\n" + config + "\nendfunction\n";
	}

	private Jass2.ConfigEnvironment lobby(final String script, final War3MapConfig config) throws IOException {
		Files.createDirectories(this.folder.resolve("Scripts"));
		Files.write(this.folder.resolve("Scripts/common.j"), this.common.getBytes(StandardCharsets.UTF_8));
		Files.write(this.folder.resolve("Scripts/Blizzard.j"), this.blizzard.getBytes(StandardCharsets.UTF_8));
		Files.write(this.folder.resolve(this.name), script.getBytes(this.charset));
		return Jass2.loadConfig(new FolderDataSource(this.folder), null, null, null, config, FILES);
	}

	/** What config gave SetPlayers. */
	private int played(final String script) throws IOException {
		final War3MapConfig config = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
		try (Jass2.ConfigEnvironment lobby = lobby(script, config)) {
			assertEquals(null, lobby.getScriptError());
			lobby.config();
		}
		return config.getPlayerCount();
	}

	private int value(final String expression) throws IOException {
		return played(script("", "", "call SetPlayers(" + expression + ")"));
	}

	private void isRefused(final String reason, final String script) throws IOException {
		try (Jass2.ConfigEnvironment lobby = lobby(script, new War3MapConfig(WarsmashConstants.MAX_PLAYERS))) {
			final Exception error = lobby.getScriptError();
			assertNotNull(error, reason);
			assertTrue(error.getMessage().startsWith(reason), error.getMessage());
			assertEquals(null, error.getCause());
		}
	}

	private static String repeated(final String text, final int times) {
		return String.join("", Collections.nCopies(times, text));
	}

	/** What config, or a global before it, gave the lobby until it failed is kept, in both languages. */
	@Test
	@NoSurvivedErrors.Expected("The failing starts")
	void whatConfigDidBeforeItFailedCounts() throws Exception {
		assertEquals(3, played(script("integer zero = 0\ninteger x = 1", "",
				"call SetPlayers(3)\nset x = 1 / zero\ncall SetPlayers(5)")));
		assertEquals(4, played(script("integer zero = 0\ninteger x = 1 / zero\ninteger late = 7", "",
				"call SetPlayers(4 + late)")));
		Files.delete(this.folder.resolve(this.name));
		this.name = "war3map.lua";
		assertEquals(3, played("function config() SetPlayers(3) local x = nil + 1 SetPlayers(5) end"));
		assertEquals(3, played("function config() pcall(function() local x = nil + 1 end) SetPlayers(3) end"));
		final int none = played("function config() end");
		assertEquals(none, played("function config() SetPlayers(3) end local x = nil + 1"));
		assertEquals(none, played("config = nil"));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void oneFunctionThatDoesNotCompileRefusesTheMapWithItsLine() throws Exception {
		final String[][] lines = { { "call Foo(1, 2)", "Undefined function: Foo" },
				{ "call Foo(1)", "Undefined function: Foo" }, { "return nope", "No such identifier: nope" },
				{ "set nope[1] = 2", "No such identifier: nope" }, { "return later()", "Undefined function: later" },
				{ "exitwhen true", "exitwhen outside of a loop" } };
		for (final String[] line : lines) {
			isRefused("war3map.j:7: " + line[1], script("integer x", FUNCTION_F + "if true then\n\n" + line[0]
					+ "\nendif\nreturn 1\nendfunction\nfunction later takes nothing returns integer\nreturn 1\nendfunction",
					"call SetPlayers(3)"));
		}
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void aGlobalThatDoesNotCompileRefusesTheMapWithItsLine() throws Exception {
		isRefused("war3map.j:3: No such identifier: late",
				script("integer a = 1\ninteger x = late\ninteger late = 5", "", "call SetPlayers(3)"));
		isRefused("war3map.j:3: Unknown type: foo", script("integer a\nfoo x\ninteger b", "", "call SetPlayers(3)"));
		isRefused("war3map.j:2: Unknown type: foo", script("foo x = null\ninteger b", "", "call SetPlayers(3)"));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void aChangedCommonOrBlizzardThatDoesNotCompileIsNamed() throws Exception {
		this.blizzard = BLIZZARD + FUNCTION_F + "    return GetNone()\nendfunction\n";
		isRefused("Scripts\\Blizzard.j:8: Undefined function: GetNone", script("", "", "call SetPlayers(3)"));
		this.blizzard = BLIZZARD;
		this.common = COMMON + "native = 3\n";
		isRefused("SmashJassLexer: syntax error at Scripts\\common.j:10:7", script("", "", "call SetPlayers(3)"));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void aNativeDeclaredAgainOrUnknownRefusesTheMapInTheLobby() throws Exception {
		isRefused("war3map.j:2: Native I2S is declared twice",
				"\nnative I2S takes integer i returns string\n" + script("", "", "call SetPlayers(3)"));
		isRefused("war3map.j:2: Native Foo does not exist",
				"\nnative Foo takes integer i returns string\n" + script("", "", "call SetPlayers(3)"));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void whatIsNoTokenIsRefusedWithTheFile() throws Exception {
		final String[][] values = { { "08", "Invalid digit in '08'" }, { "0x", "Missing digits in '0x'" },
				{ "'ab'", "Invalid rawcode 'ab'" }, { "\"\\q\"", "Invalid string escape \\q" },
				{ "\"open", "Unexpected character '\"'" }, { "\0", "Unexpected character '\0'" } };
		for (final String[] value : values) {
			isRefused("war3map.j:6:4: " + value[1], script("", "", "set " + value[0]));
		}
	}

	/** The original counts the bytes of a code and compares strings by theirs, whatever they are. */
	@Test
	void bytesThatAreNoUtf8KeepTheirValue() throws Exception {
		this.charset = StandardCharsets.ISO_8859_1;
		assertEquals(0x68E4FC58, value("'h\u00E4\u00FCX'"));
		assertEquals(0xE4, value("'\u00E4'"));
		assertEquals(1, played(script("integer x = 0", "// \u00FF\u00FE",
				"if \"\u00E4\" == \"\u00E4\" and \"\u00E4\" != \"\u00FC\" then\nset x = 1\nendif\ncall SetPlayers(x)")));
		this.charset = StandardCharsets.UTF_8;
		assertEquals(0x68C3A458, value("'h\u00E4X'"));
	}

	@Test
	void linesOfTensOfThousandsOfStepsArePlayed() throws Exception {
		assertEquals(25001, value("1" + repeated(" + 1", 25000)));
		assertEquals(3, played(script("string s = \"\"", "", "set s = \"a\"" + repeated(" + \"a\"", 25000)
				+ "\nif " + repeated("s != \"\" and ", 8000) + "true then\ncall SetPlayers(3)\nendif")));
		assertEquals(3, played(script("integer x = 7", "//" + repeated("x", 100000), "local integer y = x\nif y == 0 then\n"
				+ repeated("elseif y == 1 then\nset y = 2\n", 5000) + "else\ncall SetPlayers(3)\nendif")));
		assertEquals(1, value(repeated("(", 50000) + "1" + repeated(")", 50000)));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusal")
	void whatIsNestedDeeperThanTheStackIsRefused() throws Exception {
		isRefused("war3map.j:4: Nested too deeply", "\n\n" + FUNCTION_F + "return " + repeated("(1 + ", 60000) + "1"
				+ repeated(")", 60000) + "\n\nendfunction\n" + script("", "", "call SetPlayers(3)"));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void whatIsNestedPlaysUpToALimitOnEveryStack() throws Exception {
		final String[][] nested = { { "", "if true then\n", "", "endif\n" }, { "", "if false then\nelse\n", "", "endif\n" },
				{ "", "loop\nexitwhen true\n", "", "endloop\n" }, { "set x = ", "f(", "1", ")" },
				{ "set x = ", "1 + (", "1", ")" }, { "set x = ", "- ", "1", "" }, { "set x = ", "a[", "1", "]" },
				{ "set b = ", "not ", "true", "" },
				{ "set b = ", "true and (false == (1 < 1 + 1 * (", "1", ")))" } };
		for (final String[] kind : nested) {
			// the last one goes three brackets down each time
			final int deep = kind[3].equals(")))") ? 3 : 1;
			for (final int depth : new int[] { 90, 9000 }) {
				assertEquals("plays", lobbyOnSmallStack(kind, depth / deep), kind[1] + depth);
			}
			final String refusal = lobbyOnSmallStack(kind, 10500 / deep);
			assertTrue(refusal.matches("war3map.j:\\d+: Nested too deeply"), kind[1] + refusal);
		}
	}

	/** On what a thread has of itself on a phone; the computer's main thread has sixteen times as much. */
	private String lobbyOnSmallStack(final String[] kind, final int times) throws Exception {
		final String script = script("integer array a", FUNCTION_F.replace("nothing returns", "integer i returns")
				+ "return i\nendfunction", "local integer x\nlocal boolean b\n" + kind[0] + repeated(kind[1], times)
						+ kind[2] + repeated(kind[3], times));
		final String[] result = new String[1];
		onStack(1L << 20, () -> {
			try (Jass2.ConfigEnvironment lobby = lobby(script, new War3MapConfig(WarsmashConstants.MAX_PLAYERS))) {
				result[0] = lobby.getScriptError() == null ? "plays" : lobby.getScriptError().getMessage();
			}
			catch (final IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		return result[0];
	}

	private static void onStack(final long stack, final Runnable work) throws InterruptedException {
		final Thread thread = new Thread(null, work, "lobby", stack);
		thread.start();
		thread.join();
	}

	@Test
	void bracketsAroundBracketsAreNoSteps() throws Exception {
		assertEquals(2, value(repeated("(", 60000) + "2" + repeated(")", 60000)));
	}

	@Test
	void linesEndInAnyWay() throws Exception {
		final String script = script("integer x = 1 // one", "// two", "set x = x + 1 // three\n\tcall\tSetPlayers(x)");
		for (final String end : new String[] { "\n", "\r", "\r\n", "\n\r" }) {
			assertEquals(2, played(script.replace("\n", end)));
			assertEquals(2, played(script.replace("\n", end) + "// no line after this"));
			assertEquals(2, played(script.trim().replace("\n", end)));
		}
		assertEquals(2, played("\uFEFF" + script.replaceFirst("\n", "\r").replaceFirst("\n", "\r\n")));
	}

	@Test
	void numbersAndCodesOfEveryKindAreRead() throws Exception {
		final Object[][] values = { { "$FF", 255 }, { "$ff", 255 }, { "0xFF", 255 }, { "0XfF", 255 }, { "0377", 255 },
				{ "2147483648", Integer.MIN_VALUE }, { "-2147483648", Integer.MIN_VALUE }, { "4294967295", -1 },
				{ "'A'", 65 }, { "'hfoo'", 0x68666F6F }, { "'\\n'", 10 }, { "'\\\\'", 92 }, { "'\\''", 39 },
				{ "'//xx'", 0x2F2F7878 } };
		for (final Object[] value : values) {
			assertEquals(value[1], value((String) value[0]), (String) value[0]);
		}
		assertEquals(3, played(script("integer x = 0", "", "if .5 + .5 == 1. and 5. == 5 then\nset x = 3\nendif\n"
				+ "call SetPlayers(x)")));
	}

	@Test
	void stringsKeepTheirLinesAndEscapes() throws Exception {
		final String[][] same = { { "\"a\nb\"", "\"a\\nb\"" }, { "\"a\r\nb\"", "\"a\\r\\nb\"" },
				{ "\"\\\"//x\\\\\"", "\"\\\"/\" + \"/x\\\\\"" },
				{ "\"" + repeated("x", 5000) + "\"",
						"\"" + repeated("x", 2500) + "\" + \"" + repeated("x", 2500) + "\"" } };
		for (final String[] strings : same) {
			assertEquals(3, played(script("integer x = 0", "",
					"if " + strings[0] + " == " + strings[1] + " then\nset x = 3\nendif\ncall SetPlayers(x)")));
		}
	}

	@Test
	void shortAndSharedNamesAreToldApart() throws Exception {
		assertEquals(1234, played(script("integer a = 1\ninteger A = 2",
				"function f takes integer x, integer X returns integer\nreturn x * 10 + X\nendfunction\n"
						+ "function F takes nothing returns integer\nreturn 3\nendfunction",
				"local integer B = 4\ncall SetPlayers(f(a, A) * 100 + F() * 10 + B)")));
		assertEquals(43, played(script("integer g = 3", FUNCTION_F + "local integer g = 4\nreturn g\nendfunction",
				"local integer f = f()\ncall SetPlayers(f * 10 + g)")));
	}

	@Test
	void indexesUpToTheArraySizeHoldValues() throws Exception {
		for (final int index : new int[] { 0, 8190, 8191, 8192, 32767 }) {
			assertEquals(5, played(script("integer array a", "",
					"set a[" + index + "] = 5\ncall SetPlayers(a[" + index + "])")));
		}
		assertEquals(0, played(script("integer array a", "", "set a[32768] = 5\ncall SetPlayers(a[32768])")));
	}

	@Test
	void codeAfterReturnAndRecursionArePlayed() throws Exception {
		assertEquals(3, played(script("", FUNCTION_F + "return 3\nreturn 4\nendfunction", "call SetPlayers(f())")));
		assertEquals(3628800, played(script("",
				"function f takes integer n returns integer\nif n < 2 then\nreturn 1\nendif\nreturn n * f(n - 1)\nendfunction",
				"call SetPlayers(f(10))")));
		assertEquals(3, played(script("integer x = 7", "",
				repeated("if x == 7 then\n", 200) + "call SetPlayers(3)\n" + repeated("endif\n", 200))));
	}

	@Test
	void aScriptInItsFolderIsPlayed() throws Exception {
		this.name = "Scripts/war3map.j";
		assertEquals(3, value("KeptBJ()"));
	}

	@Test
	void theScriptInTheRootIsPlayedWhenThereAreBoth() throws Exception {
		this.name = "Scripts/war3map.j";
		assertEquals(5, value("5"));
		this.name = "war3map.j";
		assertEquals(4, value("4"));
	}

	@Test
	void twoMinusesBetweenValuesAreTwoSigns() throws Exception {
		assertEquals(9, played(script("integer a = 4", "", "call SetPlayers(a--5)")));
		assertEquals(1, played(script("integer a = 4", "", "set a=a---3\ncall SetPlayers(a)")));
		assertEquals(3, played(script("integer a = 4", "", "a--\t// one less\ncall SetPlayers(a)")));
	}

	private int playedInLua(final String lines) throws IOException {
		this.name = "war3map.lua";
		return played(lines + "\nfunction main() end\nfunction config() SetPlayers(x) end\n");
	}

	@Test
	void whatLuaHasBeyondOrdinaryScriptsIsPlayed() throws Exception {
		assertEquals(3, playedInLua("\uFEFFx = 3"));
		assertEquals(3, playedInLua("x = 3\ngoto over\nx = 4\n::over::"));
		assertEquals(3, playedInLua("x = 7 // 2"));
		assertEquals(3, playedInLua("x = string.unpack('<i4', string.pack('<i4s2', 3, 'ab'))"));
		assertEquals(3, playedInLua("x = load('return 1 + 2')()"));
		assertEquals(3, playedInLua("local f, e = load('return +')\nx = f == nil and e:find('unexpected') and 3"));
		assertEquals(200000, playedInLua("local t = {" + repeated("1,", 200000) + "}\nx = #t"));
		assertEquals(25001, playedInLua("x = 1" + repeated(" + 1", 25000)));
		assertEquals(3, playedInLua("x = 3 -- one\n-- two".replace("\n", "\r")));
		this.charset = StandardCharsets.ISO_8859_1;
		assertEquals(1, playedInLua("x = #'\u00E4'"));
	}

	@Test
	@NoSurvivedErrors.Expected("The refusals")
	void aLuaScriptThatDoesNotCompileIsRefusedWithTheFile() throws Exception {
		this.name = "war3map.lua";
		isRefused("war3map.lua:2: unexpected symbol near '='", "x = 1\ny = = 3\n");
		isRefused("war3map.lua:3: 'end' expected (to close 'if' at line 2)", "x = 1\nif x then\n");
		isRefused("war3map.lua: attempt to load a binary chunk", "\u001BLua");
	}
}

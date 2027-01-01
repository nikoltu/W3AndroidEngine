package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/**
 * The same games in Java machines of their own that differ as devices do: another language, time zone and character
 * set, other identity hashes of the objects, soft references let go at once, no compiled code. Every step has the same
 * checksum, and the scripts the same words.
 */
class SameOnEveryDeviceTest {
	private static final String LINE = "GAME ";
	private static final int SEED = 3;
	private static final int STEP_OF_LINES = 20;
	/** Scenes of StepBenchmarkTest: a battle, scripts in both languages, the spells and buffs of big fights. */
	private static final String[] SCENES = { "", "fight", "luafight", "towers", "auras",
			"missiles", "buffs", "races+", "crowd+", "heroes+" };

	@TempDir
	static Path folder;
	private static List<String> expected;
	private static List<String> expectedShort;

	/** What a machine of its own runs: "all" games or a "short" part of them, for the slow interpreter. */
	static final class Games {
		public static void main(final String[] args) throws Exception {
			final PrintStream out = System.out;
			out.println("MACHINE " + Locale.getDefault() + " " + TimeZone.getDefault().getID() + " "
					+ Charset.defaultCharset() + " " + "TITLE".toLowerCase().length() + "TITLE".toLowerCase().equals("title"));
			final boolean all = args[0].equals("all");
			for (final RandomWorld.Kind kind : all ? RandomWorld.Kind.values()
					: new RandomWorld.Kind[] { RandomWorld.Kind.SPELLS, RandomWorld.Kind.LUA, RandomWorld.Kind.COMPUTER }) {
				final RandomGames.Played played = RandomGames.play(new RandomWorld(kind, SEED, RandomGames.LAST_PRESS));
				int all31 = 0;
				for (int step = 1; step < played.checksums.length; step++) {
					all31 = (((all31 * 31) + played.checksums[step]) * 31)
							+ (step <= played.said.size() ? played.said.get(step - 1).toString().hashCode() : 0);
					if ((step % STEP_OF_LINES) == 0) {
						out.println(LINE + kind + " step " + step + " " + Integer.toHexString(all31));
					}
				}
				out.println(LINE + kind + " fault " + played.fault.replace('\n', ' '));
			}
			for (final String script : new String[] { "random-triggers.j", "random-things.j" }) {
				for (final boolean lua : new boolean[] { false, true }) {
					out.println(LINE + script + (lua ? " in Lua " : " in JASS ")
							+ Integer.toHexString(RandomScriptsBothWaysTest.playSeed(script, SEED, lua).hashCode()));
				}
			}
			if (all) {
				for (final String scene : SCENES) {
					printScene(scene, out);
				}
				final LongGame game = new LongGame();
				for (int minute = 1; minute <= 3; minute++) {
					game.playMinutes(1);
					out.println(LINE + "long, minute " + minute + " "
							+ Integer.toHexString(SimulationChecksum.compute(game.game)));
				}
			}
			out.println(LINE + "end");
			System.exit(0);
		}

		private static void printScene(final String scene, final PrintStream out) throws Exception {
			final Path sums = Files.createTempFile("scene", ".txt");
			try {
				final Method main = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchmarkTest")
						.getMethod("main", String[].class);
				main.setAccessible(true);
				main.invoke(null, (Object) new String[] { "sum", "60", "300", sums.toString(), scene });
				final List<String> lines = Files.readAllLines(sums);
				for (int i = STEP_OF_LINES - 1; i < lines.size(); i += STEP_OF_LINES) {
					out.println(LINE + "scene " + scene + " step " + lines.get(i));
				}
			}
			finally {
				Files.delete(sums);
			}
		}
	}

	private static List<String> played(final String games, final String locale, final String... options)
			throws Exception {
		final File out = Files.createTempFile(folder, "games", ".txt").toFile();
		final List<String> command = new ArrayList<>();
		command.add(new File(System.getProperty("java.home"), "bin/java").getPath());
		command.addAll(Arrays.asList("-Xmx1g", "-XX:+UseSerialGC", "-cp", System.getProperty("java.class.path")));
		final String lua = System.getProperty("warsmash.lua.native");
		if (lua != null) {
			command.add("-Dwarsmash.lua.native=" + lua);
		}
		command.addAll(Arrays.asList(options));
		command.addAll(Arrays.asList(Games.class.getName(), games));
		final ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(out);
		if (locale != null) {
			builder.environment().put("LOCPATH", folder.toString());
			builder.environment().put("LC_ALL", locale);
		}
		final Process process = builder.start();
		try {
			assertTrue(process.waitFor(10, TimeUnit.MINUTES), "takes too long");
		}
		finally {
			process.destroyForcibly();
		}
		final List<String> lines = new ArrayList<>();
		final String text = new String(Files.readAllBytes(out.toPath()), StandardCharsets.ISO_8859_1);
		for (final String line : text.split("\r?\n")) {
			if (line.startsWith("MACHINE ")) {
				System.out.println(line);
			}
			else if (line.startsWith(LINE)) {
				lines.add(line);
			}
		}
		assertTrue(!lines.isEmpty() && lines.get(lines.size() - 1).equals(LINE + "end"),
				text.substring(Math.max(0, text.length() - 4000)));
		return lines;
	}

	@BeforeAll
	static void playHere() throws Exception {
		expected = played("all", "C", "-Duser.language=en", "-Duser.country=US", "-Duser.timezone=UTC",
				"-Dfile.encoding=UTF-8");
		expectedShort = played("short", "C", "-Duser.language=en", "-Duser.country=US", "-Duser.timezone=UTC",
				"-Dfile.encoding=UTF-8");
		for (final String line : expected) {
			assertTrue(!line.contains(" fault ") || line.endsWith(" fault "), line);
		}
	}

	private static void same(final List<String> before, final List<String> now) {
		for (int i = 0; i < before.size(); i++) {
			assertEquals(before.get(i), now.get(i));
		}
		assertEquals(before.size(), now.size());
	}

	/** Makes the language for the C library; without localedef the C library stays as it is, only Java has the language. */
	private static String language(final String name, final String charset, final String file) throws Exception {
		try {
			new ProcessBuilder("localedef", "-i", name, "-f", charset, folder.resolve(name + "." + file).toString())
					.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
		}
		catch (final IOException e) {
			return null;
		}
		return name + "." + charset;
	}

	@Test
	void inTurkishAndNepal() throws Exception {
		same(expected, played("all", language("tr_TR", "UTF-8", "utf8"), "-Duser.language=tr", "-Duser.country=TR",
				"-Duser.timezone=Asia/Kathmandu"));
	}

	@Test
	void inGermanWithAnOldCharacterSet() throws Exception {
		same(expected, played("all", language("de_DE", "ISO-8859-1", "iso88591"), "-Duser.language=de",
				"-Duser.country=DE", "-Duser.timezone=America/St_Johns", "-Dfile.encoding=COMPAT"));
	}

	@Test
	void inArabicWithOtherDigits() throws Exception {
		same(expected, played("all", "C", "-Duser.language=ar", "-Duser.country=EG",
				"-Duser.extensions=nu-arab", "-Duser.timezone=Pacific/Kiritimati"));
	}

	@Test
	void withEveryObjectOfOneHash() throws Exception {
		same(expected, played("all", "C", "-XX:+UnlockExperimentalVMOptions", "-XX:hashCode=2"));
	}

	@Test
	void withHashesThatCount() throws Exception {
		same(expected, played("all", "C", "-XX:+UnlockExperimentalVMOptions", "-XX:hashCode=3"));
	}

	@Test
	void withHashesAtRandomAndSoftReferencesLetGo() throws Exception {
		same(expected, played("all", "C", "-XX:+UnlockExperimentalVMOptions", "-XX:hashCode=0",
				"-XX:SoftRefLRUPolicyMSPerMB=0", "-Xmn4m"));
	}

	@Test
	void withTheInterpreterOnly() throws Exception {
		same(expectedShort, played("short", "C", "-Xint"));
	}
}

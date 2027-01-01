package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.StreamUtils;
import com.etheller.interpreter.ast.util.CompiledScripts;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;

/**
 * Scripts that do at random whatever is likely to differ, from within each other: triggers, timers, waits and groups in
 * one, regions, items, tables and game caches in the other. Each is played as JASS, written out as Lua, and in both ways
 * over a save, and has to say the same and leave the same world after every step.
 *
 * -Dscripts.random.seeds=N (to the test process, as by JAVA_TOOL_OPTIONS) plays N seeds of each,
 * -Dscripts.random.from=M from the seed M on, for a longer search.
 */
@NoSurvivedErrors.Expected("The scripts divide by zero, wait where they cannot and never end")
class RandomScriptsBothWaysTest {
	private static final int SEEDS = Integer.getInteger("scripts.random.seeds", 45);
	private static final int FROM = Integer.getInteger("scripts.random.from", 1);
	private static final int STEPS = 120;

	private static final class NoDisk implements CGameCache.Disk {
		@Override
		public byte[] read() {
			return null;
		}

		@Override
		public boolean write(final byte[] bytes) {
			return true;
		}
	}

	/** The caches of the profile are one set for the whole process. */
	@BeforeEach
	void ownCaches() throws IOException {
		CGameCache.setDisk(new NoDisk());
		CGameCache.restoreSnapshot(null);
	}

	@AfterEach
	void cachesOfTheProfile() throws IOException {
		CGameCache.setDisk(null);
		CGameCache.restoreSnapshot(null);
	}

	/** What the script said in each step and the world after it. */
	private static List<String> play(final String script, final boolean lua, final int saveAt) throws IOException {
		return play(script, lua, saveAt, null);
	}

	private static List<String> play(final String script, final boolean lua, final int saveAt,
			final AtomicReference<CompiledScripts> compiled) throws IOException {
		CGameCache.restoreSnapshot(null);
		final SameScriptBothWays.Told story = new SameScriptBothWays.Told(script) {
			@Override
			boolean inLua() {
				return lua;
			}

			@Override
			AtomicReference<CompiledScripts> compiled() {
				return compiled;
			}
		};
		ContinuedGame game = new ContinuedGame(story);
		final List<String> steps = new ArrayList<>();
		for (int step = 1; step <= STEPS; step++) {
			game.playTo(step);
			steps.add(String.join("\n", game.said) + "\n" + String.join("\n", SameScriptBothWays.world(game)));
			game.said.clear();
			if (step == saveAt) {
				final ContinuedGame loaded = ContinuedGame.load(story, game.save());
				game.close();
				game = loaded;
			}
		}
		game.close();
		return steps;
	}

	private static String firstDifference(final List<String> expected, final List<String> found) {
		for (int step = 0; step < STEPS; step++) {
			if (!expected.get(step).equals(found.get(step))) {
				final String[] left = expected.get(step).split("\n");
				final String[] right = found.get(step).split("\n");
				int line = 0;
				while ((line < left.length) && (line < right.length) && left[line].equals(right[line])) {
					line++;
				}
				return "step " + (step + 1) + ": " + (line < left.length ? left[line] : "nothing") + " / "
						+ (line < right.length ? right[line] : "nothing");
			}
		}
		return "";
	}

	private static String read(final String name) throws IOException {
		try (InputStream in = RandomScriptsBothWaysTest.class.getResourceAsStream("/" + name)) {
			return StreamUtils.copyStreamToString(in, 1 << 14, StandardCharsets.UTF_8.name()).replace("\r", "");
		}
	}

	private static String seeded(final String script, final int seed) {
		return script.replace("@SEED@", String.valueOf(seed * 104729));
	}

	/** One of the games, in a process of its own: what the script said in each step and the world after it. */
	static List<String> playSeed(final String name, final int seed, final boolean lua) throws IOException {
		CGameCache.setDisk(new NoDisk());
		return play(seeded(read(name), seed), lua, 0);
	}

	private static void search(final String name) throws IOException {
		final String script = read(name);
		final StringBuilder differ = new StringBuilder();
		for (int seed = FROM; seed < (FROM + SEEDS); seed++) {
			final String seeded = seeded(script, seed);
			final int save = 2 + ((seed * 7) % 90);
			final List<String> expected = play(seeded, false, 0);
			assertTrue(String.join("", expected).split(": o\\d").length > 500, name + " did next to nothing with seed " + seed);
			for (int way = 1; way < 4; way++) {
				final boolean lua = way != 2;
				final int saveAt = way == 1 ? 0 : save;
				final String difference = firstDifference(expected, play(seeded, lua, saveAt));
				if (!difference.isEmpty()) {
					differ.append("seed ").append(seed).append(lua ? " in Lua" : " in JASS")
							.append(saveAt == 0 ? "" : " saved after step " + saveAt).append(", ").append(difference).append('\n');
				}
			}
		}
		assertEquals("", differ.toString());
	}

	/** The second and the third game run on what the first compiled, the third over a save. */
	@Test
	void theNextGamesOfTheSameMapGoAsTheFirst() throws IOException {
		final StringBuilder differ = new StringBuilder();
		for (final String name : new String[] { "random-triggers.j", "random-things.j" }) {
			final String script = read(name);
			for (int seed = FROM; seed < (FROM + (SEEDS / 3)); seed++) {
				final String seeded = seeded(script, seed);
				final AtomicReference<CompiledScripts> compiled = new AtomicReference<>();
				final List<String> first = play(seeded, false, 0, compiled);
				assertNotNull(compiled.get());
				for (final int saveAt : new int[] { 0, 2 + ((seed * 7) % 90) }) {
					final String difference = firstDifference(first, play(seeded, false, saveAt, compiled));
					if (!difference.isEmpty()) {
						differ.append(name).append(" seed ").append(seed).append(", ").append(difference).append('\n');
					}
				}
			}
		}
		assertEquals("", differ.toString());
	}

	@Test
	void triggersTimersWaitsAndGroups() throws IOException {
		search("random-triggers.j");
	}

	@Test
	void regionsItemsTablesAndCaches() throws IOException {
		search("random-things.j");
	}
}

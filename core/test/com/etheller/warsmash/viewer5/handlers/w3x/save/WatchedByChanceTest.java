package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;

/**
 * Long games of two players with a script in both languages, saved while they are recorded: whoever watches the replay,
 * however fast, with pauses and jumps, and leaves it and comes back, sees the recorded game to its end.
 */
class WatchedByChanceTest {
	private static final int STEPS_OF_A_MINUTE = 1200;

	/** With -Dwarsmash.watchedMinutes=120 in JAVA_TOOL_OPTIONS two games of two hours. */
	private static final int MINUTES = Integer.getInteger("warsmash.watchedMinutes", 4);

	private static final int GAMES = MINUTES > 30 ? 1 : 3;

	private static final class Played extends SeededGame {
		private final int seed;
		private final boolean lua;

		private Played(final int seed, final boolean lua) {
			super(seed);
			this.seed = seed;
			this.lua = lua;
		}

		@Override
		boolean inLua() {
			return this.lua;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			RandomReplaysTest.people(step, game);
			if ((step % 7) == 0) {
				RandomReplaysTest.press(this.seed, step, game);
			}
		}
	}

	private static void watch(final boolean lua, final int seed, final Path dir) throws IOException {
		final int end = MINUTES * STEPS_OF_A_MINUTE;
		final ReplayedGameTest.Watched watched = ReplayedGameTest.watchByChance(new Played(seed, lua), end, 1999,
				Math.min(3600, end / 8), seed, (seed % 2) == 0 ? SimThreadMode.ON : SimThreadMode.OFF, dir);
		System.out.println("WATCHED " + (lua ? "Lua " : "JASS ") + seed + ": " + watched.steps + " steps, back "
				+ watched.jumpsBack + ", ahead " + watched.jumpsAhead + ", pauses " + watched.pauses + ", speeds "
				+ watched.speeds + ", opened again " + watched.openedAgain + ", longest jump back "
				+ (watched.longestJump / 1000000) + " ms (load " + (watched.loadOfLongest / 1000000) + " ms, "
				+ watched.stepsOfLongest + " steps), kept " + watched.statesKept + " of " + (watched.bytesKept >> 10)
				+ " KB");
		assertTrue((watched.jumpsBack + watched.openedAgain) > 0);
	}

	@Test
	void gamesWithAJassScript(@TempDir final Path dir) throws IOException {
		for (int seed = 2; seed < (2 + GAMES); seed++) {
			watch(false, seed, dir);
		}
	}

	@Test
	void gamesWithALuaScript(@TempDir final Path dir) throws IOException {
		for (int seed = 5; seed < (5 + GAMES); seed++) {
			watch(true, seed, dir);
		}
	}
}

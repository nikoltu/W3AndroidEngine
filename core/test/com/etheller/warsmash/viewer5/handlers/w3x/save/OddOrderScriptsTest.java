package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.parsers.jass.TwoPlayersNativesTest;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;

/**
 * Scripts of random calls of all natives at odd moments: at the start of the map, in events, conditions and filters, in
 * the middle of a loop through a group, with what is null, destroyed or out of range. None may break the game, and each
 * has to do the same as JASS, written out as Lua, over a save in both, and on the machine of another player.
 *
 * -Dscripts.odd.seeds=N (to the test process, as by JAVA_TOOL_OPTIONS) plays N seeds, -Dscripts.odd.from=M from the seed
 * M on, for a longer search. A finding is told with the fewest statements that still show it.
 */
@NoSurvivedErrors.Expected("Natives called with everything they cannot use")
class OddOrderScriptsTest {
	private static final int SEEDS = Integer.getInteger("scripts.odd.seeds", 40);
	private static final int FROM = Integer.getInteger("scripts.odd.from", 1);
	private static final int STEPS = 60;
	/** One script in so many plays in a map of heroes, casters, shops and items, whose data it changes at random. */
	private static final int RICH = Integer.getInteger("scripts.odd.rich", 5);
	private static final int SHOWN = 8;
	private static final String[] WAYS = { "in JASS", "in Lua", "in JASS over a save", "in Lua over a save",
			"on the other machine" };

	/** The caches of the profile are one set for the whole process. */
	@BeforeEach
	void ownCaches() throws IOException {
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return null;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		});
		CGameCache.restoreSnapshot(null);
	}

	@AfterEach
	void cachesOfTheProfile() throws IOException {
		CGameCache.setDisk(null);
		CGameCache.restoreSnapshot(null);
	}

	/** What the map's script leaves in the player's profile, as the difficulty the next game starts on. */
	private static void forgetProgress() {
		try {
			final Method forget = CCampaignProgress.class.getDeclaredMethod("forgetLoaded");
			forget.setAccessible(true);
			forget.invoke(null);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	static SameScriptBothWays.Told story(final OddScript script, final boolean lua) {
		if (!script.rich) {
			return new SameScriptBothWays.Told(script.script()) {
				@Override
				boolean inLua() {
					return lua;
				}
			};
		}
		final RandomWorld world = new RandomWorld(RandomWorld.Kind.HEROES, 0, 0);
		return new SameScriptBothWays.Told(script.script()) {
			@Override
			boolean inLua() {
				return lua;
			}

			@Override
			boolean needsDescribedSpells() {
				return true;
			}

			@Override
			String units() {
				return script.changed(world.units());
			}

			@Override
			String items() {
				return script.changed(world.items());
			}

			@Override
			String abilities() {
				return script.changed(world.abilities());
			}

			@Override
			String upgrades() {
				return world.upgrades();
			}

			@Override
			String misc() {
				return world.misc();
			}
		};
	}

	/** What the script said in each step and the world after it, up to the error that ends the game. */
	private static List<String> play(final OddScript script, final int way, final int save) {
		final boolean lua = (way == 1) || (way == 3);
		final int saveAt = (way == 2) || (way == 3) ? save : 0;
		final List<String> steps = new ArrayList<>();
		try {
			CGameCache.setDisk(CGameCache.diskOf(true));
			CGameCache.restoreSnapshot(null);
			final SameScriptBothWays.Told story = story(script, lua);
			ContinuedGame game = new ContinuedGame(story);
			if (way == 4) {
				TestObjects.set(game.viewer, "localPlayerIndex", 1);
			}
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
		}
		catch (final Exception | Error e) {
			final StringBuilder text = new StringBuilder("breaks: " + e);
			for (int i = 0; i < Math.min(SHOWN, e.getStackTrace().length); i++) {
				text.append("\n  ").append(e.getStackTrace()[i]);
			}
			for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
				text.append("\n  by ").append(cause).append(" at ").append(cause.getStackTrace()[0]);
			}
			steps.add(text.toString());
		}
		forgetProgress();
		return steps;
	}

	private static String firstDifference(final List<String> expected, final List<String> found) {
		for (int step = 0; step < Math.max(expected.size(), found.size()); step++) {
			final String[] left = (step < expected.size() ? expected.get(step) : "").split("\n");
			final String[] right = (step < found.size() ? found.get(step) : "").split("\n");
			for (int line = 0; line < Math.max(left.length, right.length); line++) {
				final String one = line < left.length ? left[line] : "nothing";
				final String other = line < right.length ? right[line] : "nothing";
				if (!one.equals(other)) {
					return "step " + (step + 1) + ": " + one + " / " + other;
				}
			}
		}
		return "";
	}

	/** What is wrong with the script played in this way, "" for nothing. */
	private static String wrong(final OddScript script, final int way, final int save, final List<String> inJass) {
		final List<String> expected = inJass == null ? play(script, 0, 0) : inJass;
		final List<String> found = way == 0 ? expected : play(script, way, save);
		final String last = found.get(found.size() - 1);
		return last.startsWith("breaks: ") ? last : way == 0 ? "" : firstDifference(expected, found);
	}

	/** What stays the same of a finding when the numbers in it change. */
	private static String kindOf(final String wrong) {
		if (wrong.startsWith("breaks: ")) {
			return wrong.split("\n").length > 1 ? wrong.split("\n")[1] : wrong;
		}
		return wrong.isEmpty() ? "" : "differs";
	}

	private static OddScript shrunk(final OddScript from, final int way, final int save, final String wrong) {
		OddScript best = from;
		for (int count = Math.max(1, from.size() / 2); count > 0; count = count == 1 ? 0 : count / 2) {
			for (int first = best.size() - 1; first >= 0; first -= count) {
				final OddScript smaller = best.without(Math.max(0, (first - count) + 1), count);
				if (kindOf(wrong(smaller, way, save, null)).equals(kindOf(wrong))) {
					best = smaller;
				}
			}
		}
		return best;
	}

	private static String told(final OddScript script) {
		return script.told().replaceAll(Pattern.quote(OddScript.LIMITED) + "return( false)?\nendif\n", "").replace("call CountSteps()\n", "")
				.replaceAll("function R\\d .*\ncall .*\n(return true\n)?endfunction\n", "")
				.replaceAll("function F\\d takes nothing returns (nothing|boolean\nreturn \\w+)?\n?endfunction\n", "");
	}

	@AfterEach
	void restoreCaches() {
		CGameCache.setDisk(CGameCache.profileDisk());
	}

	@Test
	void everyNativeAtOddMoments() throws IOException {
		final OddScript.Natives all = new OddScript.Natives(java.util.Collections.emptySet());
		final OddScript.Natives shared = new OddScript.Natives(TwoPlayersNativesTest.READ_THE_LOCAL_PLAYER);
		final List<String> found = new ArrayList<>();
		for (int seed = FROM; seed < (FROM + SEEDS); seed++) {
			final OddScript script = new OddScript((seed % 2) == 0 ? all : shared, seed,
					(seed % RICH) == 0);
			final int save = 2 + ((seed * 7) % 50);
			final List<String> expected = play(script, 0, 0);
			assertTrue(!expected.isEmpty());
			for (int way = 0; way < ((seed % 2) == 0 ? 4 : WAYS.length); way++) {
				final long before = System.nanoTime();
				final String wrong = wrong(script, way, save, expected);
				if (Boolean.getBoolean("scripts.odd.slow") && ((System.nanoTime() - before) > 3e9)) {
					found.add("seed " + seed + " " + WAYS[way] + " takes long");
				}
				if (!wrong.isEmpty()) {
					final OddScript small = shrunk(script, way, save, wrong);
					found.add("seed " + seed + " " + WAYS[way] + ((way == 2) || (way == 3) ? " after step " + save : "") + ", "
							+ wrong(small, way, save, null) + "\n" + told(small));
					System.out.println("FOUND " + found.get(found.size() - 1));
					break;
				}
			}
		}
		assertEquals("", String.join("\n", found));
	}
}

package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ScriptCostTest.FunctionCosts;
import com.etheller.warsmash.parsers.jass.ScriptCostTest.Played;

/**
 * Each thing the scripts of large played maps do much of, by itself, as test-resources/script-loads has it in JASS and
 * in Lua: both must come to the same game, and a step must not take more memory than it does. Run {@link #main} in the
 * core folder: "load jass|lua steps rounds" prints what a step costs, "functions load jass|lua steps" its dearest
 * functions, "first load jass|lua steps" each step of a machine that has just begun, "long load jass|lua
 * steps" what is held after each twelfth of a game.
 */
class ScriptLoadsTest {
	/** The hashtable of "tables" is full by then. */
	private static final int WARM_UP = 200;
	private static final int STEPS = 200;

	private static String text(final String file) throws IOException {
		return new String(Files.readAllBytes(Paths.get("test-resources", "script-loads", file)), StandardCharsets.UTF_8);
	}

	private static Played play(final String load, final boolean lua) throws Exception {
		final String declared = ScriptCostDrawing.DECLARED + text("natives.j");
		final int units = load.equals("groups") ? 500 : load.equals("dummies") ? 200 : 120;
		return lua ? new Played(declared, text(load + ".lua"), true, units)
				: new Played(declared + text(load + ".j"), null, true, units);
	}

	/** What the script told and where the units are, without the handle numbers, of which Lua takes others. */
	private static String game(final Played played) {
		final String outcome = played.outcome();
		return outcome.substring(0, outcome.lastIndexOf(' '));
	}

	/** The limits leave room for a machine that other tests have warmed up: its compiler leaves out fewer objects. */
	private static void check(final String load, final int jassBytes, final int luaBytes) throws Exception {
		final String[] outcomes = new String[2];
		final StringBuilder tooMuch = new StringBuilder();
		for (int i = 0; i < 2; i++) {
			try (Played played = play(load, i == 1)) {
				played.run(WARM_UP);
				final long before = ScriptCostTest.allocatedBytes();
				played.run(STEPS);
				final long bytes = (ScriptCostTest.allocatedBytes() - before) / STEPS;
				outcomes[i] = game(played);
				System.out.println(load + (i == 1 ? " in Lua: " : ": ") + bytes + " bytes a step; " + outcomes[i]);
				if (bytes > (i == 1 ? luaBytes : jassBytes)) {
					tooMuch.append(load).append(i == 1 ? " in Lua" : "").append(" takes ").append(bytes).append("; ");
				}
			}
		}
		if (!load.equals("dummies")) {
			// a real is a double in JASS and a float in Lua: the units stand a hair apart
			assertEquals(outcomes[0], outcomes[1], "the same game in Lua");
		}
		assertEquals("", tooMuch.toString());
		assertTrue(Integer.parseInt(outcomes[0].substring(0, outcomes[0].indexOf(' '))) >= 199, outcomes[0]);
	}

	@Test
	void fiveHundredTimersEachStep() throws Exception {
		check("timers", 48_000, 125_000);
	}

	@Test
	void twoHundredUnitsMovedByTheScript() throws Exception {
		check("dummies", 150_000, 140_000);
	}

	@Test
	void twentyOneTriggersOnEachHit() throws Exception {
		check("damage", 300_000, 400_000);
	}

	@Test
	void aHashtableWithAHundredThousandEntries() throws Exception {
		check("tables", 145_000, 110_000);
	}

	@Test
	void groupsOverTheWholeMapTenTimesASecond() throws Exception {
		check("groups", 45_000, 80_000);
	}

	@Test
	void threeHundredTextTags() throws Exception {
		check("texts", 85_000, 85_000);
	}

	@Test
	void multiboardsChangedEverySecond() throws Exception {
		check("boards", 36_000, 46_000);
	}

	@Test
	void textsBuiltInLoops() throws Exception {
		check("strings", 135_000, 265_000);
	}

	@Test
	void fiveThousandItemsOfWhichSomeAreMadeMovedAndRemoved() throws Exception {
		check("items", 180_000, 270_000);
	}

	@Test
	void threeThousandDestructablesLookedThrough() throws Exception {
		check("trees", 800_000, 1_250_000);
	}

	@Test
	void twoHundredRegionsWithEnterEvents() throws Exception {
		check("regions", 115_000, 110_000);
	}

	@Test
	void soundsAndTextTagsMadeAndDestroyedEachStep() throws Exception {
		check("sounds", 105_000, 160_000);
	}

	@Test
	void handlesOfEveryKindMadeAndDestroyed() throws Exception {
		check("handles", 60_000, 80_000);
	}

	/** Nobody destroys what a trigger was given, nor a text that came to the end of its life: they go by themselves. */
	@Test
	void aLuaScriptLetsGoOfWhatEndedWithItsTriggerAndOfTextsThatRanOut() throws Exception {
		try (Played played = play("handles", true)) {
			played.run(400);
			final String held = played.held();
			for (final String kind : new String[] { "event ", "triggeraction", "triggercondition" }) {
				assertTrue(!held.contains(kind), held);
			}
			final java.util.regex.Matcher texts = java.util.regex.Pattern.compile("texttag (\\d+)").matcher(held);
			assertTrue(texts.find() && (Integer.parseInt(texts.group(1)) < 50), held);
		}
	}

	@Test
	void anActionOfADestroyedTriggerKeepsItsNumberAndDoesNothing() throws Exception {
		final String declared = ScriptCostDrawing.DECLARED + text("natives.j");
		final String script = "for i = 0, 119 do Mage(i % 2, i) end local trigger, other = CreateTrigger(), CreateTrigger() "
				+ "local action = TriggerAddAction(trigger, function() end) local keys = {[action] = 5} "
				+ "TriggerAddAction(other, function() Tell(40) end) "
				+ "local id = GetHandleId(action) DestroyTrigger(trigger) TriggerRemoveAction(other, action) "
				+ "TriggerExecute(other) Tell(GetHandleId(action) - id + keys[action])";
		try (Played played = new Played(declared, script, true, 120)) {
			assertTrue(played.outcome().startsWith("2 " + ((40 * 31) + 5) + " "), played.outcome());
		}
	}

	public static void main(final String[] args) throws Exception {
		final boolean special = args[0].equals("functions") || args[0].equals("first") || args[0].equals("long");
		final String load = args[special ? 1 : 0];
		final boolean lua = args[special ? 2 : 1].equals("lua");
		final int steps = Integer.parseInt(args[special ? 3 : 2]);
		if (args[0].equals("functions")) {
			try (Played played = play(load, lua)) {
				final FunctionCosts costs = new FunctionCosts();
				played.run(WARM_UP);
				played.watch(new FunctionCosts());
				played.run(steps);
				played.watch(costs);
				played.run(steps);
				System.out.print(costs.top(10, steps));
			}
			return;
		}
		if (args[0].equals("long")) {
			try (Played played = play(load, lua)) {
				long total = 0;
				for (int part = 0; part < 12; part++) {
					long longest = 0;
					long late = 0;
					final long begun = System.nanoTime();
					for (int i = 0; i < (steps / 12); i++) {
						final long start = System.nanoTime();
						played.run(1);
						final long took = System.nanoTime() - start;
						longest = Math.max(longest, took);
						late += took > 2_000_000 ? 1 : 0;
					}
					total = System.nanoTime() - begun;
					System.gc();
					System.gc();
					System.out.printf("%d: mean %.1f us, longest %.1f ms, %d over 2 ms, heap %.1f MB; %s; %s%n", part,
							total / 1e3 / (steps / 12), longest / 1e6, late,
							(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1e6,
							played.held(), played.outcome());
				}
			}
			return;
		}
		if (args[0].equals("first")) {
			try (Played played = play(load, lua)) {
				final StringBuilder text = new StringBuilder(load);
				for (int i = 0; i < steps; i++) {
					final long start = System.nanoTime();
					played.run(1);
					text.append(' ').append((System.nanoTime() - start) / 1000);
				}
				System.out.println(text);
			}
			return;
		}
		final long[] best = new long[steps];
		Arrays.fill(best, Long.MAX_VALUE);
		long bytes = 0;
		String outcome = "";
		for (int round = 0; round < Integer.parseInt(args[3]); round++) {
			try (Played played = play(load, lua)) {
				played.run(WARM_UP);
				final long before = ScriptCostTest.allocatedBytes();
				for (int i = 0; i < steps; i++) {
					final long start = System.nanoTime();
					played.run(1);
					best[i] = Math.min(best[i], System.nanoTime() - start);
				}
				bytes = (ScriptCostTest.allocatedBytes() - before) / steps;
				outcome = game(played);
			}
		}
		Arrays.sort(best);
		System.out.printf("%s %s: mean %.1f us, 99%% %.1f us, longest %.1f us, %d bytes a step; %s%n", load, args[1],
				Arrays.stream(best).average().getAsDouble() / 1000, best[(steps * 99) / 100] / 1e3,
				best[steps - 1] / 1e3, bytes, outcome);
	}
}

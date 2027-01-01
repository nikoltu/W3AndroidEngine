package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.parsers.jass.ScriptCostTest.Played;

/**
 * Ten pieces of code as the scripts of maps have them, one each step, in JASS and in Lua: the same results, and no
 * more memory than they take now. Run {@link #main} in the core folder with "jass|lua steps rounds" for the time of
 * each.
 */
class ScriptKernelsTest {
	private static final String[] NAMES = { "nothing", "numbers", "arrays", "texts", "calls", "tables", "units",
			"conditions", "path", "sort", "damage" };
	private static final int WARM_UP = 50;
	private static final int STEPS = 50;

	private static String text(final String file) throws IOException {
		return new String(Files.readAllBytes(Paths.get("test-resources", "script-loads", file)), StandardCharsets.UTF_8);
	}

	private static Played play(final int kernel, final boolean lua) throws Exception {
		final String declared = ScriptCostDrawing.DECLARED + text("natives.j");
		return lua
				? new Played(declared,
						text("kernels.lua").replace("total, kind = {}, InitHashtable(), 0, 0, 0",
								"total, kind = {}, InitHashtable(), 0, 0, " + kernel),
						true, 120)
				: new Played(declared + text("kernels.j").replace("integer kind = 0", "integer kind = " + kernel), null,
						true, 120);
	}

	private static String told(final Played played) {
		return played.outcome().substring(0, played.outcome().indexOf(' ', played.outcome().indexOf(' ') + 1));
	}

	/** The limits leave room for a machine that other tests have warmed up: its compiler leaves out fewer objects. */
	@ParameterizedTest
	@CsvSource({ "1,410000,5000", "2,370000,5000", "3,290000,560000", "4,80000,5000", "5,95000,160000",
			"6,85000,120000", "7,70000,205000", "8,5000,5000", "9,25000,5000", "10,80000,75000" })
	void kernel(final int kernel, final int jassBytes, final int luaBytes) throws Exception {
		final String[] told = new String[2];
		String tooMuch = "";
		for (int i = 0; i < 2; i++) {
			try (Played played = play(kernel, i == 1)) {
				played.run(WARM_UP);
				final long before = ScriptCostTest.allocatedBytes();
				played.run(STEPS);
				final long bytes = (ScriptCostTest.allocatedBytes() - before) / STEPS;
				told[i] = told(played);
				System.out.println(NAMES[kernel] + (i == 1 ? " in Lua: " : ": ") + bytes + " bytes a step; " + told[i]);
				if (bytes > (i == 1 ? luaBytes : jassBytes)) {
					tooMuch += NAMES[kernel] + (i == 1 ? " in Lua takes " : " takes ") + bytes + "; ";
				}
			}
		}
		assertEquals(told[0], told[1], "the same results in Lua");
		assertEquals("", tooMuch);
	}

	public static void main(final String[] args) throws Exception {
		final boolean lua = args[0].equals("lua");
		final int steps = Integer.parseInt(args[1]);
		double nothing = 0;
		for (int kernel = 0; kernel < NAMES.length; kernel++) {
			final long[] best = new long[steps];
			Arrays.fill(best, Long.MAX_VALUE);
			long bytes = 0;
			String told = "";
			for (int round = 0; round < Integer.parseInt(args[2]); round++) {
				try (Played played = play(kernel, lua)) {
					played.run(steps);
					final long before = ScriptCostTest.allocatedBytes();
					for (int i = 0; i < steps; i++) {
						final long start = System.nanoTime();
						played.run(1);
						best[i] = Math.min(best[i], System.nanoTime() - start);
					}
					bytes = (ScriptCostTest.allocatedBytes() - before) / steps;
					told = told(played);
				}
			}
			final double mean = Arrays.stream(best).average().getAsDouble() / 1000;
			nothing = kernel == 0 ? mean : nothing;
			System.out.printf("%-10s %8.1f us %8d bytes; %s%n", NAMES[kernel], kernel == 0 ? mean : mean - nothing,
					bytes, told);
		}
	}
}

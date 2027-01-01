package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What the bug report says of a slow game: enough to name the cause, in twenty lines, and for next to no time. */
class SlowRecordTest {
	private static final long SECOND = 1_000_000_000L;
	private static final long MILLI = 1_000_000L;

	private final long[] sections = new long[PerfStats.Section.values().length + PerfStats.Step.values().length];
	private final long[] steps = new long[PerfStats.Step.values().length];

	@Test
	void theSlowestPicturesAndStepsAreToldWithWhatTookTheTime() {
		final SlowRecord record = new SlowRecord();
		record.picture(SECOND, 90 * MILLI, this.sections, 5);
		assertNull(record.text(), "no game yet");
		record.next("Map.w3x");
		record.begin(SECOND);
		this.sections[PerfStats.Section.SWAP.ordinal()] = 12 * MILLI;
		for (int i = 0; i < 1000; i++) {
			record.picture(SECOND + (i * 20 * MILLI), 20 * MILLI, this.sections, 700);
		}
		this.sections[PerfStats.Section.OPAQUE.ordinal()] = 60 * MILLI;
		record.load("units\\footman.mdx", 30 * MILLI);
		record.picture(62 * SECOND, 120 * MILLI, this.sections, 900);
		record.collected(62 * SECOND, 1, 17);
		record.load("later.mdx", MILLI);
		this.steps[PerfStats.Step.PATHING.ordinal()] = 40 * MILLI;
		this.steps[PerfStats.Step.JASS.ordinal()] = 5 * MILLI;
		record.step(63 * SECOND, 50 * MILLI, this.steps);
		for (int i = 0; i < 12; i++) {
			record.note((70 + i) * SECOND, "note " + i);
		}
		record.heat(90 * SECOND, 31, 0, 100);
		record.heat(100 * SECOND, 44, 3, 60);
		final String text = record.text();
		assertTrue(text.startsWith("Game: Map.w3x, 1:01 since it began\nPictures: 1001, 50 a second, 20.1 ms each, 1 over 33 ms, "
				+ "1 over 50 ms, 1 over 100 ms, 700 draw calls each\n"), text);
		assertTrue(text.contains("Slow picture at 1:01, 120 ms: models 60.0, waiting for the screen or the GPU 12.0, other 48.0; "
				+ "900 draw calls; 1 files in 30 ms, slowest units\\footman.mdx; garbage collection of 17 ms about then\n"), text);
		assertTrue(text.contains("Slow step at 1:02, 50 ms: paths 40.0, scripts 5.0, other 5.0\n"), text);
		assertTrue(text.contains("Heat: 31 C at first, 44 C at most, status 3 of 6; processor allowed 60% of its speed, 60% at"), text);
		assertTrue(text.contains("Changed: 1:39 the device says it is hot (3 of 6)\n"), text);
		assertFalse(text.contains("note 10"), text);
		assertTrue(text.contains("note 11\n"), text);
		for (int i = 0; i < 20; i++) {
			record.picture(110 * SECOND, (100 + i) * MILLI, this.sections, 1);
			record.step(110 * SECOND, (100 + i) * MILLI, this.steps);
		}
		assertTrue(record.text().split("\n").length <= SlowRecord.LINES, record.text());
		record.begin(200 * SECOND);
		assertNull(record.text());
	}

	@Test
	void aPictureAndAStepCostNextToNothing() {
		final SlowRecord record = new SlowRecord();
		record.begin(0);
		final int rounds = 200_000;
		long best = Long.MAX_VALUE;
		for (int pass = 0; pass < 10; pass++) {
			final long start = System.nanoTime();
			for (int i = 0; i < rounds; i++) {
				record.picture(i, 16 * MILLI, this.sections, 1);
				record.step(i, 5 * MILLI, this.steps);
			}
			best = Math.min(best, System.nanoTime() - start);
		}
		System.out.println("A picture and a step in the record: " + (best / rounds) + " ns");
		assertTrue((best / rounds) < 20_000, best / rounds + " ns");
	}

	/** A whole picture's marks, as the game sets them, with nothing logged. */
	@Test
	void theMarksOfAPictureCostMicroseconds() {
		final boolean before = PerfStats.ENABLED;
		PerfStats.ENABLED = false;
		try {
			PerfStats.gameNamed("Marks.w3x");
			PerfStats.showDone(0, new long[7], 0, 0);
			final int rounds = 50_000;
			long best = Long.MAX_VALUE;
			for (int pass = 0; pass < 6; pass++) {
				final long start = System.nanoTime();
				for (int i = 0; i < rounds; i++) {
					PerfStats.beginFrame();
					PerfStats.frameStart();
					PerfStats.stepBegins();
					for (final PerfStats.Step step : PerfStats.Step.values()) {
						PerfStats.stepEnd(step);
					}
					PerfStats.stepEnded();
					for (final PerfStats.Section section : PerfStats.Section.values()) {
						PerfStats.end(section);
					}
					for (int draw = 0; draw < 1000; draw++) {
						PerfStats.draw();
					}
					PerfStats.renderEnd();
				}
				best = Math.min(best, System.nanoTime() - start);
			}
			System.out.println("The marks of a picture: " + (best / rounds) + " ns");
			assertTrue((best / rounds) < 200_000, best / rounds + " ns");
			assertEquals((6L * rounds) - 1, PerfStats.recordedPictures());
			assertTrue(PerfStats.slowness().contains("Game: Marks.w3x"), PerfStats.slowness());
		}
		finally {
			PerfStats.ENABLED = before;
		}
	}
}

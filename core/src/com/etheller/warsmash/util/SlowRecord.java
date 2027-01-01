package com.etheller.warsmash.util;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * What one game spent its time on, kept during every game for the bug report: the averages, the slowest pictures and
 * steps with their parts, the files read, garbage collections, heat, and the settings the game changed by itself. Made
 * of fixed arrays, so a picture costs a comparison and a few additions; its text has at most {@link #LINES} lines.
 */
final class SlowRecord {
	static final int LINES = 20;
	private static final int PICTURES = 6;
	private static final int STEPS = 4;
	private static final int NOTES = 3;
	private static final int PARTS_SHOWN = 6;
	/** What the average has to hold to be told, in microseconds. */
	private static final long LEAST_SHOWN = 100;
	private static final long SECOND = 1_000_000_000L;
	private static final String[] PICTURE_PARTS = { "ground update", "scene update", "units shown", "game steps",
		"shadows", "ground", "cliffs", "models", "splats", "water", "see-through models", "interface", "interface update",
		"end of the picture", "waiting for the GPU", "frame limit", "waiting for the screen or the GPU" };
	private static final String[] STEP_PARTS = { "units", "projectiles", "paths", "timers and their scripts", "scripts",
		"computer players", "fog of war", "after the step", "end of the step", "network turn", "saving" };

	/** One of the slowest pictures or steps. */
	private static final class Row {
		private final long[] parts;
		private long nanos;
		private long at;
		private int draws;
		private int loads;
		private long loadNanos;
		private String slowest;
		private long collected;

		Row(final int parts) {
			this.parts = new long[parts];
		}
	}

	/** The parts of the step being made and when it began, on the thread that makes the steps. */
	final long[] stepParts = new long[STEP_PARTS.length];
	long stepBegan;
	/** On the thread that draws: the time up to the next picture does not count. */
	boolean pictureSkipped;
	/** The watching thread's: how many collections there were when it asked last, and how to ask where not on Android. */
	long gcCountAtLook;
	long gcTimeAtLook;
	List<?> collectors = Collections.emptyList();
	Method collectionCount;
	Method collectionTime;

	private final Row[] pictures = rows(PICTURES, PICTURE_PARTS.length);
	private final Row[] steps = rows(STEPS, STEP_PARTS.length);
	private final long[] pictureTotals = new long[PICTURE_PARTS.length];
	private final long[] stepTotals = new long[STEP_PARTS.length];
	private final String[] notes = new String[NOTES];
	private String nextGame = "unknown";
	private String game;
	private long began;
	private long now;
	private long pictureCount;
	private long pictureNanos;
	private long over33;
	private long over50;
	private long over100;
	private long draws;
	private long stepCount;
	private long stepNanos;
	private int loads;
	private long loadNanos;
	private long slowestLoad;
	private String slowestLoaded;
	private long collections;
	private long collectedMillis;
	private int noteCount;
	private float firstTemperature = Float.NaN;
	private float mostTemperature = Float.NaN;
	private int mostThermal = -1;
	private int clock = 100;
	private int leastClock = 100;
	/** The files read since the last picture. */
	private int pictureLoads;
	private long pictureLoadNanos;
	private long pictureSlowestLoad;
	private String pictureSlowest;

	private static Row[] rows(final int count, final int parts) {
		final Row[] rows = new Row[count];
		for (int i = 0; i < count; i++) {
			rows[i] = new Row(parts);
		}
		return rows;
	}

	/** The game that begins next; the record stays that of the game before until then. */
	synchronized void next(final String name) {
		this.nextGame = name;
	}

	synchronized void begin(final long at) {
		this.game = this.nextGame;
		this.began = at;
		this.now = at;
		for (final Row row : this.pictures) {
			row.nanos = 0;
		}
		for (final Row row : this.steps) {
			row.nanos = 0;
		}
		Arrays.fill(this.pictureTotals, 0);
		Arrays.fill(this.stepTotals, 0);
		Arrays.fill(this.notes, null);
		this.pictureCount = this.pictureNanos = this.over33 = this.over50 = this.over100 = this.draws = 0;
		this.stepCount = this.stepNanos = this.loadNanos = this.slowestLoad = 0;
		this.collections = this.collectedMillis = 0;
		this.loads = this.noteCount = 0;
		this.slowestLoaded = null;
		this.firstTemperature = this.mostTemperature = Float.NaN;
		this.mostThermal = -1;
		this.clock = this.leastClock = 100;
		forgetPictureLoads();
	}

	private void forgetPictureLoads() {
		this.pictureLoads = 0;
		this.pictureLoadNanos = 0;
		this.pictureSlowestLoad = 0;
		this.pictureSlowest = null;
	}

	/** The time since the last picture was none of the game's: it was away, or stood still on purpose. */
	synchronized void skip() {
		forgetPictureLoads();
	}

	/** @param parts the time of each section, by its ordinal; more may follow them */
	synchronized void picture(final long at, final long nanos, final long[] parts, final int drawn) {
		if (this.game == null) {
			return;
		}
		this.now = at;
		this.pictureCount++;
		this.pictureNanos += nanos;
		this.draws += drawn;
		if (nanos > 33_500_000L) {
			this.over33++;
			if (nanos > 50_000_000L) {
				this.over50++;
			}
			if (nanos > 100_000_000L) {
				this.over100++;
			}
		}
		for (int i = 0; i < this.pictureTotals.length; i++) {
			this.pictureTotals[i] += parts[i];
		}
		final Row row = enter(this.pictures, at, nanos, parts);
		if (row != null) {
			row.draws = drawn;
			row.loads = this.pictureLoads;
			row.loadNanos = this.pictureLoadNanos;
			row.slowest = this.pictureSlowest;
		}
		if (this.pictureLoads > 0) {
			forgetPictureLoads();
		}
	}

	synchronized void step(final long at, final long nanos, final long[] parts) {
		if (this.game == null) {
			return;
		}
		this.stepCount++;
		this.stepNanos += nanos;
		for (int i = 0; i < this.stepTotals.length; i++) {
			this.stepTotals[i] += parts[i];
		}
		enter(this.steps, at, nanos, parts);
	}

	/** Takes the place of the quickest of the rows if it was slower; the rows stay sorted, the slowest first. */
	private static Row enter(final Row[] rows, final long at, final long nanos, final long[] parts) {
		int place = rows.length - 1;
		final Row row = rows[place];
		if (nanos <= row.nanos) {
			return null;
		}
		while ((place > 0) && (rows[place - 1].nanos < nanos)) {
			rows[place] = rows[place - 1];
			place--;
		}
		rows[place] = row;
		row.nanos = nanos;
		row.at = at;
		row.collected = -1;
		System.arraycopy(parts, 0, row.parts, 0, row.parts.length);
		return row;
	}

	synchronized void load(final String path, final long nanos) {
		this.loads++;
		this.loadNanos += nanos;
		if (nanos > this.slowestLoad) {
			this.slowestLoad = nanos;
			this.slowestLoaded = path;
		}
		this.pictureLoads++;
		this.pictureLoadNanos += nanos;
		if (nanos > this.pictureSlowestLoad) {
			this.pictureSlowestLoad = nanos;
			this.pictureSlowest = path;
		}
	}

	/** Garbage collections of about the last second. */
	synchronized void collected(final long at, final long count, final long millis) {
		this.collections += count;
		this.collectedMillis += millis;
		for (final Row[] rows : new Row[][] { this.pictures, this.steps }) {
			for (final Row row : rows) {
				if ((row.nanos > 0) && (row.collected < 0) && ((at - row.at) < ((3 * SECOND) / 2))) {
					row.collected = millis;
				}
			}
		}
	}

	/** @param clockPercent how fast the processor may run of its full speed, or -1 when the system does not tell */
	synchronized void heat(final long at, final float temperature, final int thermal, final int clockPercent) {
		if (this.game == null) {
			return;
		}
		if (!Float.isNaN(temperature)) {
			if (Float.isNaN(this.firstTemperature)) {
				this.firstTemperature = temperature;
				this.mostTemperature = temperature;
			}
			this.mostTemperature = Math.max(this.mostTemperature, temperature);
		}
		if (thermal > this.mostThermal) {
			this.mostThermal = thermal;
			if (thermal > 0) {
				note(at, "the device says it is hot (" + thermal + " of 6)");
			}
		}
		if (clockPercent >= 0) {
			if (clockPercent < (this.leastClock - 4)) {
				note(at, "the processor is held to " + clockPercent + "% of its speed");
			}
			this.clock = clockPercent;
			this.leastClock = Math.min(this.leastClock, clockPercent);
		}
	}

	/** Something the game changed by itself; the newest are kept. */
	synchronized void note(final long at, final String what) {
		if (this.game != null) {
			this.notes[this.noteCount++ % NOTES] = time(at - this.began) + " " + what;
		}
	}

	synchronized long pictures() {
		return this.pictureCount;
	}

	/** The record as the report shows it, or null while there is nothing to tell. */
	synchronized String text() {
		if ((this.game == null) || (this.pictureCount == 0)) {
			return null;
		}
		final StringBuilder out = new StringBuilder(4096);
		out.append("Game: ").append(this.game).append(", ").append(time(this.now - this.began)).append(" since it began\n");
		out.append(String.format(Locale.ROOT,
				"Pictures: %d, %.0f a second, %.1f ms each, %d over 33 ms, %d over 50 ms, %d over 100 ms, %d draw calls each\n",
				this.pictureCount, (this.pictureCount * (double) SECOND) / Math.max(1, this.pictureNanos),
				this.pictureNanos / 1e6 / this.pictureCount, this.over33, this.over50, this.over100,
				this.draws / this.pictureCount));
		out.append("A picture:");
		parts(out, this.pictureTotals, PICTURE_PARTS, this.pictureCount, this.pictureNanos);
		out.append(String.format(Locale.ROOT, "\nSteps: %d, %.1f ms each:", this.stepCount,
				this.stepCount == 0 ? 0 : this.stepNanos / 1e6 / this.stepCount));
		parts(out, this.stepTotals, STEP_PARTS, Math.max(1, this.stepCount), this.stepNanos);
		out.append(String.format(Locale.ROOT, "\nFiles read: %d in %.0f ms", this.loads, this.loadNanos / 1e6));
		if (this.slowestLoaded != null) {
			out.append(String.format(Locale.ROOT, ", slowest %.0f ms %s", this.slowestLoad / 1e6, this.slowestLoaded));
		}
		out.append("\nGarbage collections: ").append(this.collections).append(", ").append(this.collectedMillis)
				.append(" ms\nHeat: ");
		if (Float.isNaN(this.firstTemperature)) {
			out.append("not told");
		}
		else {
			out.append(String.format(Locale.ROOT, "%.0f C at first, %.0f C at most", this.firstTemperature,
					this.mostTemperature));
		}
		if (this.mostThermal >= 0) {
			out.append(", status ").append(this.mostThermal).append(" of 6");
		}
		out.append("; processor allowed ").append(this.clock).append("% of its speed, ").append(this.leastClock)
				.append("% at least\n");
		rows(out, "Slow picture", this.pictures, PICTURE_PARTS);
		rows(out, "Slow step", this.steps, STEP_PARTS);
		for (int i = Math.max(0, this.noteCount - NOTES); i < this.noteCount; i++) {
			out.append("Changed: ").append(this.notes[i % NOTES]).append('\n');
		}
		return out.toString();
	}

	private void rows(final StringBuilder out, final String what, final Row[] rows, final String[] names) {
		for (final Row row : rows) {
			if (row.nanos == 0) {
				return;
			}
			out.append(what).append(" at ").append(time(row.at - this.began))
					.append(String.format(Locale.ROOT, ", %.0f ms:", row.nanos / 1e6));
			parts(out, row.parts, names, 1, row.nanos);
			if (rows == this.pictures) {
				out.append("; ").append(row.draws).append(" draw calls");
				if (row.loads > 0) {
					out.append(String.format(Locale.ROOT, "; %d files in %.0f ms, slowest %s", row.loads, row.loadNanos / 1e6,
							row.slowest));
				}
			}
			if (row.collected >= 0) {
				out.append("; garbage collection of ").append(row.collected).append(" ms about then");
			}
			out.append('\n');
		}
	}

	/** The largest parts, and what none of them covers. */
	private static void parts(final StringBuilder out, final long[] parts, final String[] names, final long count,
			final long whole) {
		long covered = 0;
		for (final long part : parts) {
			covered += part;
		}
		final long[] left = parts.clone();
		for (int shown = 0; shown < PARTS_SHOWN; shown++) {
			int most = 0;
			for (int i = 1; i < left.length; i++) {
				if (left[i] > left[most]) {
					most = i;
				}
			}
			if ((left[most] / 1000 / count) < LEAST_SHOWN) {
				break;
			}
			out.append(shown == 0 ? " " : ", ").append(names[most])
					.append(String.format(Locale.ROOT, " %.1f", left[most] / 1e6 / count));
			left[most] = 0;
		}
		// The fog of war is part of the timers as well, so the parts may be more than the whole.
		if (((whole - covered) / 1000 / count) >= LEAST_SHOWN) {
			out.append(String.format(Locale.ROOT, ", other %.1f", (whole - covered) / 1e6 / count));
		}
	}

	private static String time(final long nanos) {
		final long seconds = Math.max(0, nanos / SECOND);
		return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
	}
}

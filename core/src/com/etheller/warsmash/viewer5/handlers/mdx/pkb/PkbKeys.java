package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Arrays;

/**
 * What the plain particles of the engine take over of the look of a layer: the values at birth, at death and at one
 * moment between, which all share, with straight lines between them.
 */
final class PkbKeys {
	private static final int MOST_KEYS = 3;
	private static final int STEPS = 64;
	/** Of the range of a curve or the largest value of a table; more would be seen. */
	private static final float LARGEST_ERROR = 0.02f;

	/** For what each particle has another way, or is not as wide as high. */
	static final PkbKeys NONE = new PkbKeys(0.5f, false);

	/** The moment between birth and death, as a share of the life. */
	final float middle;
	/** Whether the lines stay near enough to the curves. */
	final boolean followed;

	private PkbKeys(final float middle, final boolean followed) {
		this.middle = middle;
		this.followed = followed;
	}

	/** The best moment for the two curves, each of which may be null. */
	static PkbKeys of(final PkbCurve color, final PkbCurve size) {
		if (Math.max(keyCount(color), keyCount(size)) <= MOST_KEYS) {
			return new PkbKeys(keyCount(color) == MOST_KEYS ? color.getTime(1)
					: keyCount(size) == MOST_KEYS ? size.getTime(1) : 0.5f, true);
		}
		final Path colorPath = color == null ? null : new Path(color);
		final Path sizePath = size == null ? null : new Path(size);
		float best = 0.5f;
		float leastError = Float.POSITIVE_INFINITY;
		for (final PkbCurve curve : new PkbCurve[] { color, size }) {
			for (int i = 0; i < keyCount(curve); i++) {
				final float time = curve.getTime(i);
				if ((time <= 0) || (time >= 1)) {
					continue;
				}
				final float error = Math.max(colorPath == null ? 0 : colorPath.error(time),
						sizePath == null ? 0 : sizePath.error(time));
				if (error < leastError) {
					leastError = error;
					best = time;
				}
			}
		}
		return new PkbKeys(best, leastError <= LARGEST_ERROR);
	}

	/** The best moment for the tables. */
	static PkbKeys of(final PkbTable... tables) {
		float best = 0.5f;
		float leastError = Float.POSITIVE_INFINITY;
		for (final float middle : times(tables)) {
			if ((middle <= 0) || (middle >= 1)) {
				continue;
			}
			float error = 0;
			for (int i = 0; (i < tables.length) && (error < leastError); i++) {
				error = Math.max(error, error(tables[i], middle));
			}
			if (error < leastError) {
				leastError = error;
				best = middle;
			}
		}
		return new PkbKeys(best, leastError <= LARGEST_ERROR);
	}

	/** All moments of the tables, and even ones. */
	private static float[] times(final PkbTable... tables) {
		int count = PkbTable.MOMENTS;
		for (final PkbTable table : tables) {
			count += table.course.getMomentCount();
		}
		final float[] times = new float[count];
		for (int i = 0; i < PkbTable.MOMENTS; i++) {
			times[i] = i / (float) (PkbTable.MOMENTS - 1);
		}
		for (final PkbTable table : tables) {
			for (int i = 0; i < table.course.getMomentCount(); i++) {
				times[--count] = table.course.getTime(i);
			}
		}
		return times;
	}

	private static int keyCount(final PkbCurve curve) {
		return curve == null ? 0 : curve.getKeyCount();
	}

	/** The greatest distance from the lines that meet at the moment, as a share of the largest value. */
	private static float error(final PkbTable table, final float middle) {
		float greatest = 0;
		float largest = 0;
		for (final float time : times(table)) {
			final boolean early = time < middle;
			final float from = early ? 0 : middle;
			final float to = early ? middle : 1;
			for (int lane = 0; lane < table.getLaneCount(); lane++) {
				final float start = table.course.at(from, lane);
				final float line = start + ((table.course.at(to, lane) - start) * ((time - from) / (to - from)));
				final float value = table.course.at(time, lane);
				greatest = Math.max(greatest, Math.abs(value - line));
				largest = Math.max(largest, Math.abs(value));
			}
		}
		return Math.max(table.error, largest == 0 ? 0 : greatest / largest);
	}

	/** A curve at many moments of a life, among them those of its keys. */
	private static final class Path {
		private final PkbCurve curve;
		private final float[] times;
		private final PkbValue[] values;
		private final float range;

		private Path(final PkbCurve curve) {
			this.curve = curve;
			this.times = new float[STEPS + 1 + curve.getKeyCount()];
			for (int i = 0; i <= STEPS; i++) {
				this.times[i] = i / (float) STEPS;
			}
			for (int i = 0; i < curve.getKeyCount(); i++) {
				this.times[STEPS + 1 + i] = Math.min(Math.max(curve.getTime(i), 0), 1);
			}
			Arrays.sort(this.times);
			this.values = new PkbValue[this.times.length];
			float least = Float.POSITIVE_INFINITY;
			float largest = Float.NEGATIVE_INFINITY;
			for (int i = 0; i < this.values.length; i++) {
				this.values[i] = at(this.times[i]);
				for (int lane = 0; lane < curve.getComponentCount(); lane++) {
					least = Math.min(least, this.values[i].getFloat(lane));
					largest = Math.max(largest, this.values[i].getFloat(lane));
				}
			}
			this.range = largest - least;
		}

		private PkbValue at(final float time) {
			final PkbValue value = new PkbValue().reset(PkbValue.floatBank(this.curve.getComponentCount()));
			this.curve.sample(time, value);
			return value;
		}

		/** The greatest distance from the lines that meet at the moment, as a share of the range. */
		private float error(final float middle) {
			if (this.range == 0) {
				return 0;
			}
			final PkbValue first = this.values[0];
			final PkbValue between = at(middle);
			final PkbValue last = this.values[this.values.length - 1];
			float greatest = 0;
			for (int i = 0; i < this.times.length; i++) {
				final boolean early = this.times[i] < middle;
				final PkbValue from = early ? first : between;
				final PkbValue to = early ? between : last;
				final float share = early ? this.times[i] / middle : (this.times[i] - middle) / (1 - middle);
				for (int lane = 0; lane < this.curve.getComponentCount(); lane++) {
					final float line = from.getFloat(lane) + ((to.getFloat(lane) - from.getFloat(lane)) * share);
					greatest = Math.max(greatest, Math.abs(this.values[i].getFloat(lane) - line));
				}
			}
			return greatest / this.range;
		}
	}
}

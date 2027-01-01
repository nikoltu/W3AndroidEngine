package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Arrays;
import java.util.Locale;
import java.util.TreeSet;

import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;

/** What several particles have of a value over their life, as one course and a factor for each particle. */
final class PkbTable {
	/** At how many moments of a life the table has the value. */
	static final int MOMENTS = 16;
	/** The value is looked at after so many even steps, of which the moments and the middles between them are some. */
	static final int STEPS = 4 * (MOMENTS - 1);
	/** As many as a table has at most, where {@link #MOMENTS} leave it {@link #TOO_FAR} off. */
	private static final int MOST_MOMENTS = 2 * MOMENTS;
	private static final float TOO_FAR = 0.2f;
	/** A table of even moments may be so far off, as a share of the largest value, before better ones are looked for. */
	private static final float ENOUGH = 0.05f;
	private static final float JUST_BEFORE = 1e-3f;
	/** Factors nearer to each other are the same. */
	private static final float LEAST_SPREAD = 0.01f;

	final ParticleLook.Course course;
	private final int laneCount;
	/** The greatest distance from what the table gives, as a share of the largest value. */
	final float error;
	/** What it would be if all particles had the same. */
	final float errorWithoutFactors;

	/**
	 * @param particles for each particle the lanes at each moment
	 * @param times     where in the life the moments are; null for even steps
	 * @param looked    where the first particle was looked at besides
	 * @param seen      the lanes it had there
	 */
	private PkbTable(final float[] times, final float[][][] particles, final float[] looked, final float[][] seen) {
		final int laneCount = particles[0][0].length;
		this.laneCount = laneCount;
		final float[][] mean = new float[particles[0].length][laneCount];
		float largest = 0;
		for (final float[][] particle : particles) {
			for (int i = 0; i < mean.length; i++) {
				for (int lane = 0; lane < laneCount; lane++) {
					mean[i][lane] += particle[i][lane] / particles.length;
					largest = Math.max(largest, Math.abs(particle[i][lane]));
				}
			}
		}
		final float[] factors = new float[particles.length];
		float distance = 0;
		float distanceFromMean = 0;
		for (int i = 0; i < factors.length; i++) {
			factors[i] = factor(particles[i], mean);
			distance = Math.max(distance, distance(particles[i], mean, factors[i]));
			distanceFromMean = Math.max(distanceFromMean, distance(particles[i], mean, 1));
		}
		float lowest = factors[0];
		float highest = factors[0];
		for (final float factor : factors) {
			lowest = Math.min(lowest, factor);
			highest = Math.max(highest, factor);
		}
		if ((highest - lowest) < LEAST_SPREAD) {
			lowest = 1;
			highest = 1;
		}
		this.course = new ParticleLook.Course(times, mean, lowest, highest);
		for (int i = 0; i < seen.length; i++) {
			for (int lane = 0; lane < laneCount; lane++) {
				largest = Math.max(largest, Math.abs(seen[i][lane]));
				distance = Math.max(distance,
						Math.abs(seen[i][lane] - (factors[0] * this.course.at(looked[i], lane))));
			}
		}
		this.error = largest == 0 ? 0 : distance / largest;
		this.errorWithoutFactors = largest == 0 ? 0 : Math.max(distanceFromMean, distance) / largest;
	}

	/** The factor that brings the mean nearest to the values. */
	private static float factor(final float[][] values, final float[][] mean) {
		double product = 0;
		double square = 0;
		for (int i = 0; i < mean.length; i++) {
			for (int lane = 0; lane < mean[i].length; lane++) {
				product += (double) values[i][lane] * mean[i][lane];
				square += (double) mean[i][lane] * mean[i][lane];
			}
		}
		return square == 0 ? 1 : (float) (product / square);
	}

	private static float distance(final float[][] values, final float[][] mean, final float factor) {
		float distance = 0;
		for (int i = 0; i < mean.length; i++) {
			for (int lane = 0; lane < mean[i].length; lane++) {
				distance = Math.max(distance, Math.abs(values[i][lane] - (factor * mean[i][lane])));
			}
		}
		return distance;
	}

	/** Some lanes of a value that is known. */
	static PkbTable of(final PkbInput input, final int firstLane, final int laneCount) {
		return new PkbTable(input.getTimes(), input.getMoments(firstLane, laneCount), input.getLookedTimes(),
				input.getLooked(firstLane, laneCount));
	}

	/** Like {@link #of(PkbInput, int, int)} for each particle that was looked at, the first one first. */
	static PkbTable[] ofEach(final PkbInput input, final int firstLane, final int laneCount) {
		final float[][][] particles = input.getMoments(firstLane, laneCount);
		final PkbTable[] tables = new PkbTable[particles.length];
		for (int i = 0; i < tables.length; i++) {
			tables[i] = new PkbTable(input.getTimes(), new float[][][] { particles[i] },
					i == 0 ? input.getLookedTimes() : new float[0],
					i == 0 ? input.getLooked(firstLane, laneCount) : new float[0][]);
		}
		return tables;
	}

	static ParticleLook.Course[] courses(final PkbTable[] tables) {
		final ParticleLook.Course[] courses = new ParticleLook.Course[tables.length];
		for (int i = 0; i < courses.length; i++) {
			courses[i] = tables[i].course;
		}
		return courses;
	}

	/**
	 * The moments between which straight lines follow the values best; null when even ones do.
	 *
	 * @param times  where the values are, rising from 0 to 1
	 * @param values the lanes there; the first three lanes are of one scale and so are the others
	 */
	static float[] findMoments(final float[] times, final float[][] values) {
		final float[] scale = new float[values[0].length];
		for (final float[] value : values) {
			for (int lane = 0; lane < scale.length; lane++) {
				final int first = (lane / 3) * 3;
				scale[first] = Math.max(scale[first], Math.abs(value[lane]));
			}
		}
		for (int lane = 0; lane < scale.length; lane++) {
			scale[lane] = scale[(lane / 3) * 3];
		}
		final int[] best = new int[MOST_MOMENTS];
		final float[] even = new float[MOMENTS];
		for (int i = 0; i < MOMENTS; i++) {
			even[i] = i / (float) (MOMENTS - 1);
			while ((best[i] < (times.length - 1)) && (times[best[i]] < (even[i] - 1e-4f))) {
				best[i]++;
			}
		}
		final float evenError = distance(times, values, scale, best, MOMENTS, null);
		if ((evenError <= ENOUGH) || (times.length < MOMENTS)) {
			return null;
		}
		best[0] = 0;
		best[1] = times.length - 1;
		final int[] farthest = new int[1];
		int count = 2;
		float error = distance(times, values, scale, best, count, farthest);
		while ((count < (error > TOO_FAR ? MOST_MOMENTS : MOMENTS)) && (error > 0)) {
			int place = count++;
			for (; best[place - 1] > farthest[0]; place--) {
				best[place] = best[place - 1];
			}
			best[place] = farthest[0];
			error = distance(times, values, scale, best, count, farthest);
		}
		if (error >= evenError) {
			return null;
		}
		final float[] found = new float[count];
		for (int i = 0; i < count; i++) {
			found[i] = times[best[i]];
		}
		return found;
	}

	/** The greatest distance from the lines between some of the values, each lane in its scale. */
	private static float distance(final float[] times, final float[][] values, final float[] scale,
			final int[] chosen, final int count, final int[] farthest) {
		float greatest = 0;
		int next = 1;
		for (int i = 0; i < times.length; i++) {
			while ((next < (count - 1)) && (chosen[next] < i)) {
				next++;
			}
			final float from = times[chosen[next - 1]];
			final float share = (times[i] - from) / (times[chosen[next]] - from);
			for (int lane = 0; lane < scale.length; lane++) {
				final float start = values[chosen[next - 1]][lane];
				final float line = start + ((values[chosen[next]][lane] - start) * share);
				final float distance = scale[lane] == 0 ? 0 : Math.abs(values[i][lane] - line) / scale[lane];
				if (distance > greatest) {
					greatest = distance;
					if (farthest != null) {
						farthest[0] = i;
					}
				}
			}
		}
		return greatest;
	}

	/** Some lanes of a curve, or of its start only. */
	static PkbTable of(final PkbCurve curve, final int firstLane, final int laneCount, final boolean onlyStart) {
		if (onlyStart) {
			return of(new float[][][] { { sample(curve, 0, firstLane, laneCount) } });
		}
		final TreeSet<Float> looked = new TreeSet<>();
		for (int i = 0; i <= STEPS; i++) {
			looked.add(i / (float) STEPS);
		}
		for (int i = 0; i < curve.getKeyCount(); i++) {
			// two keys at one time are a jump
			for (final float time : new float[] { curve.getTime(i) - JUST_BEFORE, curve.getTime(i) }) {
				if ((time > 0) && (time < 1)) {
					looked.add(time);
				}
			}
		}
		final float[] lookedTimes = new float[looked.size()];
		int count = 0;
		for (final float time : looked) {
			lookedTimes[count++] = time;
		}
		final float[][] seen = sample(curve, lookedTimes, firstLane, laneCount);
		final float[] times = findMoments(lookedTimes, seen);
		final float[] moments = times != null ? times : new float[MOMENTS];
		for (int i = 0; (times == null) && (i < MOMENTS); i++) {
			moments[i] = i / (float) (MOMENTS - 1);
		}
		return new PkbTable(times, new float[][][] { sample(curve, moments, firstLane, laneCount) }, lookedTimes, seen);
	}

	private static float[][] sample(final PkbCurve curve, final float[] times, final int firstLane,
			final int laneCount) {
		final float[][] values = new float[times.length][];
		for (int i = 0; i < values.length; i++) {
			values[i] = sample(curve, times[i], firstLane, laneCount);
		}
		return values;
	}

	/** For each particle the lanes at each moment. */
	static PkbTable of(final float[][][] particles) {
		return new PkbTable(null, particles, new float[0], new float[0][]);
	}

	static PkbTable constant(final float value, final int laneCount) {
		final float[] lanes = new float[laneCount];
		Arrays.fill(lanes, value);
		return of(new float[][][] { { lanes } });
	}

	private static float[] sample(final PkbCurve curve, final float time, final int firstLane, final int laneCount) {
		final PkbValue value = new PkbValue().reset(PkbValue.floatBank(curve.getComponentCount()));
		curve.sample(time, value);
		return lanes(value, firstLane, laneCount);
	}

	/** Lanes that the value has not are like its first one, but an alpha is 1. */
	static float[] lanes(final PkbValue value, final int firstLane, final int laneCount) {
		final float[] lanes = new float[laneCount];
		for (int i = 0; i < laneCount; i++) {
			final int lane = firstLane + i;
			lanes[i] = lane < value.getLaneCount() ? value.getFloat(lane) : lane == 3 ? 1 : value.getFloat(0);
		}
		return lanes;
	}

	int getLaneCount() {
		return this.laneCount;
	}

	boolean differsByParticle() {
		return this.course.getLowest() != this.course.getHighest();
	}

	/** For notes: what the factors of the particles span, and how far the values are from the course and the factors. */
	String describe(final String name) {
		return String.format(Locale.ROOT, "%s error %.2f (%.2f without factors of %.2f to %.2f)", name, this.error,
				this.errorWithoutFactors, this.course.getLowest(), this.course.getHighest());
	}
}

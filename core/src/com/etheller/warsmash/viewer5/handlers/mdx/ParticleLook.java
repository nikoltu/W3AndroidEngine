package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * The size and the color of the particles of an effect layer over their life, for all emitters that show the layer.
 * The values are given at some moments, which may be even steps, from birth to death, or once when they stay; each
 * particle has its own factors.
 */
public final class ParticleLook {
	/** One value of some lanes over the life. */
	public static final class Course {
		/** Rising from 0 to 1; null when they are even. */
		private final float[] times;
		private final float[][] values;
		private final float lowest;
		private final float highest;

		/** @param lowest each particle has the values times a factor between this and the next */
		public Course(final float[][] values, final float lowest, final float highest) {
			this(null, values, lowest, highest);
		}

		/** @param times where in the life the values are; null for even steps */
		public Course(final float[] times, final float[][] values, final float lowest, final float highest) {
			this.times = times;
			this.values = values;
			this.lowest = lowest;
			this.highest = highest;
		}

		/** Writes the values of some lanes times as many factors and another one. */
		void write(final float age, final float factor, final float[] factors, final float[] out, final int offset,
				final int lanes) {
			final float[] start;
			final float[] end;
			final float share;
			if (this.values.length == 1) {
				start = this.values[0];
				end = start;
				share = 0;
			}
			else if (this.times != null) {
				final int next = next(age);
				start = this.values[next - 1];
				end = this.values[next];
				share = (age - this.times[next - 1]) / (this.times[next] - this.times[next - 1]);
			}
			else {
				final float place = age * (this.values.length - 1);
				final int from = Math.min((int) place, this.values.length - 1);
				start = this.values[from];
				end = this.values[Math.min(from + 1, this.values.length - 1)];
				share = place - from;
			}
			for (int i = 0; i < lanes; i++) {
				out[offset + i] = (start[i] + ((end[i] - start[i]) * share)) * factor * factors[i];
			}
		}

		private int next(final float age) {
			int next = 1;
			while ((next < (this.times.length - 1)) && (this.times[next] < age)) {
				next++;
			}
			return next;
		}

		public float at(final float age, final int lane) {
			if (this.values.length == 1) {
				return this.values[0][lane];
			}
			if (this.times != null) {
				final int next = next(age);
				final float before = this.values[next - 1][lane];
				return before + ((this.values[next][lane] - before)
						* ((age - this.times[next - 1]) / (this.times[next] - this.times[next - 1])));
			}
			final float place = age * (this.values.length - 1);
			final int from = Math.min((int) place, this.values.length - 1);
			final float start = this.values[from][lane];
			return start + ((this.values[Math.min(from + 1, this.values.length - 1)][lane] - start) * (place - from));
		}

		void write(final DataOutputStream out) throws IOException {
			writeFloats(this.times, out);
			writeRows(this.values, out);
			out.writeFloat(this.lowest);
			out.writeFloat(this.highest);
		}

		static Course read(final DataInputStream in) throws IOException {
			return new Course(readFloats(in), readRows(in), in.readFloat(), in.readFloat());
		}

		public int getMomentCount() {
			return this.values.length;
		}

		public float getTime(final int moment) {
			return this.times != null ? this.times[moment]
					: this.values.length == 1 ? 0 : moment / (float) (this.values.length - 1);
		}

		public float getLowest() {
			return this.lowest;
		}

		public float getHighest() {
			return this.highest;
		}

		float factor(final float chance) {
			return this.lowest + ((this.highest - this.lowest) * chance);
		}
	}

	/** How often a flicker changes; effects of the game are made for some such number of steps. */
	private static final int STEPS_A_SECOND = 30;

	private final Course size;
	private final Course color;
	private final Course alpha;
	/** Whether each particle has another factor at each step of its life, and not one for all of it. */
	private final boolean sizeFlickers;
	private final boolean colorFlickers;
	/**
	 * For particles that live as long as the effect: how long it takes them to come to what they stay at, and to go
	 * when the effect stops. The courses then go over both, one after the other.
	 */
	private final float startSeconds;
	private final float stopSeconds;
	/** Null when all particles have the color and the alpha but for their factors; else each has one of these. */
	private final Course[] colors;
	private final Course[] alphas;

	/** @param size half the width and half the height */
	public ParticleLook(final Course size, final Course color, final Course alpha) {
		this(size, color, alpha, false, false);
	}

	public ParticleLook(final Course size, final Course color, final Course alpha, final boolean sizeFlickers,
			final boolean colorFlickers) {
		this(size, color, alpha, sizeFlickers, colorFlickers, 0, 0);
	}

	public ParticleLook(final Course size, final Course color, final Course alpha, final boolean sizeFlickers,
			final boolean colorFlickers, final float startSeconds, final float stopSeconds) {
		this(size, color, alpha, sizeFlickers, colorFlickers, startSeconds, stopSeconds, null, null);
	}

	/**
	 * @param colors in place of the color, of which each particle has one; null when they do not differ so
	 * @param alphas those that go with them
	 */
	public ParticleLook(final Course size, final Course color, final Course alpha, final boolean sizeFlickers,
			final boolean colorFlickers, final float startSeconds, final float stopSeconds, final Course[] colors,
			final Course[] alphas) {
		this.colors = colors;
		this.alphas = alphas;
		this.startSeconds = startSeconds;
		this.stopSeconds = stopSeconds;
		this.sizeFlickers = sizeFlickers;
		this.colorFlickers = colorFlickers;
		this.size = size;
		this.color = color;
		this.alpha = alpha;
	}

	/** Whether the courses go over the start and the stop of the effect. */
	public boolean isOfEffect() {
		return (this.startSeconds + this.stopSeconds) > 0;
	}

	public float getStartSeconds() {
		return this.startSeconds;
	}

	public float getStopSeconds() {
		return this.stopSeconds;
	}

	/**
	 * The place in the courses of a particle that lives as long as the effect.
	 *
	 * @param seconds     since it was born
	 * @param stopSeconds since the effect stopped, negative before
	 */
	float ageOfEffect(final float seconds, final float stopSeconds) {
		return stopSeconds < 0 ? Math.min(seconds, this.startSeconds) / (this.startSeconds + this.stopSeconds)
				: Math.min((this.startSeconds + stopSeconds) / (this.startSeconds + this.stopSeconds), 1);
	}

	/** @param seconds since the particle was born */
	float sizeFactor(final float chance, final float seconds) {
		return this.size.factor(this.sizeFlickers ? flicker(chance, seconds) : chance);
	}

	/** Another number from 0 to 1 at each step, always the same for the same particle and step. */
	private static float flicker(final float chance, final float seconds) {
		int bits = Float.floatToRawIntBits(chance) + ((int) (seconds * STEPS_A_SECOND) * 0x9E3779B9);
		bits = (bits ^ (bits >>> 16)) * 0x85EBCA6B;
		bits = (bits ^ (bits >>> 13)) * 0xC2B2AE35;
		return ((bits ^ (bits >>> 16)) >>> 8) / (float) (1 << 24);
	}

	public Course getSize() {
		return this.size;
	}

	public Course getColor() {
		return this.color;
	}

	public Course getAlpha() {
		return this.alpha;
	}

	public void write(final DataOutputStream out) throws IOException {
		this.size.write(out);
		this.color.write(out);
		this.alpha.write(out);
		out.writeBoolean(this.sizeFlickers);
		out.writeBoolean(this.colorFlickers);
		out.writeFloat(this.startSeconds);
		out.writeFloat(this.stopSeconds);
		out.writeInt(this.colors == null ? 0 : this.colors.length);
		for (int i = 0; (this.colors != null) && (i < this.colors.length); i++) {
			this.colors[i].write(out);
			this.alphas[i].write(out);
		}
	}

	public static ParticleLook read(final DataInputStream in) throws IOException {
		final Course size = Course.read(in);
		final Course color = Course.read(in);
		final Course alpha = Course.read(in);
		final boolean sizeFlickers = in.readBoolean();
		final boolean colorFlickers = in.readBoolean();
		final float startSeconds = in.readFloat();
		final float stopSeconds = in.readFloat();
		final int count = in.readInt();
		final Course[] colors = count == 0 ? null : new Course[count];
		final Course[] alphas = count == 0 ? null : new Course[count];
		for (int i = 0; i < count; i++) {
			colors[i] = Course.read(in);
			alphas[i] = Course.read(in);
		}
		return new ParticleLook(size, color, alpha, sizeFlickers, colorFlickers, startSeconds, stopSeconds, colors,
				alphas);
	}

	/** Writes numbers, or that there are none. */
	public static void writeFloats(final float[] values, final DataOutputStream out) throws IOException {
		out.writeInt(values == null ? -1 : values.length);
		for (int i = 0; (values != null) && (i < values.length); i++) {
			out.writeFloat(values[i]);
		}
	}

	public static float[] readFloats(final DataInputStream in) throws IOException {
		final int count = in.readInt();
		if (count < 0) {
			return null;
		}
		final float[] values = new float[count];
		for (int i = 0; i < count; i++) {
			values[i] = in.readFloat();
		}
		return values;
	}

	public static void writeRows(final float[][] rows, final DataOutputStream out) throws IOException {
		out.writeInt(rows == null ? -1 : rows.length);
		for (int i = 0; (rows != null) && (i < rows.length); i++) {
			writeFloats(rows[i], out);
		}
	}

	public static float[][] readRows(final DataInputStream in) throws IOException {
		final int count = in.readInt();
		if (count < 0) {
			return null;
		}
		final float[][] rows = new float[count][];
		for (int i = 0; i < count; i++) {
			rows[i] = readFloats(in);
		}
		return rows;
	}

	/** Writes red, green and blue, and gives the alpha, from 0 to 1. */
	float writeColor(final float age, final float seconds, final float drawn, final float[] tint, final float[] out,
			final int offset) {
		final float chance = this.colorFlickers ? flicker(drawn, seconds) : drawn;
		if (this.colors != null) {
			final int choice = Math.min((int) (chance * this.colors.length), this.colors.length - 1);
			this.colors[choice].write(age, 1, tint, out, offset, 3);
			return Math.min(Math.max(this.alphas[choice].at(age, 0) * tint[3], 0), 1);
		}
		this.color.write(age, this.color.factor(chance), tint, out, offset, 3);
		return Math.min(Math.max(this.alpha.at(age, 0) * this.alpha.factor(chance) * tint[3], 0), 1);
	}
}

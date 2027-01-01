package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;

/**
 * Axes that differ by particle: each one draws a direction between two angles from a pole, and a length. That is a cone
 * for directions round their mean, but also its shell, a ring or a ball when they go all round.
 */
public final class AxisSpread {
	private static final int LEAST_FOR_A_RING = 5;
	private static final float SHORTEST = 1e-6f;

	private final Vector3 pole = new Vector3();
	private final Vector3 across = new Vector3();
	private final Vector3 other = new Vector3();
	/** The cosines of the two angles. */
	private final float lowest;
	private final float highest;
	private final ParticleLook.Course length;

	/**
	 * @param seen   the axes of some particles when they are born, whose lengths do not count here
	 * @param length of one lane, over the life
	 */
	public AxisSpread(final float[][] seen, final ParticleLook.Course length) {
		this.length = length;
		final Vector3[] directions = new Vector3[seen.length];
		int count = 0;
		for (final float[] axis : seen) {
			final Vector3 direction = new Vector3(axis);
			if (direction.len() > SHORTEST) {
				directions[count++] = direction.nor();
				this.pole.add(direction);
			}
		}
		final Vector3[] found = Arrays.copyOf(directions, count);
		if (this.pole.len() <= (0.01f * count)) {
			this.pole.set(0, 0, 1);
		}
		this.pole.nor();
		float low = 1;
		for (final Vector3 direction : found) {
			low = Math.min(low, direction.dot(this.pole));
		}
		float high = 1;
		for (final Vector3 candidate : new Vector3[] { this.pole.cpy(), new Vector3(0, 0, 1), new Vector3(0, 1, 0),
				new Vector3(1, 0, 0) }) {
			float least = 1;
			float most = -1;
			for (final Vector3 direction : found) {
				least = Math.min(least, direction.dot(candidate));
				most = Math.max(most, direction.dot(candidate));
			}
			// a whole cone hardly shows its innermost directions, so a hollow one has to be much narrower
			if ((most >= least) && (((most - least) * 2) < (high - low)) && isAllRound(found, candidate)) {
				this.pole.set(candidate);
				low = least;
				high = most;
			}
		}
		this.lowest = Math.max(low, -1);
		this.highest = Math.min(high, 1);
		findAcross(this.pole, this.across);
		this.other.set(this.pole).crs(this.across);
	}

	private AxisSpread(final DataInputStream in) throws IOException {
		this.pole.set(ParticleLook.readFloats(in));
		this.lowest = in.readFloat();
		this.highest = in.readFloat();
		this.length = ParticleLook.Course.read(in);
		findAcross(this.pole, this.across);
		this.other.set(this.pole).crs(this.across);
	}

	static AxisSpread read(final DataInputStream in) throws IOException {
		return new AxisSpread(in);
	}

	void write(final DataOutputStream out) throws IOException {
		ParticleLook.writeFloats(new float[] { this.pole.x, this.pole.y, this.pole.z }, out);
		out.writeFloat(this.lowest);
		out.writeFloat(this.highest);
		this.length.write(out);
	}

	/** Whether the directions leave no half of the way round the pole empty. */
	private static boolean isAllRound(final Vector3[] directions, final Vector3 pole) {
		if (directions.length < LEAST_FOR_A_RING) {
			return false;
		}
		final Vector3 across = findAcross(pole, new Vector3());
		final Vector3 other = new Vector3(pole).crs(across);
		final double[] angles = new double[directions.length];
		for (int i = 0; i < angles.length; i++) {
			angles[i] = Math.atan2(directions[i].dot(other), directions[i].dot(across));
		}
		Arrays.sort(angles);
		double gap = (angles[0] + (2 * Math.PI)) - angles[angles.length - 1];
		for (int i = 1; i < angles.length; i++) {
			gap = Math.max(gap, angles[i] - angles[i - 1]);
		}
		return gap < Math.PI;
	}

	/** Any unit vector across a direction. */
	static Vector3 findAcross(final Vector3 direction, final Vector3 out) {
		if (Math.abs(direction.x) <= Math.min(Math.abs(direction.y), Math.abs(direction.z))) {
			out.set(1, 0, 0);
		}
		else if (Math.abs(direction.y) <= Math.abs(direction.z)) {
			out.set(0, 1, 0);
		}
		else {
			out.set(0, 0, 1);
		}
		return out.crs(direction).nor();
	}

	/** The axis at an age, for what the particle drew when it was born, each from 0 to 1. */
	void write(final float age, final float chance, final float turnChance, final float lengthChance,
			final Vector3 out) {
		writeDirection(chance, turnChance, out);
		scale(age, lengthChance, out);
	}

	/** What stays of the axis over the life. */
	void writeDirection(final float chance, final float turnChance, final Vector3 out) {
		final float along = this.lowest + ((this.highest - this.lowest) * chance);
		final float away = (float) Math.sqrt(Math.max(1 - (along * along), 0));
		final float angle = turnChance * MathUtils.PI2;
		out.set(this.pole).scl(along).mulAdd(this.across, away * (float) Math.cos(angle)).mulAdd(this.other,
				away * (float) Math.sin(angle));
	}

	void scale(final float age, final float lengthChance, final Vector3 out) {
		out.scl(this.length.at(age, 0) * this.length.factor(lengthChance));
	}
}

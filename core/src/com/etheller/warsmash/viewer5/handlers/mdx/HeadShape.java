package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/**
 * How the heads of an emitter lie in space, as the renderers of Reforged effect files have it. The vectors are in the
 * space of the effect and may change over the life of a particle: they are given at even steps from birth to death, or
 * once when they stay.
 */
public final class HeadShape {
	public enum Kind {
		/** They face the screen, turned. */
		SCREEN,
		/** The two axes are half the width and half the height. */
		HALF_AXES,
		/** The first axis is the whole height, about which they turn to the viewer. */
		AXIAL,
		/** Like the former, but they reach beyond both ends of the axis by their size, as a ball there would look. */
		SPHEROID,
		/** They reach beyond both ends too, but in a point, which is drawn as three pieces. */
		CAPSULE,
		/**
		 * They lie across the second axis, turned. Their width is across the first one too, if that has a length and is
		 * not parallel, and their height is as many times that of the file as the second axis is long.
		 */
		PLANE
	}

	/** Two directions are parallel when the sine between them is no more. */
	private static final float PARALLEL = 1e-3f;
	/** Of the cosine between the second axis of a plane and the sky, from where on the width is not across the sky. */
	private static final float UPRIGHT = 0.9f;

	private final Kind kind;
	private final float[][] axis0;
	private final float[][] axis1;
	private final float[] axisLengths;
	private final HeadTurn turn;
	/** In place of the axes: those of several particles, one of which each particle takes, or a spread of the first. */
	private final float[][][] choices0;
	private final float[][][] choices1;
	private final AxisSpread spread;

	private HeadShape(final Kind kind, final float[][] axis0, final float[][] axis1, final float[] axisLengths,
			final HeadTurn turn, final float[][][] choices0, final float[][][] choices1, final AxisSpread spread) {
		this.kind = kind;
		this.axis0 = axis0;
		this.axis1 = axis1;
		this.axisLengths = axisLengths;
		this.turn = turn;
		this.choices0 = choices0;
		this.choices1 = choices1;
		this.spread = spread;
	}

	/** Towards the screen. @param turn may be null */
	public static HeadShape turned(final HeadTurn turn) {
		return new HeadShape(Kind.SCREEN, null, null, null, turn, null, null, null);
	}

	/**
	 * @param axis1    only for the kinds that have two
	 * @param turn may be null
	 */
	public static HeadShape of(final Kind kind, final float[][] axis0, final float[][] axis1, final HeadTurn turn) {
		return new HeadShape(kind, axis0, axis1, null, turn, null, null, null);
	}

	/** The first axis is the way each particle flies, with these lengths; a negative one points back. */
	public static HeadShape alongWay(final Kind kind, final float[] axisLengths) {
		return new HeadShape(kind, null, null, axisLengths, null, null, null, null);
	}

	/** For the kinds with one axis, when each particle draws its own. */
	public static HeadShape scattered(final Kind kind, final AxisSpread spread) {
		return new HeadShape(kind, null, null, null, null, null, null, spread);
	}

	/**
	 * For the kinds with two axes, when they differ by particle: they belong together, so each particle takes both of
	 * one of those given.
	 */
	public static HeadShape chosen(final Kind kind, final float[][][] axis0, final float[][][] axis1,
			final HeadTurn turn) {
		return new HeadShape(kind, null, null, null, turn, axis0, axis1, null);
	}

	public void write(final DataOutputStream out) throws IOException {
		out.writeUTF(this.kind.name());
		ParticleLook.writeRows(this.axis0, out);
		ParticleLook.writeRows(this.axis1, out);
		ParticleLook.writeFloats(this.axisLengths, out);
		out.writeBoolean(this.turn != null);
		if (this.turn != null) {
			this.turn.write(out);
		}
		writeChoices(this.choices0, out);
		writeChoices(this.choices1, out);
		out.writeBoolean(this.spread != null);
		if (this.spread != null) {
			this.spread.write(out);
		}
	}

	public static HeadShape read(final DataInputStream in) throws IOException {
		return new HeadShape(Kind.valueOf(in.readUTF()), ParticleLook.readRows(in), ParticleLook.readRows(in),
				ParticleLook.readFloats(in), in.readBoolean() ? HeadTurn.read(in) : null, readChoices(in), readChoices(in),
				in.readBoolean() ? AxisSpread.read(in) : null);
	}

	private static void writeChoices(final float[][][] choices, final DataOutputStream out) throws IOException {
		out.writeInt(choices == null ? -1 : choices.length);
		for (int i = 0; (choices != null) && (i < choices.length); i++) {
			ParticleLook.writeRows(choices[i], out);
		}
	}

	private static float[][][] readChoices(final DataInputStream in) throws IOException {
		final int count = in.readInt();
		if (count < 0) {
			return null;
		}
		final float[][][] choices = new float[count][][];
		for (int i = 0; i < count; i++) {
			choices[i] = ParticleLook.readRows(in);
		}
		return choices;
	}

	/** About half the width times half the height of a head, for comparing. @param size half the width of the file */
	float extent(final float age, final float size) {
		if ((this.kind == Kind.SCREEN) || (this.kind == Kind.PLANE)) {
			return size * size;
		}
		final float first = this.spread != null ? 2 * size : this.axisLengths != null ? Math.abs(at(this.axisLengths, age))
				: length(this.choices0 != null ? this.choices0[0] : this.axis0, age);
		if (this.kind == Kind.HALF_AXES) {
			return first * length(this.choices1 != null ? this.choices1[0] : this.axis1, age);
		}
		return size * (this.kind == Kind.AXIAL ? first / 2 : (first / 2) + size);
	}

	/** Of an axis that is not known as one, the length is 0. */
	private static float length(final float[][] axis, final float age) {
		if (axis == null) {
			return 0;
		}
		final float[] nearest = axis[Math.round(age * (axis.length - 1))];
		return (float) Math.sqrt((nearest[0] * nearest[0]) + (nearest[1] * nearest[1]) + (nearest[2] * nearest[2]));
	}

	/** Whether the particles draw their axes. */
	boolean drawsAxes() {
		return (this.spread != null) || (this.choices0 != null);
	}

	public Kind getKind() {
		return this.kind;
	}

	public boolean followsWay() {
		return this.axisLengths != null;
	}

	/** What a particle needs beside its shape. The vectors are used up by the call. */
	static final class Pose {
		/** Whether the velocity is told in the space of the effect too. */
		boolean velocityInSpace;
		/** What the particle drew when it was born, from 0 to 1. */
		float chance;
		float otherChance;
		float axisChance;
		float axisTurnChance;
		float axisLengthChance;
		final Quaternion spaceRotation = new Quaternion();
		/** The particle, for what it has of its head from the picture before; or null. */
		Particle2 particle;
		/** Of which shape {@link HeadShape#begin} told what the next ones know for all heads. */
		private HeadShape begun;
		private final Vector3 sideOfSpace = new Vector3();
		private final Vector3 frontOfSpace = new Vector3();
		private final Vector3 topOfSpace = new Vector3();
		private final Vector3 restingFirst = new Vector3();
		private final Vector3 restingSecond = new Vector3();
		/** The space's unit vectors to the right and up of the screen. */
		final Vector3 right = new Vector3();
		final Vector3 up = new Vector3();
		final Vector3 velocity = new Vector3();
		/** From the eye to the particle. */
		final Vector3 view = new Vector3();
		private final Vector3 first = new Vector3();
		private final Vector3 second = new Vector3();
		private final Vector3 across = new Vector3();
		private final Vector3 width = new Vector3();
		private final Vector3 height = new Vector3();

		/** The first axis of the head written last. */
		Vector3 getAxis() {
			return this.first;
		}
	}

	/** To be called before the heads of an emitter: finds what the rotation of the space makes of them all. */
	void begin(final Pose pose) {
		pose.begun = this;
		pose.spaceRotation.transform(pose.sideOfSpace.set(1, 0, 0));
		pose.spaceRotation.transform(pose.frontOfSpace.set(0, 1, 0));
		pose.spaceRotation.transform(pose.topOfSpace.set(0, 0, 1));
		if (rests(this.axis0)) {
			rotate(pose, pose.restingFirst.set(this.axis0[0]));
		}
		if (rests(this.axis1)) {
			rotate(pose, pose.restingSecond.set(this.axis1[0]));
		}
	}

	private static boolean rests(final float[][] axis) {
		return (axis != null) && (axis.length == 1);
	}

	private static Vector3 rotate(final Pose pose, final Vector3 vector) {
		final Vector3 side = pose.sideOfSpace;
		final Vector3 front = pose.frontOfSpace;
		final Vector3 top = pose.topOfSpace;
		return vector.set((side.x * vector.x) + (front.x * vector.y) + (top.x * vector.z),
				(side.y * vector.x) + (front.y * vector.y) + (top.y * vector.z),
				(side.z * vector.x) + (front.z * vector.y) + (top.z * vector.z));
	}

	private void writeSpread(final Pose pose, final float age, final Vector3 axis) {
		final Particle2 particle = pose.particle;
		if (particle == null) {
			this.spread.write(age, pose.axisChance, pose.axisTurnChance, pose.axisLengthChance, axis);
			return;
		}
		if (!particle.directionKnown) {
			this.spread.writeDirection(pose.axisChance, pose.axisTurnChance, axis);
			particle.directionKnown = true;
			particle.directionX = axis.x;
			particle.directionY = axis.y;
			particle.directionZ = axis.z;
		}
		axis.set(particle.directionX, particle.directionY, particle.directionZ);
		this.spread.scale(age, pose.axisLengthChance, axis);
	}

	/**
	 * Writes half the width and half the height of a head, three numbers each; for a capsule the height is that of one
	 * of its points, and {@link Pose#getAxis} what lies between them.
	 *
	 * @param age    the share of its life that is over
	 * @param size   half the width of the file
	 * @param sizeUp half the height, for the kinds that have both from the file
	 */
	void write(final Pose pose, final float age, final float size, final float sizeUp, final float[] out, final int offset) {
		final Vector3 width = pose.width;
		final Vector3 height = pose.height;
		final Vector3 axis = pose.first;
		if (pose.begun != this) {
			begin(pose);
			// by itself, and the next one may have another space
			pose.begun = null;
		}
		if (this.axisLengths != null) {
			axis.set(pose.velocity);
			if (pose.velocityInSpace) {
				rotate(pose, axis);
			}
			axis.nor().scl(at(this.axisLengths, age));
		}
		else if (this.spread != null) {
			writeSpread(pose, age, axis);
			rotate(pose, axis);
		}
		else if (rests(this.axis0)) {
			axis.set(pose.restingFirst);
		}
		else if ((this.axis0 != null) || (this.choices0 != null)) {
			at(choice(this.axis0, this.choices0, pose), age, pose, axis);
		}
		switch (this.kind) {
		case SCREEN:
			width.set(pose.right);
			height.set(pose.up);
			if (this.turn != null) {
				turn(width, height, angle(pose, age), 1, pose.particle);
			}
			width.scl(size);
			height.scl(sizeUp);
			break;
		case HALF_AXES:
			width.set(axis);
			second(pose, age, height);
			break;
		case AXIAL:
			acrossOr(width.set(pose.view), axis, pose.right).scl(size);
			height.set(axis).scl(0.5f);
			break;
		case SPHEROID:
			if (axis.isZero()) {
				width.setZero();
				height.setZero();
				break;
			}
			pose.view.nor();
			acrossOr(width.set(axis), pose.view, pose.right).scl(size);
			height.set(pose.view).crs(width).mulAdd(axis, 0.5f);
			break;
		case CAPSULE:
			pose.view.nor();
			acrossOr(width.set(axis), pose.view, pose.right).scl(size);
			height.set(pose.view).crs(width);
			break;
		case PLANE: {
			final Vector3 normal = second(pose, age, pose.second);
			pose.across.set(pose.topOfSpace);
			if (Math.abs(normal.dot(pose.across)) > (UPRIGHT * normal.len())) {
				pose.across.set(pose.sideOfSpace);
			}
			acrossOr(width.set(axis), normal, pose.across.crs(normal).scl(-1).nor());
			height.set(normal).crs(width);
			if (this.turn != null) {
				turn(width, height, angle(pose, age), -1, pose.particle);
			}
			width.scl(size);
			height.scl(sizeUp);
			break;
		}
		default:
			throw new IllegalStateException(this.kind.name());
		}
		out[offset + 0] = width.x;
		out[offset + 1] = width.y;
		out[offset + 2] = width.z;
		out[offset + 3] = height.x;
		out[offset + 4] = height.y;
		out[offset + 5] = height.z;
	}

	private Vector3 second(final Pose pose, final float age, final Vector3 out) {
		return rests(this.axis1) ? out.set(pose.restingSecond)
				: at(choice(this.axis1, this.choices1, pose), age, pose, out);
	}

	private static float[][] choice(final float[][] axis, final float[][][] choices, final Pose pose) {
		return choices == null ? axis : choices[Math.min((int) (pose.axisChance * choices.length), choices.length - 1)];
	}

	/** Makes the first vector the unit vector across it and the other; the third one when they are parallel. */
	private static Vector3 acrossOr(final Vector3 vector, final Vector3 other, final Vector3 instead) {
		final float lengths = vector.len2() * other.len2();
		vector.crs(other);
		return vector.len2() <= (lengths * PARALLEL * PARALLEL) ? vector.set(instead) : vector.nor();
	}

	private float angle(final Pose pose, final float age) {
		return this.turn.at(age, pose.chance, pose.otherChance);
	}

	/** @param way 1 or -1 */
	private static void turn(final Vector3 width, final Vector3 height, final float angle, final float way,
			final Particle2 particle) {
		if (angle == 0) {
			return;
		}
		final float cos;
		final float sin;
		if (particle == null) {
			cos = (float) Math.cos(angle);
			sin = (float) Math.sin(angle) * way;
		}
		else {
			if (particle.turnAngle != angle) {
				particle.turnAngle = angle;
				particle.turnCos = (float) Math.cos(angle);
				particle.turnSin = (float) Math.sin(angle);
			}
			cos = particle.turnCos;
			sin = particle.turnSin * way;
		}
		final float x = width.x;
		final float y = width.y;
		final float z = width.z;
		width.scl(cos).mulAdd(height, sin);
		height.scl(cos).add(-sin * x, -sin * y, -sin * z);
	}

	static float at(final float[] values, final float age) {
		final float place = age * (values.length - 1);
		final int from = Math.min((int) place, values.length - 1);
		final int to = Math.min(from + 1, values.length - 1);
		return values[from] + ((values[to] - values[from]) * (place - from));
	}

	private static Vector3 at(final float[][] values, final float age, final Pose pose, final Vector3 out) {
		final float place = age * (values.length - 1);
		final int from = Math.min((int) place, values.length - 1);
		final float[] start = values[from];
		final float[] end = values[Math.min(from + 1, values.length - 1)];
		final float share = place - from;
		out.set(start[0] + ((end[0] - start[0]) * share), start[1] + ((end[1] - start[1]) * share),
				start[2] + ((end[2] - start[2]) * share));
		return rotate(pose, out);
	}
}

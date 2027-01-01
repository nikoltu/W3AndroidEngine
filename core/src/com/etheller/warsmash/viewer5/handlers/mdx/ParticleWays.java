package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import com.badlogic.gdx.math.Vector3;

/**
 * Where the particles of an effect layer are from birth to death, as the programs of the effect have some of them: each
 * particle takes the way of one, in turn. The places lie at even steps of time, from the middle of the emitter.
 */
public final class ParticleWays {
	static final int LANES = 3;

	/** By particle the places, three numbers each. */
	private final float[][] ways;
	/** What comes to all of them along the axes of the world, however the emitter is turned; or null. */
	private final float[] ofWorld;
	/** The seconds the places are told for, after which they begin anew. */
	private final float seconds;
	/** What comes to the ways of each parent, in turn, while that goes on: by parent the places at even steps; or null. */
	private final float[][] starts;
	/** By parent how long that goes on. */
	private final float[] startSeconds;
	/** Whether the parents are born with the effect, so that its time tells where they are. */
	private final boolean timed;
	/** Whether they turn with the emitter; if not, they lie along the axes of the world. */
	private final boolean turning;
	/** Of the ways: where the last place begins, and how many steps there are in a second; 0 for one place. */
	private final int last;
	private final float stepsPerSecond;

	public ParticleWays(final float[][] ways, final float[] ofWorld, final float seconds, final boolean turning,
			final float[][] starts, final float[] startSeconds, final boolean timed) {
		this.starts = starts;
		this.startSeconds = startSeconds;
		this.timed = timed;
		this.ways = ways;
		this.ofWorld = ofWorld;
		this.seconds = seconds;
		this.turning = turning;
		this.last = ways[0].length - LANES;
		this.stepsPerSecond = this.last == 0 ? 0 : (this.last / LANES) / seconds;
	}

	float[] getWay(final int particle) {
		return this.ways[particle];
	}

	/** Which place a particle has at an age, the share of the way to the next one included. */
	float placeOf(final float age) {
		return this.last == 0 ? 0 : (age <= this.seconds ? age : age % this.seconds) * this.stepsPerSecond;
	}

	/** Where the numbers begin of the step that a place is on. */
	int stepOf(final float place) {
		return Math.max(Math.min((int) place * LANES, this.last - LANES), 0);
	}

	/** Where those of the next one begin. */
	int after(final int step) {
		return Math.min(step + LANES, this.last);
	}

	/** The same places of birth, and that many times the way from there. */
	public ParticleWays withSpeed(final float speed) {
		if (speed == 1) {
			return this;
		}
		final float[][] faster = new float[this.ways.length][];
		for (int i = 0; i < faster.length; i++) {
			faster[i] = withSpeed(this.ways[i], speed);
		}
		return new ParticleWays(faster, this.ofWorld == null ? null : withSpeed(this.ofWorld, speed), this.seconds,
				this.turning, this.starts, this.startSeconds, this.timed);
	}

	private static float[] withSpeed(final float[] way, final float speed) {
		final float[] faster = new float[way.length];
		for (int i = 0; i < way.length; i++) {
			faster[i] = way[i % LANES] + ((way[i] - way[i % LANES]) * speed);
		}
		return faster;
	}

	public int getCount() {
		return this.ways.length;
	}

	public int getStepCount() {
		return (this.ways[0].length / LANES) - 1;
	}

	/** How many numbers it holds. */
	public int getSize() {
		return ((this.ways.length + (this.ofWorld == null ? 0 : 1)) * this.ways[0].length)
				+ (this.starts == null ? 0 : this.starts.length * (this.starts[0].length + 1));
	}

	boolean isTurning() {
		return this.turning;
	}

	boolean isPartlyOfWorld() {
		return this.ofWorld != null;
	}

	/**
	 * Writes what comes to the way of a particle for good.
	 *
	 * @param time seconds since the start of the effect
	 * @param chance from 0 to 1, for parents that are of any age
	 */
	void readStart(final int particle, final float time, final float chance, final Vector3 place, final Vector3 step) {
		if (this.starts == null) {
			place.setZero();
		}
		else {
			final int parent = particle % this.starts.length;
			final float seconds = this.startSeconds[parent];
			read(this.starts[parent], seconds, this.timed ? time : chance * seconds, place, step);
		}
	}

	void readOfWorld(final float age, final Vector3 place, final Vector3 step) {
		read(this.ofWorld, this.seconds, age, place, step);
	}

	private static void read(final float[] way, final float seconds, final float age, final Vector3 place,
			final Vector3 step) {
		final int last = way.length - LANES;
		if (last == 0) {
			place.set(way[0], way[1], way[2]);
			step.setZero();
			return;
		}
		final float at = ((age <= seconds ? age : age % seconds) / seconds) * (last / LANES);
		final int from = Math.min((int) at * LANES, last - LANES);
		final float share = at - (from / LANES);
		step.set(way[from + 3] - way[from], way[from + 4] - way[from + 1], way[from + 5] - way[from + 2]);
		place.set(way[from] + (step.x * share), way[from + 1] + (step.y * share), way[from + 2] + (step.z * share));
	}

	public void write(final DataOutputStream out) throws IOException {
		ParticleLook.writeRows(this.ways, out);
		ParticleLook.writeFloats(this.ofWorld, out);
		out.writeFloat(this.seconds);
		out.writeBoolean(this.turning);
		ParticleLook.writeRows(this.starts, out);
		ParticleLook.writeFloats(this.startSeconds, out);
		out.writeBoolean(this.timed);
	}

	public static ParticleWays read(final DataInputStream in) throws IOException {
		return new ParticleWays(ParticleLook.readRows(in), ParticleLook.readFloats(in), in.readFloat(), in.readBoolean(),
				ParticleLook.readRows(in), ParticleLook.readFloats(in), in.readBoolean());
	}
}

package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** How far heads are turned, in radians: from where each one starts, and over its life. */
public final class HeadTurn {
	private final float lowestStart;
	private final float highestStart;
	private final float lowestSpeed;
	private final float highestSpeed;
	private final float[] course;

	/**
	 * @param lowestStart  each particle starts somewhere between the two
	 * @param lowestSpeed  and turns evenly by something between the next two in its life
	 * @param course       and by this, given at even steps from birth to death, or once when it stays
	 */
	public HeadTurn(final float lowestStart, final float highestStart, final float lowestSpeed,
			final float highestSpeed, final float... course) {
		this.lowestStart = lowestStart;
		this.highestStart = highestStart;
		this.lowestSpeed = lowestSpeed;
		this.highestSpeed = highestSpeed;
		this.course = course;
	}

	void write(final DataOutputStream out) throws IOException {
		ParticleLook.writeFloats(new float[] { this.lowestStart, this.highestStart, this.lowestSpeed, this.highestSpeed },
				out);
		ParticleLook.writeFloats(this.course, out);
	}

	static HeadTurn read(final DataInputStream in) throws IOException {
		final float[] limits = ParticleLook.readFloats(in);
		return new HeadTurn(limits[0], limits[1], limits[2], limits[3], ParticleLook.readFloats(in));
	}

	/** @param chance what the particle drew when it was born, from 0 to 1 */
	float at(final float age, final float chance, final float otherChance) {
		return this.lowestStart + ((this.highestStart - this.lowestStart) * chance)
				+ (age * (this.lowestSpeed + ((this.highestSpeed - this.lowestSpeed) * otherChance)))
				+ HeadShape.at(this.course, age);
	}
}

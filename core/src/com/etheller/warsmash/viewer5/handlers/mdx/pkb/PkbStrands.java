package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;

/**
 * How the ribbons of an effect layer are made: the particles that one parent starts are the points of one, in the order
 * of their birth. It tells when a parent starts them, and where they are for the age the parent has then.
 */
public final class PkbStrands {
	/** Of a point, by the age of the parent: three numbers each for its place at birth and its change over life. */
	public static final int PLACE = 0;
	/** Times the share of the life. */
	public static final int WAY = 3;
	/** Times the square of that. */
	public static final int BEND = 6;
	/** What the flat of the ribbon faces, where that is told. */
	public static final int FACING = 9;
	/** The place in the texture at birth and at death. */
	public static final int TEXTURE = 12;
	/** The number of the picture in the texture at birth and at death. */
	public static final int PICTURE = 14;
	public static final int VALUES = 16;
	/** Of one of the points that start together, besides: how large, bright and opaque it is, against the look. */
	public static final int SIZE = VALUES;
	public static final int BRIGHTNESS = VALUES + 1;
	public static final int ALPHA = VALUES + 2;
	public static final int VALUES_OF_START = VALUES + 3;

	/**
	 * By parent, as they differ, and at even steps through {@link #seconds}; one row when nothing changes. For parents
	 * that live for no time the rows are the points in their order.
	 */
	private final List<float[][]> places = new ArrayList<>();
	/** The time the places are told for; a parent that lives longer begins with them anew. */
	public final float seconds;
	/** Seconds, infinite for parents that live as long as the effect. */
	public final float parentLife;
	/** When a parent starts points: the time, the duration or 0, and how many in all or for each second. */
	private final float[][] starts;
	/** Whether it is for each unit of the way that the effect covers, and not for each second. */
	public final boolean alongWay;
	/** How far the place in the texture moves on with each unit of that way. */
	public final float textureByWay;
	/** Whether the points stay with the model when it moves on. */
	public final boolean follow;

	/** Of the renderer. */
	final int blend;
	/** Whether the flat faces what the points tell, and not the viewer. */
	public final boolean faces;
	/** Whether the ribbon runs along the height of the texture, and not along its width. */
	public final boolean alongHeight;
	/** Whether it runs from the end of the texture to its start. */
	public final boolean reversed;
	/** Whether the points tell their place in the texture; if not, it lies once between each two of them. */
	public final boolean ownTexture;

	PkbStrands(final float[][] places, final float seconds, final float parentLife, final List<PkbBurst> starts,
			final boolean alongWay, final float textureByWay, final boolean follow) {
		this.places.add(places);
		this.seconds = seconds;
		this.parentLife = parentLife;
		this.starts = new float[starts.size()][];
		for (int i = 0; i < this.starts.length; i++) {
			final PkbBurst start = starts.get(i);
			this.starts[i] = new float[] { start.time, start.duration, start.amount };
		}
		this.alongWay = alongWay;
		this.textureByWay = textureByWay;
		this.follow = follow;
		this.blend = PkbRenderer.BLEND_NONE;
		this.faces = false;
		this.alongHeight = false;
		this.reversed = false;
		this.ownTexture = false;
	}

	/** The same for a renderer. */
	PkbStrands(final PkbStrands other, final PkbRenderer renderer) {
		this.places.addAll(other.places);
		this.seconds = other.seconds;
		this.parentLife = other.parentLife;
		this.starts = other.starts;
		this.alongWay = other.alongWay;
		this.textureByWay = other.textureByWay;
		this.follow = other.follow;
		this.blend = renderer.blend;
		this.faces = renderer.billboardMode == PkbRenderer.RIBBON_ACROSS_AXIS;
		this.alongHeight = renderer.rotatesTexture;
		this.reversed = renderer.flipsU != renderer.rotatesTexture;
		this.ownTexture = renderer.ownTexture;
	}

	PkbStrands(final DataInputStream in) throws IOException {
		for (int count = in.readInt(); count > 0; count--) {
			this.places.add(ParticleLook.readRows(in));
		}
		this.seconds = in.readFloat();
		this.parentLife = in.readFloat();
		this.starts = ParticleLook.readRows(in);
		this.alongWay = in.readBoolean();
		this.textureByWay = in.readFloat();
		this.follow = in.readBoolean();
		this.blend = in.readInt();
		this.faces = in.readBoolean();
		this.alongHeight = in.readBoolean();
		this.reversed = in.readBoolean();
		this.ownTexture = in.readBoolean();
	}

	void write(final DataOutputStream out) throws IOException {
		out.writeInt(this.places.size());
		for (final float[][] rows : this.places) {
			ParticleLook.writeRows(rows, out);
		}
		out.writeFloat(this.seconds);
		out.writeFloat(this.parentLife);
		ParticleLook.writeRows(this.starts, out);
		out.writeBoolean(this.alongWay);
		out.writeFloat(this.textureByWay);
		out.writeBoolean(this.follow);
		out.writeInt(this.blend);
		out.writeBoolean(this.faces);
		out.writeBoolean(this.alongHeight);
		out.writeBoolean(this.reversed);
		out.writeBoolean(this.ownTexture);
	}

	/** Adds how the points of another parent lie. */
	void addParent(final PkbStrands other) {
		this.places.addAll(other.places);
	}

	/** How many parents were looked at, that differ. */
	public int getParentCount() {
		return this.places.size();
	}

	/** Whether its points lie otherwise as a parent gets older. */
	public boolean isMoving(final int parent) {
		return this.places.get(parent).length > 1;
	}

	public boolean isOfEndlessParents() {
		return this.parentLife == Float.POSITIVE_INFINITY;
	}

	/** Whether a parent starts all its points at once, as it lives for no time. */
	public boolean isOfOneStart() {
		return this.parentLife == 0;
	}

	/** How many points a parent of {@link #isOfOneStart} starts. */
	public int getStartCount(final int parent) {
		return this.places.get(parent).length;
	}

	/** Writes the {@link #VALUES_OF_START} of one of those points. */
	public void readOfStart(final int parent, final int index, final float[] out) {
		System.arraycopy(this.places.get(parent)[index], 0, out, 0, VALUES_OF_START);
	}

	public boolean adds() {
		return (this.blend == PkbRenderer.BLEND_ADD) || (this.blend == PkbRenderer.BLEND_NO_ALPHA_ADD);
	}

	public boolean isKeyed() {
		return this.blend == PkbRenderer.BLEND_ALPHA_KEY;
	}

	/** Writes the {@link #VALUES} of a point that a parent of some age starts. */
	public void read(final int parent, final float age, final float[] out) {
		final float[][] rows = this.places.get(parent);
		final float place = Math.min(Math.max(age / this.seconds, 0), 1) * (rows.length - 1);
		final int from = Math.min((int) place, rows.length - 1);
		final float[] before = rows[from];
		final float[] after = rows[Math.min(from + 1, rows.length - 1)];
		final float share = place - from;
		for (int i = 0; i < VALUES; i++) {
			out[i] = before[i] + ((after[i] - before[i]) * share);
		}
	}

	/** How many points a parent starts while it goes from one age to another and the effect covers so much way. */
	public float count(final float from, final float to, final float way) {
		float count = 0;
		for (final float[] start : this.starts) {
			if (start[1] == 0) {
				count += (start[0] >= from) && (start[0] < to) ? start[2] : 0;
				continue;
			}
			final float seconds = Math.max(Math.min(to, start[0] + start[1]) - Math.max(from, start[0]), 0);
			count += start[2] * (this.alongWay ? (seconds / (to - from)) * way : seconds);
		}
		return count;
	}
}

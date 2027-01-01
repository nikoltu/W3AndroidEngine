package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.FogSettings;

/**
 * What a picture of shadows was drawn from last: where it was looked at from, and the place, pose and look of every model
 * in it. While all of that is as it was, the picture is not drawn again.
 */
public final class ShadowPicture {
	/** The look of a model that may be another one in the next frame. */
	static final long UNSETTLED = 0;
	private static final int VIEW_FLOATS = 16 + 3 + 8;
	/** The variants of {@link MdxShadowCaster} are less. */
	private static final int VARIANTS = 16;

	private final float[] view = new float[VIEW_FLOATS];
	private int ground;
	private MdxComplexInstance[] models = new MdxComplexInstance[0];
	private long[] poses = new long[0];
	private float[] numbers = new float[0];
	private long[] looks = new long[0];
	private int count;
	private int drawnCount;
	/** Whether the looks are those of the picture; while the poses change they are not asked for. */
	private boolean looksKnown;
	private boolean drawn;
	private boolean same;

	/**
	 * Begins with a frame.
	 *
	 * @param ground another number for each shape of the ground the shadows are laid on
	 */
	void begin(final Matrix4 viewProjection, final Vector3 light, final int ground) {
		this.same = this.drawn && (this.ground == ground);
		this.drawn = false;
		this.ground = ground;
		for (int i = 0; i < 16; i++) {
			put(i, viewProjection.val[i]);
		}
		put(16, light.x);
		put(17, light.y);
		put(18, light.z);
		this.drawnCount = this.count;
		this.count = 0;
	}

	/** The fog of the frame begun; where it is seen from is known by the view. */
	void setFog(final FogSettings fog) {
		put(19, fog.style.ordinal());
		put(20, fog.start);
		put(21, fog.end);
		put(22, fog.density);
		put(23, fog.maxOpacity);
		put(24, fog.heightMin);
		put(25, fog.heightMax);
		put(26, fog.squaredFalloff ? 1 : 0);
	}

	private void put(final int at, final float value) {
		if (this.view[at] != value) {
			this.view[at] = value;
			this.same = false;
		}
	}

	void add(final MdxComplexInstance model, final float number, final int variant) {
		final int at = this.count++;
		if (at == this.models.length) {
			final int size = Math.max(16, at * 2);
			this.models = Arrays.copyOf(this.models, size);
			this.poses = Arrays.copyOf(this.poses, size);
			this.numbers = Arrays.copyOf(this.numbers, size);
			this.looks = Arrays.copyOf(this.looks, size);
		}
		final boolean packed = model.packedBoneTexture() != null;
		final long pose = packed ? (model.packedBoneVersion() * VARIANTS) + variant : 0;
		if (this.same && packed && (at < this.drawnCount) && (this.models[at] == model) && (this.poses[at] == pose)
				&& (this.numbers[at] == number)) {
			return;
		}
		this.same = false;
		this.models[at] = model;
		this.poses[at] = pose;
		this.numbers[at] = number;
	}

	/** Whether it would be drawn just as it is. */
	boolean isAsDrawn() {
		if (this.count < this.drawnCount) {
			Arrays.fill(this.models, this.count, this.drawnCount, null);
			this.same = false;
		}
		if (!this.same) {
			this.looksKnown = false;
			return false;
		}
		boolean settled = true;
		for (int i = 0; i < this.count; i++) {
			final long look = this.models[i].shadowLook();
			settled &= look != UNSETTLED;
			this.same &= this.looks[i] == look;
			this.looks[i] = look;
		}
		this.same &= this.looksKnown && settled;
		this.looksKnown = settled;
		this.drawn = this.same;
		return this.same;
	}

	/** It was drawn from what was added. */
	public void drawn() {
		this.drawn = true;
	}

	/** There is no picture any more. */
	public void forget() {
		Arrays.fill(this.models, null);
		this.count = 0;
		this.drawn = false;
	}
}

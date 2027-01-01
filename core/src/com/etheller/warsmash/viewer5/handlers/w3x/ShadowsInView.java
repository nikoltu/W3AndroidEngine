package com.etheller.warsmash.viewer5.handlers.w3x;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.Vector4;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ShadowsBeside;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;

/**
 * Whether the shadow a model lays on the ground is in the picture. A point's shadow is a linear function of the point,
 * so how far it is from a side of the picture is too: the side, turned by the light, is compared with the upright
 * cylinder around the model.
 */
final class ShadowsInView implements ShadowsBeside {
	private static final int SIDES = 6;
	/** What stands on the ground is not looked for from further away than the shadow of something this tall reaches. */
	private static final float TALLEST = 768f;
	/** The ground a shadow falls on lies no further above or below the foot of its caster than this. */
	private static final float STEEPEST = 512f;

	private final float[] x = new float[SIDES];
	private final float[] y = new float[SIDES];
	private final float[] z = new float[SIDES];
	private final float[] w = new float[SIDES];
	/** The length of (x, y). */
	private final float[] across = new float[SIDES];
	/** How much further inside a shadow is for each unit the ground lies higher, for the light and straight down. */
	private final float[] slant = new float[SIDES];
	private final Vector3 light;
	private Terrain terrain;
	private float middleX;
	private float middleY;
	private float middleZ;
	private float halfAcross;
	private float halfHigh;

	/** @param light towards the light, with a positive z; read anew for each picture */
	ShadowsInView(final Vector3 light) {
		this.light = light;
	}

	void setTerrain(final Terrain terrain) {
		this.terrain = terrain;
	}

	@Override
	public void begin(final Camera camera) {
		final float lx = this.light.x / this.light.z;
		final float ly = this.light.y / this.light.z;
		for (int i = 0; i < SIDES; i++) {
			final Vector4 side = camera.planes[i];
			this.x[i] = side.x;
			this.y[i] = side.y;
			this.z[i] = side.z;
			this.w[i] = side.w;
			this.across[i] = (float) Math.sqrt((side.x * side.x) + (side.y * side.y));
			this.slant[i] = (side.x * lx) + (side.y * ly);
		}
	}

	@Override
	public float reachX() {
		return -(this.light.x / this.light.z) * TALLEST;
	}

	@Override
	public float reachY() {
		return -(this.light.y / this.light.z) * TALLEST;
	}

	@Override
	public boolean reaches(final ModelInstance instance) {
		if (!(instance instanceof MdxComplexInstance)) {
			return false;
		}
		final MdxComplexInstance caster = (MdxComplexInstance) instance;
		if (!caster.groundShadow && !caster.sceneryShadow) {
			return false;
		}
		measure(caster);
		if (caster.sceneryShadow) {
			// it stands on the ground: most are told to be too far away without asking how high that is there
			final float foot = caster.dirty ? caster.localLocation.z : caster.worldLocation.z;
			for (int i = 0; i < SIDES; i++) {
				if ((inside(i, foot, false) + (STEEPEST * Math.abs(this.slant[i] + this.z[i]))) < 0) {
					return false;
				}
			}
		}
		return lies(caster, this.terrain.getGroundHeight(this.middleX, this.middleY));
	}

	/** The same for a model that is seen, whose shadow may lie outside of the picture. */
	boolean isInView(final MdxComplexInstance caster, final float groundZ) {
		measure(caster);
		return lies(caster, groundZ);
	}

	private boolean lies(final MdxComplexInstance caster, final float groundZ) {
		final boolean inTheAir = ((caster.dirty ? caster.localLocation.z : caster.worldLocation.z)
				- groundZ) > DynamicShadowManager.AIRBORNE_HEIGHT;
		float landing = groundZ;
		boolean landed = inTheAir;
		for (int i = 0; i < SIDES; i++) {
			if (inside(i, landing, inTheAir) < 0) {
				if (!landed) {
					// out of it on level ground: the ground the shadow falls on may be another
					landed = true;
					final float down = Math.max(0, this.middleZ - groundZ);
					landing = this.terrain.getGroundHeight(this.middleX - ((this.light.x / this.light.z) * down),
							this.middleY - ((this.light.y / this.light.z) * down));
					if (inside(i, landing, false) >= 0) {
						continue;
					}
				}
				return false;
			}
		}
		return true;
	}

	/** How far the shadow on ground of this height reaches inside a side of the picture; negative when outside. */
	private float inside(final int side, final float ground, final boolean straightDown) {
		final float slant = straightDown ? 0 : this.slant[side];
		final float turned = -slant;
		final float above = this.middleZ - ground;
		final float high = Math.min(this.halfHigh, Math.max(0, (above + this.halfHigh) * 0.5f));
		// what of it is under the ground casts nothing
		final float middle = above + (this.halfHigh - high);
		return (this.x[side] * this.middleX) + (this.y[side] * this.middleY) + (this.z[side] * ground) + this.w[side]
				+ (turned * middle) + (this.across[side] * this.halfAcross) + (Math.abs(turned) * high);
	}

	private void measure(final MdxComplexInstance caster) {
		final Bounds bounds = caster.model.bounds;
		final Vector3 at = caster.dirty ? caster.localLocation : caster.worldLocation;
		final Vector3 scale = caster.dirty ? caster.localScale : caster.worldScale;
		final Quaternion turned = caster.dirty ? caster.localRotation : caster.worldRotation;
		final float wide = Math.max(Math.abs(scale.x), Math.abs(scale.y));
		final float beside = (float) Math.sqrt((bounds.x * bounds.x) + (bounds.y * bounds.y));
		this.middleX = at.x;
		this.middleY = at.y;
		this.middleZ = at.z + (bounds.z * scale.z);
		this.halfAcross = (beside + (float) Math.sqrt((bounds.halfX * bounds.halfX) + (bounds.halfY * bounds.halfY)))
				* wide;
		this.halfHigh = bounds.halfZ * Math.abs(scale.z);
		if ((turned.x != 0) || (turned.y != 0)) {
			// tilted, no side of it is known to be upright
			final float biggest = Math.max(wide, Math.abs(scale.z));
			final float all = (bounds.reach + beside + Math.abs(bounds.z)) * biggest;
			this.halfAcross = all;
			this.halfHigh = all;
		}
	}
}

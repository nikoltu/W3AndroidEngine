package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;

public class Bounds {
	private static final Vector3 tempVec = new Vector3();
	public float x, y, z, r;
	/** The radius of the sphere around the whole box, 0 for a model that does not say how large it is. */
	public float around;
	/** The radius of a sphere that holds both, for telling whether anything of the model is in the picture. */
	public float reach;
	/** The radius of such a sphere about where the model is placed, which holds the model whichever way it is turned. */
	float reachOfOrigin;
	/**
	 * Half of each side of the box. A file that gives a side no length may not have measured it: there it is the radius
	 * of the sphere.
	 */
	public float halfX, halfY, halfZ;
	private BoundingBox boundingBox;

	public void fromExtents(final float[] min, final float[] max, final float boundsRadius) {
		final float x = min[0];
		final float y = min[1];
		final float z = min[2];
		final float w = max[0] - x;
		final float d = max[1] - y;
		final float h = max[2] - z;

		this.x = x + (w / 2f);
		this.y = y + (d / 2f);
		this.z = z + (h / 2f);
		this.r = boundsRadius > 0 ? boundsRadius : (float) (Math.max(Math.max(w, d), h) / 2.);
		final float across = (float) Math.sqrt((w * w) + (d * d) + (h * h)) / 2f;
		this.around = across > 0 ? across : this.r;
		this.reach = Math.max(this.r, this.around);
		this.reachOfOrigin = this.reach
				+ (float) Math.sqrt((this.x * this.x) + (this.y * this.y) + (this.z * this.z));
		this.halfX = w > 0 ? w / 2f : this.around;
		this.halfY = d > 0 ? d / 2f : this.around;
		this.halfZ = h > 0 ? h / 2f : this.around;
		this.boundingBox = new BoundingBox(new Vector3(min), new Vector3(max));
	}

	/** How far the edge of the model, however it is turned about the vertical, may be from where it is placed. */
	float acrossGround() {
		return (float) Math.sqrt((this.x * this.x) + (this.y * this.y)) + this.reach;
	}

	public boolean intersectRay(final Ray ray, final Vector3 intersection) {
		if (this.boundingBox == null) {
			return false;
		}
		return Intersector.intersectRayBounds(ray, this.boundingBox, intersection);
	}

	public BoundingBox getBoundingBox() {
		return this.boundingBox;
	}

	public float getEstimatedMaxZ() {
		if (this.boundingBox == null) {
			return 0;
		}
		this.boundingBox.getMax(tempVec);
		return tempVec.z;
	}
}

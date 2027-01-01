package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import java.util.List;

import com.badlogic.gdx.math.Rectangle;

/** The areas the player's camera is kept out of, copied from the script's list for the render side. */
public final class CameraBlockers {
	private final CameraBlocker[] blockers;
	private float outsideX;
	private float outsideY;

	public CameraBlockers(final List<CameraBlocker> blockers) {
		this.blockers = blockers.toArray(new CameraBlocker[0]);
	}

	/** Whether the point lies inside a blocker, or on an edge two blockers share: there is no way between them. */
	boolean covers(final float x, final float y) {
		boolean leftOf = false;
		boolean rightOf = false;
		boolean below = false;
		boolean above = false;
		for (final CameraBlocker blocker : this.blockers) {
			final boolean withinX = (x > blocker.minX) && (x < blocker.maxX);
			final boolean withinY = (y > blocker.minY) && (y < blocker.maxY);
			if (withinX && withinY) {
				return true;
			}
			if (withinY) {
				leftOf |= x == blocker.minX;
				rightOf |= x == blocker.maxX;
			}
			else if (withinX) {
				below |= y == blocker.minY;
				above |= y == blocker.maxY;
			}
		}
		return (leftOf && rightOf) || (below && above);
	}

	/**
	 * Finds the place for a camera sent to a covered point: the nearest edge of the blocker there.
	 *
	 * @return false when that place is covered too or out of bounds
	 */
	boolean findOutside(final float x, final float y, final Rectangle bounds) {
		for (final CameraBlocker blocker : this.blockers) {
			if ((x > blocker.minX) && (x < blocker.maxX) && (y > blocker.minY) && (y < blocker.maxY)) {
				final float toMinX = x - blocker.minX;
				final float toMaxX = blocker.maxX - x;
				final float toMinY = y - blocker.minY;
				final float toMaxY = blocker.maxY - y;
				this.outsideX = x;
				this.outsideY = y;
				if (Math.min(toMinX, toMaxX) <= Math.min(toMinY, toMaxY)) {
					this.outsideX = toMinX <= toMaxX ? blocker.minX : blocker.maxX;
				}
				else {
					this.outsideY = toMinY <= toMaxY ? blocker.minY : blocker.maxY;
				}
				return isWithin(bounds, this.outsideX, this.outsideY) && !covers(this.outsideX, this.outsideY);
			}
		}
		return false;
	}

	private static boolean isWithin(final Rectangle bounds, final float x, final float y) {
		return (bounds == null) || ((x >= bounds.x) && (x <= (bounds.x + bounds.width)) && (y >= bounds.y)
				&& (y <= (bounds.y + bounds.height)));
	}

	float getOutsideX() {
		return this.outsideX;
	}

	float getOutsideY() {
		return this.outsideY;
	}
}

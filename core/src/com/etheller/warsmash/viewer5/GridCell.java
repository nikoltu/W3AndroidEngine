package com.etheller.warsmash.viewer5;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.RenderMathUtils;

public class GridCell {
	public final float left;
	public final float right;
	public final float bottom;
	public final float top;
	public int plane;
	final List<ModelInstance> instances;
	/** What gets its instance when the cell first comes into view, or null. */
	List<UnmadeInstance> unmade;
	public final boolean visible;
	/** Terrain, flying units and tall models stand well above or below height 0, so the cell is tested as a tall box. */
	float lowest = -2048;
	float highest = 4096;

	public GridCell(final float left, final float right, final float bottom, final float top) {
		this.left = left;
		this.right = right;
		this.bottom = bottom;
		this.top = top;
		this.plane = -1;
		this.instances = new ArrayList<ModelInstance>();
		this.visible = false;
	}

	public void add(final ModelInstance instance) {
		this.instances.add(instance);
	}

	public void remove(final ModelInstance instance) {
		this.instances.remove(instance);
	}

	public void clear() {
		this.instances.clear();
		this.unmade = null;
	}

	/** Whether what stands in the cell may lay a shadow into the picture of a camera that does not see the cell. */
	boolean isBeside(final Camera camera, final ShadowsBeside shadows) {
		final float reachX = shadows.reachX();
		final float reachY = shadows.reachY();
		this.plane = RenderMathUtils.testCell(camera.planes, this.left + Math.min(0, reachX),
				this.right + Math.max(0, reachX), this.bottom + Math.min(0, reachY), this.top + Math.max(0, reachY),
				this.lowest, this.highest, this.plane);
		return this.plane == -1;
	}

	public boolean isVisible(final Camera camera) {
		this.plane = RenderMathUtils.testCell(camera.planes, this.left, this.right, this.bottom, this.top, this.lowest,
				this.highest, this.plane);

		return this.plane == -1;
	}
}

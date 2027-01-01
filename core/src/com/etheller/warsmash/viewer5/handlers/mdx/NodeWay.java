package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

/** The way of a node in the world from one frame to the next, for what it leaves behind on it. */
final class NodeWay {
	/** Units of the world in a second; what moves faster was put elsewhere, or not looked at for some time. */
	private static final float FASTEST = 5000;
	/** Units of the world for which nothing is taken for a jump, however short the frame. */
	private static final float NO_JUMP = 20;

	private final Matrix4 matrix = new Matrix4();
	private final Vector3 scale = new Vector3();
	private final Vector3 place = new Vector3();
	private final Vector3 step = new Vector3();
	private boolean known;
	private boolean jumped;
	private int lastFrame;
	private float births;
	private int born;

	/** Has the way start anew at the next frame. */
	void forget() {
		this.known = false;
		this.step.setZero();
	}

	/** Whether what comes from now on does not follow on what came before the last step. */
	boolean hasJumped() {
		return this.jumped;
	}

	/**
	 * Goes on to where the node is now, and tells how far that is in units of the model.
	 *
	 * @param frame the number of the frame: a node is not followed while it is hidden or out of view
	 */
	float follow(final MdxNode node, final float seconds, final int frame) {
		if ((frame - this.lastFrame) > 1) {
			forget();
		}
		this.lastFrame = frame;
		final Vector3 now = this.step.set(node.pivot).prj(node.getWorldMatrix(this.matrix));
		final float x = now.x;
		final float y = now.y;
		final float z = now.z;
		now.sub(this.place);
		this.place.set(x, y, z);
		final float length = this.step.len();
		final float scale = node.getWorldScale(this.scale).x;
		if (!this.known || !(length <= Math.max(FASTEST * seconds, NO_JUMP)) || !(scale > 0)) {
			this.known = true;
			this.jumped = true;
			this.step.setZero();
			return 0;
		}
		this.jumped = false;
		return length / scale;
	}

	/** Has the next births, of which there are so many, lie evenly on the last step. */
	void startBirths(final float count) {
		this.births = count;
		this.born = 0;
	}

	/** How much of the last step was yet to come at the next birth, from 0 to 1. */
	private float nextShare() {
		this.born++;
		return Math.min(Math.max((this.births - this.born) / Math.max(this.births, 1), 0), 1);
	}

	/** Moves a place at the end of the last step to where the next birth is. */
	void place(final Vector3 place) {
		goBack(place, nextShare());
	}

	/** @param share how much of the last step was yet to come */
	void goBack(final Vector3 place, final float share) {
		place.x -= this.step.x * share;
		place.y -= this.step.y * share;
		place.z -= this.step.z * share;
	}
}

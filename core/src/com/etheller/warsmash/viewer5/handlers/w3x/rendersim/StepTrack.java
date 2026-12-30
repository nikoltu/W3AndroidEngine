package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

/**
 * Where a unit is drawn between the game's steps, without the frames of a simulation thread. The last few steps are
 * remembered and the picture is held {@link #DELAY_STEPS} behind the game, so that there is a step on either side of the
 * moment shown and the unit moves evenly. Walked after its newest place faster than it goes, as it was before, a unit got
 * there early, stood still until the next step and stuttered whenever a step came a frame later than the one before.
 */
final class StepTrack {
	/** A step for the pair to draw between, and half of one for a frame that comes late. */
	static final double DELAY_STEPS = 1.5;
	/** A unit that goes further in one step was put there (Blink, a script), not walked: it is not drawn on the way. */
	private static final float JUMP = 256f;
	private static final int KEPT = 4;

	private final int[] ticks = new int[KEPT];
	private final float[] xs = new float[KEPT];
	private final float[] ys = new float[KEPT];
	private int count;
	private double shown;
	private float x;
	private float y;

	void reset() {
		this.count = 0;
	}

	/** Takes the place the game has the unit at after the step. */
	void sample(final int tick, final float simulationX, final float simulationY) {
		if ((this.count > 0) && (tick < this.ticks[this.count - 1])) {
			// a game loaded or started again
			this.count = 0;
		}
		if ((this.count > 0) && (tick == this.ticks[this.count - 1])) {
			this.count--;
		}
		if (this.count > 0) {
			final int last = this.count - 1;
			final float dx = simulationX - this.xs[last];
			final float dy = simulationY - this.ys[last];
			final float reach = JUMP * (tick - this.ticks[last]);
			if (((dx * dx) + (dy * dy)) > (reach * reach)) {
				this.count = 0;
			}
		}
		if (this.count == 0) {
			this.shown = Double.NEGATIVE_INFINITY;
		}
		else if (this.count == KEPT) {
			this.count--;
			System.arraycopy(this.ticks, 1, this.ticks, 0, this.count);
			System.arraycopy(this.xs, 1, this.xs, 0, this.count);
			System.arraycopy(this.ys, 1, this.ys, 0, this.count);
		}
		this.ticks[this.count] = tick;
		this.xs[this.count] = simulationX;
		this.ys[this.count] = simulationY;
		this.count++;
	}

	/** Finds the place for the game time now, in steps; the picture never goes back. */
	void show(final double gameSteps) {
		this.shown = Math.max(this.shown, gameSteps - DELAY_STEPS);
		int next = 0;
		while ((next < this.count) && (this.ticks[next] < this.shown)) {
			next++;
		}
		if (next == 0) {
			this.x = this.xs[0];
			this.y = this.ys[0];
		}
		else if (next == this.count) {
			this.x = this.xs[next - 1];
			this.y = this.ys[next - 1];
		}
		else {
			final float part = (float) ((this.shown - this.ticks[next - 1]) / (this.ticks[next] - this.ticks[next - 1]));
			this.x = this.xs[next - 1] + ((this.xs[next] - this.xs[next - 1]) * part);
			this.y = this.ys[next - 1] + ((this.ys[next] - this.ys[next - 1]) * part);
		}
	}

	float getX() {
		return this.x;
	}

	float getY() {
		return this.y;
	}
}

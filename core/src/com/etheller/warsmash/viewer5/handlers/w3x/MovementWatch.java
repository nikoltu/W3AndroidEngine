package com.etheller.warsmash.viewer5.handlers.w3x;

/** Whether a unit is on its way, judged from where it is drawn from one frame to the next. */
final class MovementWatch {
	private static final float LEAST_STEP = 0.1f;
	/** A step longer than this is a jump to another place, not a way walked. */
	private static final float JUMP = 200f;
	// The place of a unit changes less often than frames are drawn.
	private static final float STILL_AFTER_SECONDS = 0.15f;

	private float x;
	private float y;
	private boolean seen;
	private float still = STILL_AFTER_SECONDS;

	boolean moving(final float nowX, final float nowY, final float seconds) {
		if (this.seen) {
			final float dx = nowX - this.x;
			final float dy = nowY - this.y;
			final float stepSq = (dx * dx) + (dy * dy);
			if ((stepSq > (LEAST_STEP * LEAST_STEP)) && (stepSq < (JUMP * JUMP))) {
				this.still = 0;
			}
			else {
				this.still += seconds;
			}
		}
		this.seen = true;
		this.x = nowX;
		this.y = nowY;
		return this.still < STILL_AFTER_SECONDS;
	}
}

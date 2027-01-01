package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * How the bar of the loading screen follows the loading: what is done in one go fills it over a moment, and while one
 * long step runs it creeps on, a part of what is left at most, so that it neither jumps nor stands still.
 */
final class LoadingBarMotion {
	/** The time in which most of the way to what is done is made up. */
	private static final float FOLLOW_SECONDS = 0.3f;
	private static final float CREEP_SECONDS = 8;
	/** The part of what is left that the bar may be ahead of the loading. */
	private static final float CREEP_PART = 0.15f;
	/** A frame that took longer moves the bar no further than this one. */
	private static final float LONGEST_FRAME = 0.1f;

	private float shown;

	void begin(final float ratio) {
		this.shown = ratio;
	}

	/**
	 * @param done the part of the loading done; it may fall, as the loader queues tasks while it runs
	 * @return the part of the bar to fill, never less than before
	 */
	float next(final float done, final float deltaTime) {
		final float seconds = Math.min(LONGEST_FRAME, Math.max(0, deltaTime));
		if (done > this.shown) {
			this.shown += (done - this.shown) * (1 - (float) Math.exp(-seconds / FOLLOW_SECONDS));
		}
		final float furthest = done + ((1 - done) * CREEP_PART);
		if (furthest > this.shown) {
			this.shown += (furthest - this.shown) * (1 - (float) Math.exp(-seconds / CREEP_SECONDS));
		}
		return this.shown;
	}
}

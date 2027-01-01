package com.etheller.warsmash.launcher;

/** How long work of many steps still takes, from the pace of the steps it has done; the first ones tell too little. */
public final class StepsLeft {
	private static final long MEASURED_NANOS = 2_000_000_000L;
	private static final int MEASURED_STEPS = 5;
	/** A quicker step only found that an earlier start had done it. */
	private static final long SKIPPED_NANOS = 2_000_000L;
	private long last;
	private long spent;
	private int made;

	/** @param now the time of {@link System#nanoTime()} at which the work begins */
	public StepsLeft(final long now) {
		this.last = now;
	}

	/** A step is done; returns the seconds left, or -1 while that cannot be told. */
	public long after(final int done, final int total, final long now) {
		final long step = now - this.last;
		this.last = now;
		if (step >= SKIPPED_NANOS) {
			this.spent += step;
			this.made++;
		}
		if ((done >= total) || (this.spent < MEASURED_NANOS) || (this.made < MEASURED_STEPS)) {
			return -1;
		}
		return Math.round((this.spent / 1e9 / this.made) * (total - done));
	}
}

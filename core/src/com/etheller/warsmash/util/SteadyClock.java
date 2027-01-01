package com.etheller.warsmash.util;

/**
 * The time by which the game measures how long something takes or is shown. The clock of the device may be set while a
 * game runs (by the network, by the player, on the way to another time zone), which kept messages on the screen for
 * the hour it went back and ended them all when it went forward.
 */
public final class SteadyClock {
	/** Large like the time of day, so that a 0 in place of a time is long ago also right after the device started. */
	private static final long OFFSET_MILLIS = System.currentTimeMillis() - (System.nanoTime() / 1_000_000L);

	private SteadyClock() {
	}

	/** Milliseconds that only go forward, at the pace of time; no time of day. */
	public static long millis() {
		return OFFSET_MILLIS + (System.nanoTime() / 1_000_000L);
	}
}

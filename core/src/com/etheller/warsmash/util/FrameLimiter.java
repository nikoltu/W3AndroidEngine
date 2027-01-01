package com.etheller.warsmash.util;

import java.util.concurrent.TimeUnit;

/**
 * A cap on the frames a second, for devices that cannot turn vertical sync off (every Android one) and would
 * otherwise draw at the full refresh rate of the screen. It waits at the end of a frame, so the frame takes at least
 * its share of the second; a frame that is already late is not made up for. A screen that shows frames only at its own
 * refreshes gets each frame after the same number of them, so that what moves does not stutter. Where that would take
 * more than a tenth of the frames the player chose, their number is kept and the refreshes are spread as evenly as they
 * can be, 2, 1, 2, 1 for 60 on a screen of 90.
 */
public final class FrameLimiter {
	private static final long SECOND = TimeUnit.SECONDS.toNanos(1);
	private static volatile int maxFps;
	private static long deadline;
	/** What the last frame left of a refresh, in parts of the cap. */
	private static int refreshParts;

	private FrameLimiter() {
	}

	/** @param fps frames a second, 0 for no cap */
	public static void setMaxFps(final int fps) {
		maxFps = Math.max(0, fps);
		deadline = 0;
	}

	public static int getMaxFps() {
		return maxFps;
	}

	/**
	 * The time from one frame to the next under a cap, the mean where it changes from frame to frame.
	 *
	 * @param fps      frames a second, 0 for no cap
	 * @param screenHz the refreshes a second of a screen whose sync the frames wait for, 0 for none
	 * @return 0 when there is nothing to wait for, as with a screen no faster than the cap: its sync keeps the time
	 */
	public static long frameNanos(final int fps, final int screenHz) {
		if (fps <= 0) {
			return 0;
		}
		if (screenHz <= 0) {
			return SECOND / fps;
		}
		final int hz = refreshRate(screenHz);
		final int refreshes = refreshes(fps, hz);
		return refreshes == 0 ? SECOND / fps : refreshes == 1 ? 0 : (SECOND * refreshes) / hz;
	}

	/** 59.94 and the like come as 59. */
	private static int refreshRate(final int screenHz) {
		return (((screenHz + 1) % 6) == 0) || (screenHz == 164) ? screenHz + 1 : screenHz;
	}

	/** The refreshes every frame stays on the screen, or 0 where the same number for all loses too many frames. */
	private static int refreshes(final int fps, final int hz) {
		final int refreshes = ((hz + fps) - 1 - (fps / 10)) / fps;
		return (refreshes > 1) && ((hz * 10) < (fps * refreshes * 9)) ? 0 : refreshes;
	}

	/** How long the frame that ends now has to wait; the next one counts from the end of that. */
	static long waitNanos(final long now, final int screenHz) {
		final int fps = maxFps;
		if (frameNanos(fps, screenHz) <= 0) {
			return 0;
		}
		final long frame;
		long late = 0;
		if (screenHz <= 0) {
			frame = SECOND / fps;
		}
		else {
			final int hz = refreshRate(screenHz);
			int refreshes = refreshes(fps, hz);
			if (refreshes == 0) {
				final int parts = (refreshParts % fps) + hz;
				refreshes = parts / fps;
				refreshParts = parts % fps;
			}
			frame = (SECOND * refreshes) / hz;
			// the frame still comes at the refresh it is meant for, and those after it keep their places
			late = SECOND / (2 * hz);
		}
		final long next = deadline + frame;
		if ((deadline == 0) || (now >= (next + late))) {
			deadline = now;
			return 0;
		}
		deadline = next;
		return Math.max(0, next - now);
	}

	/**
	 * Called once at the end of every frame drawn.
	 *
	 * @param screenHz as for {@link #frameNanos}
	 */
	public static void limit(final int screenHz) {
		final long wait = waitNanos(System.nanoTime(), screenHz);
		if (wait <= 0) {
			return;
		}
		try {
			Thread.sleep(TimeUnit.NANOSECONDS.toMillis(wait), (int) (wait % 1_000_000L));
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}

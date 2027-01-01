package com.etheller.warsmash.desktop;

/** The most times a second the window is drawn, whatever draws in it. */
public final class WindowFrameRate {
	/** The game makes 20 steps a second and up to three in a frame, so it keeps its time in a window nobody sees. */
	private static final int UNSEEN = 30;

	private WindowFrameRate() {
	}

	/**
	 * With vertical sync the screen keeps the time. The rate given then lies a little above the screen's, so that it only
	 * holds where a driver ignores the sync: two clocks of the same rate drop a frame whenever they drift apart.
	 *
	 * @param usual    the rate the window is set up with
	 * @param seen     whether anything of the window is on the screen
	 * @param vSync    whether the frames wait for the screen
	 * @param screenHz the refreshes a second of the screen, 0 when unknown
	 * @param frameCap the frames a second the player allows, 0 for no limit
	 */
	public static int of(final int usual, final boolean seen, final boolean vSync, final int screenHz,
			final int frameCap) {
		if (usual <= 0) {
			return usual;
		}
		if (!seen) {
			return Math.min(usual, UNSEEN);
		}
		return Math.max(usual, vSync ? screenHz + (screenHz / 10) : frameCap);
	}
}

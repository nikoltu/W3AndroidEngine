package com.etheller.warsmash.launcher;

/** Where a slider goes that is moved in steps instead of dragged, as a screen reader moves it. */
public final class SliderSteps {
	/** About so many steps lead from one end to the other. */
	private static final int STEPS = 20;

	private SliderSteps() {
	}

	/**
	 * @param value  the place from 0 to 100 the slider stands on
	 * @param places how many different values it has, 0 for any
	 * @return the next place from 0 to 100 that stands for another value; the same one at the end
	 */
	public static int next(final int value, final int places, final boolean up) {
		final int last = places > 1 ? places - 1 : STEPS;
		final int step = Math.max(1, Math.round(last / (float) STEPS));
		final int at = Math.round((value * last) / 100f) + (up ? step : -step);
		return Math.round((Math.max(0, Math.min(last, at)) * 100f) / last);
	}
}

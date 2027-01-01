package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

/** What the owner of a miner is warned of after a mining step. */
public enum GoldMineWarning {
	LOW,
	COLLAPSED;

	/**
	 * @param before    the gold of the mine before the step
	 * @param after     what the step left
	 * @param lowAmount the data's amount at which a mine is running low
	 * @return the warning the step gives, once for each of the two, or null
	 */
	public static GoldMineWarning of(final int before, final int after, final int lowAmount) {
		if (before <= 0) {
			return null;
		}
		if (after <= 0) {
			return COLLAPSED;
		}
		return (before > lowAmount) && (after <= lowAmount) ? LOW : null;
	}
}

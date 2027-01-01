package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHeroStatistic;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityStatDetails;

/**
 * The statistics of the selected hero, written only for a living one the player commands that has the ability to show
 * them.
 */
public final class StatDetailsModel {
	/** The hero, 0 for none. */
	public int unit;
	/** The statistics to show, see {@link CHeroStatistic#listed}. */
	public int listed;
	/** Of each {@link CHeroStatistic} at its place; of the listed ones. */
	public final float[] values = new float[CHeroStatistic.count()];

	public void clear() {
		this.unit = 0;
		this.listed = 0;
	}

	public void copyFrom(final StatDetailsModel other) {
		this.unit = other.unit;
		this.listed = other.listed;
		if (other.unit != 0) {
			System.arraycopy(other.values, 0, this.values, 0, this.values.length);
		}
	}

	void write(final CSimulation game, final CUnit hero) {
		final CAbilityStatDetails ability = CAbilityStatDetails.of(hero);
		if (ability == null) {
			return;
		}
		this.unit = hero.getHandleId();
		this.listed = ability.getListed();
		for (int i = 0; i < this.values.length; i++) {
			if ((this.listed & (1 << i)) != 0) {
				this.values[i] = CHeroStatistic.at(i).of(game, hero);
			}
		}
	}
}

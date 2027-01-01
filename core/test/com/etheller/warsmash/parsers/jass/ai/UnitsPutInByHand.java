package com.etheller.warsmash.parsers.jass.ai;

import java.util.ArrayList;
import java.util.function.Predicate;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The units of a game a test fills itself: the game forgets its lists by owner with each change, as with its own. */
final class UnitsPutInByHand extends ArrayList<CUnit> {
	private final transient CSimulation game;

	UnitsPutInByHand(final CSimulation game) {
		this.game = game;
	}

	private void changed() {
		TestObjects.set(this.game, "unitsByOwner", null);
	}

	@Override
	public boolean add(final CUnit unit) {
		changed();
		return super.add(unit);
	}

	@Override
	public boolean remove(final Object unit) {
		changed();
		return super.remove(unit);
	}

	@Override
	public boolean removeIf(final Predicate<? super CUnit> filter) {
		changed();
		return super.removeIf(filter);
	}

	@Override
	public void clear() {
		changed();
		super.clear();
	}
}

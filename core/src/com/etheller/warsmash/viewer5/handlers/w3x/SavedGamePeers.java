package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

/**
 * Makes what is drawn of a loaded game's destructables, units and items, some at a time: a type the map itself does not
 * place has its model read here, and the loading screen draws between.
 */
final class SavedGamePeers {
	private final War3MapViewer viewer;
	private final Set<CDestructable> current;
	private final Iterator<CDestructable> destructables;
	private final Iterator<CUnit> units;
	private final Iterator<CItem> items;
	private final int count;
	private int done;

	SavedGamePeers(final War3MapViewer viewer, final Collection<CDestructable> preparedDestructables) {
		this.viewer = viewer;
		this.current = new HashSet<>(viewer.simulation.getDestructables());
		this.destructables = preparedDestructables.iterator();
		// A unit made late in the step the game was saved after joins the unit list only in the next one.
		final Collection<CUnit> units = viewer.simulation.getUnitsIncludingNew();
		this.units = units.iterator();
		final Collection<CItem> items = viewer.simulation.getItems();
		this.items = items.iterator();
		this.count = preparedDestructables.size() + units.size() + items.size();
	}

	/** @return whether all are made */
	boolean next(final long budgetNanos) {
		final long end = System.nanoTime() + budgetNanos;
		SimThreadGuard.renderOwnsSimulation(true);
		try {
			while (this.destructables.hasNext()) {
				MapViewerUnits.restorePeer(this.viewer, this.destructables.next(), this.current);
				if (((++this.done & 31) == 0) && (System.nanoTime() >= end)) {
					return false;
				}
			}
			while (this.units.hasNext()) {
				MapViewerUnits.createRenderUnitForSavedGame(this.viewer, this.units.next());
				this.done++;
				if (System.nanoTime() >= end) {
					return false;
				}
			}
			while (this.items.hasNext()) {
				MapViewerUnits.createRenderItemForSavedGame(this.viewer, this.items.next());
				this.done++;
				if (System.nanoTime() >= end) {
					return false;
				}
			}
			MapViewerUnits.finishSavedGamePeers(this.viewer);
			return true;
		}
		finally {
			SimThreadGuard.renderOwnsSimulation(false);
		}
	}

	float getRatio() {
		return this.count == 0 ? 1 : (float) this.done / this.count;
	}
}

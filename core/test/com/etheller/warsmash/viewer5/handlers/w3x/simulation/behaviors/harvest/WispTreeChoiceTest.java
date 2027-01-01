package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/** A Wisp passes by the trees that others stand around on all sides. */
class WispTreeChoiceTest {
	private static final int CELLS = 16;
	private static final float MIDDLE = 256;

	/** Everything blocked but the given cell. */
	private static PathingGrid allButCell(final int openX, final int openY) {
		final short[] cells = new short[CELLS * CELLS];
		Arrays.fill(cells, (short) PathingGrid.PathingFlags.UNWALKABLE);
		if (openX >= 0) {
			cells[(openY * CELLS) + openX] = 0;
		}
		return new PathingGrid(new War3MapWpm(CELLS, CELLS, cells), new float[] { 0, 0 });
	}

	private static boolean closedIn(final int openX, final int openY) {
		return CBehaviorWispHarvest.isClosedIn(allButCell(openX, openY), MIDDLE, MIDDLE, MovementType.FOOT);
	}

	@Test
	void aTreeWithoutAFreeSideIsClosedIn() {
		assertTrue(closedIn(-1, -1));
		assertTrue(closedIn(3, 8), "a free place further off is not beside it");
	}

	@Test
	void oneFreeCellBesideAnySideIsEnough() {
		assertFalse(closedIn(5, 8));
		assertFalse(closedIn(10, 6));
		assertFalse(closedIn(9, 5));
		assertFalse(closedIn(6, 10));
	}
}

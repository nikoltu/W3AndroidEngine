package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class SellStockStateTest {
	@Test
	void everyChangeOfTheStockOrItsTimerChangesTheVersion() {
		final SellStockState state = new SellStockState(2, 100, 1);
		state.init(0, 0);
		assertEquals(1, state.getStock());
		int seen = state.getVersion();
		assertEquals(100, state.getCooldownMax() / com.etheller.warsmash.util.WarsmashConstants.SIMULATION_STEP_TIME, 0.5f);
		assertEquals(true, state.chargeStock(1));
		assertNotEquals(seen, state.getVersion(), "a purchase");
		seen = state.getVersion();
		state.update(1);
		seen = state.getVersion();
		state.update(50);
		assertEquals(seen, state.getVersion(), "nothing changes while the timer runs");
		state.update(101);
		assertEquals(1, state.getStock());
		assertNotEquals(seen, state.getVersion(), "the restock");
	}

	@Test
	void stockOfAScriptIsCutToTheMaximumButOneIsSoldWithoutAny() {
		final int[][] cases = { { 1, 0, 1 }, { 3, 1, 1 }, { 5, 3, 3 }, { 0, 2, 0 }, { 3, 3, 3 } };
		for (final int[] each : cases) {
			final SellStockState state = new SellStockState(each[1], 100000, 0);
			state.setStock(each[0], each[1]);
			int sold = 0;
			while (state.chargeStock(1)) {
				sold++;
				state.update(sold);
			}
			assertEquals(each[2], sold, each[0] + " of " + each[1]);
		}
	}

	@Test
	void aScriptCanStockSomethingThatIsSoldOnce() {
		final SellStockState state = new SellStockState(0, 100, 1);
		state.setStock(1, 0);
		state.update(1);
		assertEquals(1, state.getStock());
		assertEquals(true, state.chargeStock(1));
		state.restoreStock(1);
		assertEquals(1, state.getStock(), "a sale that did not go through");
		assertEquals(true, state.chargeStock(1));
		state.update(1000);
		assertEquals(0, state.getStock(), "no refill");
		assertEquals(false, state.chargeStock(1));
	}

	/** Seen in the original game (1.29.2) at a Marketplace. */
	@Test
	void aScriptCannotStockMoreThanTheMaximum() {
		final SellStockState state = new SellStockState(0, 100, 1);
		state.setStock(5, 2);
		assertEquals(2, state.getStock());
		state.restoreStock(1);
		assertEquals(2, state.getStock());
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class GoldMineWarningTest {
	@Test
	void warnsOnceWhenLowAndOnceWhenEmpty() {
		assertNull(GoldMineWarning.of(1520, 1510, 1500));
		assertEquals(GoldMineWarning.LOW, GoldMineWarning.of(1510, 1500, 1500));
		assertNull(GoldMineWarning.of(1500, 1490, 1500));
		assertEquals(GoldMineWarning.COLLAPSED, GoldMineWarning.of(10, 0, 1500));
		assertNull(GoldMineWarning.of(0, 0, 1500));
	}

	@Test
	void anEmptyingStepSaysCollapsedOnly() {
		assertEquals(GoldMineWarning.COLLAPSED, GoldMineWarning.of(2000, 0, 1500));
	}
}

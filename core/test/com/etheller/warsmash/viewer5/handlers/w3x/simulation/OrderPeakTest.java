package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** Hundreds of units sent across a large wooded map at once: a crowd round a unit does not make its search look at it all. */
class OrderPeakTest {
	private static final int MINUTE = 1200;

	private static OrderPeak sent(final int players, final boolean apart) throws IOException {
		final OrderPeak peak = new OrderPeak(200, players, apart);
		peak.orderAll();
		peak.run(MINUTE);
		return peak;
	}

	@Test
	void mostOfAnArmyHaveTheirWayAfterAMinute() throws IOException {
		final OrderPeak peak = sent(1, false);
		assertTrue(peak.waiting() < 120, peak.row());
	}

	@Test
	void theUnitsOfFourPlayersGetTheirsAsSoonAndTheSameEveryTime() throws IOException {
		final OrderPeak peak = sent(4, true);
		assertTrue(peak.waiting() < 70, peak.row());
		assertEquals(peak.digest(), sent(4, true).digest());
	}
}

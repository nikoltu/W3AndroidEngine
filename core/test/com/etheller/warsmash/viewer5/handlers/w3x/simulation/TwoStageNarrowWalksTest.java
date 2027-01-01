package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** With the two-stage search, too, everybody comes through where there is little room. */
class TwoStageNarrowWalksTest {
	private static final int STEPS_IN_SECOND = 20;

	/** The gap of two cells lies across the squares of the long search. */
	@ParameterizedTest
	@CsvSource({ "meet, 40, 0", "meet, 24, 22", "meetup, 40, 0", "meetgap, 40, 2", "gap1, 40, 0", "gap2, 40, 0",
			"gap2, 100, 1", "gap2script, 40, 0", "ramp, 40, 0", "bigsmallgap, 40, 1" })
	void nobodyGivesUp(final String name, final int count, final int variant) throws IOException {
		final NarrowWalks walks = new NarrowWalks(name, count, variant);
		walks.useTwoStageSearch();
		walks.run(180 * STEPS_IN_SECOND);
		assertEquals(0, walks.notThere(), walks.row() + "\n" + walks.missing());
		assertEquals(0, walks.stillWalking(), walks.row());
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Nobody who can walk on stands still, walks into a wall, jumps or leaves the map in some minutes of {@link LongWalks}. */
class LongWalksTest {
	private static final int FIRST_MAP = 1000;
	private static final int MAPS = 2;
	private static final int STEPS = 5 * 60 * SimulationTestWorld.SECOND;

	@ParameterizedTest
	@ValueSource(ints = { LongWalks.POINTS, LongWalks.POINTS | LongWalks.GROUND, LongWalks.GROUND, LongWalks.ALL })
	void everybodyGetsOn(final int events) throws Exception {
		final List<String> found = new ArrayList<>();
		for (int map = FIRST_MAP; map < (FIRST_MAP + MAPS); map++) {
			final LongWalks walks = new LongWalks(map, events);
			walks.play(STEPS);
			for (final String example : walks.examples) {
				if (!example.contains(LongWalks.HAS_NO_WAY)) {
					found.add(example);
				}
			}
		}
		assertEquals(List.of(), found);
	}
}

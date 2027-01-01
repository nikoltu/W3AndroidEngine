package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** A shore wave rolls only where the local player sees. */
class WaveSightTest {
	@Test
	void aWaveOutOfSightIsHeldBack() {
		final CFogState[] byCell = { CFogState.VISIBLE, CFogState.FOGGED, CFogState.MASKED };
		final byte[] states = { 0, 1, 2 };
		assertFalse(WaveBuilder.isOutOfSight(states, 0, byCell));
		assertTrue(WaveBuilder.isOutOfSight(states, 1, byCell));
		assertTrue(WaveBuilder.isOutOfSight(states, 2, byCell));
	}

	@Test
	void aWavePastTheFogMapRolls() {
		assertFalse(WaveBuilder.isOutOfSight(new byte[0], 0, new CFogState[] { CFogState.VISIBLE }));
		assertFalse(WaveBuilder.isOutOfSight(new byte[] { 1 }, -1, new CFogState[] { CFogState.VISIBLE, CFogState.FOGGED }));
	}
}
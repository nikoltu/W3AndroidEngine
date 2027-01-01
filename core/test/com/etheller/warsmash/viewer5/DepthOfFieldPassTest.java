package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DepthOfFieldPassTest {
	@Test
	void whatIsAtTheFocusIsSharp() {
		assertEquals(0f, DepthOfFieldPass.circleOfConfusion(1000, 1000, 2000));
		assertEquals(0f, DepthOfFieldPass.circleOfConfusion(1000, 5000, 0));
	}

	@Test
	void theBlurGrowsAwayFromTheFocusUpToItsLimit() {
		assertEquals(1f, DepthOfFieldPass.circleOfConfusion(1000, 2000, 2000));
		assertEquals(0.5f, DepthOfFieldPass.circleOfConfusion(1000, 2000, 1000), 1e-6f);
		assertEquals(1f, DepthOfFieldPass.circleOfConfusion(1000, DepthOfFieldPass.SKY_DISTANCE, 2000));
		assertEquals(-1f, DepthOfFieldPass.circleOfConfusion(1000, 500, 1000));
		assertEquals(-1f, DepthOfFieldPass.circleOfConfusion(1000, 100, 1000));
	}

	/** The spiral of the shader comes as far as the widest blur of a large screen within its samples. */
	@Test
	void theSamplesReachTheWidestBlur() {
		for (final int height : new int[] { 540, 1080, 2160, 4320 }) {
			final double limit = DepthOfFieldPass.MAX_RADIUS * height;
			final double samples = DepthOfFieldPass.MAX_SAMPLES;
			final double pace = Math.max(1, Math.sqrt((samples * samples) + (limit * limit)) - samples);
			double radius = pace;
			for (int i = 1; i < samples; i++) {
				radius += pace / radius;
			}
			assertTrue(radius >= (limit * 0.99), height + ": " + radius + " of " + limit);
		}
	}
}

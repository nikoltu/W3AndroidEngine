package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;

/** A turn between two keys whose angle was worked out before is the one worked out in full. */
class SlerpSetupTest {
	@Test
	void itIsTheTurnOfTheFullFormula() {
		final Random random = new Random(4);
		final float[] keys = new float[8];
		final float[] setup = new float[RenderMathUtils.SLERP_SETUP_SIZE];
		final float[] expected = new float[4];
		final float[] actual = new float[4];
		for (int round = 0; round < 200000; round++) {
			final float near = (round % 3) == 0 ? 0.01f : 1;
			for (int i = 0; i < 4; i++) {
				keys[i] = random.nextFloat() - 0.5f;
				keys[4 + i] = (keys[i] * (1 - near)) + (near * (random.nextFloat() - 0.5f));
			}
			for (int i = 0; i < 8; i += 4) {
				final Quaternion turn = new Quaternion(keys[i], keys[i + 1], keys[i + 2], keys[i + 3]).nor();
				keys[i] = turn.x;
				keys[i + 1] = turn.y;
				keys[i + 2] = turn.z;
				keys[i + 3] = turn.w;
			}
			// before the first key of a sequence whose last lies near its end the time is far out of 0 to 1
			final float t = (round % 10) == 0 ? (random.nextFloat() - 0.5f) * 40 : random.nextFloat();
			RenderMathUtils.slerpSetup(keys, 0, keys, 4, setup, 0);
			RenderMathUtils.slerp(expected, keys, 0, keys, 4, t);
			RenderMathUtils.slerp(actual, keys, 0, keys, 4, t, setup, 0);
			for (int i = 0; i < 4; i++) {
				assertEquals(expected[i], actual[i], 1e-6f, "round " + round + " t " + t);
			}
		}
	}
}

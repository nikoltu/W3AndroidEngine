package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ParticleLookTest {
	private static final ParticleLook.Course ONE = new ParticleLook.Course(new float[][] { { 1, 1, 1 } }, 1, 3);

	@Test
	void valuesLieBetweenTheMomentsAtTheirSides() {
		final ParticleLook.Course course = new ParticleLook.Course(new float[] { 0, 0.4f, 0.5f, 1 },
				new float[][] { { 0 }, { 4 }, { 8 }, { 0 } }, 1, 1);
		assertEquals(0, course.at(0, 0));
		assertEquals(2, course.at(0.2f, 0), 1e-5f);
		assertEquals(6, course.at(0.45f, 0), 1e-5f);
		assertEquals(4, course.at(0.75f, 0), 1e-5f);
		assertEquals(0, course.at(1, 0));
	}

	@Test
	void aFlickerChangesWithTheStepAndStaysWithinIt() {
		final ParticleLook look = new ParticleLook(ONE, ONE, ONE, true, false);
		final float first = look.sizeFactor(0.3f, 0);
		assertEquals(first, look.sizeFactor(0.3f, 0.03f));
		assertNotEquals(first, look.sizeFactor(0.3f, 0.04f));
		assertNotEquals(first, look.sizeFactor(0.31f, 0));
		float sum = 0;
		for (int i = 0; i < 1000; i++) {
			final float factor = look.sizeFactor(0.3f, (i + 0.5f) / 30);
			assertTrue((factor >= 1) && (factor <= 3));
			sum += factor;
		}
		assertEquals(2, sum / 1000, 0.1f);
	}

	@Test
	void withoutAFlickerAParticleKeepsItsFactor() {
		assertEquals(1.6f, new ParticleLook(ONE, ONE, ONE, false, true).sizeFactor(0.3f, 5), 1e-5f);
	}
}

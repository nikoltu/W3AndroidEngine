package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;

/** Axes are drawn from those that eight particles were seen with. */
class AxisSpreadTest {
	private static final int SEEN = 8;
	private static final int DRAWN = 20;

	/** So many axes round the upward direction, over some of the way round. */
	private static float[][] round(final double tilt, final double way) {
		final float[][] axes = new float[SEEN][];
		for (int i = 0; i < SEEN; i++) {
			final double angle = (way * i) / SEEN;
			axes[i] = new float[] { (float) (Math.sin(tilt) * Math.cos(angle)), (float) (Math.sin(tilt) * Math.sin(angle)),
					(float) Math.cos(tilt) };
		}
		return axes;
	}

	private static AxisSpread spread(final float[][] seen) {
		return new AxisSpread(seen, new ParticleLook.Course(new float[][] { { 2 }, { 4 } }, 0.5f, 1.5f));
	}

	private interface Check {
		void check(Vector3 direction);
	}

	private static void forAll(final AxisSpread spread, final Check check) {
		final Vector3 axis = new Vector3();
		for (int i = 0; i <= DRAWN; i++) {
			for (int j = 0; j <= DRAWN; j++) {
				spread.write(0, i / (float) DRAWN, j / (float) DRAWN, 0.5f, axis);
				assertEquals(2, axis.len(), 1e-4f);
				check.check(axis.nor());
			}
		}
	}

	@Test
	void axesInAPlaneStayInIt() {
		forAll(spread(round(Math.PI / 2, 2 * Math.PI)), direction -> assertEquals(0, direction.z, 1e-3f));
	}

	@Test
	void axesOfOneTiltKeepIt() {
		forAll(spread(round(0.6, 2 * Math.PI)), direction -> assertEquals(Math.cos(0.6), direction.z, 1e-3f));
	}

	@Test
	void axesToOneSideStayThere() {
		final AxisSpread spread = spread(round(Math.PI / 2, 1));
		// the last of the eight is at 7/8
		final Vector3 middle = new Vector3((float) Math.cos(7 / 16.0), (float) Math.sin(7 / 16.0), 0);
		forAll(spread, direction -> assertTrue(direction.dot(middle) > (Math.cos(7 / 16.0) - 1e-3)));
	}

	@Test
	void oppositeAxesGiveADirectionToo() {
		forAll(spread(new float[][] { { 1, 0, 0 }, { -1, 0, 0 } }), direction -> {
		});
	}

	@Test
	void theLengthFollowsTheAgeAndWhatWasDrawn() {
		final Vector3 axis = new Vector3();
		spread(round(0.6, 1)).write(0.5f, 0.3f, 0.7f, 1, axis);
		assertEquals(4.5f, axis.len(), 1e-4f);
	}
}

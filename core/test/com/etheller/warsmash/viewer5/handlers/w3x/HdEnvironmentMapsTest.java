package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** The light a surface gets from the surroundings and how they are turned to the sun. */
class HdEnvironmentMapsTest {
	private static final int SIZE = 16;

	private static double[] turned(final float[] frame, final double x, final double y, final double z) {
		final double[] out = new double[3];
		for (int row = 0; row < 3; row++) {
			out[row] = (frame[row] * x) + (frame[3 + row] * y) + (frame[6 + row] * z);
		}
		return out;
	}

	@Test
	void theFrontOfTheSurroundingsLooksAtTheSun() {
		final float[] frame = new float[9];
		for (final float[] sun : new float[][] { { 1, 2, 3 }, { -1.05f, -0.45f, 1 }, { 0, 0, 1 }, { 0, -1, 0.1f } }) {
			HdEnvironmentMaps.frameOf(sun[0], sun[1], sun[2], frame);
			final double length = Math.sqrt((sun[0] * sun[0]) + (sun[1] * sun[1]) + (sun[2] * sun[2]));
			final double[] front = turned(frame, sun[0] / length, sun[1] / length, sun[2] / length);
			assertEquals(0, front[0], 0.0001);
			assertEquals(0, front[1], 0.0001);
			assertEquals(1, front[2], 0.0001);
			final double[] up = turned(frame, 0, 0, 1);
			assertEquals(0, up[0], 0.0001);
			assertEquals(1, (up[0] * up[0]) + (up[1] * up[1]) + (up[2] * up[2]), 0.0001);
			assertTrue(up[1] >= -0.0001);
		}
	}

	@Test
	void withoutASunTheUprightSurroundingsAreNotTurnedAtRandom() {
		for (final float[] sun : new float[][] { { 1, 2 }, { -1.05f, -0.45f }, { 0, 0 } }) {
			final double[] up = turned(HdEnvironmentMaps.uprightFrameOf(sun[0], sun[1], new float[9]), 0, 0, 1);
			assertEquals(0, up[0], 0.0001);
			assertEquals(1, up[1], 0.0001);
			assertEquals(0, up[2], 0.0001);
		}
		final double[] north = turned(HdEnvironmentMaps.uprightFrameOf(0, 0, new float[9]), 0, 1, 0);
		assertEquals(-1, north[2], 0.0001);
	}

	private static byte[][] cube(final int[] shades) {
		final byte[][] faces = new byte[6][SIZE * SIZE * 4];
		for (int face = 0; face < 6; face++) {
			Arrays.fill(faces[face], (byte) shades[face]);
		}
		return faces;
	}

	private static double light(final float[] light, final double x, final double y, final double z) {
		final double[] terms = new double[HdEnvironmentMaps.LIGHT_TERMS];
		HdEnvironmentMaps.basis(x, y, z, terms);
		double sum = 0;
		for (int i = 0; i < terms.length; i++) {
			sum += terms[i] * light[i * 3];
		}
		return sum;
	}

	@Test
	void evenSurroundingsLightEverySideAlike() {
		final float[] light = HdEnvironmentMaps.lightOfCube(cube(new int[] { 128, 128, 128, 128, 128, 128 }), SIZE);
		final double expected = Math.pow(128 / 255.0, 2.2);
		assertEquals(expected, light(light, 1, 0, 0), 0.001);
		assertEquals(expected, light(light, 0, -1, 0), 0.001);
		assertEquals(expected, light(light, 0.6, 0, 0.8), 0.001);
	}

	@Test
	void theSideOfABrightFaceIsTheBrightest() {
		final double[][] sides = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
		for (int bright = 0; bright < 6; bright++) {
			final int[] shades = new int[6];
			shades[bright] = 255;
			final float[] light = HdEnvironmentMaps.lightOfCube(cube(shades), SIZE);
			final double[] at = sides[bright];
			final double front = light(light, at[0], at[1], at[2]);
			for (int side = 0; side < 6; side++) {
				if (side != bright) {
					assertTrue(light(light, sides[side][0], sides[side][1], sides[side][2]) < (front / 2));
				}
			}
		}
	}
}
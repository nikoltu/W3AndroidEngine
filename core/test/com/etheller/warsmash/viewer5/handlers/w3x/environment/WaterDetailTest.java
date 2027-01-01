package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.HdEnvironmentMaps;

/** The numbers of the moving waves, which the water's shader is written with. */
class WaterDetailTest {
	@Test
	void theWavesAreWeakerInThinWater() {
		assertEquals(0.4f, WaterDetail.strength(0, 1), 1e-6f);
		assertEquals(0.65f, WaterDetail.strength(0.5f, 1), 1e-6f);
		assertEquals(1f, WaterDetail.strength(1, 1), 1e-6f);
		assertEquals(0.5f, WaterDetail.strength(1, 0.5f), 1e-6f);
		final int[] water = HdWater.defaults();
		assertEquals(1f, HdWater.waveStrength(water));
		water[HdWater.WAVE_STRENGTH] = 30;
		assertEquals(0.3f, HdWater.waveStrength(water), 1e-6f);
	}

	@Test
	void theLayersMoveBothWays() {
		final float wide = WaterDetail.moved(0, 10, WaterDetail.WIDE_SPEED);
		assertEquals(1.435f, WaterDetail.coordinate(100, WaterDetail.WIDE_SCALE, wide, false), 1e-5f);
		assertEquals(0.035f, WaterDetail.coordinate(0, WaterDetail.WIDE_SCALE, wide, false), 1e-5f);
		assertEquals(1.358f, WaterDetail.coordinate(100, WaterDetail.WIDE_SCALE, wide, true), 1e-5f);
		final float narrow = WaterDetail.moved(0, 10, WaterDetail.NARROW_SPEED);
		assertEquals(12.3f, WaterDetail.coordinate(100, WaterDetail.NARROW_SCALE, narrow, false), 1e-5f);
	}

	@Test
	void aLongGameLeavesOutWholePictures() {
		assertEquals(0.3f, WaterDetail.moved(0.5f, 60, WaterDetail.NARROW_SPEED), 1e-5f);
	}

	@Test
	void theWavesHaveNoSeams() {
		final int size = WaterDetail.WAVES_SIZE;
		final byte[] normals = WaterDetail.waveNormals(size);
		int inside = 0;
		int seam = 0;
		double tilt = 0;
		for (int i = 0; i < size; i++) {
			for (int channel = 0; channel < 2; channel++) {
				seam = Math.max(seam, Math.abs(value(normals, 0, i, channel) - value(normals, size - 1, i, channel)));
				seam = Math.max(seam, Math.abs(value(normals, i, 0, channel) - value(normals, i, size - 1, channel)));
				for (int j = 1; j < size; j++) {
					inside = Math.max(inside, Math.abs(value(normals, j, i, channel) - value(normals, j - 1, i, channel)));
					inside = Math.max(inside, Math.abs(value(normals, i, j, channel) - value(normals, i, j - 1, channel)));
				}
			}
			for (int j = 0; j < size; j++) {
				final double x = ((value(normals, i, j, 0) / 255.0) * 2) - 1;
				final double y = ((value(normals, i, j, 1) / 255.0) * 2) - 1;
				final double z = ((value(normals, i, j, 2) / 255.0) * 2) - 1;
				assertEquals(1, Math.sqrt((x * x) + (y * y) + (z * z)), 0.02);
				tilt += x + y;
			}
		}
		assertTrue(seam <= inside, "seam " + seam + ", inside " + inside);
		assertEquals(0, tilt / (size * size), 0.02, "the waves lean to no side");
	}

	@Test
	void theWaterThinsOutAtTheShore() {
		final float full = 72 / 128f;
		assertEquals(0, WaterDetail.opacity(0, 0.2f, 0.9f, 1));
		assertEquals(0, WaterDetail.opacity(-1, 0.2f, 0.9f, 1));
		assertEquals(0.9f, WaterDetail.opacity(full, 0.2f, 0.9f, 1), 1e-6f);
		assertEquals(0.9f, WaterDetail.opacity(3, 0.2f, 0.9f, 1), 1e-6f);
		assertEquals(0.55f / 0.5f * (full / 2), WaterDetail.opacity(full / 2, 0.2f, 0.9f, 1), 1e-6f);
		assertEquals(0.55f, WaterDetail.opacity(full / 2, 0.2f, 0.9f, 0.1f), 1e-6f, "a harder edge");
		assertEquals(0.9f, WaterDetail.opacity(full, 0.2f, 0.9f, 0), 1e-6f, "no softness at all");
	}

	@Test
	void shallowWaterMirrorsLess() {
		assertEquals(0, WaterDetail.mirrorShare(0));
		assertEquals(0.5f, WaterDetail.mirrorShare(22.5f / 128), 1e-6f);
		assertEquals(1, WaterDetail.mirrorShare(45f / 128), 1e-6f);
		assertEquals(1, WaterDetail.mirrorShare(2));
	}

	@Test
	void foamLiesAtTheShoreOnly() {
		assertEquals(1, WaterDetail.foam(0));
		assertEquals(0.5f, WaterDetail.foam(23f / 128), 1e-5f);
		assertEquals(0, WaterDetail.foam(27f / 128), 1e-5f);
		assertEquals(0, WaterDetail.foam(2));
	}

	@Test
	void aMapWithoutSettingsHasTheSoftestEdge() {
		assertEquals(1, HdWater.edgeSoftness(WaterDetail.settingsOfNoMap()));
		assertEquals(0.1f, HdWater.edgeSoftness(HdWater.defaults()), 1e-6f);
	}

	private static final int FACE = 64;

	/** Surroundings of which each direction has its own colour: its x, y and z in the space of the cube. */
	private static byte[] picture() throws ReflectiveOperationException {
		final byte[][] faces = new byte[6][FACE * FACE * 4];
		for (int i = 0; i < (FACE * FACE); i++) {
			final double u = ((((i % FACE) + 0.5) / FACE) * 2) - 1;
			final double v = ((((i / FACE) + 0.5) / FACE) * 2) - 1;
			final double[][] directions = { { 1, -v, -u }, { -1, -v, u }, { u, 1, v }, { u, -1, -v }, { u, -v, 1 },
					{ -u, -v, -1 } };
			for (int face = 0; face < 6; face++) {
				final double length = Math.sqrt((u * u) + (v * v) + 1);
				for (int axis = 0; axis < 3; axis++) {
					faces[face][(i * 4) + axis] = (byte) Math.round(((directions[face][axis] / length) + 1) * 127.5);
				}
			}
		}
		final Method layOut = HdEnvironmentMaps.class.getDeclaredMethod("equirectOfCube", byte[][].class, int.class);
		layOut.setAccessible(true);
		return (byte[]) layOut.invoke(null, faces, FACE);
	}

	private static HdEnvironmentMaps sky() {
		final HdEnvironmentMaps sky = TestObjects.allocate(HdEnvironmentMaps.class);
		TestObjects.set(sky, "sun", new float[3]);
		TestObjects.set(sky, "light", new float[0]);
		TestObjects.set(sky, "frame", new float[9]);
		TestObjects.set(sky, "uprightFrame", new float[9]);
		return sky;
	}

	/** The lookup of the HD models: their skyDirection and sampleEnvironmentMap. */
	private static double[] seen(final byte[] picture, final float[] frame, final Vector3 world) {
		final double[] d = new double[3];
		for (int row = 0; row < 3; row++) {
			d[row] = (frame[row] * world.x) + (frame[3 + row] * world.y) + (frame[6 + row] * world.z);
		}
		final double u = (Math.atan2(d[0], -d[2]) * 0.1591) + 0.5;
		final double v = (-Math.asin(Math.max(-1, Math.min(1, d[1]))) * 0.3183) + 0.5;
		final int at = ((Math.min(255, (int) (v * 256)) * 512) + Math.min(511, (int) (u * 512))) * 4;
		final double[] colour = new double[3];
		for (int axis = 0; axis < 3; axis++) {
			colour[axis] = ((picture[at + axis] & 0xFF) / 127.5) - 1;
		}
		return colour;
	}

	private static Vector3 tilted(final double tilt, final double turn) {
		return new Vector3((float) (Math.sin(tilt) * Math.cos(turn)), (float) (Math.sin(tilt) * Math.sin(turn)),
				(float) Math.cos(tilt));
	}

	@Test
	void theWavesMirrorTheSkyTheyLookInto() throws ReflectiveOperationException {
		final byte[] picture = picture();
		final float[][] suns = { { 0.5f, 0.55f, 0.67f }, { -1.05f, -0.45f, 1 }, { 0.9f, 0, 0.1f }, { 0, 0, 1 },
				{ 1, -1, -0.5f } };
		for (final float[] sun : suns) {
			final HdEnvironmentMaps sky = sky();
			TestObjects.set(sky, "dayLight", new float[0]);
			TestObjects.set(sky, "nightLight", new float[0]);
			sky.setSky(0, sun[0], sun[1], sun[2]);
			final double flat = Math.hypot(sun[0], sun[1]);
			final double sunX = flat > 0 ? sun[0] / flat : 0;
			final double sunY = flat > 0 ? sun[1] / flat : -1;
			for (final int tilt : new int[] { 0, 10, 20, 40 }) {
				for (int turn = 0; turn < 360; turn += 30) {
					final double around = Math.toRadians(turn);
					final Vector3 way = WaterDetail.mirrored(new Vector3(0, 0, 1), tilted(Math.toRadians(tilt), around),
							new Vector3());
					final double out = Math.sin(Math.toRadians(2 * tilt));
					final String what = "sun " + Arrays.toString(sun) + " tilt " + tilt + " turn " + turn;
					final double[] colour = seen(picture, sky.getUprightFrame(), way);
					assertEquals(Math.cos(Math.toRadians(2 * tilt)), colour[1], 0.03, what);
					assertEquals(out * ((Math.cos(around) * sunX) + (Math.sin(around) * sunY)), colour[2], 0.03, what);
					assertEquals(out * ((Math.sin(around) * sunX) - (Math.cos(around) * sunY)), colour[0], 0.03, what);
				}
			}
			for (int look = 0; look <= 80; look += 20) {
				for (int tilt = 0; tilt <= 60; tilt += 10) {
					for (int turn = 0; turn < 360; turn += 30) {
						final Vector3 way = WaterDetail.mirrored(tilted(Math.toRadians(look), 0),
								tilted(Math.toRadians(tilt), Math.toRadians(turn)), new Vector3());
						assertTrue(way.z > 0);
						assertTrue(seen(picture, sky.getUprightFrame(), way)[1] > 0, "the ground, look " + look
								+ " tilt " + tilt + " turn " + turn);
					}
				}
			}
		}
	}

	@Test
	void theGlintOfTheSunGoesWithTheDay() {
		assertEquals(0.4f, WaterDetail.glint(0.4f, 0));
		assertEquals(0.2f, WaterDetail.glint(0.4f, 0.5f), 1e-6f);
		assertEquals(0, WaterDetail.glint(0.4f, 1));
	}

	private static int value(final byte[] normals, final int x, final int y, final int channel) {
		return normals[(((y * WaterDetail.WAVES_SIZE) + x) * 4) + channel] & 0xFF;
	}
}

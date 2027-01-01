package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

/** The particles of a plane emitter leave it in a round cone, those of a line emitter in a flat fan. */
class ParticleConeTest {
	private static final float EPSILON = 1e-3f;

	private static Vector3 direction(final boolean line, final double tiltDegrees, final double turnDegrees) {
		return Particle2.localRotation(line, (float) Math.toRadians(tiltDegrees), (float) Math.toRadians(turnDegrees),
				new Quaternion()).transform(new Vector3(0, 0, 1));
	}

	private static double angleToUp(final Vector3 direction) {
		return Math.toDegrees(Math.atan2(Math.hypot(direction.x, direction.y), direction.z));
	}

	private static void assertVector(final float x, final float y, final float z, final Vector3 actual) {
		assertTrue(actual.epsilonEquals(x, y, z, EPSILON), () -> "expected " + x + ", " + y + ", " + z + " but was " + actual);
	}

	@Test
	void theConeIsAsWideAsTheLatitudeOnEverySide() {
		assertEquals(45, angleToUp(direction(false, 45, 45)), 0.1);
		for (int tilt = -45; tilt <= 45; tilt += 5) {
			for (int turn = -180; turn <= 180; turn += 15) {
				final Vector3 direction = direction(false, tilt, turn);
				assertEquals(Math.abs(tilt), angleToUp(direction), 0.1, "tilt " + tilt + " turn " + turn);
				assertEquals(1, direction.len(), EPSILON);
			}
		}
	}

	@Test
	void theTurnGoesRoundTheUpAxis() {
		final Vector3 first = direction(false, 45, 0);
		final Vector3 quarter = direction(false, 45, 90);
		assertVector(-first.y, first.x, first.z, quarter);
	}

	@Test
	void aFullLatitudeReachesStraightDown() {
		assertVector(0, 0, -1, direction(false, 180, 70));
	}

	@Test
	void withoutLatitudeEveryParticleGoesUp() {
		assertVector(0, 0, 1, direction(false, 0, 70));
		assertVector(0, 0, 1, direction(true, 0, 0));
	}

	/** Not off by a rounding that differs with each turn. */
	@Test
	void particlesThatAreNotTiltedAllGoTheVerySameWay() {
		final Vector3 up = direction(true, 0, 0);
		for (int turn = -180; turn <= 180; turn++) {
			assertEquals(up, direction(false, 0, turn), "turn " + turn);
		}
	}

	@Test
	void aLineEmitterKeepsItsFlatFan() {
		for (int tilt = -45; tilt <= 45; tilt += 5) {
			final double radians = Math.toRadians(tilt);
			assertVector(0, (float) Math.sin(radians), (float) Math.cos(radians), direction(true, tilt, 0));
		}
	}
}

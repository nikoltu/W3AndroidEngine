package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;

class TurnedScrollTest {
	@Test
	void forwardIsWhereTheCameraLooks() {
		final Vector3 north = new Vector3();
		GameCameraManager.scrollTurned(north, 1, 10, 0);
		assertEquals(1, north.x, 0.001f);
		assertEquals(10, north.y, 0.001f);
		// a camera turned to look west: forward goes west, right goes north
		final Vector3 west = new Vector3();
		GameCameraManager.scrollTurned(west, 1, 10, (float) Math.toRadians(90));
		assertEquals(-10, west.x, 0.001f);
		assertEquals(1, west.y, 0.001f);
	}

	/** The strict sine makes garbage on newer Java, and most frames scroll nowhere: an angle that is none does no harm. */
	@Test
	void withoutAScrollTheAngleIsNotAskedFor() {
		final Vector3 target = new Vector3(3, 4, 5);
		GameCameraManager.scrollTurned(target, 0, 0, Float.NaN);
		assertEquals(new Vector3(3, 4, 5), target);
	}
}

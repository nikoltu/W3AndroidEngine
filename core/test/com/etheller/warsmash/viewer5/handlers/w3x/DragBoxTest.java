package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.Camera;

class DragBoxTest {
	/** Looks down and north: what is higher is drawn further up the screen, which counts down from the top. */
	private static final class TiltedCamera extends Camera {
		@Override
		public Vector3 worldToCamera(final Vector3 out, final Vector3 v) {
			return out.set(v.x, v.y, v.z - 1000);
		}

		@Override
		public Vector2 worldToScreen(final Vector2 out, final Vector3 v) {
			return out.set(v.x, 1000 - v.y - v.z);
		}
	}

	@Test
	void aFlyerIsBoxedWhereItIsDrawn() {
		final Camera camera = new TiltedCamera();
		// over (500, 100) at height 300, so drawn at screen y 600
		assertTrue(War3MapViewer.isDrawnIn(camera, 500, 100, 300, 16, new Rectangle(450, 550, 100, 100)));
		// the ground under it is at screen y 900, where nothing of it is drawn
		assertFalse(War3MapViewer.isDrawnIn(camera, 500, 100, 300, 16, new Rectangle(450, 850, 100, 100)));
	}

	@Test
	void whatIsBehindTheCameraIsNotBoxed() {
		assertFalse(War3MapViewer.isDrawnIn(new TiltedCamera(), 500, 100, 2000, 16, new Rectangle(0, -3000, 3000, 6000)));
	}
}

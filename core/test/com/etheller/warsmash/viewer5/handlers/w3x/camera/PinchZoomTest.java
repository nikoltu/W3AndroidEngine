package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;

/**
 * A pinch zooms as far as the fingers go, without steps, comes to a soft stop when they lift and at the nearest and
 * farthest view, and keeps the ground under the fingers where it is.
 */
class PinchZoomTest {
	private static final int WIDTH = 2400;
	private static final int HEIGHT = 1080;
	private static final float X = 1700;
	private static final float Y = 300;
	private static final int RATE = 60;
	private static final float SPREAD = -0.03f;

	private final Vector2 screen = new Vector2();
	private final float[] ray = new float[6];
	private GameCameraManager manager;
	private int tick;
	private int frames;

	@BeforeEach
	void start() {
		start(0);
	}

	private void start(final float below) {
		final CameraPreset[] presets = new CameraPreset[5];
		for (int i = 0; i < presets.length; i++) {
			// another angle and field of view for each, as a map may have
			presets[i] = new CameraPreset(304 + (i * 2), 70 - i, 90, 135, 45, 1650 + (i * 200), 5000, 100, i * 10, 0, 0);
		}
		this.manager = new GameCameraManager(presets, new CameraRates(100, 100, 100, 1000, 1000, 1000));
		this.manager.camera = new Camera();
		this.manager.resize(new Rectangle(0, 0, WIDTH, HEIGHT), below);
		TestObjects.set(this.manager, "worldUp", new Vector3(0, 0, 1));
		TestObjects.set(this.manager, "position", new Vector3());
		this.manager.target = new Vector3(500, -300, 0);
		this.tick = 0;
		this.frames = 0;
		this.manager.setStepClock(() -> this.tick, (x, y) -> 0);
		while (this.tick < 2) {
			frame();
		}
	}

	private float zoom() {
		return (Float) TestObjects.get(this.manager, "zoomPosition");
	}

	/** @return how far the shown eye is from what it looks at */
	private float frame() {
		this.tick = (this.frames++ * 20) / RATE;
		this.manager.frameTime(1f / RATE, false);
		this.manager.updateCamera();
		this.manager.camera.update();
		return this.manager.camera.location.dst(this.manager.getShownTarget());
	}

	private void step() {
		final int before = this.tick;
		while (this.tick == before) {
			frame();
		}
	}

	/** The ground under a point of the picture as it is drawn, at a height above the shown target. */
	private Vector2 groundAt(final float x, final float y, final float height) {
		this.manager.camera.screenToWorldRay(this.ray, this.screen.set(x, y));
		final float part = ((this.manager.getShownTarget().z + height) - this.ray[2]) / (this.ray[5] - this.ray[2]);
		return new Vector2(this.ray[0] + ((this.ray[3] - this.ray[0]) * part),
				this.ray[1] + ((this.ray[4] - this.ray[1]) * part));
	}

	private void pinch(final float steps, final float height) {
		this.manager.pinched(steps, X, Y, height);
	}

	@Test
	void betweenTheLimitsTheViewGoesAsFarAsTheFingers() {
		this.manager.scrolled(-2);
		pinch(-0.3f, 0);
		assertEquals(2.3f, zoom(), 1e-5f);
		pinch(0.9f, 0);
		assertEquals(1.4f, zoom(), 1e-5f);
	}

	@Test
	void theLastPartOfTheWaySlowsDownToAStop() {
		for (final int direction : new int[] { 1, -1 }) {
			start(0);
			this.manager.scrolled(-2);
			float before = zoom();
			float moved = 0.1f;
			for (int i = 0; i < 80; i++) {
				pinch(direction * 0.1f, 0);
				final float step = Math.abs(zoom() - before);
				assertTrue(step <= (moved + 0.001f), "faster again at " + zoom());
				assertTrue((moved - step) < 0.03f, "stops with a jerk at " + zoom());
				moved = step;
				before = zoom();
			}
			assertEquals(direction > 0 ? 0 : 4, zoom(), "ends at the limit of the game");
			pinch(direction * -0.7f, 0);
			assertEquals(direction > 0 ? 0.7f : 3.3f, zoom(), 1e-5f, "back at once");
		}
	}

	@Test
	void theViewFollowsWithoutStepsAndComesToRestSoftly() {
		float last = frame();
		float moved = 0;
		for (int i = 0; i < 60; i++) {
			pinch(SPREAD, 0);
			final float now = frame();
			assertTrue((now - last) > 0, "stands still in frame " + i);
			assertTrue((now - last) >= (moved - 0.01f), "slower again in frame " + i);
			assertTrue((now - last) < 6.1f, "jumps in frame " + i);
			moved = now - last;
			last = now;
		}
		assertTrue(moved > 5, "as fast as the fingers: " + moved);
		this.manager.letPinchGo();
		int frames = 0;
		while (last != 2010) {
			final float now = frame();
			assertTrue((now - last) <= (moved + 0.01f), "faster again after the fingers have lifted");
			assertTrue((moved - (now - last)) < 1.2f, "stops with a jerk");
			moved = now - last;
			last = now;
			if (Math.abs(2010 - now) < 0.01f) {
				break;
			}
			assertTrue(++frames < RATE, "never at rest: " + now);
		}
		assertTrue(frames > 8, "stops at once: " + frames);
		frame();
		frame();
		assertTrue(this.manager.isSettled());
	}

	@Test
	void theGroundStaysUnderTheFingers() {
		for (final float below : new float[] { 0, 200 }) {
			for (final float height : new float[] { 0, 128 }) {
				start(below);
				final Vector2 held = groundAt(X, Y, height);
				final Vector2 middle = groundAt(WIDTH / 2, HEIGHT / 2, height);
				for (int i = 0; i < 150; i++) {
					if (i < 60) {
						pinch(SPREAD, height);
					}
					else if (i < 80) {
						pinch(-SPREAD, height);
					}
					else {
						this.manager.letPinchGo();
					}
					frame();
					assertEquals(0, groundAt(X, Y, height).dst(held), 0.3f, "frame " + i + " below " + below);
				}
				assertTrue(this.manager.isSettled());
				assertTrue(groundAt(WIDTH / 2, HEIGHT / 2, height).dst(middle) > 30, "the view has moved for it");
			}
		}
	}

	@Test
	void theGroundGoesWithTheFingersThatMoveWhileTheyZoom() {
		final Vector2 held = groundAt(X, Y, 0);
		pinch(SPREAD, 0);
		for (int i = 1; i <= 60; i++) {
			assertTrue(this.manager.dragPinched(X - (i * 9), Y + (i * 5), 1));
			pinch(SPREAD, 0);
			frame();
			assertEquals(0, groundAt(X - (i * 9), Y + (i * 5), 0).dst(held), 0.3f, "frame " + i);
		}
	}

	@Test
	void whatElseMovesTheCameraTakesItFromTheFingers() {
		pinch(SPREAD * 10, 0);
		frame();
		this.manager.jumpTo(4000, 4000);
		for (int i = 0; i < 60; i++) {
			frame();
			assertEquals(4000, this.manager.target.x);
			assertEquals(4000, this.manager.target.y);
		}
		assertFalse(this.manager.dragPinched(X, Y, 1));
	}

	@Test
	void aScriptThatSetsTheCameraReadsWhatItSet() {
		pinch(SPREAD * 10, 0);
		frame();
		this.manager.setField(CCameraField.TARGET_DISTANCE, 2500, 0);
		assertEquals(2500, this.manager.getField(CCameraField.TARGET_DISTANCE), 0.01f);
		frame();
		assertEquals(2500, this.manager.distance, 0.01f);
	}

	/** The hold gives nothing for a point the camera may not go for, and takes the point up again on the way back. */
	@Test
	void theCameraStaysInTheBoundsOfTheMap() {
		final Vector2 held = groundAt(X, Y, 0);
		this.manager.setCameraBounds(new Rectangle(490, -310, 20, 20));
		for (int i = 0; i < 60; i++) {
			pinch(SPREAD, 0);
			frame();
			assertTrue(new Rectangle(490, -310, 20, 20).contains(this.manager.target.x, this.manager.target.y));
		}
		assertTrue(groundAt(X, Y, 0).dst(held) > 30);
		pinch(-SPREAD * 60, 0);
		for (int i = 0; i < 60; i++) {
			frame();
		}
		assertEquals(0, groundAt(X, Y, 0).dst(held), 0.3f);
	}

	@Test
	void theWheelGoesByWholeStepsAtItsOwnSpeed() {
		this.manager.scrolled(-1);
		pinch(-0.3f, 0);
		this.manager.scrolled(-1);
		assertEquals(2, zoom());
		this.manager.scrolled(-9);
		assertEquals(4, zoom());
		start(0);
		final Vector2 target = new Vector2(this.manager.target.x, this.manager.target.y);
		this.manager.scrolled(-1);
		step();
		assertEquals(1700, this.manager.distance, 0.01f);
		this.manager.zoomed(-0.5f);
		assertEquals(1.5f, zoom());
		step();
		assertEquals(1750, this.manager.distance, 0.01f);
		assertEquals(target, new Vector2(this.manager.target.x, this.manager.target.y));
	}
}

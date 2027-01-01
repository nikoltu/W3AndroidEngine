package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** With the smooth zoom the ground under both fingers stays under them, and what moves on does so by the clock. */
class SmoothZoomTest {
	private static final int WIDTH = 2400;
	private static final int HEIGHT = 1080;
	private static final float X = 1500;
	private static final float Y = 400;
	private static final int[] RATES = { 30, 60, 120 };

	private final Vector2 screen = new Vector2();
	private final float[] ray = new float[6];
	private GameCameraManager manager;
	private int rate;
	private int tick;
	private int frames;

	/** @param nearerBy how much nearer each further view is */
	private void start(final int rate, final float nearerBy) {
		final CameraPreset[] presets = new CameraPreset[5];
		for (int i = 0; i < presets.length; i++) {
			presets[i] = new CameraPreset(304, 70, 90, 135, 45, 2800 - (i * nearerBy), 5000, 100, 0, 0, 0);
		}
		this.manager = new GameCameraManager(presets, new CameraRates(100, 100, 100, 1000, 1000, 1000));
		this.manager.camera = new Camera();
		this.manager.resize(new Rectangle(0, 0, WIDTH, HEIGHT), 0);
		TestObjects.set(this.manager, "worldUp", new Vector3(0, 0, 1));
		TestObjects.set(this.manager, "position", new Vector3());
		this.manager.target = new Vector3(500, -300, 0);
		this.rate = rate;
		this.tick = 0;
		this.frames = 0;
		this.manager.setStepClock(() -> this.tick, (x, y) -> 0);
		this.manager.setSmoothZoom(true);
		frames(rate / 5);
	}

	private void frame() {
		this.tick = (this.frames++ * 20) / this.rate;
		this.manager.frameTime(1f / this.rate, false);
		this.manager.updateCamera();
		this.manager.camera.update();
	}

	private void frames(final int count) {
		for (int i = 0; i < count; i++) {
			frame();
		}
	}

	private Vector2 groundAt(final float x, final float y, final float height) {
		this.manager.camera.screenToWorldRay(this.ray, this.screen.set(x, y));
		final float part = ((this.manager.getShownTarget().z + height) - this.ray[2]) / (this.ray[5] - this.ray[2]);
		return new Vector2(this.ray[0] + ((this.ray[3] - this.ray[0]) * part),
				this.ray[1] + ((this.ray[4] - this.ray[1]) * part));
	}

	private float zoom() {
		return (Float) TestObjects.get(this.manager, "zoomPosition");
	}

	/** Two fingers spread for a third of a second as fast as this, in the logarithm of their distance a second. */
	private void fling(final float speed) {
		for (int i = 0; i < (this.rate / 3); i++) {
			this.manager.spread((float) Math.exp(speed / this.rate), X, Y, 0);
			frame();
		}
	}

	@Test
	void theGroundUnderEachOfTwoFingersStaysUnderIt() {
		for (final int rate : RATES) {
			for (final float height : new float[] { 0, 128 }) {
				start(rate, 400);
				float half = 300;
				final Vector2 left = groundAt(X - half, Y, height);
				final Vector2 right = groundAt(X + half, Y, height);
				for (int i = 1; i <= rate; i++) {
					// apart to 1.4 times the distance and half the way back
					final float now = 300 * (1 + (0.4f * (i <= (rate / 2) ? (2f * i) / rate : 1.5f - ((float) i / rate))));
					this.manager.spread(now / half, X, Y, height);
					half = now;
					frame();
					final float pixel = left.dst(right) / (2 * half);
					assertEquals(0, groundAt(X - half, Y, height).dst(left) / pixel, 1, "left finger at frame " + i);
					assertEquals(0, groundAt(X + half, Y, height).dst(right) / pixel, 1, "right finger at frame " + i);
				}
			}
		}
	}

	@Test
	void theZoomStopsSoftlyAtTheViewsOfTheGame() {
		for (final int way : new int[] { 1, -1 }) {
			start(60, 400);
			this.manager.scrolled(-2);
			frames(120);
			float before = this.manager.distance;
			float moved = Float.MAX_VALUE;
			for (int i = 0; i < 400; i++) {
				this.manager.spread((float) Math.exp(way * 0.01), X, Y, 0);
				frame();
				final float step = Math.abs(this.manager.distance - before);
				if (moved != Float.MAX_VALUE) {
					assertTrue(step <= ((moved * 1.02f) + 0.5f), "faster again in frame " + i);
					assertTrue((moved - step) < 5, "stops with a jerk in frame " + i);
				}
				moved = step;
				before = this.manager.distance;
				assertTrue((before >= 1199.99f) && (before <= 2800.01f), "past the limit: " + before);
			}
			assertEquals(way > 0 ? 1200 : 2800, this.manager.distance, 0.01f);
		}
	}

	@Test
	void afterTheFingersTheZoomGlidesAsFarAtEveryPictureRate() {
		final float[] glided = new float[RATES.length];
		for (int i = 0; i < RATES.length; i++) {
			start(RATES[i], 400);
			final Vector2 held = groundAt(X, Y, 0);
			fling(1.5f);
			final float lifted = this.manager.distance;
			this.manager.endSpread();
			this.manager.letPinchGo();
			frames(RATES[i] / 10);
			final float soon = this.manager.distance;
			assertTrue(soon < (lifted - 50), "stops at once at " + RATES[i]);
			frames(RATES[i]);
			glided[i] = lifted - this.manager.distance;
			assertTrue((soon - this.manager.distance) < (lifted - soon), "does not slow down");
			assertTrue(glided[i] < 400, "glides too far: " + glided[i]);
			assertEquals(0, groundAt(X, Y, 0).dst(held), 1);
			assertTrue(this.manager.isSettled());
		}
		assertEquals(glided[1], glided[0], glided[1] * 0.06f);
		assertEquals(glided[1], glided[2], glided[1] * 0.06f);
	}

	@Test
	void fingersThatStoodStillBeforeTheyLiftedLeaveTheZoomThere() {
		start(60, 400);
		fling(1.5f);
		for (int i = 0; i < 30; i++) {
			frame();
		}
		final float rested = this.manager.distance;
		this.manager.endSpread();
		this.manager.letPinchGo();
		frames(60);
		assertEquals(rested, this.manager.distance, 0.5f);
	}

	@Test
	void theWheelGlidesToTheNextViewAtEveryPictureRate() {
		final float[] halfway = new float[RATES.length];
		for (int i = 0; i < RATES.length; i++) {
			start(RATES[i], 400);
			final Vector2 target = new Vector2(this.manager.target.x, this.manager.target.y);
			this.manager.scrolled(-1);
			float before = this.manager.distance;
			float moved = Float.MAX_VALUE;
			for (int f = 0; f < (RATES[i] / 10); f++) {
				frame();
				assertTrue((before - this.manager.distance) < moved, "does not slow down");
				moved = before - this.manager.distance;
				before = this.manager.distance;
			}
			halfway[i] = this.manager.distance;
			frames(RATES[i]);
			assertEquals(2400, this.manager.distance);
			assertEquals(1, zoom());
			assertTrue(this.manager.isSettled());
			assertEquals(target, new Vector2(this.manager.target.x, this.manager.target.y));
		}
		assertEquals(halfway[1], halfway[0], 1);
		assertEquals(halfway[1], halfway[2], 1);
	}

	@Test
	void whatElseSetsTheCameraEndsTheGlideAtOnce() {
		for (int way = 0; way < 4; way++) {
			start(60, 400);
			fling(1.5f);
			this.manager.endSpread();
			this.manager.letPinchGo();
			frame();
			if (way == 0) {
				this.manager.setField(CCameraField.TARGET_DISTANCE, 2500, 0);
				assertEquals(2500, this.manager.getField(CCameraField.TARGET_DISTANCE), 0.01f);
				frames(60);
				assertEquals(2500, this.manager.distance, 0.01f);
			}
			else {
				if (way == 1) {
					this.manager.stopGlide();
				}
				else if (way == 2) {
					this.manager.jumpTo(4000, 4000);
				}
				else {
					this.manager.scriptJumpTo(3000, 4000);
				}
				final float before = zoom();
				frames(60);
				assertEquals(before, zoom(), "way " + way);
				if (way > 1) {
					assertEquals(4000, this.manager.target.y);
				}
			}
		}
	}

	@Test
	void aLockedDistanceIsNotZoomed() {
		start(60, 400);
		this.manager.setFieldControlledByInput(CCameraField.TARGET_DISTANCE, false);
		this.manager.setFieldControlledByInput(CCameraField.ANGLE_OF_ATTACK, false);
		fling(1.5f);
		this.manager.endSpread();
		this.manager.letPinchGo();
		frames(60);
		assertEquals(2800, this.manager.distance, 0.01f);
	}

	@Test
	void switchedOffTheWheelGoesAtTheRateOfTheGame() {
		start(60, 400);
		this.manager.setSmoothZoom(false);
		this.manager.scrolled(-1);
		final int before = this.tick;
		while (this.tick == before) {
			frame();
		}
		assertEquals(2750, this.manager.distance, 0.01f);
		assertFalse(this.manager.isSettled());
	}

	/**
	 * In a process of its own: a JDK whose StrictMath is written in Java makes an array in every cosine, which the
	 * compiler leaves out only as long as no other test has asked for the cosines of large angles.
	 */
	@Test
	void aPinchTakesNoMemory() throws IOException {
		final Process process = new ProcessBuilder(
				Paths.get(System.getProperty("java.home"), "bin", "java").toString(), "-XX:+UseSerialGC", "-cp",
				System.getProperty("java.class.path"), SmoothZoomTest.class.getName())
				.redirectError(ProcessBuilder.Redirect.INHERIT).start();
		final long least;
		try (BufferedReader out = new BufferedReader(
				new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
			least = Long.parseLong(out.readLine());
		}
		assertTrue(least < 200, least + " bytes for 100 moves");
	}

	/** Prints the least bytes that 100 moves of a pinch take. */
	public static void main(final String[] arguments) {
		System.out.println(new SmoothZoomTest().bytesOfPinch());
	}

	private long bytesOfPinch() {
		start(60, 400);
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		long least = Long.MAX_VALUE;
		for (int round = 0; round < 200; round++) {
			final long before = memory.getThreadAllocatedBytes(thread);
			for (int i = 0; i < 100; i++) {
				this.manager.spread((i % 20) < 10 ? 1.01f : 1 / 1.01f, X, Y, 0);
			}
			least = Math.min(least, memory.getThreadAllocatedBytes(thread) - before);
		}
		return least;
	}

	/** A finger drags the camera for a third of a second at this speed. */
	private void drag(final float speed) {
		for (int i = 0; i < (this.rate / 3); i++) {
			this.manager.holdDrag();
			this.manager.stopPan();
			this.manager.target.x += speed / this.rate;
			frame();
		}
	}

	private float glides() {
		final float from = this.manager.target.x;
		this.manager.letPinchGo();
		frames(this.rate);
		return this.manager.target.x - from;
	}

	@Test
	void aDraggedCameraGlidesOutAlikeAtEveryRate() {
		for (final int rate : RATES) {
			start(rate, 400);
			drag(900);
			assertEquals(90, glides(), 6, rate + " a second");
			final float rest = this.manager.target.x;
			frames(rate);
			assertEquals(rest, this.manager.target.x);
		}
	}

	@Test
	void fingersThatCameToRestLeaveTheDraggedCameraWhereItIs() {
		start(60, 400);
		drag(900);
		for (int i = 0; i < 30; i++) {
			this.manager.holdDrag();
			frame();
		}
		assertEquals(0, glides(), 0.5f);
	}

	@Test
	void whatElseMovesTheCameraEndsTheGlideOfADragAtOnce() {
		final Runnable[] others = { () -> this.manager.jumpTo(-800, 200), () -> this.manager.scriptJumpTo(-800, 200),
				() -> this.manager.stopGlide(), () -> this.manager.setSmoothZoom(false) };
		for (int i = 0; i < others.length; i++) {
			start(60, 400);
			if (i == 3) {
				others[i].run();
			}
			drag(900);
			this.manager.letPinchGo();
			if (i < 3) {
				frames(2);
				others[i].run();
			}
			final float there = this.manager.target.x;
			frames(30);
			assertEquals(there, this.manager.target.x, "other " + i);
		}
	}

	/** How far the ground under the last place of the fingers goes on after they zoomed and went this far a frame. */
	private float groundGoesOn(final float pixels) {
		start(60, 400);
		float at = X;
		for (int i = 0; i < 20; i++) {
			this.manager.holdDrag();
			at += pixels;
			this.manager.dragPinched(at, Y, 1);
			this.manager.spread((float) Math.exp(1.5f / 60), at, Y, 0);
			frame();
		}
		final float zoom = zoom();
		this.manager.letPinchGo();
		// the picture reaches the fingers first
		final float ground = (Float) TestObjects.get(this.manager, "pinchGroundX");
		frames(60);
		assertTrue(zoom() > zoom);
		return groundAt(at, Y, 0).x - ground;
	}

	@Test
	void aDragAndAZoomOfTheSameFingersGlideOutTogether() {
		assertEquals(0, groundGoesOn(0), 1);
		assertTrue(groundGoesOn(15) < -40, "on by " + groundGoesOn(15));
	}

	@Test
	void aMapThatPansAndTheEdgeOfTheMapEndTheGlideOfADrag() {
		start(60, 400);
		drag(900);
		this.manager.letPinchGo();
		frames(2);
		this.manager.scriptPanToTimed(-800, 200, 1);
		frames(90);
		assertEquals(-800, this.manager.target.x, 0.5f);
		assertEquals(200, this.manager.target.y, 0.5f);

		start(60, 400);
		drag(900);
		this.manager.setCameraBounds(new Rectangle(-2000, -2000, 2000 + this.manager.target.x + 20, 4000));
		final float edge = this.manager.target.x + 20;
		this.manager.letPinchGo();
		frames(60);
		assertEquals(edge, this.manager.target.x, 0.01f);
	}

	private RenderUnit unitAt(final float x, final float y) {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[] { x, y, 0 });
		return unit;
	}

	/** A camera that still glides after a drag or a zoom. */
	private void letGlide(final boolean zoom) {
		start(60, 400);
		if (zoom) {
			fling(1.5f);
			this.manager.endSpread();
		}
		else {
			drag(900);
		}
		this.manager.letPinchGo();
		frames(2);
		final float there = zoom ? zoom() : this.manager.target.x;
		frame();
		assertTrue((zoom ? zoom() : this.manager.target.x) > there, "it does not glide");
	}

	@Test
	void aCameraThatFollowsAUnitDoesNotGlideOffItNorAfterIt() {
		for (final boolean zoom : new boolean[] { false, true }) {
			letGlide(zoom);
			this.manager.setTargetController(unitAt(-800, 200), 0, 0, false);
			for (int i = 0; i < 30; i++) {
				frame();
				if (i > 3) {
					assertEquals(-800, this.manager.target.x, 0.01f, "frame " + i);
					assertEquals(200, this.manager.target.y, 0.01f, "frame " + i);
				}
			}
			this.manager.setTargetController(null, 0, 0, false);
			frames(30);
			assertEquals(-800, this.manager.target.x, 0.01f);
		}
	}

	/** As every shot of a cutscene does. */
	@Test
	void aFieldOfTheCameraSetByTheMapEndsTheGlide() {
		for (final boolean zoom : new boolean[] { false, true }) {
			letGlide(zoom);
			this.manager.setField(CCameraField.TARGET_DISTANCE, 1700, 0);
			frame();
			final float there = this.manager.target.x;
			frames(40);
			assertEquals(there, this.manager.target.x);
			assertEquals(1700, this.manager.distance, 0.5f);
		}
	}

	@Test
	void theEdgeOfTheScreenScrollsAsFarAfterADragAsFromRest() throws ReflectiveOperationException {
		final Field options = GameOptions.class.getDeclaredField("current");
		options.setAccessible(true);
		final Object before = options.get(null);
		final Constructor<GameOptions> made = GameOptions.class.getDeclaredConstructor();
		made.setAccessible(true);
		options.set(null, made.newInstance());
		try {
			scrollAtTheEdge();
		}
		finally {
			options.set(null, before);
		}
	}

	private void scrollAtTheEdge() {
		final float[] gone = new float[2];
		for (int i = 0; i < 2; i++) {
			start(60, 400);
			drag(i * 900);
			this.manager.letPinchGo();
			frames(i == 0 ? 60 : 2);
			this.manager.touchScroll(-1, 0);
			this.manager.applyVelocity(1f / this.rate, false, false, false, false);
			frame();
			final float from = this.manager.target.x;
			for (int k = 0; k < 30; k++) {
				this.manager.touchScroll(-1, 0);
				this.manager.applyVelocity(1f / this.rate, false, false, false, false);
				frame();
			}
			gone[i] = this.manager.target.x - from;
			frames(30);
			assertEquals(gone[i], this.manager.target.x - from, 0.01f, "nothing goes on once it ends");
		}
		assertTrue(gone[0] < -100, "scrolled " + gone[0]);
		assertEquals(gone[0], gone[1], 0.01f);
	}

	/** The minimap's drag jumps in every frame, the camera of the Hero Arena scheme goes after the hero in every one. */
	@Test
	void theMinimapAndTheCameraAfterTheHeroAreNotCarriedOnByAGlide() {
		for (int i = 0; i < 4; i++) {
			letGlide(i > 1);
			for (int k = 0; k < 20; k++) {
				final float x = -800 + (k * 10);
				if ((i % 2) == 0) {
					this.manager.jumpTo(x, 200);
				}
				else {
					this.manager.panToTimed(x, 200, 0);
				}
				frame();
				assertEquals(x, this.manager.target.x, 0.01f, "way " + i + " frame " + k);
				assertEquals(200, this.manager.target.y, 0.01f, "way " + i + " frame " + k);
			}
			frames(30);
			assertEquals(-610, this.manager.target.x, 0.01f);
		}
	}
}

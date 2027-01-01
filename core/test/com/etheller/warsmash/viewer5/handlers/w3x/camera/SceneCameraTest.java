package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The camera of a map's scenes: moves one after another and several at once, of no time, of a long time, in a pause. */
class SceneCameraTest {
	private static final int STEPS_A_SECOND = 20;

	private Field currentField;
	private Object savedOptions;
	private int tick;
	private GameCameraManager camera;

	@BeforeEach
	void makeCamera() throws Exception {
		this.currentField = GameOptions.class.getDeclaredField("current");
		this.currentField.setAccessible(true);
		this.savedOptions = this.currentField.get(null);
		final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		this.currentField.set(null, constructor.newInstance());
		this.camera = newCamera();
	}

	@AfterEach
	void restoreOptions() throws Exception {
		this.currentField.set(null, this.savedOptions);
	}

	private GameCameraManager newCamera() {
		this.tick = 0;
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		final GameCameraManager made = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		made.target = new Vector3();
		made.position = new Vector3();
		made.setStepClock(() -> this.tick, (x, y) -> 0);
		play(made, 1);
		return made;
	}

	private void play(final GameCameraManager played, final int steps) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			played.syncToGameStep();
		}
	}

	private void seconds(final float seconds) {
		play(this.camera, Math.round(seconds * STEPS_A_SECOND));
	}

	private float rotation() {
		return (float) Math.toDegrees(this.camera.getField(CCameraField.ROTATION));
	}

	private void assertRotation(final float degrees, final String when) {
		final float off = Math.abs(rotation() - degrees) % 360;
		assertEquals(0, Math.min(off, 360 - off), 0.5f, when + ": " + rotation());
	}

	@Test
	void aTurnToAnAnglePastAFullCircleTakesItsTime() {
		this.camera.setField(CCameraField.ROTATION, 540, 3);
		seconds(1);
		assertRotation(120, "a third of the way");
		seconds(1);
		assertRotation(150, "two thirds of the way");
		seconds(1.1f);
		assertRotation(180, "there");
	}

	@Test
	void aTurnGoesOnFromAnAngleOnItsWayTheOtherWayRound() {
		this.camera.setField(CCameraField.ROTATION, 280, 4);
		seconds(3.5f);
		assertRotation(301.25f, "turning back past 0");
		this.camera.setField(CCameraField.ROTATION, 200, 0);
		this.camera.setField(CCameraField.ROTATION, 90, 0);
		this.camera.setField(CCameraField.ROTATION, 300, 3);
		seconds(2);
		assertRotation(350, "backwards");
		this.camera.setField(CCameraField.ROTATION, 180, 10);
		seconds(8);
		assertRotation(214, "still backwards");
		this.camera.setField(CCameraField.ROTATION, 304, 3);
		seconds(1);
		assertRotation(244, "forwards again");
	}

	@Test
	void aSetupThatIsNotThereLeavesTheCameraAlone() {
		this.camera.scriptPanToTimed(1000, 0, 2);
		play(this.camera, STEPS_A_SECOND);
		this.camera.applyCameraSetup(null, true, true);
		this.camera.applyCameraSetupForceDuration(null, true, 1);
		play(this.camera, STEPS_A_SECOND);
		assertEquals(1000, this.camera.target.x, 1);
	}

	@Test
	void aResetWithATimeBelowZeroBringsTheGameCameraBackAtOnce() {
		this.camera.setField(CCameraField.TARGET_DISTANCE, 900, 0);
		this.camera.setField(CCameraField.ROTATION, 45, 0);
		this.camera.resetToGameCamera(-1);
		seconds(5);
		assertEquals(1650, this.camera.getField(CCameraField.TARGET_DISTANCE), 0.01f);
		assertRotation(90, "after the reset");
		assertTrue(this.camera.isSettled());
	}

	@Test
	void aPanEndsAtBoundsSetWhileItRuns() {
		this.camera.setCameraBounds(new Rectangle(-4000, -4000, 8000, 8000));
		this.camera.panToTimed(2000, 1000, 2);
		seconds(1);
		this.camera.setCameraBounds(new Rectangle(-1200, -1200, 2400, 2400));
		seconds(2);
		assertEquals(1200, this.camera.target.x, 0.01f);
		assertTrue(this.camera.isSettled(), "arrived");
		this.camera.setCameraBounds(new Rectangle(-4000, -4000, 8000, 8000));
		seconds(2);
		assertEquals(1200, this.camera.target.x, 0.01f, "no pan is left to go on");
	}

	@Test
	void aPanOfLessThanNoTimeIsThereAtOnce() {
		this.camera.scriptPanToTimed(1000, 500, -1);
		play(this.camera, 1);
		assertEquals(1000, this.camera.target.x, 0.01f);
		assertTrue(this.camera.isSettled());
	}

	@Test
	void thePlayerMovesTheCameraAgainOnceTheUnitItFollowedIsGone() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[] { 700, -300, 0 });
		this.camera.setTargetController(unit, 0, 0, true);
		this.camera.setOrientController(unit, 0, 0);
		play(this.camera, 2);
		assertEquals(700, this.camera.target.x, 0.01f);
		TestObjects.set(unit, "goneFromWorld", true);
		play(this.camera, 1);
		assertEquals(700, this.camera.target.x, 0.01f, "it stays where the unit was");
		this.camera.target.x += 300;
		play(this.camera, 1);
		assertEquals(1000, this.camera.target.x, 0.01f);
		assertNull(this.camera.getTargetControllerUnit());
		assertNull(TestObjects.get(this.camera, "orientUnit"));
	}

	private interface Order {
		void give(GameCameraManager to);
	}

	/** Orders of a script for given steps, several in one step now and then. */
	private static List<List<Order>> randomScene(final Random random, final RenderUnit unit, final int steps) {
		final float[] times = { 0, 0, 0.01f, 0.05f, 0.7f, 2, 5, 600 };
		final List<List<Order>> scene = new ArrayList<>();
		for (int step = 0; step < steps; step++) {
			final List<Order> orders = new ArrayList<>();
			for (int n = random.nextInt(12) == 0 ? 1 + random.nextInt(3) : 0; n > 0; n--) {
				final float time = times[random.nextInt(times.length)];
				final float x = random.nextInt(8000) - 4000;
				final float y = random.nextInt(8000) - 4000;
				final float angle = random.nextInt(1400) - 500;
				final CCameraField field = CCameraField.VALUES[random.nextInt(CCameraField.VALUES.length)];
				switch (random.nextInt(14)) {
				case 0:
					orders.add(to -> to.panToTimed(x, y, time));
					break;
				case 1:
					orders.add(to -> to.panTo(x, y));
					break;
				case 2:
					orders.add(to -> to.setField(field, angle, time));
					break;
				case 3:
					orders.add(to -> to.adjustField(field, angle, time));
					break;
				case 4:
				case 5: {
					final CustomCameraSetup setup = new CustomCameraSetup(Math.abs(angle), 50, Math.abs(y / 10), 0,
							Math.abs(x), 6000, 100, 50);
					setup.setDestPositionX(x);
					setup.setDestPositionY(y);
					orders.add(to -> to.applyCameraSetupForceDuration(setup, true, time));
					break;
				}
				case 6: {
					final CustomCameraSetup setup = new CustomCameraSetup(310, 60, Math.abs(angle), 0, 1000, 6000, 100, 0);
					orders.add(to -> to.applyCameraSetup(setup, false, false));
					break;
				}
				case 7:
					orders.add(to -> to.resetToGameCamera(time));
					break;
				case 8:
					orders.add(GameCameraManager::stopPan);
					break;
				case 9:
					orders.add(to -> to.setRotateMode(x, y, angle, time));
					break;
				case 10:
					orders.add(to -> to.setTargetController(unit, x / 10, y / 10, angle > 0));
					break;
				case 11:
					orders.add(to -> to.setCameraBounds(new Rectangle(-3000, -3000, 6000 - Math.abs(x), 6000 - Math.abs(y))));
					break;
				case 12:
					orders.add(to -> to.setSourceNoise(Math.abs(x) / 100, Math.abs(y), angle > 0));
					break;
				default:
					orders.add(to -> to.setOrientController(angle > 0 ? unit : null, x / 10, y / 10));
					break;
				}
			}
			scene.add(orders);
		}
		return scene;
	}

	private static final CCameraField[] READ = { CCameraField.TARGET_DISTANCE, CCameraField.ANGLE_OF_ATTACK,
			CCameraField.ROTATION, CCameraField.FIELD_OF_VIEW, CCameraField.ZOFFSET, CCameraField.ROLL };

	private static void read(final GameCameraManager from, final List<Float> to) {
		to.add(from.getNoisyTargetX());
		to.add(from.getNoisyTargetY());
		to.add(from.getNoisyTargetZ());
		to.add(from.getEyeX());
		to.add(from.getEyeY());
		to.add(from.getEyeZ());
		for (final CCameraField field : READ) {
			to.add(from.getField(field));
		}
	}

	/** What the scripts read at every step of the scene, with the frames of the given rate between the steps. */
	private List<Float> pathOf(final List<List<Order>> scene, final double framesAStep) {
		final GameCameraManager made = newCamera();
		TestObjects.set(made, "camera", new com.etheller.warsmash.viewer5.Camera());
		TestObjects.set(made, "worldUp", new Vector3(0, 0, 1));
		made.resize(new Rectangle(0, 0, 1600, 900));
		final List<Float> path = new ArrayList<>();
		double frames = 0;
		for (final List<Order> orders : scene) {
			this.tick++;
			for (final Order order : orders) {
				made.runAtSimulationStep(() -> order.give(made));
			}
			read(made, path);
			for (frames += framesAStep; frames >= 1; frames--) {
				made.frameTime((float) (0.05 / framesAStep), false);
				made.updateCamera();
			}
		}
		return path;
	}

	@Test
	void thePathIsTheSameAtAnyFrameRateAndSpeedAndStaysAPlace() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[] { 700, -300, 0 });
		for (int seed = 0; seed < 60; seed++) {
			final List<List<Order>> scene = randomScene(new Random(seed), unit, 600);
			final List<Float> path = pathOf(scene, 1);
			for (final float value : path) {
				assertTrue(Math.abs(value) < 100000, "seed " + seed + ": " + value);
			}
			// 60 and 144 frames a second, and 60 at three times and at half the speed
			for (final double framesAStep : new double[] { 3, 7.2, 1, 6 }) {
				assertEquals(path, pathOf(scene, framesAStep), "seed " + seed);
			}
			assertFalse(path.contains(Float.NaN));
		}
	}

	/** What a script's real may be at most: too much for a float. */
	private static final float ENDLESS = (float) Math.pow(2, 128);
	private static final float[] ODD = { ENDLESS, -ENDLESS, 3e38f, -3e38f, 1e20f, -1e9f, 1e-30f, 0, -1, 1, 360, 1e6f };

	private static float odd(final Random random) {
		return ODD[random.nextInt(ODD.length)];
	}

	private static void oddOrder(final Random random, final GameCameraManager to, final List<String> log) {
		final CCameraField field = CCameraField.VALUES[random.nextInt(CCameraField.VALUES.length)];
		final float a = odd(random);
		final float b = odd(random);
		final float time = odd(random);
		final int kind = random.nextInt(11);
		log.add(kind + " " + field + " " + a + " " + b + " " + time);
		switch (kind) {
		case 0:
			to.scriptPanToTimed(a, b, time);
			break;
		case 1:
			to.panTo(a, b);
			break;
		case 2:
			to.setField(field, a, time);
			break;
		case 3:
			to.adjustField(field, a, time);
			break;
		case 4:
		case 5: {
			final CustomCameraSetup setup = new CustomCameraSetup(a, b, a, b, a, b, a, b);
			setup.setField(CCameraField.LOCAL_PITCH, a);
			setup.setField(CCameraField.LOCAL_ROLL, b);
			setup.setDestPositionX(a);
			setup.setDestPositionY(b);
			if (kind == 4) {
				to.applyCameraSetupForceDuration(setup, true, time);
			}
			else {
				setup.setDestDuration(time);
				setup.setFieldDuration(field, time);
				to.applyCameraSetup(setup, true, a > 0);
			}
			break;
		}
		case 6:
			to.scriptJumpTo(a, b);
			break;
		case 7:
			to.setRotateMode(a, b, a, time);
			break;
		case 8:
			to.setSourceNoise(a, b, time > 0);
			break;
		case 9:
			to.setTargetNoise(a, b, time > 0);
			break;
		default:
			to.setTargetZOffset(a, time);
			break;
		}
	}

	@Test
	void theGameCameraComesBackWhateverValuesAScriptGave() {
		for (int seed = 0; seed < 3000; seed++) {
			final Random random = new Random(seed);
			this.camera = newCamera();
			this.camera.setCameraBounds(new Rectangle(-4000, -4000, 8000, 8000));
			final List<String> log = new ArrayList<>();
			for (int i = random.nextInt(12); i >= 0; i--) {
				oddOrder(random, this.camera, log);
				play(this.camera, random.nextInt(8));
			}
			final float time = random.nextInt(3);
			log.add("reset in " + time);
			final String what = "seed " + seed + " " + log;
			this.camera.setSourceNoise(0, 0, false);
			this.camera.setTargetNoise(0, 0, false);
			this.camera.resetToGameCamera(time);
			this.camera.scriptPanToTimed(1000, 500, time);
			seconds(time + 0.2f);
			final List<Float> read = new ArrayList<>();
			read(this.camera, read);
			final GameCameraManager fresh = newCamera();
			fresh.setCameraBounds(new Rectangle(-4000, -4000, 8000, 8000));
			fresh.scriptJumpTo(1000, 500);
			play(fresh, 2);
			final List<Float> wanted = new ArrayList<>();
			read(fresh, wanted);
			for (int i = 0; i < wanted.size(); i++) {
				final float off = read.get(i) - wanted.get(i);
				// an angle of a full circle is one of none
				assertTrue((Math.abs(off) < 0.05f) || ((i > 6) && (Math.abs(Math.abs(off) - (2 * Math.PI)) < 0.01f)),
						() -> "value " + read + " for " + wanted + ", " + what);
			}
			// a way of hardly any length may take longer by rounding
			seconds(2 * time);
			assertTrue(this.camera.isSettled(), what);
		}
	}

	private static void runOn(final GameCameraManager camera, final Order order) {
		camera.runAtSimulationStep(() -> order.give(camera));
	}

	@Test
	void aSceneSavedAtAnyMomentGoesOnTheSame() {
		final CUnit simulationUnit = TestObjects.allocate(CUnit.class);
		TestObjects.set(simulationUnit, "handleId", 77);
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "simulationUnit", simulationUnit);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[] { 700, -300, 0 });
		for (int seed = 0; seed < 300; seed++) {
			final Random random = new Random(seed);
			final List<List<Order>> scene = randomScene(random, unit, 300);
			this.camera = newCamera();
			GameCameraManager loaded = newCamera();
			for (int step = 0; step < scene.size(); step++) {
				this.tick++;
				if (random.nextInt(20) == 0) {
					final Rectangle bounds = loaded.getCameraBounds();
					final SavedCamera saved = loaded.capture();
					final int at = this.tick;
					loaded = newCamera();
					this.tick = at;
					// the interface keeps the bounds
					loaded.setCameraBounds(bounds);
					loaded.restore(saved, handle -> unit, file -> null);
				}
				for (final Order order : scene.get(step)) {
					runOn(this.camera, order);
					runOn(loaded, order);
				}
				final List<Float> one = new ArrayList<>();
				final List<Float> other = new ArrayList<>();
				read(this.camera, one);
				read(loaded, other);
				assertEquals(one, other, "seed " + seed + ", step " + step);
			}
		}
	}

	@Test
	void aPanIsAsSmoothAtAnySpeedOfTheGame() {
		for (final double speed : new double[] { 0.5, 1, 2, 3 }) {
			this.camera = newCamera();
			TestObjects.set(this.camera, "camera", new com.etheller.warsmash.viewer5.Camera());
			TestObjects.set(this.camera, "worldUp", new Vector3(0, 0, 1));
			this.camera.resize(new Rectangle(0, 0, 1600, 900));
			this.camera.scriptPanToTimed(6000, 0, 10);
			double due = 0;
			float shown = 0;
			// what a frame of a sixtieth of a second shows of 600 a second
			final float way = (float) (600 * speed / 60);
			for (int frame = 0; frame < 120; frame++) {
				for (due += (speed / 60) * STEPS_A_SECOND; due >= 1; due--) {
					this.tick++;
				}
				if (frame == 40) {
					// the game waits for something, and the steps of that time are never made
					this.camera.frameTime(0.2f, (float) (0.2 * speed), false);
				}
				else {
					this.camera.frameTime(1f / 60, (float) (speed / 60), false);
				}
				this.camera.updateCamera();
				final float now = this.camera.getShownTarget().x;
				if (((frame > 10) && (frame < 40)) || (frame > 60)) {
					assertEquals(way, now - shown, way * 0.05f, "speed " + speed + ", frame " + frame);
				}
				shown = now;
			}
		}
	}
}

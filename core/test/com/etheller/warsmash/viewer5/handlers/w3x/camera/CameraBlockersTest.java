package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptSwitches;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The areas a script keeps the player's camera out of. */
class CameraBlockersTest {
	private final Rectangle rect = new Rectangle(0, 0, 512, 512);
	private final ScriptSwitches switches = new ScriptSwitches();
	private Field currentField;
	private Object savedOptions;
	private int tick;
	private GameCameraManager camera;

	@BeforeEach
	void aCameraBesideABlocker() throws Exception {
		this.currentField = GameOptions.class.getDeclaredField("current");
		this.currentField.setAccessible(true);
		this.savedOptions = this.currentField.get(null);
		final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		this.currentField.set(null, constructor.newInstance());
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		this.camera = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1000, 1000));
		this.camera.target = new Vector3();
		this.camera.position = new Vector3();
		this.camera.setStepClock(() -> this.tick, (x, y) -> 0);
		this.camera.setCameraBounds(new Rectangle(-2000, -2000, 4000, 4000));
		steps(1);
		block(this.rect, true);
		this.camera.scriptJumpTo(-100, 250);
	}

	@AfterEach
	void restoreOptions() throws Exception {
		this.currentField.set(null, this.savedOptions);
	}

	private void block(final Rectangle area, final boolean enabled) {
		this.switches.setCameraBlocker(area, enabled);
		this.camera.setBlockers(this.switches.copyCameraBlockers());
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			this.camera.syncToGameStep();
		}
	}

	private void frame() {
		this.camera.applyVelocity(0.016f, false, false, false, false);
	}

	/** As a finger or a held mouse button does. */
	private void drag(final float x, final float y) {
		this.camera.target.set(x, y, 0);
		frame();
	}

	private void at(final float x, final float y) {
		assertEquals(x + ", " + y, this.camera.target.x + ", " + this.camera.target.y);
	}

	@Test
	void aScrollStopsAtTheEdge() {
		for (int i = 0; i < 30; i++) {
			this.camera.applyVelocity(0.016f, false, false, false, true);
		}
		assertEquals(0, this.camera.target.x);
		assertEquals(250, this.camera.target.y, 0.01f);
	}

	@Test
	void aMoveIntoABlockerEndsAtItsNearestEdge() {
		drag(100, 250);
		at(0, 250);
		drag(500, 500);
		at(512, 500);
		drag(250, 400);
		at(250, 512);
		this.camera.jumpTo(300, 20);
		at(300, 0);
		steps(3);
		frame();
		at(300, 0);
	}

	@Test
	void aPanOfThePlayerEndsAtTheEdge() {
		this.camera.panToTimed(100, 250, 0.25f);
		steps(10);
		at(0, 250);
		this.camera.panToTimed(100, 250, 0);
		frame();
		at(0, 250);
	}

	@Test
	void aScriptPutsTheCameraWhereItWants() {
		this.camera.panTo(256, 256);
		steps(40);
		frame();
		at(256, 256);
		steps(10);
		frame();
		at(256, 256);
		this.camera.scriptPanToTimed(200, 300, 0.5f);
		steps(20);
		frame();
		at(200, 300);
		final CustomCameraSetup setup = new CustomCameraSetup(320, 60, 45, 10, 2500, 4000, 100, 50);
		setup.setDestPositionX(100);
		setup.setDestPositionY(120);
		this.camera.applyCameraSetup(setup, true, false);
		steps(5);
		frame();
		at(100, 120);
	}

	@Test
	void theRestOfASmoothedScrollLeavesTheCameraWhereAScriptPutIt() {
		this.camera.setSmoothingFactor(10);
		this.camera.scriptJumpTo(-1500, 250);
		for (int i = 0; i < 20; i++) {
			this.camera.applyVelocity(0.016f, false, false, false, true);
		}
		this.camera.scriptJumpTo(200, 250);
		frame();
		assertEquals(200, this.camera.target.x, 40);
		assertEquals(true, this.camera.target.x > 200, "still coasting");
	}

	@Test
	void aBlockerTakenAwayLeavesTheCameraFree() {
		block(this.rect, false);
		drag(100, 250);
		at(100, 250);
	}

	@Test
	void theSameRectIsOneBlockerWhereItWasWhenEnabled() {
		block(this.rect, true);
		this.rect.setPosition(1000, 0);
		drag(100, 250);
		at(0, 250);
		block(this.rect, true);
		drag(100, 250);
		at(100, 250);
		drag(1100, 250);
		at(1000, 250);
		block(this.rect, false);
		drag(1100, 250);
		at(1100, 250);
	}

	@Test
	void thereIsNoWayBetweenTwoAdjoiningBlockers() {
		block(new Rectangle(512, 0, 512, 512), true);
		this.camera.scriptJumpTo(512, -50);
		drag(510, 100);
		at(512, -50);
		drag(512, 100);
		at(512, -50);
		drag(100, 0);
		at(100, 0);
	}

	@Test
	void anEdgeOutOfTheCameraBoundsIsNoPlaceToGo() {
		this.camera.setCameraBounds(new Rectangle(50, -2000, 1950, 4000));
		this.camera.scriptJumpTo(600, 250);
		drag(100, 250);
		at(600, 250);
	}

	@Test
	void aFollowedUnitDoesNotTakeTheCameraIntoABlocker() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "frameMode", true);
		final float[] location = { -50, 250, 0 };
		TestObjects.set(unit, "location", location);
		this.camera.setTargetController(unit, 0, 0, false);
		steps(1);
		at(-50, 250);
		location[0] = 60;
		steps(3);
		at(0, 250);
		location[0] = 600;
		steps(1);
		at(600, 250);
	}

	@Test
	void theCheckAllocatesNothing() {
		for (int i = 0; i < 7; i++) {
			block(new Rectangle(2000 + (i * 600), 0, 512, 512), true);
		}
		final long blocked = AllocatedBytes.perRun(() -> drag(100, 250));
		at(0, 250);
		this.camera.setBlockers(null);
		assertEquals(AllocatedBytes.perRun(() -> drag(100, 250)), blocked);
	}
}

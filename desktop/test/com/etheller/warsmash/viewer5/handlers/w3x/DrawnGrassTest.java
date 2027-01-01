package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The grass of a made-up map, all of whose ground is grass, up to the calls of the graphics card. */
class DrawnGrassTest {
	private static final float FRAME = 0.03f;
	/** As many indices as only a tuft has. */
	private static final int TUFT_INDICES = 18;

	private GL30 driver;
	private DrawnGame game;
	private int draws;
	private int tufts;
	private int uploads;

	@BeforeEach
	void start() throws Exception {
		DrawnGame.installBackend();
		this.driver = (GL30) TestObjects.get(DrawnGame.driver, "driver");
		TestObjects.set(DrawnGame.driver, "driver", Proxy.newProxyInstance(DrawnGrassTest.class.getClassLoader(),
				new Class<?>[] { GL30.class }, (proxy, method, args) -> {
					if (method.getName().equals("glDrawElementsInstanced") && ((Integer) args[1] == TUFT_INDICES)) {
						this.draws++;
						this.tufts += (Integer) args[4];
					}
					else if (method.getName().equals("glBufferData") && calledByGrass()) {
						this.uploads++;
					}
					return method.invoke(this.driver, args);
				}));
		this.game = new DrawnGame(new String(
				Files.readAllBytes(
						Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/remembered-buildings.j")),
				StandardCharsets.UTF_8).replace("\r\n", "\n"));
	}

	@AfterEach
	void end() {
		GameOptions.get().setGroundGrass(false);
		if (this.game != null) {
			this.game.dispose();
		}
		TestObjects.set(DrawnGame.driver, "driver", this.driver);
	}

	private static boolean calledByGrass() {
		for (final StackTraceElement line : new Throwable().getStackTrace()) {
			if (line.getClassName().endsWith(".GrassRenderer")) {
				return true;
			}
		}
		return false;
	}

	private void frame() {
		this.draws = 0;
		this.tufts = 0;
		this.uploads = 0;
		this.game.frames(1, FRAME);
	}

	private void lookAt(final float x, final float y) {
		final Vector3 target = (Vector3) TestObjects.get(TestObjects.get(this.game, "camera"), "target");
		target.x = x;
		target.y = y;
	}

	private static Map<String, Integer> ofGrass() {
		final Map<String, Integer> live = new TreeMap<>(DrawnGame.driver.counts());
		live.keySet().removeIf((name) -> !name.contains("Grass") && !name.startsWith("VertexArray")
				&& !name.startsWith("Framebuffer"));
		return live;
	}

	@Test
	void nothingIsMadeOrDrawnWhileTheSettingIsOff() {
		final Map<String, Integer> before = ofGrass();
		assertFalse(before.toString().contains("Grass"), before.toString());
		frame();
		assertEquals(0, this.draws);
		GameOptions.get().setGroundGrass(true);
		// it is made in one frame, and then the ground near the camera grows a piece in each
		for (int i = 0; (i < 10) && (this.draws == 0); i++) {
			frame();
		}
		assertTrue(this.draws > 0);
		assertTrue(ofGrass().toString().contains("Grass"));
		GameOptions.get().setGroundGrass(false);
		frame();
		assertEquals(0, this.draws);
		assertEquals(before, ofGrass());
	}

	@Test
	void leavingTheMapGivesAllOfItBack() {
		GameOptions.get().setGroundGrass(true);
		frame();
		this.game.dispose();
		this.game = null;
		assertFalse(ofGrass().toString().contains("Grass"), ofGrass().toString());
	}

	@Test
	void itIsSentOnceAndDrawnEachFrame() {
		GameOptions.get().setGroundGrass(true);
		lookAt(2000, 2000);
		this.game.frames(20, FRAME);
		frame();
		assertEquals(0, this.uploads);
		// The map is four chunks of at most 4096 tufts.
		assertTrue((this.draws > 0) && (this.draws <= 4), this.draws + " draws");
		assertTrue((this.tufts > 1000) && (this.tufts <= (4 * 4096)), this.tufts + " tufts");
	}

	@Test
	void onlyWhatIsInViewAndNearIsDrawn() {
		GameOptions.get().setGroundGrass(true);
		lookAt(2000, 2000);
		this.game.frames(20, FRAME);
		frame();
		final int all = this.draws;
		lookAt(300, 3900);
		this.game.frames(20, FRAME);
		frame();
		assertTrue((this.draws > 0) && (this.draws < all), this.draws + " of " + all);
		lookAt(2000, -9000);
		this.game.frames(20, FRAME);
		frame();
		assertEquals(0, this.draws);
	}

	/** A gap would tell of a building the player has not seen; the one that is seen has no tufts under it. */
	@Test
	void theGrassStandsWhereABuildingIsHiddenInTheFog() {
		GameOptions.get().setGroundGrass(true);
		lookAt(1000, 800);
		this.game.frames(40, FRAME);
		// the fog has just cleared from the building; all of the ground in view is looked at again in a few frames
		this.game.frames(10, FRAME);
		assertEquals(0, tuftsNear(1024, 896), "under the seen building");
		lookAt(3400, 700);
		this.game.frames(40, FRAME);
		assertTrue(tuftsNear(3456, 512) > 0, "under the unseen building");
	}

	private int tuftsNear(final float x, final float y) {
		int found = 0;
		for (final Object slot : (Object[]) TestObjects.get(TestObjects.get(this.game.viewer.terrain, "grass"), "slots")) {
			final float[] values = (float[]) TestObjects.get(slot, "tufts");
			for (int i = 0; (values != null) && (i < values.length); i += 6) {
				if ((Math.abs(values[i] - x) < 60) && (Math.abs(values[i + 1] - y) < 60)) {
					found++;
				}
			}
		}
		return found;
	}
}

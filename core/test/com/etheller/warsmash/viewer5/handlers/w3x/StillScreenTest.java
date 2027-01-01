package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.parsers.fdf.frames.FadingSpriteBatch;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.FrameLimiter;
import com.etheller.warsmash.util.IdleFrames;
import com.etheller.warsmash.viewer5.TextureLoadQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.HudViewport;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** The screen of a paused game in which nothing moves is drawn a few times a second, and at once when it is touched. */
class StillScreenTest extends WorldFrameRig {
	private static final int A_SECOND = 60;

	private final List<Runnable> posted = new ArrayList<>();
	private WarsmashGdxMapScreen screen;
	private FadingSpriteBatch batch;
	private boolean continuous = true;
	private float frameTime = 1 / 60f;
	private float interfaceTime;
	private float buttonX;
	private Application app;
	private Graphics graphics;

	@BeforeEach
	void openScreen() throws Exception {
		GdxNativesLoader.load();
		this.app = Gdx.app;
		this.graphics = Gdx.graphics;
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class }, (proxy, method, args) -> {
					if (method.getName().equals("postRunnable")) {
						synchronized (this.posted) {
							this.posted.add((Runnable) args[0]);
						}
						return null;
					}
					return method.invoke(this.app, args);
				});
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, args) -> {
					if (method.getName().equals("setContinuousRendering")) {
						this.continuous = (Boolean) args[0];
						return null;
					}
					if (method.getName().endsWith("DeltaTime")) {
						return this.frameTime;
					}
					return method.invoke(this.graphics, args);
				});
		this.batch = new FadingSpriteBatch();
		final Texture picture = TestObjects.allocate(Texture.class);
		final WarsmashUI ui = (WarsmashUI) Proxy.newProxyInstance(WarsmashUI.class.getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> {
					if (method.getName().equals("update")) {
						this.interfaceTime = (Float) args[0];
					}
					else if (method.getName().equals("afterFrame")) {
						this.batch.begin();
						this.batch.draw(picture, this.buttonX, 0, 100, 20);
						this.batch.end();
					}
					return method.getReturnType() == boolean.class ? false : null;
				});
		TestObjects.set(this.map, "deferredTextureLoads", new TextureLoadQueue(null, 1, 1));
		TestObjects.set(this.map, "pendingSaves", new ArrayDeque<>());
		TestObjects.set(this.map, "fastForwardTarget", -1);
		this.screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(this.screen, "viewer", this.map);
		TestObjects.set(this.screen, "meleeUI", ui);
		TestObjects.set(this.screen, "batch", this.batch);
		TestObjects.set(this.screen, "uiCamera", new OrthographicCamera());
		TestObjects.set(this.screen, "uiViewport", new HudViewport(1.6f, 1.2f, new OrthographicCamera()));
		TestObjects.set(this.screen, "idleFrames", new IdleFrames());
		TestObjects.set(this.screen, "heldPicture",
				TestObjects.allocate(WarsmashGdxMapScreen.class.getDeclaredField("heldPicture").getType()));
		TestObjects.set(this.screen, "filterScene", this.map.worldScene);
	}

	@AfterEach
	void closeScreen() {
		Gdx.app = this.app;
		Gdx.graphics = this.graphics;
	}

	private void frames(final int count) {
		for (int i = 0; i < count; i++) {
			this.screen.render(0);
		}
	}

	private void untilItRests() {
		for (int i = 0; (i < (2 * A_SECOND)) && this.continuous; i++) {
			frames(1);
		}
		assertFalse(this.continuous);
	}

	/** Waits for the frame that the rest itself asks for. */
	private void rest() throws InterruptedException {
		for (int i = 0; i < 500; i++) {
			synchronized (this.posted) {
				if (!this.posted.isEmpty()) {
					this.posted.forEach(Runnable::run);
					this.posted.clear();
					this.frameTime = 0.1f;
					return;
				}
			}
			Thread.sleep(10);
		}
		throw new AssertionError("no frame is asked for");
	}

	private void pause(final boolean paused) {
		this.map.setGamePaused(War3MapViewer.PauseSource.PLAYER, paused);
	}

	@Test
	void aPausedGameRestsAndAGameThatRunsDoesNot() throws InterruptedException {
		final int cap = FrameLimiter.getMaxFps();
		// the world is drawn, but no step comes due
		TestObjects.set(this.map, "timeScale", 0f);
		frames(3 * A_SECOND);
		assertTrue(this.continuous);
		pause(true);
		frames(A_SECOND / 2);
		assertTrue(this.continuous);
		untilItRests();
		for (int i = 0; i < 3; i++) {
			rest();
			frames(1);
			assertFalse(this.continuous);
			// a message fades in its own time
			assertEquals(0.1f, this.interfaceTime);
		}
		assertEquals(cap, FrameLimiter.getMaxFps());
	}

	@Test
	void aTouchIsShownAtOnceAndEndsTheRest() {
		pause(true);
		untilItRests();
		this.frameTime = 0.09f;
		frames(1);
		assertTrue(this.continuous);
		assertEquals(1 / 60f, this.interfaceTime);
		frames(A_SECOND / 2);
		assertTrue(this.continuous);
	}

	@Test
	void whatMovesByItselfEndsTheRest() throws InterruptedException {
		pause(true);
		untilItRests();
		rest();
		this.buttonX = 0.5f;
		frames(1);
		assertTrue(this.continuous);
		untilItRests();
		rest();
		this.map.worldScene.camera.move(new Vector3(10, 0, 0));
		frames(1);
		assertTrue(this.continuous);
	}

	@Test
	void aPictureThatMovesAllTheTimeIsNeverStill() {
		pause(true);
		for (int i = 0; i < (3 * A_SECOND); i++) {
			this.buttonX = i % 2;
			frames(1);
		}
		assertTrue(this.continuous);
	}

	@Test
	void theRestIsNotPlayedWhenTheGameGoesOn() {
		pause(true);
		untilItRests();
		final float before = (Float) TestObjects.get(this.map, "updateTime");
		this.frameTime = 0.09f;
		pause(false);
		frames(1);
		assertTrue(this.continuous);
		assertEquals(before, (Float) TestObjects.get(this.map, "updateTime"));
	}

	@Test
	void aScreenThatIsLeftDoesNotKeepTheNextOneAtRest() {
		pause(true);
		untilItRests();
		((IdleFrames) TestObjects.get(this.screen, "idleFrames")).stop();
		assertTrue(this.continuous);
	}
}

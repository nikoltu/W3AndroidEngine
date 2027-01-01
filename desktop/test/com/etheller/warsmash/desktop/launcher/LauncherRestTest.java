package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.LifecycleListener;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.Timer;
import com.etheller.warsmash.GlueBackdropRenderer;
import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.launcher.GameSetup;
import com.etheller.warsmash.launcher.LauncherStarts;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.lan.LanLauncherModel;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.IdleFrames;

/** The launcher in which nothing moves is drawn a few times a second, and at once when the mouse moves. */
class LauncherRestTest {
	private static final int A_SECOND = 60;

	@TempDir
	Path folder;
	private final List<Runnable> posted = new ArrayList<>();
	private final List<LifecycleListener> listeners = new ArrayList<>();
	private final Object[] before = { Gdx.app, Gdx.graphics, Gdx.gl, Gdx.gl20, Gdx.gl30, Gdx.input, Gdx.files };
	private boolean continuous = true;
	private int mouseX;
	private int boundArrays;
	private int draws;
	private int drawsWithoutArrays;
	private LauncherScreen screen;

	private static <T> T answering(final Class<T> type, final java.util.function.BiFunction<String, Object[], Object> answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Object given = answer.apply(method.getName(), args);
			if (given != null) {
				return given;
			}
			final Class<?> returned = method.getReturnType();
			return returned == boolean.class ? (Object) false : returned == int.class ? (Object) 0
					: returned == float.class ? (Object) 0f : returned == long.class ? (Object) 0L : null;
		}));
	}

	@BeforeEach
	void open() throws Exception {
		GdxNativesLoader.load();
		final CountingDrawing drawing = new CountingDrawing() {
			@Override
			public void glBindVertexArray(final int array) {
				super.glBindVertexArray(array);
				LauncherRestTest.this.boundArrays = array;
			}

			@Override
			public void glDrawElements(final int mode, final int count, final int type, final int offset) {
				super.glDrawElements(mode, count, type, offset);
				LauncherRestTest.this.draws++;
				if (LauncherRestTest.this.boundArrays == 0) {
					LauncherRestTest.this.drawsWithoutArrays++;
				}
			}
		};
		Gdx.gl = drawing;
		Gdx.gl20 = drawing;
		Gdx.gl30 = drawing;
		Gdx.app = answering(Application.class, (name, args) -> {
			if (name.equals("postRunnable")) {
				synchronized (this.posted) {
					this.posted.add((Runnable) args[0]);
				}
			}
			else if (name.equals("addLifecycleListener")) {
				this.listeners.add((LifecycleListener) args[0]);
			}
			return name.equals("getType") ? Application.ApplicationType.Desktop : null;
		});
		Gdx.graphics = answering(Graphics.class, (name, args) -> {
			if (name.equals("setContinuousRendering")) {
				this.continuous = (Boolean) args[0];
			}
			return name.equals("getWidth") || name.equals("getBackBufferWidth") ? (Object) 1280
					: name.equals("getHeight") || name.equals("getBackBufferHeight") ? (Object) 720
							: name.endsWith("DeltaTime") ? (Object) (1 / 60f) : null;
		});
		Gdx.input = answering(Input.class, (name, args) -> name.equals("getX") ? this.mouseX : null);
		Gdx.files = answering(Files.class, (name, args) -> new FileHandle((String) args[0]));

		this.screen = TestObjects.allocate(LauncherScreen.class);
		final DesktopStore store = new DesktopStore(new KeptPreferences(this.folder.resolve("launcher.prefs").toFile()));
		set("idleFrames", new IdleFrames());
		set("starts", new LauncherStarts(this.folder.resolve("crashes").toFile()));
		set("preferences", store);
		set("gui", new Gui());
		set("dataFailed", true);
		set("updateHandled", true);
		set("setupPointerChecked", true);
		set("strings", new LauncherStrings(LauncherScreen.class.getResourceAsStream("/strings.xml")));
		set("stoppedImportOffered", true);
		set("setupSearched", true);
		set("setupEmblem", new TextureRegion(NoTexture.make()));
		set("gameSetup", new GameSetup(null));
		set("page", LauncherScreen.Page.HOME);
		set("dialog", LauncherScreen.Dialog.NONE);
		set("sceneKeys", new String[GlueBackdropRenderer.LAYERS]);
		set("recordings", new SceneRecording[GlueBackdropRenderer.LAYERS]);
		final LanPages lan = TestObjects.allocate(LanPages.class);
		TestObjects.set(lan, "model", TestObjects.allocate(LanLauncherModel.class));
		set("lan", lan);
	}

	@AfterEach
	void close() {
		((IdleFrames) TestObjects.get(this.screen, "idleFrames")).stop();
		Gdx.app = (Application) this.before[0];
		Gdx.graphics = (Graphics) this.before[1];
		Gdx.gl = (GL20) this.before[2];
		Gdx.gl20 = (GL20) this.before[3];
		Gdx.gl30 = (GL30) this.before[4];
		Gdx.input = (Input) this.before[5];
		Gdx.files = (Files) this.before[6];
	}

	private void set(final String field, final Object value) {
		TestObjects.set(this.screen, field, value);
	}

	private void frames(final int count) {
		for (int i = 0; i < count; i++) {
			this.screen.render(1 / 60f);
		}
	}

	@Test
	void theFirstPageShownEndsTheCountOfCrashedStarts() throws Exception {
		final Path crashes = this.folder.resolve("crashes");
		java.nio.file.Files.write(crashes, new byte[LauncherStarts.CRASHES]);
		((LauncherStarts) TestObjects.get(this.screen, "starts")).launcherStarts();
		frames(1);
		assertTrue(java.nio.file.Files.exists(crashes));
		frames(1);
		assertFalse(java.nio.file.Files.exists(crashes));
	}

	@Test
	void theFirstWindowRestsUntilTheMouseMoves() {
		untilItRests();
		this.mouseX = 5;
		frames(1);
		assertTrue(this.continuous);
	}

	private void untilItRests() {
		for (int i = 0; (i < (2 * A_SECOND)) && this.continuous; i++) {
			frames(1);
		}
		assertFalse(this.continuous);
	}

	private void assertNoRest() {
		for (int i = 0; i < (2 * A_SECOND); i++) {
			frames(1);
			assertTrue(this.continuous);
		}
	}

	@Test
	void aSceneGoesOn() {
		set("renderer", TestObjects.allocate(GlueBackdropRenderer.class));
		final String[] scenes = new String[GlueBackdropRenderer.LAYERS];
		set("sceneKeys", scenes);
		scenes[0] = "MainMenu";
		assertNoRest();
		scenes[0] = null;
		untilItRests();
	}

	@Test
	void aRecordedSceneGoesOnUnlessItIsAStillOne() {
		final SceneRecording recording = TestObjects.allocate(SceneRecording.class);
		TestObjects.set(recording, "animated", true);
		final SceneRecording[] recordings = new SceneRecording[GlueBackdropRenderer.LAYERS];
		recordings[0] = recording;
		set("recordings", recordings);
		assertNoRest();
		TestObjects.set(recording, "animated", false);
		untilItRests();
	}

	/** Others join, leave and write without anything the player does here. */
	@Test
	void thePagesOfTheNetworkGoOn() {
		set("page", LauncherScreen.Page.LAN);
		assertNoRest();
	}

	/** Then maps are fetched with a browser, which the page of the maps finds in the player's folder. */
	@Test
	void theRestGoesOnWhileAnotherWindowHasTheFocus() throws InterruptedException {
		Timer.schedule(new Timer.Task() {
			@Override
			public void run() {
			}
		}, 1000);
		assertFalse(this.listeners.isEmpty());
		this.listeners.forEach(LifecycleListener::pause);
		untilItRests();
		for (int k = 0; k < 3; k++) {
			boolean asked = false;
			for (int i = 0; (i < 200) && !asked; i++) {
				Thread.sleep(10);
				synchronized (this.posted) {
					asked = !this.posted.isEmpty();
					this.posted.forEach(Runnable::run);
					this.posted.clear();
				}
			}
			assertTrue(asked, "no frame is asked for");
			frames(1);
			assertFalse(this.continuous);
		}
	}

	/** No other keeps a vertex array object bound here, without which nothing is drawn. */
	@Test
	void thePagesAreDrawnWithTheirOwnVertexArrays() {
		frames(1);
		assertTrue(this.draws > 0);
		assertEquals(0, this.drawsWithoutArrays);
	}
}

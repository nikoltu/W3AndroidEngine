package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.etheller.warsmash.desktop.DesktopScreens;
import com.etheller.warsmash.input.WindowMode;

class LauncherWindowTest {
	@Test
	void aWindowThatIsTooSmallGrowsToTheLeastSize() {
		assertArrayEquals(new int[] { 1280, 720 }, LauncherWindow.grown(900, 500, 1920, 1080));
		assertArrayEquals(new int[] { 1500, 720 }, LauncherWindow.grown(1500, 500, 1920, 1080));
		assertNull(LauncherWindow.grown(1280, 720, 1920, 1080));
	}

	private static final int[] MAIN = { 0, 0, 1920, 1040 };
	private static final int[] LEFT = { -2560, -200, 0, 1240 };

	@Test
	void aWindowOpensOnTheScreenItWasLeftOn() {
		final List<int[]> both = Arrays.asList(MAIN, LEFT);
		assertArrayEquals(new int[] { -2300, 40, 2400, 1300 },
				LauncherWindow.restored(new int[] { -2300, 40, 2400, 1300 }, both, 1920, 1080));
		assertArrayEquals(new int[] { 200, 100, 1280, 720 },
				LauncherWindow.restored(new int[] { 200, 100, 1280, 720 }, both, 1920, 1080));
		// a maximized window has its frame outside the screen
		assertArrayEquals(new int[] { -8, -8, 1920, 1009 },
				LauncherWindow.restored(new int[] { -8, -8, 1920, 1009 }, both, 1920, 1080));
		assertArrayEquals(new int[] { 0, 0, 1280, 720 },
				LauncherWindow.restored(new int[] { -1, -1, 1280, 720 }, both, 1920, 1080));
	}

	@Test
	void aWindowWhoseScreenIsGoneOpensInTheMiddleOfTheMainOne() {
		final List<int[]> main = Collections.singletonList(MAIN);
		assertArrayEquals(new int[] { -1, -1, 1920, 1080 },
				LauncherWindow.restored(new int[] { -2300, 40, 2200, 1300 }, main, 1920, 1080));
		assertArrayEquals(new int[] { -1, -1, 1280, 720 },
				LauncherWindow.restored(new int[] { 100, 1000, 1280, 720 }, main, 1920, 1080));
		assertArrayEquals(new int[] { -1, -1, 1280, 720 }, LauncherWindow.restored(new int[] { 1900, 40, 1280, 720 },
				Collections.emptyList(), 1920, 1080));
	}

	@Test
	void itNeverGrowsPastTheScreen() {
		assertNull(LauncherWindow.grown(1024, 700, 1024, 700));
		assertArrayEquals(new int[] { 1024, 720 }, LauncherWindow.grown(800, 600, 1024, 768));
	}

	private static Preferences preferences(final java.util.Map<String, Object> values) {
		return (Preferences) java.lang.reflect.Proxy.newProxyInstance(Preferences.class.getClassLoader(),
				new Class<?>[] { Preferences.class },
				(proxy, method, arguments) -> values.getOrDefault(arguments[0], arguments.length > 1 ? arguments[1] : null));
	}

	private static LwjglApplicationConfiguration opened(final java.util.Map<String, Object> kept,
			final boolean forceWindow, final List<int[]> screens) {
		final LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
		LauncherWindow.configure(config, preferences(kept), forceWindow, new Graphics.DisplayMode(1920, 1080, 60, 32) {
		}, screens, screens);
		return config;
	}

	@Test
	void aBorderlessWindowCoversTheWholeScreenTheWindowWasOn() {
		final List<int[]> screens = Arrays.asList(DesktopScreens.screen(new Rectangle(0, 0, 1097, 617), 1920, 1080),
				DesktopScreens.screen(new Rectangle(-2560, -100, 2048, 1152), 2560, 1440));
		final java.util.Map<String, Object> kept = new java.util.HashMap<>();
		kept.put(LauncherScreen.KEY_FULLSCREEN, true);
		kept.put(LauncherScreen.KEY_BORDERLESS, true);
		kept.put(LauncherScreen.KEY_WINDOW, "-2300,40,1280,720");
		LwjglApplicationConfiguration config = opened(kept, false, screens);
		assertTrue(config.undecorated);
		assertFalse(config.fullscreen);
		assertArrayEquals(new int[] { -2560, -100, 2560, 1440 },
				new int[] { config.x, config.y, config.width, config.height });

		config = opened(kept, false, screens.subList(0, 1));
		assertArrayEquals(new int[] { 0, 0, 1920, 1080 }, new int[] { config.x, config.y, config.width, config.height },
				"its screen was unplugged");
		kept.remove(LauncherScreen.KEY_WINDOW);
		config = opened(kept, false, screens);
		assertArrayEquals(new int[] { 0, 0, 1920, 1080 }, new int[] { config.x, config.y, config.width, config.height });

		config = opened(kept, true, screens);
		assertFalse(config.undecorated || config.fullscreen, "a window was asked for");
		kept.put(LauncherScreen.KEY_BORDERLESS, false);
		config = opened(kept, false, screens);
		assertTrue(config.fullscreen && !config.undecorated);
	}

	@Test
	void altAndEnterFillTheScreenInTheWayChosenLast() {
		final Graphics before = Gdx.graphics;
		final boolean[] fullscreen = { false };
		Gdx.graphics = (Graphics) java.lang.reflect.Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, arguments) -> fullscreen[0]);
		final String key = "org.lwjgl.opengl.Window.undecorated";
		try {
			final java.util.Map<String, Object> kept = new java.util.HashMap<>();
			assertEquals(WindowMode.FULLSCREEN, LauncherWindow.toggled(preferences(kept)));
			kept.put(LauncherScreen.KEY_BORDERLESS, true);
			assertEquals(WindowMode.BORDERLESS, LauncherWindow.toggled(preferences(kept)));
			System.setProperty(key, "true");
			assertEquals(WindowMode.BORDERLESS, LauncherWindow.mode());
			assertEquals(WindowMode.WINDOW, LauncherWindow.toggled(preferences(kept)));
			fullscreen[0] = true;
			assertEquals(WindowMode.FULLSCREEN, LauncherWindow.mode());
			assertEquals(WindowMode.WINDOW, LauncherWindow.toggled(preferences(kept)));
		}
		finally {
			System.clearProperty(key);
			Gdx.graphics = before;
		}
	}
}

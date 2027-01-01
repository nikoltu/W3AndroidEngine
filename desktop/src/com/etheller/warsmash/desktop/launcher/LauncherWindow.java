package com.etheller.warsmash.desktop.launcher;

import java.io.File;
import java.util.Collections;
import java.util.List;

import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics.DisplayMode;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl.LwjglFileHandle;
import com.badlogic.gdx.backends.lwjgl.LwjglPreferences;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.desktop.DesktopScreens;
import com.etheller.warsmash.input.WindowMode;

/** The launcher's window: fullscreen, a borderless window over the whole screen or a window of the size and place the player left it at. */
public final class LauncherWindow {
	/** LWJGL reads it whenever it opens the window, so it stays set for as long as the window has no frame. */
	private static final String UNDECORATED = "org.lwjgl.opengl.Window.undecorated";

	private LauncherWindow() {
	}

	/** The window the program opens with, from the launcher's preferences; before the application starts. */
	public static void configure(final LwjglApplicationConfiguration config, final boolean forceWindow) {
		final Preferences preferences = new LwjglPreferences(new LwjglFileHandle(
				new File(config.preferencesDirectory, LauncherScreen.PREFERENCES), config.preferencesFileType));
		final DisplayMode desktop = LwjglApplicationConfiguration.getDesktopDisplayMode();
		configure(config, preferences, forceWindow, desktop, DesktopScreens.screens(), DesktopScreens.workAreas());
	}

	static void configure(final LwjglApplicationConfiguration config, final Preferences preferences,
			final boolean forceWindow, final DisplayMode desktop, final List<int[]> screens, final List<int[]> workAreas) {
		final WindowMode mode = forceWindow ? WindowMode.WINDOW : kept(preferences);
		config.fullscreen = mode == WindowMode.FULLSCREEN;
		if (config.fullscreen) {
			config.width = desktop.width;
			config.height = desktop.height;
			return;
		}
		final int[] stored = stored(preferences);
		if (mode == WindowMode.BORDERLESS) {
			final int[] screen = covered(stored, screens, desktop.width, desktop.height);
			config.undecorated = true;
			config.x = screen[0];
			config.y = screen[1];
			config.width = screen[2] - screen[0];
			config.height = screen[3] - screen[1];
		}
		else if (stored != null) {
			final int[] window = restored(stored, workAreas, desktop.width, desktop.height);
			config.x = window[0];
			config.y = window[1];
			config.width = Math.max(Math.min(desktop.width, LauncherScreen.MIN_WIDTH), window[2]);
			config.height = Math.max(Math.min(desktop.height, LauncherScreen.MIN_HEIGHT), window[3]);
		}
		else {
			// A first start: most of the screen, in the 16:9 the pages are drawn for, and never below 1280x720.
			config.width = Math.max(LauncherScreen.MIN_WIDTH, Math.min(desktop.width - 160, ((desktop.height - 160) * 16) / 9));
			config.height = Math.max(LauncherScreen.MIN_HEIGHT, (config.width * 9) / 16);
			config.width = Math.min(config.width, desktop.width);
			config.height = Math.min(config.height, desktop.height);
		}
	}

	/** The size a window that is smaller than the pages need goes to, but no larger than the screen; null when it stays. */
	static int[] grown(final int width, final int height, final int screenW, final int screenH) {
		final int leastW = Math.min(LauncherScreen.MIN_WIDTH, screenW);
		final int leastH = Math.min(LauncherScreen.MIN_HEIGHT, screenH);
		return (width < leastW) || (height < leastH) ? new int[] { Math.max(leastW, width), Math.max(leastH, height) }
				: null;
	}

	/**
	 * Where a window goes that was left at a place and size: there, on whichever screen that is, or in the middle of the
	 * main one (-1, -1 for LWJGL) when that screen is gone, and no larger than the screen it is on.
	 */
	static int[] restored(final int[] stored, final List<int[]> screens, final int mainWidth, final int mainHeight) {
		final int[] screen = DesktopScreens.holding(stored[0], stored[1], stored[2], screens.isEmpty()
				? Collections.singletonList(new int[] { 0, 0, mainWidth, mainHeight }) : screens);
		if (screen == null) {
			return new int[] { -1, -1, Math.min(mainWidth, stored[2]), Math.min(mainHeight, stored[3]) };
		}
		// -1 is no place to LWJGL
		return new int[] { stored[0] == -1 ? 0 : stored[0], stored[1] == -1 ? 0 : stored[1],
				Math.min(screen[2] - screen[0], stored[2]), Math.min(screen[3] - screen[1], stored[3]) };
	}

	private static int[] stored(final Preferences preferences) {
		final String[] parts = preferences.getString(LauncherScreen.KEY_WINDOW, "").split(",");
		if (parts.length != 4) {
			return null;
		}
		try {
			final int[] values = new int[4];
			for (int i = 0; i < 4; i++) {
				values[i] = Integer.parseInt(parts[i].trim());
			}
			return values;
		}
		catch (final NumberFormatException e) {
			return null;
		}
	}

	/** Keeps the window's place and size for the next start; one over the whole screen keeps the last window's. */
	static void remember(final Preferences preferences, final Runnable write) {
		// Windows puts a minimized window far outside every screen
		if (Gdx.graphics.isFullscreen() || isBorderless() || !Display.isCreated() || !Display.isVisible()
				|| GameDataFolders.standingInForFullscreen()) {
			return;
		}
		final String value = Display.getX() + "," + Display.getY() + "," + Gdx.graphics.getWidth() + ","
				+ Gdx.graphics.getHeight();
		if (!value.equals(preferences.getString(LauncherScreen.KEY_WINDOW, ""))) {
			preferences.putString(LauncherScreen.KEY_WINDOW, value);
			write.run();
		}
	}

	/** The screen with the window that was left at that place, as left, top, right and bottom; else the main one. */
	static int[] covered(final int[] stored, final List<int[]> screens, final int mainWidth, final int mainHeight) {
		final int[] screen = stored == null ? null : DesktopScreens.holding(stored[0], stored[1], stored[2], screens);
		return screen == null ? new int[] { 0, 0, mainWidth, mainHeight } : screen;
	}

	/** What is kept: that the screen is filled, which older versions read too, and in which of the two ways. */
	private static WindowMode kept(final Preferences preferences) {
		return preferences.getBoolean(LauncherScreen.KEY_FULLSCREEN, false) ? filling(preferences) : WindowMode.WINDOW;
	}

	private static WindowMode filling(final Preferences preferences) {
		return preferences.getBoolean(LauncherScreen.KEY_BORDERLESS, false) ? WindowMode.BORDERLESS
				: WindowMode.FULLSCREEN;
	}

	/** Alt and Enter: a window fills the screen in the way chosen last, and what fills it becomes a window. */
	public static WindowMode toggled(final Preferences preferences) {
		return mode() == WindowMode.WINDOW ? filling(preferences) : WindowMode.WINDOW;
	}

	public static boolean isBorderless() {
		return Boolean.getBoolean(UNDECORATED) && !Gdx.graphics.isFullscreen();
	}

	public static WindowMode mode() {
		return Gdx.graphics.isFullscreen() || GameDataFolders.standingInForFullscreen() ? WindowMode.FULLSCREEN
				: isBorderless() ? WindowMode.BORDERLESS : WindowMode.WINDOW;
	}

	/** Opens the window without a frame over that screen. */
	static void cover(final int[] screen) {
		open(screen[2] - screen[0], screen[3] - screen[1], true);
		Display.setLocation(screen[0], screen[1]);
	}

	public static void setMode(final Preferences preferences, final Runnable write, final WindowMode mode) {
		remember(preferences, write);
		preferences.putBoolean(LauncherScreen.KEY_FULLSCREEN, mode != WindowMode.WINDOW);
		if (mode != WindowMode.WINDOW) {
			preferences.putBoolean(LauncherScreen.KEY_BORDERLESS, mode == WindowMode.BORDERLESS);
		}
		write.run();
		GameDataFolders.endStandingIn();
		final int[] stored = stored(preferences);
		final DisplayMode desktop = Gdx.graphics.getDisplayMode();
		if (mode == WindowMode.BORDERLESS) {
			cover(covered(stored, DesktopScreens.screens(), desktop.width, desktop.height));
			return;
		}
		if (mode == WindowMode.FULLSCREEN) {
			fill();
			return;
		}
		final int[] window = stored != null ? restored(stored, DesktopScreens.workAreas(), desktop.width, desktop.height)
				: new int[] { -1, -1, Math.min(desktop.width, Math.max(LauncherScreen.MIN_WIDTH, (desktop.width * 3) / 4)),
						Math.min(desktop.height, Math.max(LauncherScreen.MIN_HEIGHT, (desktop.height * 3) / 4)) };
		open(window[2], window[3], false);
		Display.setLocation(window[0], window[1]);
	}

	static void fill() {
		System.setProperty(UNDECORATED, "false");
		Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
	}

	private static void open(final int width, final int height, final boolean bare) {
		final boolean other = bare != isBorderless();
		System.setProperty(UNDECORATED, Boolean.toString(bare));
		if (other && !Gdx.graphics.isFullscreen() && (width == Gdx.graphics.getWidth())
				&& (height == Gdx.graphics.getHeight())) {
			// libGDX keeps a window that has the size already, with or without its frame.
			try {
				Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(width, height));
			}
			catch (final LWJGLException e) {
				throw new GdxRuntimeException(e);
			}
		}
		Gdx.graphics.setWindowedMode(width, height);
		// A resizable window keeps a thin frame even without its title, and libGDX has just made it one.
		Display.setResizable(!bare);
	}
}

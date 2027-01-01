package com.etheller.warsmash.desktop;

import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.ArrayList;
import java.util.List;

/** Where the screens of the desktop are, in the pixels windows are placed in, and what of a window is on them. */
public final class DesktopScreens {
	/** As much of a window as has to be on a screen for the player to take hold of it. */
	private static final int HOLD = 100;
	/** A maximized window has its frame outside the screen. */
	private static final int FRAME = 16;

	private DesktopScreens() {
	}

	/** Left, top, right and bottom of the part of each screen that the taskbar leaves free; none without a desktop. */
	public static List<int[]> workAreas() {
		final List<int[]> areas = new ArrayList<>();
		try {
			for (final GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
				final GraphicsConfiguration screen = device.getDefaultConfiguration();
				areas.add(workArea(screen.getBounds(), Toolkit.getDefaultToolkit().getScreenInsets(screen),
						screen.getDefaultTransform().getScaleX(), screen.getDefaultTransform().getScaleY()));
			}
		}
		catch (final HeadlessException e) {
			areas.clear();
		}
		return areas;
	}

	/** Left, top, right and bottom of each whole screen; none without a desktop. */
	public static List<int[]> screens() {
		final List<int[]> screens = new ArrayList<>();
		try {
			for (final GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
				final GraphicsConfiguration screen = device.getDefaultConfiguration();
				screens.add(screen(screen.getBounds(), device.getDisplayMode().getWidth(),
						device.getDisplayMode().getHeight()));
			}
		}
		catch (final HeadlessException e) {
			screens.clear();
		}
		return screens;
	}

	/** Its bounds are rounded to units of its scale, so its size is taken from the mode it runs in. */
	public static int[] screen(final Rectangle bounds, final int width, final int height) {
		return new int[] { bounds.x, bounds.y, bounds.x + width, bounds.y + height };
	}

	/** AWT tells where a screen starts in pixels, and its size and its insets in units of its scale. */
	static int[] workArea(final Rectangle bounds, final Insets insets, final double scaleX, final double scaleY) {
		return new int[] { bounds.x + (int) Math.round(insets.left * scaleX),
				bounds.y + (int) Math.round(insets.top * scaleY),
				bounds.x + (int) Math.round((bounds.width - insets.right) * scaleX),
				bounds.y + (int) Math.round((bounds.height - insets.bottom) * scaleY) };
	}

	/** The area around the free parts of all screens that the window reaches onto, or null when it is on none. */
	static int[] areaUnder(final int[] window, final List<int[]> screens) {
		int[] area = null;
		for (final int[] screen : screens) {
			if ((Math.min(window[2], screen[2]) <= Math.max(window[0], screen[0]))
					|| (Math.min(window[3], screen[3]) <= Math.max(window[1], screen[1]))) {
				continue;
			}
			if (area == null) {
				area = screen.clone();
				continue;
			}
			area[0] = Math.min(area[0], screen[0]);
			area[1] = Math.min(area[1], screen[1]);
			area[2] = Math.max(area[2], screen[2]);
			area[3] = Math.max(area[3], screen[3]);
		}
		return area;
	}

	/**
	 * Whether what draws in the window has to hear of its size. One without an area, as pushed together at its edge or
	 * minimized by some window managers, has no room to lay anything out in: the size after it counts.
	 */
	public static boolean isResized(final boolean told, final int width, final int height, final int knownWidth,
			final int knownHeight) {
		return (width > 0) && (height > 0) && (told || (width != knownWidth) || (height != knownHeight));
	}

	/** The screen with most of a window of that place and width that can be taken hold of there, or null, as when it was unplugged. */
	public static int[] holding(final int x, final int y, final int width, final List<int[]> screens) {
		int[] holding = null;
		int most = HOLD - 1;
		for (final int[] screen : screens) {
			final int shared = Math.min(x + width, screen[2]) - Math.max(x, screen[0]);
			if ((shared > most) && (y >= (screen[1] - FRAME)) && ((y + HOLD) <= screen[3])) {
				most = shared;
				holding = screen;
			}
		}
		return holding;
	}
}

package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Insets;
import java.awt.Rectangle;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

class HeldPointerTest {
	private static final class Window implements HeldPointer.Window {
		private boolean active = true;
		private final int[] client = { 0, 35, 3440, 1404 };
		private int[] workArea = { 0, 0, 3440, 1392 };
		private int[] confined;
		private boolean arrowHidden;
		private int x = 100;
		private int y = 100;
		private String standing;

		@Override
		public boolean isActive() {
			return this.active;
		}

		@Override
		public int[] client() {
			return this.client;
		}

		@Override
		public int[] workArea() {
			return this.workArea;
		}

		@Override
		public void confine(final int[] rect) {
			this.confined = rect;
		}

		@Override
		public void hideArrow(final boolean hidden) {
			this.arrowHidden = hidden;
		}

		@Override
		public int pointerX() {
			return this.x;
		}

		@Override
		public int pointerY() {
			return this.y;
		}

		@Override
		public void standAt(final int atX, final int atY) {
			this.standing = atX + "," + atY;
		}

		@Override
		public void followPointer() {
			this.standing = null;
		}
	}

	private final Window window = new Window();
	private final HeldPointer pointer = new HeldPointer(this.window);

	@Test
	void holdingKeepsThePointerInTheWindowAndOffTheTaskbar() {
		this.pointer.hold(true);
		assertArrayEquals(new int[] { 0, 35, 3440, 1392 }, this.window.confined);
		assertEquals(true, this.window.arrowHidden);
		assertNull(this.window.standing);
	}

	@Test
	void anotherProgramGetsThePointerBack() {
		this.pointer.hold(true);
		this.window.active = false;
		this.pointer.update();
		assertNull(this.window.confined);
		this.window.active = true;
		this.pointer.update();
		assertArrayEquals(new int[] { 0, 35, 3440, 1392 }, this.window.confined);
	}

	@Test
	void theLauncherGetsItsPointerBack() {
		this.pointer.hold(true);
		this.pointer.hold(false);
		assertNull(this.window.confined);
		assertEquals(false, this.window.arrowHidden);
	}

	@Test
	void aScaledDisplayIsReachedToItsLastPixel() {
		// 3440 x 1440 at 125 %, as AWT tells of it.
		this.window.workArea = DesktopScreens.workArea(new Rectangle(0, 0, 2752, 1152),
				new Insets(0, 0, 38, 0), 1.25, 1.25);
		this.window.x = 3000;
		this.window.y = 1200;
		this.pointer.hold(true);
		assertArrayEquals(new int[] { 0, 35, 3440, 1393 }, this.window.confined);
		assertNull(this.window.standing);
	}

	@Test
	void aWindowOnTheSecondScreenKeepsThePointerThere() {
		final int[] main = { 0, 0, 1920, 1040 };
		final int[] left = { -2560, -200, 0, 1240 };
		this.window.workArea = DesktopScreens.areaUnder(new int[] { -2000, 0, -720, 720 }, Arrays.asList(main, left));
		assertArrayEquals(left, this.window.workArea);
		// one that stands on both is used on both
		this.window.workArea = DesktopScreens.areaUnder(this.window.client, Arrays.asList(main, left));
		assertArrayEquals(main, this.window.workArea);
		assertArrayEquals(new int[] { -2560, -200, 1920, 1240 },
				DesktopScreens.areaUnder(new int[] { -500, 100, 780, 820 }, Arrays.asList(main, left)));
		assertNull(DesktopScreens.areaUnder(new int[] { 1920, 0, 3000, 700 }, Arrays.asList(main, left)));
	}

	@Test
	void theLastReachableLineCountsAsTheWindowsEdge() {
		this.pointer.hold(true);
		this.window.y = 1356;
		this.pointer.update();
		assertEquals("100,1368", this.window.standing);
		this.window.y = 700;
		this.pointer.update();
		assertNull(this.window.standing);
	}
}

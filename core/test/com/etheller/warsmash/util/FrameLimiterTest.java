package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.LauncherOptions;

/** The frames under a cap come evenly on the screen, and the thread sleeps between them. */
class FrameLimiterTest {
	private static final int[] SCREENS = { 48, 60, 90, 120, 144, 165 };
	private final int before = FrameLimiter.getMaxFps();

	@AfterEach
	void restore() {
		FrameLimiter.setMaxFps(this.before);
	}

	/** A screen that shows a frame at the first refresh after it is done, and the game that draws for it. */
	private static final class Screen {
		// a wait ends up to 0.3 ms late, which the next frame does not inherit
		private final Random random = new Random(7);
		private double refreshAt = 1e9;
		private double drawnAt = 1e9;

		/** @return the refreshes each of the next frames stays on the screen */
		private int[] frames(final int count, final int hz, final int saidHz) {
			final double refresh = 1e9 / hz;
			final int[] stays = new int[count];
			for (int i = 0; i < count; i++) {
				final double done = this.drawnAt + 1_500_000 + this.random.nextInt(1_000_000);
				final long wait = FrameLimiter.waitNanos((long) done, saidHz);
				final double end = done + (wait > 0 ? wait + this.random.nextInt(300_000) : 0);
				do {
					this.refreshAt += refresh;
					stays[i]++;
				}
				while (this.refreshAt < end);
				this.drawnAt = this.refreshAt;
			}
			return stays;
		}
	}

	private static void assertSpread(final int[] stays, final int cap, final int hz, final String what) {
		int sum = 0;
		int least = Integer.MAX_VALUE;
		int most = 0;
		for (final int stay : stays) {
			sum += stay;
			least = Math.min(least, stay);
			most = Math.max(most, stay);
		}
		final double fps = ((double) hz * stays.length) / sum;
		assertTrue(fps >= (Math.min(cap, hz) * 0.9), what + ": " + fps);
		assertTrue(fps <= (cap * 1.1), what + ": " + fps);
		assertTrue((most - least) <= 1, what + ": " + least + " to " + most);
		if (most == least) {
			return;
		}
		assertEquals(cap, fps, cap * 0.01, what);
		// spread evenly: any stretch of frames takes as many refreshes as any other of its length, or one more
		for (int length = 2; length <= 12; length++) {
			int fewest = Integer.MAX_VALUE;
			int highest = 0;
			for (int from = 0; (from + length) <= stays.length; from++) {
				int taken = 0;
				for (int i = 0; i < length; i++) {
					taken += stays[from + i];
				}
				fewest = Math.min(fewest, taken);
				highest = Math.max(highest, taken);
			}
			assertTrue((highest - fewest) <= 1, what + ", " + length + " frames: " + fewest + " to " + highest);
		}
	}

	private static int[] settled(final Screen screen, final int hz, final int saidHz) {
		screen.frames(4, hz, saidHz);
		return screen.frames(600, hz, saidHz);
	}

	@Test
	void everyLimitKeepsItsFramesAndSpreadsThemEvenlyOnEveryScreen() {
		for (final int cap : LauncherOptions.FRAME_CAPS) {
			if (cap == 0) {
				continue;
			}
			for (final int hz : SCREENS) {
				FrameLimiter.setMaxFps(cap);
				assertSpread(settled(new Screen(), hz, hz), cap, hz, cap + " on " + hz);
			}
		}
	}

	@Test
	void sixtyOnNinetyTakesTurnsAndWholeRefreshesStayWhereTheyLoseLittle() {
		FrameLimiter.setMaxFps(60);
		final int[] turns = settled(new Screen(), 90, 90);
		for (int i = 1; i < turns.length; i++) {
			assertEquals(3, turns[i - 1] + turns[i]);
		}
		for (final int stay : settled(new Screen(), 120, 120)) {
			assertEquals(2, stay);
		}
		for (final int stay : settled(new Screen(), 165, 165)) {
			assertEquals(3, stay);
		}
	}

	@Test
	void aScreenThatChangesItsRateUnderWayIsFollowed() {
		for (final int cap : LauncherOptions.FRAME_CAPS) {
			if (cap == 0) {
				continue;
			}
			FrameLimiter.setMaxFps(cap);
			final Screen screen = new Screen();
			int said = SCREENS[0];
			for (final int hz : new int[] { 48, 120, 60, 165, 90, 144, 60, 90 }) {
				// the game hears of it a second later
				screen.frames(cap, hz, said);
				said = hz;
				assertSpread(settled(screen, hz, said), cap, hz, cap + " on " + hz + " after a change");
			}
		}
	}

	@Test
	void aScreenAsFastAsTheCapIsNotWaitedForTwice() {
		assertEquals(0, FrameLimiter.frameNanos(60, 60));
		assertEquals(0, FrameLimiter.frameNanos(60, 59));
		assertEquals(0, FrameLimiter.frameNanos(120, 90));
		assertEquals(33_333_333, FrameLimiter.frameNanos(30, 59));
		// uneven, so the mean
		assertEquals(16_666_666, FrameLimiter.frameNanos(60, 90));
		assertEquals(0, FrameLimiter.frameNanos(0, 60));
		assertEquals(0, FrameLimiter.frameNanos(0, 0));
		// without the screen's sync the clock is all there is
		assertEquals(16_666_666, FrameLimiter.frameNanos(60, 0));
	}

	@Test
	void theThreadSleepsUntilTheNextFrame() {
		FrameLimiter.setMaxFps(60);
		FrameLimiter.limit(120);
		final long start = System.nanoTime();
		final long busy = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
		for (int i = 0; i < 30; i++) {
			FrameLimiter.limit(120);
		}
		final long worked = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - busy;
		final long took = System.nanoTime() - start;
		assertTrue(took >= 480_000_000L, took + " ns");
		assertTrue(worked < (took / 5), worked + " of " + took + " ns");
	}
}

package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** A game that draws nothing for five seconds leaves in the log what its threads did. */
class GameWatchTest {
	private static final long SECOND = 1_000_000_000L;
	private final List<String> log = Collections.synchronizedList(new ArrayList<>());

	private static void looks(final GameWatch watch, final long from, final int seconds) {
		for (int i = 0; i <= seconds; i++) {
			watch.look(from + (i * SECOND));
		}
	}

	/** The watch's own thread looks so seldom that only the test does. */
	private GameWatch watch() {
		return new GameWatch(this.log::add, GameWatch.STALL_NANOS, 3_600_000);
	}

	@Test
	void aGameThatStandsStillIsToldOnceWithTheStackOfItsThread() {
		final GameWatch watch = watch();
		watch.frame();
		looks(watch, System.nanoTime(), 4);
		assertEquals(0, this.log.size());
		looks(watch, System.nanoTime() + (5 * SECOND), 20);
		assertEquals(1, this.log.size());
		assertTrue(this.log.get(0).contains("aGameThatStandsStillIsToldOnce"), this.log.get(0));
		watch.frame();
		watch.look(System.nanoTime() + (26 * SECOND));
		assertEquals(2, this.log.size());
		assertTrue(this.log.get(1).startsWith("The game draws again after "), this.log.get(1));
		watch.end();
	}

	@Test
	void aGameAwayFromTheScreenAndADeviceThatSleptAreNoStandstill() {
		final GameWatch watch = watch();
		watch.frame();
		watch.look(System.nanoTime());
		watch.look(System.nanoTime() + (60 * SECOND));
		assertEquals(0, this.log.size(), "the device slept");
		watch.away();
		looks(watch, System.nanoTime() + (61 * SECOND), 60);
		assertEquals(0, this.log.size(), "the app is away");
		watch.end();
	}

	@Test
	void theWatchLooksByItself() throws Exception {
		final GameWatch watch = new GameWatch(this.log::add, 50_000_000L, 5);
		watch.frame();
		final long end = System.nanoTime() + (20 * SECOND);
		while (this.log.isEmpty() && (System.nanoTime() < end)) {
			Thread.sleep(5);
		}
		watch.end();
		assertEquals(1, this.log.size());
	}
}

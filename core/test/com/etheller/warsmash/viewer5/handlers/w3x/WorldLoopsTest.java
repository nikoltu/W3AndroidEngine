package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorldLoopsTest {
	private static final class Recorded extends WorldLoops.Source {
		private boolean seen = true;
		private float gain = -1;
		private int starts;
		private int stops;

		private Recorded(final float x, final int rate) {
			super(rate, rate);
			this.x = x;
		}

		@Override
		float range() {
			return 900;
		}

		@Override
		boolean audible() {
			return this.seen;
		}

		@Override
		long start(final float startGain) {
			this.starts++;
			this.gain = startGain;
			return this.starts;
		}

		@Override
		void gain(final long id, final float newGain) {
			this.gain = newGain;
		}

		@Override
		void stop(final long id) {
			this.stops++;
		}
	}

	private static Recorded add(final WorldLoops loops, final float x, final int rate) {
		final Recorded source = new Recorded(x, rate);
		loops.add(source);
		loops.want(source, true);
		return source;
	}

	@Test
	void onlyTheNearestPlayAndTheyFollowTheCamera() {
		final WorldLoops loops = new WorldLoops();
		final Recorded[] sources = new Recorded[WorldLoops.MAX_VOICES + 4];
		for (int i = 0; i < sources.length; i++) {
			sources[i] = add(loops, i * 50, 0);
		}
		loops.update(0.1f, 0, 0, 0);
		for (int i = 0; i < sources.length; i++) {
			assertEquals(i < WorldLoops.MAX_VOICES, sources[i].isPlaying(), "source " + i);
		}
		loops.update(0.3f, (sources.length - 1) * 50, 0, 0);
		loops.update(0.3f, (sources.length - 1) * 50, 0, 0);
		assertFalse(sources[0].isPlaying());
		assertTrue(sources[sources.length - 1].isPlaying());
	}

	@Test
	void outOfRangeOrUnseenIsNotPlayed() {
		final WorldLoops loops = new WorldLoops();
		final Recorded far = add(loops, 1000, 0);
		final Recorded unseen = add(loops, 10, 0);
		unseen.seen = false;
		loops.update(0.1f, 0, 0, 0);
		assertFalse(far.isPlaying());
		assertFalse(unseen.isPlaying());
		unseen.seen = true;
		loops.update(0.3f, 0, 0, 0);
		assertTrue(unseen.isPlaying());
	}

	@Test
	void fadesInAndOutAtTheDataRate() {
		final WorldLoops loops = new WorldLoops();
		// 127 steps a second: a second for the whole fade
		final Recorded source = add(loops, 0, 127);
		loops.update(0.5f, 0, 0, 0);
		assertEquals(0.5f, source.gain, 0.001f);
		loops.update(0.5f, 0, 0, 0);
		assertEquals(1f, source.gain, 0.001f);
		loops.want(source, false);
		loops.update(0.75f, 0, 0, 0);
		assertEquals(0.25f, source.gain, 0.001f);
		assertEquals(0, source.stops);
		loops.update(0.5f, 0, 0, 0);
		assertEquals(1, source.stops);
		assertFalse(source.isPlaying());
	}

	@Test
	void fadesAtTheRateAScriptGaveIt() {
		final WorldLoops loops = new WorldLoops();
		final Recorded source = add(loops, 0, 127);
		source.setFadeIn(254);
		source.setFadeOut(0);
		loops.update(0.25f, 0, 0, 0);
		assertEquals(0.5f, source.gain, 0.001f);
		loops.want(source, false);
		loops.update(0.01f, 0, 0, 0);
		assertFalse(source.isPlaying());
	}

	@Test
	void aRemovedSourceFadesOutAndSilenceEndsAllAtOnce() {
		final WorldLoops loops = new WorldLoops();
		final Recorded removed = add(loops, 0, 127);
		final Recorded kept = add(loops, 10, 127);
		loops.update(1f, 0, 0, 0);
		loops.remove(removed);
		loops.update(0.5f, 0, 0, 0);
		assertTrue(removed.isPlaying());
		loops.silence();
		assertFalse(removed.isPlaying());
		assertFalse(kept.isPlaying());
		loops.update(0.1f, 0, 0, 0);
		assertTrue(kept.isPlaying());
		assertFalse(removed.isPlaying());
	}

	@Test
	void movementIsHeardOnlyWhileTheUnitMoves() {
		final MovementWatch watch = new MovementWatch();
		assertFalse(watch.moving(0, 0, 0.016f));
		assertTrue(watch.moving(5, 0, 0.016f));
		assertTrue(watch.moving(5, 0, 0.05f), "a frame between two steps of the game");
		assertFalse(watch.moving(5, 0, 0.2f));
		assertFalse(watch.moving(900, 0, 0.016f), "a jump is no way walked");
	}

	@Test
	void typesWithoutLabelsHaveNoSounds() {
		assertNull(UnitLoopSounds.of("_", "", 512, 512));
		assertNull(UnitLoopSounds.of(null, "-", 512, 512));
		assertEquals("BuildingConstructionLoop",
				UnitLoopSounds.of(null, "BuildingConstructionLoop", 512, 512).construction);
	}
}

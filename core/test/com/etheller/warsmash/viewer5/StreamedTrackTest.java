package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** A phone ends an output in the middle of speech: nothing of it is lost, and little is heard twice. */
class StreamedTrackTest {
	private static final int BUFFER_FRAMES = 50;

	private long now;
	private boolean serviceGone;
	private boolean diesAtOnce;
	private final List<Short> heard = new ArrayList<>();
	private final List<Phone> outputs = new ArrayList<>();

	/** Plays a frame each millisecond. */
	private final class Phone implements StreamedTrack.Output {
		private final List<Short> held = new ArrayList<>();
		private boolean dead;
		private boolean playing;
		private boolean released;
		private long frames;
		private int rate;

		private Phone() {
			if (StreamedTrackTest.this.serviceGone) {
				throw new UnsupportedOperationException("Cannot create AudioTrack");
			}
			this.dead = StreamedTrackTest.this.diesAtOnce;
			StreamedTrackTest.this.outputs.add(this);
		}

		private void tick() {
			if (this.playing && !this.dead && (this.held.size() >= 2)) {
				StreamedTrackTest.this.heard.add(this.held.remove(0));
				StreamedTrackTest.this.heard.add(this.held.remove(0));
				this.frames++;
			}
		}

		@Override
		public int write(final short[] samples, final int offset, final int count) {
			if (this.dead) {
				return -6;
			}
			final int taken = Math.min(count, (BUFFER_FRAMES * 2) - this.held.size());
			for (int i = 0; i < taken; i++) {
				this.held.add(samples[offset + i]);
			}
			return taken;
		}

		@Override
		public long heardFrames() {
			return this.dead ? 0 : this.frames;
		}

		@Override
		public void setRate(final int samplesPerSecond) {
			this.rate = samplesPerSecond;
		}

		@Override
		public void play() {
			this.playing = true;
		}

		@Override
		public void pause() {
			this.playing = false;
		}

		@Override
		public void flush() {
			this.held.clear();
			this.frames = 0;
		}

		@Override
		public void stop() {
		}

		@Override
		public void release() {
			this.released = true;
		}
	}

	private StreamedTrack track() {
		final StreamedTrack track = new StreamedTrack(Phone::new, BUFFER_FRAMES, () -> this.now);
		track.setRate(44100);
		track.setPlaying(true);
		return track;
	}

	private Phone last() {
		return this.outputs.get(this.outputs.size() - 1);
	}

	private void pass(final int millis) {
		for (int i = 0; i < millis; i++) {
			this.now++;
			last().tick();
		}
	}

	private static short[] numbered(final int from, final int frames) {
		final short[] samples = new short[frames * 2];
		for (int i = 0; i < samples.length; i++) {
			samples[i] = (short) (((from * 2) + i) % 30000);
		}
		return samples;
	}

	@Test
	void whatWasNotHeardWhenTheOutputDiedIsHeardFromTheNext() {
		for (int seed = 0; seed < 200; seed++) {
			this.heard.clear();
			this.outputs.clear();
			final Random random = new Random(seed);
			final StreamedTrack track = track();
			final int frames = 2000;
			int given = 0;
			int deaths = 0;
			while (given < frames) {
				final short[] piece = numbered(given, Math.min(1 + random.nextInt(120), frames - given));
				int written = 0;
				while (written < piece.length) {
					if ((deaths < 4) && (random.nextInt(40) == 0)) {
						last().dead = true;
						deaths++;
					}
					final int taken = track.write(piece, written, piece.length - written);
					assertTrue(taken >= 0);
					written += taken;
					pass(random.nextInt(20));
				}
				given += piece.length / 2;
			}
			while (track.unheardFrames() > 0) {
				pass(10);
			}
			int next = 0;
			int twice = 0;
			for (final short sample : this.heard) {
				if (sample == next) {
					next++;
				}
				else {
					assertTrue(sample < next, "seed " + seed + ": " + next + " is missing before " + sample);
					twice++;
					next = sample + 1;
				}
			}
			assertEquals(frames * 2, next, "seed " + seed);
			assertTrue(twice <= deaths, "seed " + seed);
			assertEquals(44100, last().rate);
			for (final Phone output : this.outputs) {
				assertEquals(output != last(), output.released);
			}
		}
	}

	@Test
	void speechGoesOnWhenTheSoundServiceComesBackAndIsGivenUpWhenItDoesNot() {
		final StreamedTrack track = track();
		final short[] samples = numbered(0, BUFFER_FRAMES);
		assertEquals(samples.length, track.write(samples, 0, samples.length));
		pass(20);
		assertEquals(30, track.unheardFrames());
		this.serviceGone = true;
		last().dead = true;
		for (int i = 0; i < 300; i++) {
			assertEquals(0, track.write(samples, 0, samples.length));
			this.now += 10;
		}
		track.setPlaying(false);
		this.serviceGone = false;
		this.now += StreamedTrack.RETRY_MILLIS;
		track.write(samples, 0, samples.length);
		assertEquals(2, this.outputs.size());
		pass(20);
		assertEquals(40, this.heard.size(), "paused meanwhile");
		track.setPlaying(true);
		pass(30);
		assertEquals(40, this.heard.get(40).intValue());

		last().dead = true;
		this.serviceGone = true;
		int answer = 0;
		final long lost = this.now;
		while (answer == 0) {
			answer = track.write(samples, 0, samples.length);
			this.now += 10;
			assertTrue((this.now - lost) < (StreamedTrack.GIVE_UP_MILLIS * 2));
		}
		assertTrue(answer < 0);
	}

	@Test
	void anOutputThatDiesEachTimeIsGivenUpAndNotMadeWithoutEnd() {
		final StreamedTrack track = track();
		last().dead = true;
		this.diesAtOnce = true;
		final short[] samples = numbered(0, 10);
		int answer = 0;
		while (answer == 0) {
			answer = track.write(samples, 0, samples.length);
			this.now += 10;
		}
		assertTrue(answer < 0);
		assertTrue(this.outputs.size() < 50, "made " + this.outputs.size());
	}

	@Test
	void aPlaceByTheClockStandsWhileTheTrackIsHeldAndBeginsAnewWithIt() {
		final PlayedPlace place = new PlayedPlace();
		place.start(1000);
		place.start(1500);
		assertEquals(3000, place.millis(4000, 0));
		place.hold(5000);
		assertEquals(4000, place.millis(99000, 0));
		place.start(100000);
		assertEquals(500, place.millis(100500, 4000));
		place.moveTo(60000, 101000);
		assertEquals(61000, place.millis(102000, 0));
	}
}

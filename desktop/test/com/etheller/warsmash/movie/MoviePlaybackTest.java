package com.etheller.warsmash.movie;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.AudioDevice;

/** A movie runs to its end beside its sound, whatever its file and the computer are like. */
class MoviePlaybackTest extends MovieStage {
	private static final byte KEY = (byte) 0x82;
	private static final byte CHANGE = (byte) 0x86;
	private static final byte DAMAGED = 0;

	/** Gives out a picture for each frame, after as long as told. */
	private static final class Decoder implements MovieDecoders.VideoDecoder {
		private final long millisPerFrame;
		private final AtomicLong lastFrame;
		private final Queue<Long> pictures = new ArrayDeque<>();
		private boolean end;

		private Decoder(final long millisPerFrame, final AtomicLong lastFrame) {
			this.millisPerFrame = millisPerFrame;
			this.lastFrame = lastFrame;
		}

		@Override
		public void send(final ByteBuffer data, final long frame) throws IOException {
			if (data == null) {
				this.end = true;
				return;
			}
			if (data.get(0) == DAMAGED) {
				throw new IOException("made up");
			}
			try {
				Thread.sleep(this.millisPerFrame);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			this.pictures.add(frame);
		}

		@Override
		public int receive(final MoviePicture into) {
			final Long frame = this.pictures.poll();
			if (frame == null) {
				return this.end ? END : NOT_YET;
			}
			into.setFormat(16, 16, false, false, frame);
			this.lastFrame.set(frame);
			return PICTURE;
		}

		@Override
		public void close() {
		}
	}

	/** Silence of a length, played by a device that takes as long as it lasts. */
	private static final class Silence implements MovieDecoders.SoundDecoder {
		private static final int RATE = 8000;
		private int left;

		private Silence(final float seconds) {
			this.left = (int) (seconds * RATE);
		}

		@Override
		public int getSampleRate() {
			return RATE;
		}

		@Override
		public int read(final short[] samples) {
			if (this.left <= 0) {
				return -1;
			}
			final int frames = Math.min(RATE / 50, this.left);
			this.left -= frames;
			return frames * 2;
		}

		@Override
		public void close() {
		}
	}

	private static Audio audio() {
		final AudioDevice device = (AudioDevice) Proxy.newProxyInstance(AudioDevice.class.getClassLoader(),
				new Class<?>[] { AudioDevice.class }, (proxy, method, args) -> {
					if (method.getName().equals("writeSamples")) {
						Thread.sleep((((Integer) args[2]) * 500L) / Silence.RATE);
					}
					return method.getReturnType() == int.class ? (Object) 0
							: method.getReturnType() == boolean.class ? (Object) false : null;
				});
		return (Audio) Proxy.newProxyInstance(Audio.class.getClassLoader(), new Class<?>[] { Audio.class },
				(proxy, method, args) -> method.getName().equals("newAudioDevice") ? device : null);
	}

	private long play(final File file, final long millisPerFrame, final AtomicLong lastFrame) throws Exception {
		return play(file, millisPerFrame, lastFrame, 0);
	}

	/** @return the milliseconds the movie took to its end */
	private long play(final File file, final long millisPerFrame, final AtomicLong lastFrame, final float soundSeconds)
			throws Exception {
		final GdxMoviePlayer player = new GdxMoviePlayer(new MovieDecoders() {
			@Override
			public VideoDecoder openVideo(final String codec, final int width, final int height) {
				return new Decoder(millisPerFrame, lastFrame);
			}

			@Override
			public SoundDecoder openSound(final File sound) {
				return new Silence(soundSeconds);
			}
		});
		final Audio audio = Gdx.audio;
		Gdx.audio = audio();
		final AtomicBoolean over = new AtomicBoolean();
		player.play(Collections.singletonList(new Movie("movie", file, soundSeconds > 0 ? file : null, null, Collections::emptyList)),
				() -> over.set(true));
		final long start = System.nanoTime();
		try {
			while (!over.get()) {
				player.render();
				Thread.sleep(5);
				assertTrue((System.nanoTime() - start) < 30_000_000_000L, "the movie does not end");
			}
			return (System.nanoTime() - start) / 1_000_000;
		}
		finally {
			player.dispose();
			Gdx.audio = audio;
		}
	}

	@Test
	void aMovieWhosePictureBreaksOffEndsThereAndNotWithItsSound() throws Exception {
		final File file = movie(frames(24 * 6, 12));
		assertTrue(play(file, 0, new AtomicLong(), 7) > 6700, "the sound of a whole movie is heard to its end");
		// inside a frame, then between two
		for (final int bytes : new int[] { 9, 10 }) {
			try (RandomAccessFile cut = new RandomAccessFile(movie(frames(24 * 6, 12)), "rw")) {
				cut.setLength(cut.length() - (24 * 5 * 10) - (10 - bytes));
			}
			final AtomicLong lastFrame = new AtomicLong(-1);
			final long millis = play(file, 0, lastFrame, 7);
			assertTrue((lastFrame.get() >= 21) && (millis < 2500), "ended after " + millis + " ms at " + lastFrame.get());
		}
	}

	private static byte[][] frames(final int count, final int keyEvery) {
		final byte[][] frames = new byte[count][];
		for (int i = 0; i < count; i++) {
			frames[i] = new byte[] { (i % keyEvery) == 0 ? KEY : CHANGE, 0 };
		}
		return frames;
	}

	@Test
	void aSlowComputerKeepsThePictureBesideTheSound() throws Exception {
		// four seconds, each frame decoded in twice its time
		final long millis = play(movie(frames(96, 12)), 84, new AtomicLong());
		assertTrue((millis > 3500) && (millis < 5500), "four seconds took " + millis + " ms");
	}

	@Test
	void theFramesBehindADamagedOneAreShown() throws Exception {
		final byte[][] frames = frames(24, 12);
		frames[5][0] = DAMAGED;
		final AtomicLong lastFrame = new AtomicLong(-1);
		play(movie(frames), 0, lastFrame);
		assertTrue(lastFrame.get() == 23, "the last picture was " + lastFrame.get());
	}
}

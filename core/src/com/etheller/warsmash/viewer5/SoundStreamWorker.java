package com.etheller.warsmash.viewer5;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Runs the calls of a sound pool on one thread of its own, in the order they were asked for. Starting a stream can
 * make the system create an audio track, which waits on another process, so the thread that plays the game's sounds
 * must not do it. A stream has its handle from the moment it is asked for, and what is asked of the handle afterwards
 * (stop, volume, pitch) is carried out after its start, or, when it was stopped before it started, it never starts.
 */
public final class SoundStreamWorker {
	/**
	 * Plays that wait for the worker beyond this many are not started when they are asked for if they play once: a
	 * pool that blocks (an audio track that is slow to be made) would otherwise build up a queue of sounds that are
	 * too late to be heard.
	 */
	static final int MAX_QUEUED_CALLS = 512;
	/** The length is not known: the pool alone decides over such a stream. */
	private static final long UNKNOWN_END = -1;
	private static final int ONE_SHOT_PRIORITY = 1;
	// A loop is the oldest stream before long, and one that lost its place to a hit would not sound again.
	private static final int LOOP_PRIORITY = 2;

	/** The sound pool's calls on a stream or a sample; the stream ids are the pool's own. */
	public interface Backend {
		/**
		 * @param priority which stream gives its place to another when all are taken and the worker made no room: the
		 *                 oldest of the lowest
		 * @return the stream id, 0 when the sound could not be started
		 */
		int play(int sampleId, float left, float right, int priority, int loop, float rate);

		void stop(int streamId);

		void pause(int streamId);

		void resume(int streamId);

		void setLoop(int streamId, int loop);

		void setRate(int streamId, float rate);

		void setVolume(int streamId, float left, float right);

		void autoPause();

		void autoResume();

		void unload(int sampleId);
	}

	/** One play of a sample. The settings are written by the thread that plays and read by the worker. */
	public static final class Stream implements VoiceSlots.Holder {
		private final int sampleId;
		private final long askedAt;
		private final boolean ofWorld;
		private final float seconds;
		private volatile float volume;
		private volatile float pan;
		private volatile float pitch;
		private volatile boolean looping;
		private volatile boolean paused;
		// Written by the worker only, once the pool has started the stream.
		private volatile int streamId;
		private volatile boolean submitted;
		private volatile boolean cancelled;
		private volatile boolean volumeQueued;
		private volatile boolean rateQueued;
		// The worker's alone: when it is over, and the pitch that was worked out with.
		private long endsAt;
		private long heldSince;
		private float playedPitch;

		public Stream(final int sampleId, final float volume, final float pitch, final float pan,
				final boolean looping, final long askedAt) {
			this(sampleId, volume, pitch, pan, looping, askedAt, false, 0);
		}

		/**
		 * @param ofWorld whether the volume is that of a sound heard from a place in the world
		 * @param seconds its length, 0 when that is not known
		 */
		public Stream(final int sampleId, final float volume, final float pitch, final float pan,
				final boolean looping, final long askedAt, final boolean ofWorld, final float seconds) {
			this.ofWorld = ofWorld;
			this.seconds = seconds;
			this.sampleId = sampleId;
			this.volume = volume;
			this.pitch = pitch;
			this.pan = pan;
			this.looping = looping;
			this.askedAt = askedAt;
		}

		@Override
		public boolean isLooping() {
			return this.looping;
		}

		@Override
		public boolean isDialogue() {
			return VoiceSlots.isDialogue(this.seconds);
		}

		@Override
		public boolean isOfWorld() {
			return this.ofWorld;
		}

		@Override
		public float loudness() {
			return this.volume;
		}

		public boolean isPaused() {
			return this.paused;
		}

		public float volume() {
			return this.volume;
		}

		public float pan() {
			return this.pan;
		}

		public float pitch() {
			return this.pitch;
		}

		public long askedAt() {
			return this.askedAt;
		}

		/** The pool's stream id, 0 until the worker started the stream. */
		public int streamId() {
			return this.streamId;
		}

		public boolean isCancelled() {
			return this.cancelled;
		}
	}

	private final Backend backend;
	private final BooleanSupplier inBackground;
	private final LongSupplier clock;
	private final long maxLateStartMillis;
	private final Consumer<Throwable> errors;
	private final LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
	private final Thread thread;
	private final int maxStreams;
	/** What the pool plays, oldest first, as far as its length is known; the worker's alone. */
	private final List<Stream> playing = new ArrayList<>();
	private boolean allHeld;

	/**
	 * @param inBackground whether the game is off the screen, which a stream that starts then must respect
	 * @param clock milliseconds, as the streams' asked-at times
	 * @param maxLateStartMillis a sound that plays once and was not started within this time is dropped
	 */
	public SoundStreamWorker(final String threadName, final Backend backend, final BooleanSupplier inBackground,
			final LongSupplier clock, final long maxLateStartMillis, final Consumer<Throwable> errors) {
		this(threadName, backend, inBackground, clock, maxLateStartMillis, errors, Integer.MAX_VALUE);
	}

	/** @param maxStreams how many streams the pool has: when all are taken the sound heard the least gives way */
	public SoundStreamWorker(final String threadName, final Backend backend, final BooleanSupplier inBackground,
			final LongSupplier clock, final long maxLateStartMillis, final Consumer<Throwable> errors,
			final int maxStreams) {
		this.maxStreams = maxStreams;
		this.backend = backend;
		this.inBackground = inBackground;
		this.clock = clock;
		this.maxLateStartMillis = maxLateStartMillis;
		this.errors = errors;
		this.thread = new Thread(this::run, threadName);
		this.thread.setDaemon(true);
		this.thread.start();
	}

	private void run() {
		try {
			while (true) {
				final Runnable task = this.queue.take();
				try {
					task.run();
				}
				catch (final RuntimeException e) {
					this.errors.accept(e);
				}
			}
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** Makes room for the stream when the pool has none left. @return false when all that sounds is more important */
	private boolean makeRoom(final Stream stream) {
		final long now = this.clock.getAsLong();
		for (int i = this.playing.size() - 1; i >= 0; i--) {
			final Stream other = this.playing.get(i);
			if (!other.looping && (other.heldSince == 0) && (now >= other.endsAt)) {
				this.playing.remove(i);
			}
		}
		if (this.playing.size() < this.maxStreams) {
			return true;
		}
		// a loop is as little refused for being quiet as speech
		final VoiceSlots.Grant<Stream> grant = VoiceSlots.request(this.playing, this.maxStreams, 0, false,
				stream.looping || stream.isDialogue(), stream.ofWorld, stream.volume);
		if (!grant.granted || grant.victim.looping) {
			return false;
		}
		this.playing.remove(grant.victim);
		this.backend.stop(grant.victim.streamId);
		return true;
	}

	private void started(final Stream stream) {
		stream.playedPitch = stream.pitch;
		stream.endsAt = stream.seconds > 0
				? this.clock.getAsLong() + (long) ((stream.seconds * 1000) / Math.max(stream.pitch, 0.01f))
				: UNKNOWN_END;
		if (stream.looping || (stream.endsAt != UNKNOWN_END)) {
			this.playing.add(stream);
			hold(stream);
		}
	}

	/** A stream that is paused keeps its place, however long that lasts. */
	private void hold(final Stream stream) {
		final boolean held = stream.paused || this.allHeld;
		if (held && (stream.heldSince == 0)) {
			stream.heldSince = Math.max(1, this.clock.getAsLong());
		}
		else if (!held && (stream.heldSince != 0)) {
			stream.endsAt += this.clock.getAsLong() - stream.heldSince;
			stream.heldSince = 0;
		}
	}

	private void holdAll(final boolean held) {
		this.allHeld = held;
		for (final Stream stream : this.playing) {
			hold(stream);
		}
	}

	private static float left(final Stream stream) {
		final float pan = stream.pan;
		return pan > 0 ? stream.volume * (1 - pan) : stream.volume;
	}

	private static float right(final Stream stream) {
		final float pan = stream.pan;
		return pan < 0 ? stream.volume * (1 + pan) : stream.volume;
	}

	/**
	 * Starts the stream. When the pool does not start it, or it is too late for a sound that plays once, it is not
	 * played and the callback tells so (on the worker).
	 */
	public void play(final Stream stream, final Runnable notPlayed) {
		if (!stream.looping && (this.queue.size() > MAX_QUEUED_CALLS)) {
			stream.cancelled = true;
			notPlayed.run();
			return;
		}
		stream.submitted = true;
		this.queue.add(() -> {
			if (stream.cancelled) {
				return;
			}
			if (!stream.looping && ((this.clock.getAsLong() - stream.askedAt) > this.maxLateStartMillis)) {
				notPlayed.run();
				return;
			}
			if (!makeRoom(stream)) {
				notPlayed.run();
				return;
			}
			final int id = this.backend.play(stream.sampleId, left(stream), right(stream),
					stream.looping ? LOOP_PRIORITY : ONE_SHOT_PRIORITY, stream.looping ? -1 : 0, stream.pitch);
			if (id == 0) {
				notPlayed.run();
				return;
			}
			stream.streamId = id;
			started(stream);
			if (stream.cancelled) {
				// Stopped while the pool started it.
				this.playing.remove(stream);
				this.backend.stop(id);
			}
			else if (stream.paused) {
				this.backend.pause(id);
			}
			else if (this.inBackground.getAsBoolean()) {
				// autoPause only holds what played when it was called, and autoResume lets go of the same.
				this.backend.autoPause();
				holdAll(true);
			}
		});
	}

	public void stop(final Stream stream) {
		stream.cancelled = true;
		if (stream.submitted) {
			this.queue.add(() -> {
				final int id = stream.streamId;
				if (id != 0) {
					this.playing.remove(stream);
					this.backend.stop(id);
				}
			});
		}
	}

	public void pause(final Stream stream) {
		stream.paused = true;
		if (stream.submitted) {
			this.queue.add(() -> {
				final int id = stream.streamId;
				if (id != 0) {
					this.backend.pause(id);
					hold(stream);
				}
			});
		}
	}

	public void resume(final Stream stream) {
		stream.paused = false;
		if (stream.submitted) {
			this.queue.add(() -> {
				final int id = stream.streamId;
				if (id != 0) {
					this.backend.resume(id);
					hold(stream);
				}
			});
		}
	}

	public void setLooping(final Stream stream, final boolean looping) {
		stream.looping = looping;
		if (stream.submitted) {
			this.queue.add(() -> {
				final int id = stream.streamId;
				if (id != 0) {
					this.backend.setLoop(id, stream.looping ? -1 : 0);
					if (!stream.looping && (stream.seconds > 0)) {
						// it plays its last round to the end; where it is in it the pool does not tell
						stream.endsAt = this.clock.getAsLong()
								+ (long) ((stream.seconds * 1000) / Math.max(stream.pitch, 0.01f));
					}
				}
			});
		}
	}

	/** Changes the pitch; changes made before the worker gets to it are applied as one, the last. */
	public void setPitch(final Stream stream, final float pitch) {
		stream.pitch = pitch;
		if (stream.submitted && !stream.rateQueued) {
			stream.rateQueued = true;
			this.queue.add(() -> {
				stream.rateQueued = false;
				final int id = stream.streamId;
				if (id != 0) {
					final float rate = stream.pitch;
					this.backend.setRate(id, rate);
					if (rate > 0) {
						final long now = stream.heldSince != 0 ? stream.heldSince : this.clock.getAsLong();
						stream.endsAt = now + (long) (((stream.endsAt - now) * stream.playedPitch) / rate);
						stream.playedPitch = rate;
					}
				}
			});
		}
	}

	/** Changes volume and pan; changes made before the worker gets to it are applied as one, the last. */
	public void setVolume(final Stream stream, final float pan, final float volume) {
		stream.pan = pan;
		stream.volume = volume;
		if (stream.submitted && !stream.volumeQueued) {
			stream.volumeQueued = true;
			this.queue.add(() -> {
				stream.volumeQueued = false;
				final int id = stream.streamId;
				if (id != 0) {
					this.backend.setVolume(id, left(stream), right(stream));
				}
			});
		}
	}

	public void autoPause() {
		this.queue.add(() -> {
			this.backend.autoPause();
			holdAll(true);
		});
	}

	public void autoResume() {
		this.queue.add(() -> {
			this.backend.autoResume();
			holdAll(false);
		});
	}

	/** Unloads a sample once everything asked of it before has been carried out. */
	public void unload(final int sampleId) {
		this.queue.add(() -> {
			this.backend.unload(sampleId);
			this.playing.removeIf(stream -> stream.sampleId == sampleId);
		});
	}

	/** Waits until what was asked so far has been carried out, or the time is up. */
	public boolean await(final long maxMillis) throws InterruptedException {
		final CountDownLatch done = new CountDownLatch(1);
		this.queue.add(done::countDown);
		return done.await(maxMillis, TimeUnit.MILLISECONDS);
	}

	/** Ends the thread after what was asked so far. */
	public void shutdown() {
		this.queue.add(this.thread::interrupt);
	}
}

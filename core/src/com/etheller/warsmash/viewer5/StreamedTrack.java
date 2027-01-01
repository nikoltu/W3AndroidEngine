package com.etheller.warsmash.viewer5;

import java.util.function.LongSupplier;

/**
 * Hands stereo samples to an output of the system a little at a time. The system may end an output under way (its sound
 * service began anew, or the headphones it played to are gone): another one is made then, which goes on with the first
 * sample that was not heard. One thread writes; whoever else calls holds the same lock.
 */
public final class StreamedTrack {
	private static final int CHANNELS = 2;
	/** The sound service of a phone takes a few seconds to come back. */
	static final long GIVE_UP_MILLIS = 10000;
	static final long RETRY_MILLIS = 250;

	/** An output as the system makes it. */
	public interface Output {
		/** @return how many of the samples were taken, negative when the output is of no use any more */
		int write(short[] samples, int offset, int count);

		/** The frames heard since the output was made or flushed. */
		long heardFrames();

		void setRate(int samplesPerSecond);

		void play();

		void pause();

		void flush();

		void stop();

		void release();
	}

	public interface Opener {
		Output open();
	}

	private final Opener opener;
	private final LongSupplier clock;
	private Output output;
	private int rate;
	private boolean playing;
	/** The last samples written, as many as an output can hold unheard, each at its number modulo the length. */
	private final short[] recent;
	private long written;
	private long heard;
	/** The number of the first sample the output got, and of the one it gets next. */
	private long outputStart;
	private long next;
	private boolean renewed;
	private long lostAt;
	private long triedAt;

	/**
	 * @param bufferFrames what an output holds at most
	 * @param clock milliseconds
	 * @throws RuntimeException when there is no output to begin with
	 */
	public StreamedTrack(final Opener opener, final int bufferFrames, final LongSupplier clock) {
		this.opener = opener;
		this.clock = clock;
		this.recent = new short[bufferFrames * CHANNELS];
		this.output = opener.open();
	}

	/** @return how many of the samples were taken, negative when there is no output to be had any more */
	public int write(final short[] samples, final int offset, final int count) {
		if ((this.output == null) && !reopen()) {
			return (this.clock.getAsLong() - this.lostAt) > GIVE_UP_MILLIS ? -1 : 0;
		}
		listen();
		while (this.next < this.written) {
			final int from = (int) (this.next % this.recent.length);
			final int again = this.output.write(this.recent, from,
					(int) Math.min(this.written - this.next, this.recent.length - from));
			if (again < 0) {
				return lost();
			}
			if (again == 0) {
				return 0;
			}
			this.next += again;
		}
		final int taken = this.output.write(samples, offset, count);
		if (taken < 0) {
			return lost();
		}
		for (int i = Math.max(0, taken - this.recent.length); i < taken; i++) {
			this.recent[(int) ((this.written + i) % this.recent.length)] = samples[offset + i];
		}
		this.written += taken;
		this.next = this.written;
		return taken;
	}

	private int lost() {
		final long now = this.clock.getAsLong();
		if (!this.renewed) {
			this.lostAt = now;
		}
		this.output.release();
		this.output = null;
		this.triedAt = now;
		if (this.renewed) {
			// The one made in its place did not sound either: not at once again.
			return (now - this.lostAt) > GIVE_UP_MILLIS ? -1 : 0;
		}
		this.triedAt = now - RETRY_MILLIS;
		reopen();
		return 0;
	}

	private boolean reopen() {
		final long now = this.clock.getAsLong();
		if ((now - this.triedAt) < RETRY_MILLIS) {
			return false;
		}
		this.triedAt = now;
		try {
			this.output = this.opener.open();
		}
		catch (final RuntimeException e) {
			// The service is not back yet; given up after a while.
			return false;
		}
		this.renewed = true;
		// What is not kept any more was heard, whatever the output told of it last.
		this.heard = Math.max(this.heard, this.written - this.recent.length);
		this.next = this.heard;
		this.outputStart = this.heard;
		if (this.rate > 0) {
			this.output.setRate(this.rate);
		}
		if (this.playing) {
			this.output.play();
		}
		return true;
	}

	/** An output that is gone tells nothing, or that it played nothing. */
	private void listen() {
		if (this.output == null) {
			return;
		}
		final long now = Math.min(this.written, this.outputStart + (this.output.heardFrames() * CHANNELS));
		if (now > this.heard) {
			this.heard = now;
			this.renewed = false;
		}
	}

	/** The frames written and not heard yet. */
	public long unheardFrames() {
		listen();
		return (this.written - this.heard) / CHANNELS;
	}

	/** Whether the output has played nothing yet of what it was given. */
	public boolean isUnstarted() {
		listen();
		return this.heard == this.outputStart;
	}

	public void setRate(final int samplesPerSecond) {
		if (this.output != null) {
			this.output.setRate(samplesPerSecond);
		}
		this.rate = samplesPerSecond;
	}

	public boolean isPlaying() {
		return this.playing;
	}

	public void setPlaying(final boolean playing) {
		if (this.playing == playing) {
			return;
		}
		this.playing = playing;
		if (this.output != null) {
			if (playing) {
				this.output.play();
			}
			else {
				this.output.pause();
			}
		}
	}

	/** Pauses and drops what was written and not heard. */
	public void drop() {
		this.playing = false;
		if (this.output != null) {
			this.output.pause();
			this.output.flush();
		}
		this.heard = this.written;
		this.next = this.written;
		this.outputStart = this.written;
	}

	/** Lets the output play what it has, also when that does not fill it. */
	public void finish() {
		if (this.output != null) {
			this.output.stop();
		}
	}

	public void release() {
		if (this.output != null) {
			this.output.release();
			this.output = null;
		}
	}
}

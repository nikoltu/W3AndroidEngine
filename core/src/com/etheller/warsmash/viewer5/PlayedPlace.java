package com.etheller.warsmash.viewer5;

/** Where in a track its player is, by the clock: a player that broke down does not tell any more. */
public final class PlayedPlace {
	private long place;
	private long since;
	private boolean running;

	public void start(final long now) {
		if (!this.running) {
			this.running = true;
			this.since = now;
		}
	}

	public void hold(final long now) {
		if (this.running) {
			this.place += now - this.since;
			this.running = false;
		}
	}

	public void moveTo(final long millis, final long now) {
		this.place = millis;
		this.since = now;
	}

	/** @param length of a track that begins anew at its end; 0 for one that does not, or when it is not known */
	public long millis(final long now, final long length) {
		final long played = this.place + (this.running ? now - this.since : 0);
		return length > 0 ? played % length : played;
	}
}

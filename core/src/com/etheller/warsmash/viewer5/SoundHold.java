package com.etheller.warsmash.viewer5;

/**
 * Why a game or film on the screen of a phone is silent: another app has the sound, or the headphones were pulled out
 * and it must not go on over the loudspeaker. The one ending does not end the other.
 */
public final class SoundHold {
	/** Told when the sound is to stop and when it may go on. */
	public interface Listener {
		void silent(boolean silent);
	}

	private final Listener listener;
	private boolean taken;
	private boolean unplugged;

	public SoundHold(final Listener listener) {
		this.listener = listener;
	}

	/** Another app took the sound, or gave it back. */
	public void setTaken(final boolean taken) {
		final boolean before = isSilent();
		this.taken = taken;
		tell(before);
	}

	public boolean isTaken() {
		return this.taken;
	}

	/** The headphones were pulled out. */
	public void unplug() {
		final boolean before = isSilent();
		this.unplugged = true;
		tell(before);
	}

	/** Headphones are there again, or the player wants the loudspeaker. */
	public void allowSpeaker() {
		final boolean before = isSilent();
		this.unplugged = false;
		tell(before);
	}

	public boolean isUnplugged() {
		return this.unplugged;
	}

	public boolean isSilent() {
		return this.taken || this.unplugged;
	}

	/** Forgets both without telling: the screen is left, which stops the sound by itself. */
	public void forget() {
		this.taken = false;
		this.unplugged = false;
	}

	private void tell(final boolean before) {
		if (isSilent() != before) {
			this.listener.silent(isSilent());
		}
	}
}

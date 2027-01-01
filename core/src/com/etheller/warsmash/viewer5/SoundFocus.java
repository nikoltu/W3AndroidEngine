package com.etheller.warsmash.viewer5;

/**
 * The rules by which a game or film on a phone asks the system for the sound, loses it to a call or another app and
 * gets it back, and falls silent when the headphones are pulled out.
 */
public final class SoundFocus {
	/** What the system says to a request for the sound. */
	public enum Answer {
		GRANTED,
		/** It gives the sound by itself once the call that has it ends. */
		DELAYED,
		REFUSED
	}

	/** The sound of the phone, as the system offers it. */
	public interface Phone {
		Answer request();

		void abandon();

		/** Whether {@link SoundFocus#unplugged()} is to be told of. */
		void watchUnplugging(boolean watch);

		/** Whether {@link SoundFocus#devicesAdded} is to be told of; it begins with the devices already there. */
		void watchDevices(boolean watch);
	}

	private final Phone phone;
	private final SoundHold hold;
	private boolean held;
	private boolean watching;
	private boolean watchingDevices;
	private boolean listedAtFirst;
	private boolean promised;

	public SoundFocus(final Phone phone, final SoundHold.Listener silent) {
		this.phone = phone;
		this.hold = new SoundHold(silent);
	}

	/** Asks for focus; the game plays on when it is refused, as it did before there was a request, but not in a call. */
	public void acquire() {
		if (!this.watching) {
			this.watching = true;
			this.phone.watchUnplugging(true);
		}
		request();
		this.hold.setTaken(this.promised);
	}

	private boolean request() {
		final Answer answer = this.phone.request();
		this.promised = answer == Answer.DELAYED;
		// A request refused leaves the one before it with the system.
		this.held |= answer != Answer.REFUSED;
		return answer == Answer.GRANTED;
	}

	/** The screen is left. */
	public void release() {
		this.hold.forget();
		watchDevices(false);
		if (this.watching) {
			this.watching = false;
			this.phone.watchUnplugging(false);
		}
		if (this.held) {
			this.phone.abandon();
		}
		this.held = false;
		this.promised = false;
	}

	/** Another app or a call took the focus. */
	public void lost() {
		this.promised = false;
		this.hold.setTaken(true);
	}

	/** The system gave the focus, or gave it back. */
	public void gained() {
		this.promised = false;
		this.hold.setTaken(false);
	}

	/** @return whether another app took the focus and the game must stay silent */
	public boolean isLost() {
		return this.hold.isTaken();
	}

	/**
	 * A player who touches the game wants it to sound: when the focus was lost (another player took it for good, or a
	 * call or alarm that has ended without handing it back), asks for it again and plays on once it is granted. While
	 * something holds it that the system will not take from (a call), the request fails and the game stays silent.
	 *
	 * @return whether the focus is held again
	 */
	public boolean regain() {
		if (!this.hold.isTaken() || this.promised) {
			return false;
		}
		if (!request()) {
			return false;
		}
		this.hold.setTaken(false);
		return true;
	}

	/** The headphones were pulled out; until there are some again the phone's devices are watched. */
	public void unplugged() {
		this.hold.unplug();
		watchDevices(true);
	}

	public void devicesAdded(final boolean headphones) {
		if (this.listedAtFirst) {
			// what was there when the watch began, which may still be the headphones just pulled out
			this.listedAtFirst = false;
			return;
		}
		if (headphones) {
			allowSpeaker();
		}
	}

	/** The sound may go on wherever the system plays it. */
	public void allowSpeaker() {
		watchDevices(false);
		this.hold.allowSpeaker();
	}

	/** Whether the game is silent because the headphones were pulled out. */
	public boolean isUnplugged() {
		return this.hold.isUnplugged();
	}

	private void watchDevices(final boolean watch) {
		if (watch == this.watchingDevices) {
			return;
		}
		this.watchingDevices = watch;
		if (watch) {
			this.listedAtFirst = true;
		}
		this.phone.watchDevices(watch);
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.viewer5.AudioPanner;
import com.etheller.warsmash.viewer5.SoundLoops;

/**
 * Fades in the voice a script sound was started with, or fades out the one it was stopped with, in real time. It is
 * only heard: the script has the sound started or stopped from the start of the fade.
 */
final class VoiceFade {
	private static final float FULL_LOUDNESS = 127f;
	/** The channel of a voice that keeps the volume it started with, as one that plays once does. */
	static final int NO_CHANNEL = -1;

	private final int inRate;
	private final int outRate;
	private Sound sound;
	private long id;
	private float volume;
	private int channel;
	private float loudness;
	private CSoundMixer mixer;
	private long startNanos;
	private float seconds;
	private boolean in;
	/** The part of its loudness a voice fades out from, less than 1 for one that was still fading in. */
	private float from;

	/** The rates are how many steps of the full loudness, 127, the sound gains or loses a second; 0 for no fade. */
	VoiceFade(final int inRate, final int outRate) {
		this.inRate = inRate;
		this.outRate = outRate;
	}

	/**
	 * The voice that the next fade is of.
	 *
	 * @param volume   what the device plays it at, before the channel's scale when it has a channel
	 * @param loudness the sound's own loudness, 1 being the full one, whatever the volume groups and the distance make
	 *                 of it
	 */
	void heard(final Sound sound, final long id, final float volume, final int channel, final float loudness) {
		this.sound = id == -1 ? null : sound;
		this.id = id;
		this.volume = volume;
		this.channel = channel;
		this.loudness = Math.min(1, loudness);
	}

	/** The volume a sound that plays once starts at on the device. */
	static float startVolume(final AudioPanner panner, final Sound sound, final float volume) {
		return panner.isPositional() && !panner.isPlacedByDevice(sound) ? volume * panner.getDistanceGain()
				: volume;
	}

	/** @return false when there is nothing to fade out, so that the sound is to end at once */
	boolean begin() {
		if ((this.sound == null) || (this.loudness <= 0) || (this.outRate <= 0)) {
			return false;
		}
		final long now = System.nanoTime();
		this.from = this.mixer == null ? 1 : gainIn(now);
		if (this.from <= 0) {
			return false;
		}
		this.in = false;
		this.seconds = (this.from * this.loudness * FULL_LOUDNESS) / this.outRate;
		this.startNanos = now;
		if (this.mixer == null) {
			follow();
		}
		return true;
	}

	/** The voice just heard begins silent and gets louder. */
	void beginIn() {
		if ((this.sound == null) || (this.loudness <= 0) || (this.inRate <= 0)) {
			return;
		}
		this.in = true;
		this.seconds = (this.loudness * FULL_LOUDNESS) / this.inRate;
		this.startNanos = System.nanoTime();
		follow();
		setGain(0);
	}

	private float gainIn(final long nowNanos) {
		return Math.max(0, Math.min(1, ((nowNanos - this.startNanos) / 1e9f) / this.seconds));
	}

	private void follow() {
		this.mixer = CSoundMixer.audible();
		if (!SoundLoops.isPlaced(this.id)) {
			// a change of the volume groups would set the loop back to its whole loudness
			this.mixer.loopStopped(this.sound, this.id);
		}
		this.mixer.addFade(this);
	}

	private void setGain(final float gain) {
		if (SoundLoops.isPlaced(this.id)) {
			SoundLoops.setGain(this.id, gain);
		}
		else {
			this.sound.setVolume(this.id, this.volume * gain
					* (this.channel == NO_CHANNEL ? 1 : this.mixer.channelScale(this.channel)));
		}
	}

	boolean isFading() {
		return this.mixer != null;
	}

	boolean isFadingOut() {
		return isFading() && !this.in;
	}

	/** Ends a fade, and with a fade out its voice, and forgets the voice. */
	void end() {
		if (this.mixer != null) {
			this.mixer.removeFade(this);
			finish();
		}
		this.sound = null;
	}

	/** The mixer has dropped the fade. */
	void finish() {
		if (this.in) {
			// from here on the voice is like one that was started whole
			this.in = false;
			setGain(1);
			if (!SoundLoops.isPlaced(this.id) && (this.channel != NO_CHANNEL)) {
				this.mixer.loopStarted(this.sound, this.id, this.volume, this.channel);
			}
			this.mixer = null;
			return;
		}
		this.mixer = null;
		final Sound ended = this.sound;
		this.sound = null;
		SoundLoops.stop(ended, this.id);
	}

	/** @return whether the fade is over */
	boolean update(final long nowNanos) {
		if (this.in) {
			final float gain = gainIn(nowNanos);
			setGain(gain);
			return gain >= 1;
		}
		final float gain = this.from * (1 - (((nowNanos - this.startNanos) / 1e9f) / this.seconds));
		if (gain <= 0) {
			return true;
		}
		setGain(gain);
		return false;
	}
}

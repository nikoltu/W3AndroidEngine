package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;

/**
 * The lasting sounds of things in the world (building sites, moving units, fountains and torches). A map can have far
 * more of them than the sound device has voices, so only the nearest audible ones play. All of it is of the picture:
 * nothing here is read by the simulation.
 */
final class WorldLoops {
	static final int MAX_VOICES = 8;
	private static final float SELECT_SECONDS = 0.25f;
	/** The fade rates of the data count steps of the full loudness, 127, per second. */
	private static final float FULL_LOUDNESS = 127f;

	abstract static class Source {
		float x;
		float y;
		float z;
		private float fadeInSeconds;
		private float fadeOutSeconds;
		private boolean wanted;
		private boolean chosen;
		private boolean playing;
		private float gain;
		private float distanceSq;
		private long id = -1;

		Source(final int fadeInRate, final int fadeOutRate) {
			this.fadeInSeconds = fadeSeconds(fadeInRate);
			this.fadeOutSeconds = fadeSeconds(fadeOutRate);
		}

		final void setFadeIn(final int rate) {
			this.fadeInSeconds = fadeSeconds(rate);
		}

		final void setFadeOut(final int rate) {
			this.fadeOutSeconds = fadeSeconds(rate);
		}

		/** How far from where the camera looks the sound carries. */
		abstract float range();

		/** Whether the player would hear it at all: in sight, and its volume group on. */
		abstract boolean audible();

		/** @return the id of the loop, -1 when there is nothing to play */
		abstract long start(float gain);

		abstract void gain(long id, float gain);

		abstract void stop(long id);

		final boolean isPlaying() {
			return this.playing;
		}

		final boolean isWanted() {
			return this.wanted;
		}
	}

	private final List<Source> sources = new ArrayList<>();
	private final List<Source> voices = new ArrayList<>();
	private final Source[] nearest = new Source[MAX_VOICES];
	private float sinceSelection;
	private boolean changed;

	static float fadeSeconds(final int rate) {
		return rate > 0 ? FULL_LOUDNESS / rate : 0;
	}

	void add(final Source source) {
		this.sources.add(source);
		this.changed |= source.wanted;
	}

	/** Forgets the source; a sound of it fades out. */
	void remove(final Source source) {
		want(source, false);
		this.sources.remove(source);
	}

	void want(final Source source, final boolean wanted) {
		if (source.wanted != wanted) {
			source.wanted = wanted;
			this.changed = true;
		}
	}

	/**
	 * @param seconds real time since the last call
	 * @param earX    where the camera looks, which distances are measured from
	 */
	void update(final float seconds, final float earX, final float earY, final float earZ) {
		this.sinceSelection += seconds;
		if (this.changed || (this.sinceSelection >= SELECT_SECONDS)) {
			select(earX, earY, earZ);
		}
		for (int i = this.voices.size() - 1; i >= 0; i--) {
			final Source source = this.voices.get(i);
			final boolean on = source.chosen && source.wanted;
			final float fade = on ? source.fadeInSeconds : source.fadeOutSeconds;
			final float step = fade > 0 ? seconds / fade : 1;
			final float gain = on ? Math.min(1, source.gain + step) : Math.max(0, source.gain - step);
			if (!on && (gain <= 0)) {
				end(i);
			}
			else if (gain != source.gain) {
				source.gain = gain;
				source.gain(source.id, gain);
			}
		}
	}

	private void select(final float earX, final float earY, final float earZ) {
		this.changed = false;
		this.sinceSelection = 0;
		int count = 0;
		for (int i = 0; i < this.sources.size(); i++) {
			final Source source = this.sources.get(i);
			source.chosen = false;
			if (!source.wanted) {
				continue;
			}
			final float dx = source.x - earX;
			final float dy = source.y - earY;
			final float dz = source.z - earZ;
			final float distanceSq = (dx * dx) + (dy * dy) + (dz * dz);
			final float range = source.range();
			if ((distanceSq > (range * range)) || !source.audible()) {
				continue;
			}
			source.distanceSq = distanceSq;
			int at = count;
			while ((at > 0) && (this.nearest[at - 1].distanceSq > distanceSq)) {
				at--;
			}
			if (at < MAX_VOICES) {
				System.arraycopy(this.nearest, at, this.nearest, at + 1, Math.min(count, MAX_VOICES - 1) - at);
				this.nearest[at] = source;
				count = Math.min(count + 1, MAX_VOICES);
			}
		}
		for (int i = 0; i < count; i++) {
			this.nearest[i].chosen = true;
		}
		for (int i = 0; i < count; i++) {
			final Source source = this.nearest[i];
			if (!source.playing) {
				makeRoom();
				start(source);
			}
			this.nearest[i] = null;
		}
	}

	/** A voice that is fading out gives way at once to one that is to be heard. */
	private void makeRoom() {
		if (this.voices.size() < MAX_VOICES) {
			return;
		}
		int quietest = -1;
		for (int i = 0; i < this.voices.size(); i++) {
			final Source source = this.voices.get(i);
			if ((!source.chosen || !source.wanted)
					&& ((quietest < 0) || (source.gain < this.voices.get(quietest).gain))) {
				quietest = i;
			}
		}
		if (quietest >= 0) {
			end(quietest);
		}
	}

	private void start(final Source source) {
		source.gain = source.fadeInSeconds > 0 ? 0 : 1;
		source.id = source.start(source.gain);
		if (source.id != -1) {
			source.playing = true;
			this.voices.add(source);
		}
	}

	private void end(final int index) {
		final Source source = this.voices.remove(index);
		source.stop(source.id);
		source.playing = false;
		source.gain = 0;
		source.id = -1;
	}

	/** Ends every sound at once, as when the game is over or its world is not shown; sources stay. */
	void silence() {
		for (int i = this.voices.size() - 1; i >= 0; i--) {
			end(i);
		}
		this.changed = true;
	}
}

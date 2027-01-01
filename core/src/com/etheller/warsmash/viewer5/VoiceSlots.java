package com.etheller.warsmash.viewer5;

import java.util.List;

/**
 * Decides which sound gets a voice when a device has few. Dialogue is never cut off for another sound, loops leave
 * room for one-shot sounds, and a dialogue may take the place of a loop. The sounds of the world give way before those
 * of the interface, the one that is heard the least first, and one quieter than all that sound is not played.
 */
public final class VoiceSlots {
	/** Files do not say what is speech; its lines are longer than hits and cries. */
	private static final float DIALOGUE_MIN_SECONDS = 2;

	/** A sound holding a voice, in the order the voices were taken (oldest first). */
	public interface Holder {
		boolean isLooping();

		boolean isDialogue();

		/** Whether it is heard from a place in the world, not as part of the interface. */
		default boolean isOfWorld() {
			return false;
		}

		/** How loud it is heard: of the short sounds the quietest gives its voice up, the oldest of equal ones. */
		default float loudness() {
			return 1;
		}
	}

	/** The outcome of asking for a voice. */
	public static final class Grant<T extends Holder> {
		public final boolean granted;
		/** The holder that must give its voice up first, null when a voice was free. */
		public final T victim;

		private Grant(final boolean granted, final T victim) {
			this.granted = granted;
			this.victim = victim;
		}
	}

	private VoiceSlots() {
	}

	public static boolean isDialogue(final float seconds) {
		return seconds >= DIALOGUE_MIN_SECONDS;
	}

	/**
	 * @param active the holders, oldest first
	 * @param max the voices there are
	 * @param oneShotReserve the voices loops leave to other sounds
	 */
	public static <T extends Holder> Grant<T> request(final List<T> active, final int max, final int oneShotReserve,
			final boolean looping, final boolean dialogue) {
		return request(active, max, oneShotReserve, looping, dialogue, false, 1);
	}

	/**
	 * @param ofWorld whether the sound that asks is heard from a place in the world: it ends none of the interface
	 * @param loudness how loud that one will be heard where the camera is; only a short sound of the world is refused
	 *                 for being quieter than all others
	 */
	public static <T extends Holder> Grant<T> request(final List<T> active, final int max, final int oneShotReserve,
			final boolean looping, final boolean dialogue, final boolean ofWorld, final float loudness) {
		if (looping) {
			int loops = 0;
			for (final T holder : active) {
				if (holder.isLooping()) {
					loops++;
				}
			}
			if (loops >= (max - oneShotReserve)) {
				return new Grant<>(false, null);
			}
		}
		if (active.size() < max) {
			return new Grant<>(true, null);
		}
		T quietest = quietest(active, true, false);
		if (quietest == null) {
			// Long sounds of the world (a building coming down) are no speech and may fill every voice.
			quietest = quietest(active, true, true);
		}
		if ((quietest == null) && !ofWorld) {
			quietest = quietest(active, false, false);
		}
		if (quietest != null) {
			return ofWorld && !dialogue && (quietest.loudness() > loudness) ? new Grant<>(false, null)
					: new Grant<>(true, quietest);
		}
		if (dialogue && !looping) {
			for (final T holder : active) {
				if (holder.isLooping()) {
					return new Grant<>(true, holder);
				}
			}
		}
		return new Grant<>(false, null);
	}

	private static <T extends Holder> T quietest(final List<T> active, final boolean ofWorld, final boolean dialogue) {
		T quietest = null;
		for (int i = 0; i < active.size(); i++) {
			final T holder = active.get(i);
			if (!holder.isLooping() && (holder.isOfWorld() == ofWorld) && (holder.isDialogue() == dialogue)
					&& ((quietest == null) || (holder.loudness() < quietest.loudness()))) {
				quietest = holder;
			}
		}
		return quietest;
	}
}

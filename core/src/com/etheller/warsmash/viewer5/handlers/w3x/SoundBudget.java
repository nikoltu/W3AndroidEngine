package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.function.LongSupplier;

/**
 * Keeps the decoded sounds within what the device has room for: past it those not played for the longest time go first.
 * One played within the last minute stays whatever the total, or a fight would read the same files again and again.
 */
final class SoundBudget {
	/** Lets go of the sounds not played for a time. */
	interface Release {
		int unplayedFor(long idleMillis);
	}

	private static final long LONGEST_IDLE_MILLIS = 960_000;
	private static final long SHORTEST_IDLE_MILLIS = 60_000;
	/** After a look that did not make enough room: what is left is in use. */
	private static final long LOOK_AGAIN_NANOS = 30_000_000_000L;

	private final long maxBytes;
	private boolean waiting;
	private long nextLookNanos;

	SoundBudget(final long maxBytes) {
		this.maxBytes = maxBytes;
	}

	/** @return how many sounds were let go */
	int hold(final LongSupplier heldBytes, final Release release, final long nowNanos) {
		if ((heldBytes.getAsLong() <= this.maxBytes) || (this.waiting && ((nowNanos - this.nextLookNanos) < 0))) {
			return 0;
		}
		int released = 0;
		for (long idle = LONGEST_IDLE_MILLIS; idle >= SHORTEST_IDLE_MILLIS; idle /= 2) {
			released += release.unplayedFor(idle);
			if (heldBytes.getAsLong() <= this.maxBytes) {
				this.waiting = false;
				return released;
			}
		}
		this.waiting = true;
		this.nextLookNanos = nowNanos + LOOK_AGAIN_NANOS;
		return released;
	}
}

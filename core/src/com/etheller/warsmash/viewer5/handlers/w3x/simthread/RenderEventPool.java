package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.ArrayDeque;

/**
 * Recycles {@link RenderEvent}s. Events are taken by the simulation thread when it records them and returned when the
 * frame holding them is reused (also the simulation thread), or by {@link SimFrameRing#clear()}. The lock is there for
 * the restart and load paths and costs a few uncontended operations per tick.
 */
public final class RenderEventPool {
	private static final int KEPT_SPARE = 64;

	private ArrayDeque<RenderEvent> free = new ArrayDeque<>();
	private int created;
	/** The least that were free at any time since {@link #trim}. */
	private int fewestFree;

	/** Simulation thread. */
	public synchronized RenderEvent obtain() {
		final RenderEvent event = free.pollLast();
		this.fewestFree = Math.min(this.fewestFree, free.size());
		if (event != null) {
			return event;
		}
		created++;
		return new RenderEvent();
	}

	/** Whoever drops a frame that still holds events; normally the simulation thread. */
	public synchronized void recycle(final RenderEvent event) {
		event.clear();
		free.addLast(event);
	}

	/**
	 * To be called now and then: of the events that nobody needed since the last time half go. The start of a map makes
	 * thousands at once, for all it places.
	 */
	public synchronized void trim() {
		final int spare = this.fewestFree / 2;
		if (spare > KEPT_SPARE) {
			final ArrayDeque<RenderEvent> kept = new ArrayDeque<>(free.size() - spare);
			for (int i = free.size() - spare; i > 0; i--) {
				kept.addLast(free.pollLast());
			}
			free = kept;
		}
		this.fewestFree = free.size();
	}

	/** How many instances were ever allocated; stays flat in steady state. */
	public synchronized int createdCount() {
		return created;
	}
}

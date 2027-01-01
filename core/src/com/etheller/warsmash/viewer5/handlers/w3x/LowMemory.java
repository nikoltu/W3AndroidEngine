package com.etheller.warsmash.viewer5.handlers.w3x;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/**
 * What a running game does when the Java heap gets full: it lets go of what it can load again, saves while there is
 * still room for a save, and when the memory did run out saves what is whole, so that its screen can leave with words
 * instead of the application closing. An error in the middle of a simulation step leaves nothing worth saving, which
 * is why the save comes before.
 */
public final class LowMemory {
	/** The Java heap, or a made-up one. */
	public interface Heap {
		long used();

		long max();

		/** Collects what is not reachable and returns when that is done. */
		void collect();
	}

	public enum Level {
		ROOM, SHORT, NEARLY_OUT
	}

	private static final long LOOK_NANOS = 1_000_000_000L;
	/** After a collection that found the heap full only of what could go, and after one that left little room. */
	private static final long ROOM_NANOS = 120 * LOOK_NANOS;
	private static final long LITTLE_ROOM_NANOS = 30 * LOOK_NANOS;
	private static final long SHORT_NANOS = 15 * LOOK_NANOS;
	private static final long SAVED_NANOS = 300 * LOOK_NANOS;
	private static final double ROOM_PART = 0.6;
	private static final double SHORT_PART = 0.85;
	private static final double NEARLY_OUT_PART = 0.92;
	private static final long IDLE_MILLIS = 60_000;
	private static final long NOT_KNOWN = -1;

	private final War3MapViewer viewer;
	private final Heap heap;
	private boolean looked;
	private long nextLook;
	private long nextCollection;
	private boolean told;
	/** Since the heap had room last, what can go was let go. */
	private boolean released;
	private long nextTold;
	private boolean collecting;
	private volatile long usedAfterCollection = NOT_KNOWN;

	public LowMemory(final War3MapViewer viewer) {
		this(viewer, new Heap() {
			@Override
			public long used() {
				final Runtime runtime = Runtime.getRuntime();
				return runtime.totalMemory() - runtime.freeMemory();
			}

			@Override
			public long max() {
				return Runtime.getRuntime().maxMemory();
			}

			@Override
			public void collect() {
				System.gc();
			}
		});
	}

	LowMemory(final War3MapViewer viewer, final Heap heap) {
		this.viewer = viewer;
		this.heap = heap;
	}

	/**
	 * Render thread, after a frame. What is in use counts what the collector has yet to take, so a heap that looks full
	 * is collected first, on a thread of its own, and the answer comes with a later frame.
	 *
	 * @return NEARLY_OUT when the game should be saved now, which is said once and again only after minutes
	 */
	public Level look(final long now) {
		if (this.looked && ((now - this.nextLook) < 0)) {
			return Level.ROOM;
		}
		if (!this.looked) {
			this.nextCollection = now;
			this.looked = true;
		}
		this.nextLook = now + LOOK_NANOS;
		if (this.collecting) {
			final long used = this.usedAfterCollection;
			if (used == NOT_KNOWN) {
				return Level.ROOM;
			}
			this.collecting = false;
			return judge(used, now);
		}
		if (((now - this.nextCollection) >= 0) && (this.heap.used() >= (this.heap.max() * SHORT_PART))) {
			this.collecting = true;
			this.usedAfterCollection = NOT_KNOWN;
			final Thread thread = new Thread(() -> {
				this.heap.collect();
				this.usedAfterCollection = this.heap.used();
			}, "Memory look");
			thread.setDaemon(true);
			thread.start();
		}
		return Level.ROOM;
	}

	private Level judge(final long used, final long now) {
		final long max = this.heap.max();
		if (used < (max * SHORT_PART)) {
			this.nextCollection = now + (used < (max * ROOM_PART) ? ROOM_NANOS : LITTLE_ROOM_NANOS);
			this.told = false;
			this.released = false;
			return Level.ROOM;
		}
		this.nextCollection = now + SHORT_NANOS;
		Log.warn("The heap is nearly full: " + (used >> 20) + " of " + (max >> 20) + " MB");
		this.viewer.releaseUnused(IDLE_MILLIS);
		final boolean first = !this.released;
		this.released = true;
		if (first && (used >= (max * NEARLY_OUT_PART))) {
			// what was let go counted as used: the next look tells whether there is still no room
			this.nextCollection = now;
			return Level.SHORT;
		}
		if ((used < (max * NEARLY_OUT_PART)) || (this.told && ((now - this.nextTold) < 0))) {
			return Level.SHORT;
		}
		this.told = true;
		this.nextTold = now + SAVED_NANOS;
		return Level.NEARLY_OUT;
	}

	/** Whether the game running is one a save can go on with. */
	public boolean canSave() {
		return (this.viewer.simulation != null) && !this.viewer.isNetworkGame() && !this.viewer.isReplayPlayback()
				&& !this.viewer.isGameEnded() && !this.viewer.isWorldHidden();
	}

	/**
	 * Render thread, once an OutOfMemoryError ended a frame: makes room and saves the game, if no step was cut off. The
	 * game is not played on afterwards, only left.
	 *
	 * @return whether the save is on the disk
	 */
	public boolean rescue(final FileHandle file) {
		final boolean whole = !this.viewer.isStepCutOff();
		// one of an earlier game may lie there under the same name
		final long before = file.lastModified();
		this.viewer.forgetStepFailure();
		if (!whole || !canSave()) {
			return false;
		}
		try {
			this.viewer.releaseUnused(0);
			final boolean[] saved = new boolean[1];
			this.viewer.whileSimulationHeldCaughtUp(() -> saved[0] = SavedGame.save(this.viewer, file));
			CSaveStorage.finishBackgroundWrites();
			return saved[0] && (file.lastModified() != before);
		}
		catch (final RuntimeException | OutOfMemoryError e) {
			Log.error(e);
			// the step waited for may have ended on the same shortage
			this.viewer.forgetStepFailure();
			return false;
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;

/**
 * The game as it stood every few minutes of a replay that is watched, each a saved game with the place in the replay
 * it belongs to, so that going back need not play everything again. They last as long as the replay is watched, over
 * its restarts, and their files have a fixed room: the further one is from what is watched, the sooner it goes.
 */
public final class ReplayStates {
	/** Three minutes of game time. */
	private static final int INTERVAL = Math.round(180 / WarsmashConstants.SIMULATION_STEP_TIME);
	/** Up to so many intervals away they thin out little, or a few files would leave most of a long game without one. */
	private static final int NEAR = 5;
	private static final long ROOM = 256L << 20;
	private static final long ROOM_ANDROID = 64L << 20;
	/** Playing again what took no longer than this is quicker than most maps are loaded. */
	private static final long QUICK_NANOS = 5_000_000_000L;
	/** A stop of the picture that is seen; one after which they are kept farther apart. */
	private static final long SLOW_NANOS = 50_000_000L;
	private static final int FARTHEST_APART = 4;
	/** One is kept this part of the interval before the step a skip goes to: who went back often goes back a bit more. */
	private static final int BEFORE_TARGET = 8;

	/** One of them; its file is there once the save is written. */
	public static final class State {
		private final int tick;
		private final FileHandle file;
		private final CReplayPlayer.Position position;
		/** Until then the save waits for the writer. */
		private boolean written;

		private State(final int tick, final FileHandle file, final CReplayPlayer.Position position) {
			this.tick = tick;
			this.file = file;
			this.position = position;
		}

		public int getTick() {
			return this.tick;
		}

		public FileHandle getFile() {
			return this.file;
		}

		CReplayPlayer.Position getPosition() {
			return this.position;
		}
	}

	/** What the watcher had set and looked at when it went back, for the panel of the replay that is loaded again. */
	public static final class View {
		public final int speedIndex;
		public final boolean paused;
		public final int visionPlayer;
		public final boolean fogShown;
		public final boolean autoCamera;
		public final float cameraX;
		public final float cameraY;

		public View(final int speedIndex, final boolean paused, final int visionPlayer, final boolean fogShown,
				final boolean autoCamera, final float cameraX, final float cameraY) {
			this.speedIndex = speedIndex;
			this.paused = paused;
			this.visionPlayer = visionPlayer;
			this.fogShown = fogShown;
			this.autoCamera = autoCamera;
			this.cameraX = cameraX;
			this.cameraY = cameraY;
		}
	}

	private View view;
	private final FileHandle folder;
	private final int interval;
	private final long room;
	/** What it takes to play up to a step may take so long before any is kept that nobody asked for. */
	private final long quickNanos;
	private final long slowNanos;
	/** So many steps one that is due waits for a moment in which few units move. */
	private final int patience;
	/** The watcher has gone somewhere in the replay, and may again. */
	private boolean wanted;
	/** What the steps from the beginning have taken. */
	private long playedNanos;
	/** What the steps since the last one have taken, which going back to just before the next one takes again. */
	private long sinceLastNanos;
	/** How many times farther apart they are while they are watched, by what the last one took. */
	private int apart = 1;
	/** By their steps. */
	private final List<State> states = new ArrayList<>();
	private int nextTick;
	/** A file could not be written, as on a full disk: no more are tried. */
	private boolean stopped;

	/** Starts with none; what an earlier program left is removed. */
	public ReplayStates() {
		this(folder(), INTERVAL, Gdx.app.getType() == ApplicationType.Android ? ROOM_ANDROID : ROOM, QUICK_NANOS,
				SLOW_NANOS, INTERVAL / 3);
	}

	/**
	 * Keeps them from the start on and whatever they take.
	 *
	 * @param interval steps from one to the next
	 * @param room     bytes their files may take together
	 */
	public ReplayStates(final FileHandle folder, final int interval, final long room) {
		this(folder, interval, room, 0, Long.MAX_VALUE, 0);
	}

	/**
	 * @param quickNanos how long the steps may take together before one is kept though the watcher never went back
	 * @param slowNanos  after one that took longer they are farther apart
	 * @param patience   steps one that is due waits for a moment in which few units move
	 */
	public ReplayStates(final FileHandle folder, final int interval, final long room, final long quickNanos,
			final long slowNanos, final int patience) {
		this.folder = folder;
		this.interval = interval;
		this.room = room;
		this.quickNanos = quickNanos;
		this.slowNanos = slowNanos;
		this.patience = patience;
		this.nextTick = interval;
		sweep(folder);
	}

	private static FileHandle folder() {
		return Gdx.files.local(CSaveStorage.REPLAY_STATES);
	}

	/** At a start of the program: removes what one that was stopped while it played a replay left. */
	public static void removeLeft() {
		sweep(folder());
	}

	private static void sweep(final FileHandle folder) {
		CSaveStorage.finishBackgroundWrites();
		if (folder.exists()) {
			folder.deleteDirectory();
		}
	}

	/** Where the game goes on, from its beginning or one of these. */
	synchronized void goOnFrom(final int tick) {
		this.sinceLastNanos = 0;
		this.nextTick = tick + this.interval;
	}

	void keepView(final View kept) {
		this.view = kept;
	}

	/** Once: a Restart after it starts with a fresh panel. */
	View takeView() {
		final View kept = this.view;
		this.view = null;
		return kept;
	}

	/** The watcher goes to another place in the replay. */
	public synchronized void want() {
		this.wanted = true;
	}

	/** A step from the replay's beginning on took so long. */
	synchronized void played(final long nanos) {
		this.playedNanos += nanos;
	}

	/** A step from any place on took so long. */
	synchronized void stepped(final long nanos) {
		this.sinceLastNanos += nanos;
	}

	/** Whether going back without one would take long, or is what the watcher does. */
	private boolean isWorth() {
		return this.wanted || (this.playedNanos >= this.quickNanos);
	}

	/** The last one took so long, while the picture stood still. */
	synchronized void took(final long nanos) {
		this.apart = nanos <= this.slowNanos ? 1
				: (int) Math.min(FARTHEST_APART, ((nanos - 1) / this.slowNanos) + 1);
	}

	/** Whether the game is to be kept as it stands at the step while it is watched, if few units move. */
	synchronized boolean isDueWatched(final int tick) {
		return (tick >= watchedTick()) && isDue(tick);
	}

	/** Whether one that is due has waited long enough for few units to move. */
	synchronized boolean isLate(final int tick) {
		return tick >= (watchedTick() + this.patience);
	}

	/** Farther apart than slow ones are put, for as long as the steps between them are quickly played again. */
	private int watchedTick() {
		return this.sinceLastNanos >= this.quickNanos ? this.nextTick
				: this.nextTick + ((this.apart - 1) * this.interval);
	}

	/** Whether the game is to be kept as it stands at the step of a skip, in which nothing is shown. */
	synchronized boolean isDueInSkip(final int tick, final int target) {
		final int before = this.interval / BEFORE_TARGET;
		if (isDue(tick)) {
			return true;
		}
		if (this.stopped || !this.wanted || (tick < (target - before)) || (tick >= target) || (tick < (2 * before))) {
			return false;
		}
		for (final State state : this.states) {
			if ((state.tick >= (tick - (2 * before))) && (state.tick <= target)) {
				return false;
			}
		}
		return true;
	}

	/** Whether the game is to be kept as it stands in a pause, in which nobody sees the stop. */
	synchronized boolean isDueInPause(final int tick) {
		if (this.stopped || !isWorth() || (tick < (this.interval / 2))) {
			return false;
		}
		for (final State state : this.states) {
			if (Math.abs(state.tick - tick) < (this.interval / 2)) {
				return false;
			}
		}
		return true;
	}

	/** Whether the game is to be kept as it stands at the step. */
	synchronized boolean isDue(final int tick) {
		if (this.stopped || (tick < this.nextTick) || !isWorth()) {
			return false;
		}
		for (final State state : this.states) {
			if (Math.abs(state.tick - tick) < (this.interval / 2)) {
				this.nextTick = state.tick + this.interval;
				return false;
			}
		}
		return true;
	}

	FileHandle fileOf(final int tick) {
		return this.folder.child(tick + CSaveStorage.SAVE_EXTENSION);
	}

	/** The save of the step is being written; once it is, there may be too many. */
	void add(final int tick, final CReplayPlayer.Position position) {
		final State state = new State(tick, fileOf(tick), position);
		synchronized (this) {
			this.nextTick = tick + this.interval;
			this.sinceLastNanos = 0;
			int at = 0;
			while ((at < this.states.size()) && (this.states.get(at).tick < tick)) {
				at++;
			}
			this.states.add(at, state);
		}
		CSaveStorage.runAfterBackgroundWrites(() -> written(state));
	}

	synchronized void notSaved() {
		this.stopped = true;
	}

	private synchronized void written(final State now) {
		if (!now.file.exists()) {
			this.states.remove(now);
			this.stopped = true;
			return;
		}
		now.written = true;
		long taken = 0;
		for (final State state : this.states) {
			if (state.written) {
				taken += state.file.length();
			}
		}
		while (taken > this.room) {
			final State spared = mostSpared(now.tick);
			this.states.remove(spared);
			taken -= spared.file.length();
			spared.file.delete();
		}
	}

	/** The one whose loss makes the least gap for its distance from what is watched. */
	private State mostSpared(final int now) {
		State most = null;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < this.states.size(); i++) {
			final int before = i == 0 ? 0 : this.states.get(i - 1).tick;
			final int tick = this.states.get(i).tick;
			final int after = i == (this.states.size() - 1) ? tick + this.interval : this.states.get(i + 1).tick;
			final double gap = (after - before) / (double) ((NEAR * this.interval) + Math.abs(now - tick));
			if (this.states.get(i).written && (gap < least)) {
				least = gap;
				most = this.states.get(i);
			}
		}
		return most;
	}

	/** The last one not after the step, or null when the replay has to be played from its beginning. */
	public State nearest(final int tick) {
		// a save asked for a moment ago counts as well
		CSaveStorage.finishBackgroundWrites();
		synchronized (this) {
			for (int i = this.states.size() - 1; i >= 0; i--) {
				final State state = this.states.get(i);
				if ((state.tick <= tick) && state.file.exists()) {
					return state;
				}
			}
			return null;
		}
	}

	/** The replay is not watched any more, or one of them could not be read. */
	public void removeAll() {
		synchronized (this) {
			this.stopped = true;
			this.states.clear();
		}
		sweep(this.folder);
	}
}

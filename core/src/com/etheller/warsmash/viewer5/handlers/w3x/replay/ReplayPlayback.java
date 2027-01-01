package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.files.FileHandle;

import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;

/**
 * A replay played as a game: the game makes its steps through this turn manager, which applies the recorded commands
 * before each step and compares the checksums after it, and stops the game at the replay's end.
 */
public final class ReplayPlayback implements GameTurnManager, ReplaySession {
	/** Steps from one look at the units to the next while a state waits for few of them to move. */
	private static final int CALM_INTERVAL = 10;
	/** Few are one in so many. */
	private static final int CALM_SHARE = 10;

	private final CReplayPlayer player;
	private final CReplay replay;
	private final FileHandle file;
	private final War3MapViewer viewer;
	private boolean forced;
	private boolean ended;
	private boolean closed;
	private WatchListener watchListener;
	private boolean differenceTold;
	private final int startTick;
	/** Where the replay can go back to, or null when it cannot. */
	private ReplayStates states;
	/** The one the game was loaded from, until its first step. */
	private ReplayStates.State from;
	/** The game was played from the replay's beginning, and what its steps take is added up. */
	private boolean fromBeginning;
	private long stepStart;

	/**
	 * @param startTick the step the playback plays on to without drawing before it shows the game, or 0 to start at the
	 *                  beginning (a seek back restarts the replay this way)
	 */
	private Runnable skipListener;
	private boolean arriving;

	public ReplayPlayback(final CReplay replay, final FileHandle file, final War3MapViewer viewer,
			final int startTick) throws IOException {
		this.viewer = viewer;
		this.replay = replay;
		this.file = file;
		this.startTick = startTick;
		this.player = replay.getHeader().isWholeChecksums()
				? new CReplayPlayer(replay, viewer.simulation, SimulationChecksum::compute)
				: new CReplayPlayer(replay, viewer.simulation,
						SimulationChecksum.sliced(replay.getHeader().getChecksumInterval()));
		CGameCache.restoreSnapshot(replay.getHeader().getGameCaches());
		CGameCache.setDisk(this.player.recordedDisk());
		viewer.setReplaySession(this);
		Log.warn("Replay: playing " + replay.getHeader().getMapPath() + " to step " + replay.getLastTick()
				+ ", " + replay.getCommands().size() + " commands");
		final int skipTo = startTick > 0 ? startTick : Integer.getInteger(GameReplays.SKIP_TO_PROPERTY, -1);
		if (skipTo > 0) {
			this.arriving = true;
			skipTo(skipTo, () -> {
				this.arriving = false;
				if (this.skipListener != null) {
					this.skipListener.run();
				}
			});
		}
	}

	/**
	 * Keeps the game every few minutes from here on.
	 *
	 * @param from the one the game was loaded from, null for one that starts at its beginning
	 */
	public void keepStates(final ReplayStates states, final ReplayStates.State from) {
		this.states = states;
		this.from = from;
		this.fromBeginning = from == null;
		states.goOnFrom(from == null ? 0 : from.getTick());
	}

	/** For the panel of this replay loaded again. */
	public void keepView(final ReplayStates.View view) {
		if (this.states != null) {
			this.states.keepView(view);
		}
	}

	/** What the watcher had set before it went back to where this playback starts, or null. */
	public ReplayStates.View takeView() {
		return this.states == null ? null : this.states.takeView();
	}

	/** Whether it is still on its way to the step it was asked to start at. */
	public boolean isArriving() {
		return this.arriving;
	}

	/** The watcher goes to another place in the replay: from now on it is kept what makes that quick. */
	public void wantStates() {
		if (this.states != null) {
			this.states.want();
		}
	}

	/** For the same replay started again, which goes on with them; this playback leaves them alone from now on. */
	public ReplayStates handOverStates() {
		final ReplayStates handed = this.states;
		this.states = null;
		return handed;
	}

	/**
	 * Render thread, between two steps: makes the save a step of this playback asked for.
	 *
	 * @return whether the file is one of this playback's; a save of the recorded game's script is not
	 */
	public boolean saveState(final FileHandle file) {
		if ((this.states == null) || !file.equals(this.states.fileOf(this.viewer.simulation.getGameTurnTick()))) {
			return false;
		}
		final long start = System.nanoTime();
		if (SavedGame.save(this.viewer, file)) {
			this.states.took(System.nanoTime() - start);
			this.states.add(this.viewer.simulation.getGameTurnTick(), this.player.position());
		}
		else {
			this.states.notSaved();
		}
		return true;
	}

	/**
	 * The state the game was to go on from cannot be read: the game that is left is followed by the same replay from its
	 * beginning, on to the step that was asked for.
	 *
	 * @return whether this game was to go on from one
	 */
	public boolean startOver() {
		if ((this.from == null) || (this.states == null)) {
			return false;
		}
		this.states.removeAll();
		this.viewer.getGameExit().setNextReplay(this.file, this.startTick, this.forced, null);
		return true;
	}

	/** What a watcher has to be told about the replay, on the render thread. */
	public interface WatchListener {
		/** The game is not the recorded one any more; it goes on all the same. */
		void differs();

		/** The recording was cut off; the game stays as it stands after its last step. */
		void brokeOff();
	}

	public void setWatchListener(final WatchListener listener) {
		this.watchListener = listener;
	}

	/** Runs when the playback reached the step it was asked to start at, once the interface is there to show it. */
	public void setSkipListener(final Runnable listener) {
		this.skipListener = listener;
	}

	/** Plays on to the step without drawing the game (see {@link War3MapViewer#fastForwardTo}). */
	public void skipTo(final int tick) {
		skipTo(tick, null);
	}

	/** @param whenReached run once the game is at the step, or where the replay ends before it */
	public void skipTo(final int tick, final Runnable whenReached) {
		this.viewer.fastForwardTo(tick, (steps, nanos) -> {
			final CSimulation game = this.viewer.simulation;
			final double seconds = nanos / 1e9;
			Log.warn(String.format(Locale.ROOT,
					"Replay: skipped to step %d, %d steps in %.2f s (%.0f steps/s), checksum %08x",
					game.getGameTurnTick(), steps, seconds, steps / Math.max(seconds, 1e-9),
					SimulationChecksum.compute(game)));
			if (whenReached != null) {
				whenReached.run();
			}
		});
	}

	/**
	 * What the viewer's own interface sends: nothing reaches the game, which only gets the recorded commands. A
	 * script's SelectUnit or ForceUIKey goes through the interface as a command again; the recorded one already has
	 * it. Only the viewer's pause stays, for the menu.
	 */
	/** Called with each chat line the recorded players sent, as the playback applies it. */
	public interface ChatListener {
		void chat(int senderIndex, int recipient, int recipientPlayerIndex, String message);
	}

	public void setChatListener(final ChatListener listener) {
		this.player.setChatListener(listener == null ? null : listener::chat);
	}

	public CPlayerUnitOrderListener viewerCommands(final int localPlayerIndex) {
		return new ReplayViewerCommands(() -> this.viewer.simulation.getPlayerCommandHost(), localPlayerIndex);
	}

	/** Whether the replay is played although this engine would have refused it. */
	public boolean isForced() {
		return this.forced;
	}

	public void setForced(final boolean forced) {
		this.forced = forced;
	}

	public CReplayPlayer getPlayer() {
		return this.player;
	}

	/** Whether the recorded game was a network game. */
	public boolean isNetworkGame() {
		return this.replay.getHeader().isNetworkGame();
	}

	public CReplay getReplay() {
		return this.replay;
	}

	/** The replay's file, or null when it was not read from one. */
	public FileHandle getFile() {
		return this.file;
	}

	/** The step the replay ends at; the time bar runs to it. */
	public int getLastTick() {
		return this.replay.getLastTick();
	}

	public boolean isEnded() {
		return this.ended;
	}

	@Override
	public int getLatestCompletedTurn() {
		if (this.from != null) {
			this.player.goOnFrom(this.from.getPosition());
			this.differenceTold = this.player.getDesyncTick() >= 0;
			this.from = null;
		}
		final int tick = this.viewer.simulation.getGameTurnTick();
		if (!this.player.canStep()) {
			end();
			return tick - 1;
		}
		this.player.beforeStep();
		this.stepStart = System.nanoTime();
		return tick;
	}

	@Override
	public void turnCompleted(final int gameTurnTick) {
		if (this.states != null) {
			final long took = System.nanoTime() - this.stepStart;
			this.states.stepped(took);
			if (this.fromBeginning) {
				this.states.played(took);
			}
		}
		this.player.afterStep();
		if (!this.differenceTold && (this.player.getDesyncTick() >= 0)) {
			this.differenceTold = true;
			if (this.watchListener != null) {
				this.viewer.onRenderThread(this.watchListener::differs);
			}
		}
		// A replay recorded before the recording stopped at the game's end goes on past it; the game ends first.
		if (!this.player.canStep() || this.viewer.isGameEnded()) {
			end();
		}
		else if ((this.states != null) && isStateDue(gameTurnTick) && this.player.isWhole()) {
			this.viewer.requestReplayState(this.states.fileOf(gameTurnTick));
		}
	}

	/** The picture stands still for it, which is seen least where little moves; in a skip nothing is shown. */
	private boolean isStateDue(final int tick) {
		if (this.viewer.isFastForwarding()) {
			return this.states.isDueInSkip(tick, this.viewer.getFastForwardTarget());
		}
		return this.states.isDueWatched(tick)
				&& (this.states.isLate(tick) || (((tick % CALM_INTERVAL) == 0) && isCalm(tick)));
	}

	private boolean isCalm(final int tick) {
		final List<CUnit> units = this.viewer.simulation.getUnits();
		int walking = 0;
		for (int i = 0; i < units.size(); i++) {
			if (units.get(i).isWalking(tick)) {
				walking++;
			}
		}
		return (walking * CALM_SHARE) <= units.size();
	}

	@Override
	public void whilePaused() {
		final int tick = this.viewer.simulation.getGameTurnTick();
		if ((this.states != null) && (this.from == null) && !this.ended && this.states.isDueInPause(tick)
				&& this.player.isWhole()) {
			this.viewer.requestReplayState(this.states.fileOf(tick));
		}
	}

	@Override
	public void framesSkipped(final float skippedCount) {
	}

	private void end() {
		if (this.ended) {
			return;
		}
		this.ended = true;
		if (!this.viewer.isGameEnded()) {
			// What the players did after the last step, such as leaving the game, ends the recorded game.
			this.player.beforeStep();
		}
		if (!this.viewer.isGameEnded()) {
			if (!this.replay.isComplete() && (this.watchListener != null)) {
				// No end was recorded, so none is shown: the watcher keeps the game, to look at or to go back in.
				this.viewer.onRenderThread(this.watchListener::brokeOff);
			}
			else {
				// The recorded game ended outside its script (its player left from the menu): the viewer is shown how
				// it stands, on the score screen; the step waits, so that no further one is made.
				this.viewer.onRenderThread(this.viewer::showGameEnd);
			}
		}
		GameReplays.report(this.player.report());
	}

	@Override
	public void gameEnded() {
	}

	@Override
	public float localValue(final float value) {
		return this.player.localValue(value);
	}

	@Override
	public int localInt(final int value) {
		return this.player.localInt(value);
	}

	@Override
	public String localText(final String text) {
		return this.player.localText(text);
	}

	@Override
	public byte[] localFile(final byte[] bytes) {
		return this.player.localFile(bytes);
	}

	@Override
	public void close() {
		if (this.closed) {
			return;
		}
		this.closed = true;
		CGameCache.setDisk(null);
		// The replay's caches are not the player's.
		CGameCache.dropUnsaved();
		if (this.states != null) {
			this.states.removeAll();
		}
		if (!this.ended) {
			Log.warn("Replay: left at step " + this.viewer.simulation.getGameTurnTick() + ", "
					+ this.player.report());
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;

/**
 * The game a player has left without ending it, by leaving the program: one save of the profile beside the player's
 * own, which the launcher offers to go on with. It is the same game that goes on, so its maps' scripts and its result
 * hear of no load.
 */
public final class LeftGame {
	private static final int NEVER = -1;

	private final War3MapViewer viewer;
	/** The step the save on the disk, or on its way there, is of. */
	private volatile int savedStep = NEVER;

	public LeftGame(final War3MapViewer viewer) {
		this.viewer = viewer;
	}

	/**
	 * Render thread, as the program is left. The state is taken here, its file is written beside the game; the one
	 * before stays until the new one is whole.
	 */
	public void save() {
		if (!new LowMemory(this.viewer).canSave() || this.viewer.isStepCutOff()
				|| MapListContainer.isTestMap(this.viewer.getMapFileName())) {
			return;
		}
		try {
			this.viewer.whileSimulationHeldCaughtUp(this::write);
		}
		catch (final RuntimeException | OutOfMemoryError e) {
			// the program is left all the same, with the save from before
			Log.error(e);
		}
	}

	private void write() {
		final FileHandle file = CSaveStorage.leftGame();
		final int step = this.viewer.simulation.getGameTurnTick();
		// won or lost, it only waits for the player to leave it
		if (isDecided() || ((step == this.savedStep) && file.exists())) {
			return;
		}
		this.savedStep = step;
		final long start = System.nanoTime();
		SavedGame.save(this.viewer, file, written -> {
			if (written != CSaveStorage.Written.DONE) {
				this.savedStep = NEVER;
			}
		});
		Log.info("The game left at step " + step + " was taken in " + ((System.nanoTime() - start) / 1_000_000L) + " ms");
	}

	/** Whether the game has its result for the local player. */
	public boolean isDecided() {
		final CPlayerGameResult result = this.viewer.simulation.getPlayer(this.viewer.getLocalPlayerIndex())
				.getRemovedResult();
		return (result != null) && (result != CPlayerGameResult.NEUTRAL);
	}

	/** Once this game has ended, or the player has saved it: the save of it goes, that of another game stays. */
	public static void remove(final War3MapViewer viewer) {
		if (viewer.isNetworkGame() || viewer.isReplayPlayback()) {
			return;
		}
		final FileHandle file = CSaveStorage.leftGame();
		final int seed = viewer.getGameSeed();
		final String map = viewer.getMapFileName();
		CSaveStorage.runAfterBackgroundWrites(() -> {
			if (!file.exists()) {
				return;
			}
			try {
				final SavedGame.Header header = SavedGame.readHeader(file);
				if ((header.gameSeed == seed) && header.mapFile.equalsIgnoreCase(map) && !file.delete()) {
					Log.warn("The save of a game that has ended could not be removed");
				}
			}
			catch (final IOException e) {
				Log.warn("The save of a left game is not read: " + e);
			}
		});
	}
}

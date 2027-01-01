package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** What ChangeLevel and EndGame do, kept so that a save made before it is done can tell of it. */
public final class ScriptExit implements Runnable {
	private final War3MapViewer viewer;
	private final WarsmashUI ui;
	/** The next map, or null for EndGame. */
	final String level;
	final boolean scoreScreen;

	public ScriptExit(final War3MapViewer viewer, final WarsmashUI ui, final String level, final boolean scoreScreen) {
		this.viewer = viewer;
		this.ui = ui;
		this.level = level;
		this.scoreScreen = scoreScreen;
	}

	@Override
	public void run() {
		// The rest of the step in which the game ended does not change where its score screen leads.
		if (this.viewer.isGameEnded()) {
			return;
		}
		// A replay ends where its game went on to another map.
		if ((this.level != null) && !this.viewer.isReplayPlayback()) {
			this.viewer.getGameExit().setNextLevel(this.level, null);
			this.viewer.getGameExit().setNextLevelScoreScreen(this.scoreScreen);
		}
		this.ui.endGame(this.scoreScreen);
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/**
 * What leaves a map while a full screen cinematic plays. The last campaign mission asks for the cinematic and for the
 * victory in one go, and the victory must not take the cinematic away.
 */
final class ExitHold {
	private Runnable held;
	/** Those of what is held that a save can keep. */
	private List<ScriptExit> scriptExits;

	void leave(final boolean cinematicPlaying, final Runnable leave) {
		if (cinematicPlaying) {
			// The first one leaves, as without a cinematic; what comes after it finds the game left.
			this.held = this.held == null ? leave : then(this.held, leave);
			if (leave instanceof ScriptExit) {
				this.scriptExits = this.scriptExits == null ? new ArrayList<>() : this.scriptExits;
				this.scriptExits.add((ScriptExit) leave);
			}
		}
		else {
			leave.run();
		}
	}

	static Runnable then(final Runnable first, final Runnable second) {
		return () -> {
			first.run();
			second.run();
		};
	}

	/** The cinematic is over. */
	void release() {
		final Runnable leave = this.held;
		drop();
		if (leave != null) {
			leave.run();
		}
	}

	/** The map is taken down by other means. */
	void drop() {
		this.held = null;
		this.scriptExits = null;
	}

	void capture(final SavedInterfaceState state) {
		if (this.scriptExits == null) {
			return;
		}
		final int count = this.scriptExits.size();
		state.waitingExitLevels = new String[count];
		state.waitingExitScoreScreens = new boolean[count];
		for (int i = 0; i < count; i++) {
			state.waitingExitLevels[i] = this.scriptExits.get(i).level;
			state.waitingExitScoreScreens[i] = this.scriptExits.get(i).scoreScreen;
		}
	}

	/** The cinematic does not go on in a loaded game, which is left after its first step. */
	static void restore(final War3MapViewer viewer, final WarsmashUI ui, final SavedInterfaceState state) {
		if (state.waitingExitLevels == null) {
			return;
		}
		for (int i = 0; i < state.waitingExitLevels.length; i++) {
			viewer.leaveAfterStep(new ScriptExit(viewer, ui, state.waitingExitLevels[i], state.waitingExitScoreScreens[i]));
		}
	}
}

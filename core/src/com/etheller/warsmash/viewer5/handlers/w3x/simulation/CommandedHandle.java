package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/** What a player's command names: a dialog, its button, a trackable. Its id for scripts may differ between machines. */
public abstract class CommandedHandle extends AllocatedHandle {
	@SavedDefault("0")
	private int commandNumber;

	void setCommandNumber(final int commandNumber) {
		this.commandNumber = commandNumber;
	}

	public int getCommandNumber() {
		return this.commandNumber == 0 ? getHandleId() : this.commandNumber;
	}
}

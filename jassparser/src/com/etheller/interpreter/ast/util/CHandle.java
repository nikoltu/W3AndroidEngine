package com.etheller.interpreter.ast.util;

public interface CHandle {
	int getHandleId();

	/** What GetHandleId tells a script, where the game has a number of its own for the object. */
	default int getScriptHandleId() {
		return getHandleId();
	}
}

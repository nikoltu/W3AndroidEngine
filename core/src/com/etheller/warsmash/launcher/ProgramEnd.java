package com.etheller.warsmash.launcher;

/** How a program that left no result of its game ended, read from the system's own record of it. */
public enum ProgramEnd {
	/** Closed by the player, or taken by the system while the player was in another app. */
	STOPPED,
	/** An error ended it. */
	CRASHED,
	/** The system took it off the screen because the memory was used up. */
	OUT_OF_MEMORY;

	/** The numbers of Android's ApplicationExitInfo. */
	static final int REASON_SIGNALED = 2;
	static final int REASON_LOW_MEMORY = 3;
	static final int REASON_CRASH = 4;
	static final int REASON_CRASH_NATIVE = 5;
	static final int REASON_ANR = 6;
	static final int REASON_INITIALIZATION_FAILURE = 7;
	private static final int SIGKILL = 9;

	/**
	 * @param onScreen    whether the program was the one on the screen; one in the background is taken for memory every
	 *                    day, and the player who comes back to it expects a fresh start
	 * @param tellsMemory whether the device names a lack of memory as the reason; one that does not only tells the
	 *                    signal it was ended with
	 */
	public static ProgramEnd of(final int reason, final int status, final boolean onScreen, final boolean tellsMemory) {
		switch (reason) {
		case REASON_CRASH:
		case REASON_CRASH_NATIVE:
		case REASON_ANR:
		case REASON_INITIALIZATION_FAILURE:
			return CRASHED;
		case REASON_LOW_MEMORY:
			return onScreen ? OUT_OF_MEMORY : STOPPED;
		case REASON_SIGNALED:
			return onScreen && !tellsMemory && (status == SIGKILL) ? OUT_OF_MEMORY : STOPPED;
		default:
			return STOPPED;
		}
	}
}

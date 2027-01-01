package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

/** A replay written in a format this engine does not know, that is by another version of it; the file may be whole. */
public class CReplayFormatException extends CReplayException {
	private static final long serialVersionUID = 1L;

	private final boolean newer;

	CReplayFormatException(final int formatVersion) {
		super("replay format " + formatVersion + ", this engine plays format " + CReplay.FORMAT_VERSION);
		this.newer = formatVersion > CReplay.FORMAT_VERSION;
	}

	/** Whether a later version of this engine wrote it, so that an update can play it. */
	public boolean isNewer() {
		return this.newer;
	}
}

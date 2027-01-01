package com.etheller.warsmash.launcher;

import java.io.IOException;

/** A map start that failed for one of the reasons a {@link MapIssue} names; its message is the issue's sentence. */
public class MapIssueException extends IOException {
	private final MapIssue issue;
	private final String mapFilename;

	public MapIssueException(final MapIssue issue, final String mapFilename) {
		super(issue.english + ((mapFilename == null) || mapFilename.isEmpty() ? "" : " (" + mapFilename + ")"));
		this.issue = issue;
		this.mapFilename = mapFilename;
	}

	/** @param words {@link LauncherText#get} for a launcher or {@link LauncherText#inGame} for the game's own menu */
	String shown(final LauncherText.Source words) {
		return words.get(this.issue.message)
				+ ((this.mapFilename == null) || this.mapFilename.isEmpty() ? "" : " (" + this.mapFilename + ")");
	}

	public MapIssue issue() {
		return this.issue;
	}
}

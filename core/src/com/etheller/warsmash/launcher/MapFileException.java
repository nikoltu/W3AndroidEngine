package com.etheller.warsmash.launcher;

import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.util.Locale;

import mpq.MPQException;

/**
 * A map or campaign file that cannot be opened. Logs have the message, the player {@link #shown}: the file named once
 * and the reason in a sentence. The failure behind it is only suppressed, as the deepest cause is what is shown.
 */
public final class MapFileException extends IOException {
	private static final long serialVersionUID = 1L;

	private enum Reason {
		DAMAGED("map_file_damaged", "the file is damaged or is no map"),
		DENIED("map_file_denied", "access to the file was denied"),
		GONE("map_file_gone", "the file is not there any more"),
		IN_USE("map_file_in_use", "another program is using the file"),
		NO_SPACE("map_file_no_space", "there is not enough free space"),
		UNREADABLE("map_file_unreadable", "the file cannot be read"),
		/** The system's own words for what has no sentence here. */
		OTHER("map_file_other", null);

		private final String text;
		private final String english;

		Reason(final String text, final String english) {
			this.text = text;
			this.english = english;
		}
	}

	private final String file;
	private final Reason reason;
	private final String systemReason;

	private MapFileException(final String file, final Reason reason, final String systemReason, final Exception failure) {
		super(file + " cannot be opened: " + (reason.english == null ? systemReason : reason.english)
				+ (failure instanceof MPQException ? " (" + failure.getMessage() + ")" : ""));
		this.file = file;
		this.reason = reason;
		this.systemReason = systemReason;
		addSuppressed(failure);
	}

	/** @param path the file or its place in the game data, of which the name is told */
	public static MapFileException of(final String path, final Exception failure) {
		if (failure instanceof MapFileException) {
			return (MapFileException) failure;
		}
		final String file = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
		final String system = systemReason(path, file, failure);
		return new MapFileException(file, reason(failure, system), system, failure);
	}

	/** What the system says beside the name of the file, or null. */
	private static String systemReason(final String path, final String file, final Exception failure) {
		final String said = failure instanceof FileSystemException ? ((FileSystemException) failure).getReason()
				: failure.getMessage();
		if ((said == null) || said.isEmpty() || said.equals(path) || said.equals(file)) {
			return null;
		}
		return said;
	}

	private static Reason reason(final Exception failure, final String system) {
		if ((failure instanceof MPQException) || (failure instanceof EOFException)) {
			return Reason.DAMAGED;
		}
		if (failure instanceof AccessDeniedException) {
			return Reason.DENIED;
		}
		if (failure instanceof NoSuchFileException) {
			return Reason.GONE;
		}
		final String said = system == null ? "" : system.toLowerCase(Locale.ROOT);
		if (said.contains("permission denied") || said.contains("access is denied") || said.contains("eacces")) {
			return Reason.DENIED;
		}
		if (said.contains("used by another process") || said.contains("locked a portion")) {
			return Reason.IN_USE;
		}
		if (said.contains("no space left") || said.contains("not enough space") || said.contains("enospc")) {
			return Reason.NO_SPACE;
		}
		if (failure instanceof FileNotFoundException) {
			return Reason.GONE;
		}
		return system == null ? Reason.UNREADABLE : Reason.OTHER;
	}

	/** @param words {@link LauncherText#get} for a launcher or {@link LauncherText#inGame} for the game's own menu */
	String shown(final LauncherText.Source words) {
		return this.reason == Reason.OTHER ? words.get(this.reason.text, this.file, this.systemReason)
				: words.get(this.reason.text, this.file);
	}
}

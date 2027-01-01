package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.file.NoSuchFileException;

import com.etheller.warsmash.units.Element;

/**
 * What ends the preparation of the launcher's art. A picture the game data lacks or that cannot be read is drawn with
 * its fallback for good, so one that is missing because the data went away or the disk is full must not count as made.
 */
public final class ArtPreparation {
	/** Less than this is no room for any of the files. */
	private static final long NO_ROOM = 64 * 1024;

	private ArtPreparation() {
	}

	/**
	 * Called when a file could not be made.
	 *
	 * @param failure what happened, null when the game data did not have the file
	 */
	public static void check(final Element dataSources, final Throwable failure) throws IOException {
		if (isDiskFull(failure)) {
			throw new IOException("The launcher art does not fit on the disk", failure);
		}
		if (!DataFolderCheck.hasGameData(dataSources)) {
			final NoSuchFileException gone = new NoSuchFileException(
					dataSources.getField("Path00").replace("\"", ""));
			gone.initCause(failure);
			throw gone;
		}
	}

	/** The error of a write that failed: a full disk is told as such, whoever wrote. */
	public static IOException writeFailed(final File folder, final IOException failure) {
		return folder.getUsableSpace() < NO_ROOM ? new IOException("ENOSPC", failure) : failure;
	}

	public static boolean isDiskFull(final Throwable failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			final String message = cause.getMessage();
			if ((message != null) && (message.contains("ENOSPC") || message.contains("No space left"))) {
				return true;
			}
		}
		return false;
	}
}

package com.etheller.warsmash.util;

import java.io.File;
import java.io.IOException;

/**
 * Files of a movie copied out of the game data for a player that opens real files only. Whoever makes one deletes it
 * when the movie ends; a program that was ended before that leaves it, and the next copies clear such files away.
 */
public final class TemporaryCopy {
	/** So long no movie plays, in this program or another one that uses the folder. */
	static final long LEFT_MILLIS = 7L * 24 * 60 * 60 * 1000;

	private TemporaryCopy() {
	}

	/**
	 * @param folder where it is made, or null for the system's folder of temporary files
	 * @param prefix how the names of these copies begin, which no other files there share
	 */
	public static File make(final File folder, final String prefix, final String suffix) throws IOException {
		final File copy = File.createTempFile(prefix, suffix, folder);
		final long made = copy.lastModified();
		final File[] left = copy.getParentFile().listFiles((dir, name) -> name.startsWith(prefix) && name.endsWith(suffix));
		if (left != null) {
			for (final File file : left) {
				if (file.isFile() && (Math.abs(made - file.lastModified()) > LEFT_MILLIS)) {
					file.delete();
				}
			}
		}
		return copy;
	}
}

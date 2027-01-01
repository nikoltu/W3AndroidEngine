package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

/**
 * Counts the starts of the launcher that crashed before its first page showed, so that a launcher that cannot start
 * offers a plain page instead. The file has a byte for each of them and goes once a page shows, so a start that works
 * writes nothing. A start that ended otherwise (closed by the player, killed by the system) leaves the count as it is.
 */
public final class LauncherStarts {
	/** After this many crashes in a row the plain page comes first. */
	public static final int CRASHES = 2;

	private final File file;
	private boolean starting;
	private boolean answered;

	public LauncherStarts(final File file) {
		this.file = file;
	}

	/** The settings of the launcher's look on every platform; without them it looks as at its first start. */
	public static List<String> lookKeys() {
		return Arrays.asList(LauncherKeys.KEY_SKIN, LauncherKeys.KEY_FORSAKEN_SCENE, LauncherKeys.KEY_EDITION,
				LauncherKeys.KEY_ANIMATED);
	}

	/** Whether the plain page comes instead of the launcher, until the player went on from it. */
	public synchronized boolean isPlainPageDue() {
		return !this.answered && (this.file.length() >= CRASHES);
	}

	/** The player goes on from the plain page to the launcher. */
	public synchronized void plainPageAnswered() {
		this.answered = true;
	}

	/** The launcher starts: until its first page shows, a crash counts. */
	public synchronized void launcherStarts() {
		this.starting = true;
	}

	/** The launcher is left before it showed a page, for a game or because it was closed: a crash from now on is not its. */
	public synchronized void launcherLeft() {
		this.starting = false;
	}

	public synchronized void pageShown() {
		if (this.starting) {
			this.starting = false;
			this.file.delete();
		}
	}

	/** Called for an exception that ends the program. */
	public synchronized void crashed() {
		if (!this.starting) {
			return;
		}
		this.starting = false;
		this.file.getAbsoluteFile().getParentFile().mkdirs();
		try (OutputStream out = new FileOutputStream(this.file, true)) {
			out.write('x');
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}

package com.etheller.interpreter.ast.util;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.util.Log;

public class JassLog {
	/** The script logs kept in the folder; the older ones are deleted when a new one is started. */
	public static final int KEEP = 5;
	private static final Comparator<File> OLDEST_FIRST = Comparator
			.comparing((final File file) -> file.getName().length()).thenComparing(File::getName);
	private static final String SUFFIX = ".jass.log";
	public static PrintStream jassLogWriter;
	private static volatile File folder = new File("Logs");

	/** Where the script logs go; a platform without a working folder names the one of its own logs. */
	public static void setFolder(final File logFolder) {
		folder = logFolder;
	}

	public static File getFolder() {
		return folder;
	}

	/** The script logs in the folder, newest first. */
	public static List<File> logs(final File logFolder) {
		final List<File> logs = new ArrayList<>();
		final File[] listed = logFolder.listFiles();
		if (listed != null) {
			for (final File file : listed) {
				if (file.isFile() && file.getName().endsWith(SUFFIX)) {
					logs.add(file);
				}
			}
		}
		logs.sort(OLDEST_FIRST.reversed());
		return logs;
	}

	/**
	 * Leaves room for the new log among the {@link #KEEP} newest. Those later than it are from before the clock was set
	 * back and go first, or no log made since would stay beside them.
	 */
	static void clear(final File logFolder, final File log) {
		final List<File> kept = logs(logFolder);
		kept.sort(Comparator.comparing((final File file) -> OLDEST_FIRST.compare(file, log) > 0)
				.thenComparing(OLDEST_FIRST.reversed()));
		for (int i = KEEP - 1; i < kept.size(); i++) {
			kept.get(i).delete();
		}
	}

	public static PrintStream getWriter() {
		if (jassLogWriter == null) {
			final File logFolder = folder;
			logFolder.mkdirs();
			final File log = new File(logFolder, System.currentTimeMillis() + SUFFIX);
			clear(logFolder, log);
			try {
				jassLogWriter = new PrintStream(
						new FileOutputStream(log));
			}
			catch (final FileNotFoundException e) {
				Log.error(e);
				jassLogWriter = System.err;
			}
		}
		return jassLogWriter;
	}

	public static void report(final Throwable t) {
		final PrintStream writer = getWriter();
		t.printStackTrace(writer);
		writer.flush();
	}
}

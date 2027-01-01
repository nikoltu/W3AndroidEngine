package com.etheller.warsmash.desktop;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What a run printed, in two files of its own named by the time it started. */
final class RunLogs {
	/** More than one program can be running, and each goes on writing its own. */
	static final int KEEP = 20;
	static final String OUT = ".out.log";
	static final String ERR = ".err.log";

	private RunLogs() {
	}

	/** Begins the file of this run; the oldest of the same kind go. */
	static PrintStream begin(final File folder, final long time, final String suffix) throws FileNotFoundException {
		clear(folder, time, suffix);
		return new PrintStream(new FileOutputStream(new File(folder, time + suffix)));
	}

	private static void clear(final File folder, final long time, final String suffix) {
		final List<Long> times = new ArrayList<>();
		final String[] names = folder.list();
		if (names == null) {
			return;
		}
		for (final String name : names) {
			if (name.endsWith(suffix) && name.matches("[0-9]{1,18}\\.[a-z]+\\.log")) {
				times.add(Long.valueOf(name.substring(0, name.length() - suffix.length())));
			}
		}
		// Those of a time to come are from before the clock was set back.
		times.sort(Comparator.comparing((final Long made) -> made > time).thenComparing(Comparator.reverseOrder()));
		for (int i = KEEP - 1; i < times.size(); i++) {
			new File(folder, times.get(i) + suffix).delete();
		}
	}
}

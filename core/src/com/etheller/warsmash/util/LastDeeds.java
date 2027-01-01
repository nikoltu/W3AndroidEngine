package com.etheller.warsmash.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The last things the program did, one short line each (a screen shown, a map loaded, a save, a film), for a crash log:
 * its many log lines do not always say them, and may be missing. Each goes into the log too.
 */
public final class LastDeeds {
	static final int KEPT = 30;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.ROOT);
	private static final LastDeeds DEEDS = new LastDeeds();

	private final String[] what = new String[KEPT];
	private final long[] when = new long[KEPT];
	private int count;

	LastDeeds() {
	}

	public static void note(final String deed) {
		DEEDS.add(deed, System.currentTimeMillis());
		Log.info("Now: " + deed);
	}

	/** The deeds so far, oldest first, one a line. */
	public static String text() {
		return DEEDS.text(ZoneId.systemDefault());
	}

	synchronized void add(final String deed, final long millis) {
		final int at = this.count++ % KEPT;
		this.what[at] = deed;
		this.when[at] = millis;
	}

	synchronized String text(final ZoneId zone) {
		final StringBuilder out = new StringBuilder();
		for (int i = Math.max(0, this.count - KEPT); i < this.count; i++) {
			out.append(TIME.format(Instant.ofEpochMilli(this.when[i % KEPT]).atZone(zone))).append(' ')
					.append(this.what[i % KEPT]).append('\n');
		}
		return out.toString();
	}
}

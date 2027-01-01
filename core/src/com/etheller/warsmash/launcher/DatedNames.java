package com.etheller.warsmash.launcher;

import java.util.Comparator;
import java.util.List;

/** The names of logs and reports, which begin with the time they were made. */
public final class DatedNames {
	private DatedNames() {
	}

	/** File systems keep times in steps of up to two seconds, and one on another device has a clock of its own. */
	private static final long AHEAD_MILLIS = 60_000;

	/**
	 * Compares the times of two files, the newer first. One of a time to come is from before the clock was set back, and
	 * older than all that were made since.
	 */
	public static int newerFirst(final long a, final long b, final long now) {
		final boolean aheadA = a > (now + AHEAD_MILLIS);
		final boolean aheadB = b > (now + AHEAD_MILLIS);
		return aheadA != aheadB ? (aheadA ? 1 : -1) : Long.compare(b, a);
	}

	/**
	 * Puts the names in the order in which they are kept. Those later than now are from before the clock was set back:
	 * they come last, or no log made since would stay beside them.
	 *
	 * @param now the name one made now has
	 */
	public static void newestFirst(final List<String> names, final String now) {
		names.sort(Comparator.comparing((final String name) -> name.compareTo(now) > 0)
				.thenComparing(Comparator.reverseOrder()));
	}
}

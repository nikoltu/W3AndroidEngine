package com.etheller.warsmash.datasources;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** The listed files of a data source for a script that walks over them. */
public final class ListedPaths {
	private ListedPaths() {
	}

	/**
	 * Every listed path by its lower case form, in an order that only depends on the names: each file system lists a
	 * folder in an order of its own, which would decide between two names of one hash or that differ in case only.
	 */
	public static Map<String, String> byLowerCase(final Collection<String> listed) {
		final Map<String, String> paths = new HashMap<>();
		for (final String path : new TreeSet<>(listed)) {
			paths.put(path.toLowerCase(Locale.US), path);
		}
		return paths;
	}
}

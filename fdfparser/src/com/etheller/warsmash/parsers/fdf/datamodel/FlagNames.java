package com.etheller.warsmash.parsers.fdf.datamodel;

import java.util.EnumSet;

/** Reads the flags a field of a definition lists with "|" between them. */
final class FlagNames {
	private FlagNames() {
	}

	/** A name that is no flag is named in the log, and the others count. */
	static <E extends Enum<E>> void add(final EnumSet<E> set, final Class<E> type, final String name) {
		final String trimmed = name.trim();
		for (final E flag : type.getEnumConstants()) {
			if (flag.name().equals(trimmed)) {
				set.add(flag);
				return;
			}
		}
		System.err.println("FDF: \"" + trimmed + "\" is none of the " + type.getSimpleName() + "; passed over");
	}
}

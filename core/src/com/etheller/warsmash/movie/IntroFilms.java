package com.etheller.warsmash.movie;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.Log;

/** The game's own films the launcher opens with, as far as the game data has them. */
public final class IntroFilms {
	/** The studio's logo, then the openings, in the order they are shown. */
	static final List<String> NAMES = Collections.unmodifiableList(Arrays.asList("blizzardlogo", "introre", "introx"));

	private IntroFilms() {
	}

	/** @return the films to play, in their order; one that is there but cannot be played is told in the log */
	public static List<Movie> find(final DataSource data, final int screenWidth) {
		final List<Movie> found = new ArrayList<>();
		for (final String name : NAMES) {
			final Movie film = Movies.find(data, name, screenWidth);
			if (film != null) {
				found.add(film);
			}
			else if (data.has("Movies\\" + name + ".avi") || data.has("Movies\\" + name + ".mpq")) {
				Log.warn("The intro film " + name + " cannot be played here, skipped");
			}
		}
		return found;
	}
}

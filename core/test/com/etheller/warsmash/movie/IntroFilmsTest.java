package com.etheller.warsmash.movie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;

/** The films the launcher opens with are those the game data has, and a bad one does not keep the others away. */
class IntroFilmsTest {
	@TempDir
	Path folder;

	private void write(final String name) throws IOException {
		final Path file = this.folder.resolve("Movies").resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, new byte[] { 1, 2, 3 });
	}

	private List<String> names(final int width) {
		return IntroFilms.find(new FolderDataSource(this.folder), width).stream().map(film -> film.getVideo().getName())
				.collect(Collectors.toList());
	}

	@Test
	void theLogoComesBeforeTheOpenings() throws IOException {
		for (final String name : new String[] { "introx", "blizzardlogo", "introre" }) {
			write(name + "_1280.avi");
			write(name + "_1920.avi");
		}
		assertEquals(List.of("blizzardlogo_1920.avi", "introre_1920.avi", "introx_1920.avi"), names(1920));
	}

	@Test
	void dataWithoutFilmsOpensWithNone() {
		assertTrue(names(1920).isEmpty());
	}

	@Test
	void aFilmThatCannotBeReadIsLeftOutAlone() throws IOException {
		write("blizzardlogo.avi");
		write("introx_640.avi");
		assertEquals(List.of("introx_640.avi"), names(1920));
	}
}

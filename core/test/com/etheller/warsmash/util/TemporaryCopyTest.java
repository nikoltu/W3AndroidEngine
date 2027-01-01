package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TemporaryCopyTest {
	@TempDir
	Path folder;

	private void file(final String name, final long age) throws Exception {
		final File file = this.folder.resolve(name).toFile();
		Files.write(file.toPath(), new byte[9]);
		assertTrue(file.setLastModified(System.currentTimeMillis() - age));
	}

	@Test
	void copiesLeftByAnEndedProgramGoWithTheNextOneAndNothingElseDoes() throws Exception {
		final long old = TemporaryCopy.LEFT_MILLIS + 60_000;
		file("movie1.mp3", old);
		file("movie2.mp3", -old);
		file("movie3.mp3", 60_000);
		file("movie4.txt", old);
		file("lan-maps.txt", old);
		final File made = TemporaryCopy.make(this.folder.toFile(), "movie", ".mp3");
		assertEquals(new TreeSet<>(Arrays.asList("movie3.mp3", "movie4.txt", "lan-maps.txt", made.getName())),
				new TreeSet<>(Arrays.asList(this.folder.toFile().list())));
	}
}

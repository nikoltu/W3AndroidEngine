package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;

/** The pictures of the interface that a map keeps in folders of its own. */
class IconPathTest {
	private static final int WIDTH = 3;

	@TempDir
	Path map;

	@Test
	void aFolderMayHaveADotInItsName() throws IOException {
		final Runnable takeDown = new NoDrawing().install();
		try {
			final byte[] picture = new byte[18 + (WIDTH * 3)];
			picture[2] = 2;
			picture[12] = WIDTH;
			picture[14] = 1;
			picture[16] = 24;
			final Path folder = Files.createDirectories(this.map.resolve("Icons").resolve("v1.2"));
			Files.write(folder.resolve("Own.tga"), picture);
			final GameUI gameUI = TestObjects.allocate(GameUI.class);
			TestObjects.set(gameUI, "dataSource", new FolderDataSource(this.map));
			for (final String cache : new String[] { "pathToTexture", "missingTextures", "fileToTexture" }) {
				TestObjects.set(gameUI, cache, new HashMap<>());
			}
			assertEquals(WIDTH, gameUI.loadTexture("Icons\\v1.2\\Own.blp", true).getWidth());
			assertEquals(WIDTH, gameUI.loadTexture("Icons\\v1.2\\Own", true).getWidth());
		}
		finally {
			takeDown.run();
		}
	}
}

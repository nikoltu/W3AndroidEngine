package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.NoDrawing;

/** The picture of a map before its game; the width of each made up one tells which it is. */
class MapPreviewTest {
	private static final int OF_THE_GAME = 1;
	private static final int PREVIEW = 2;
	private static final int MINIMAP = 3;

	@TempDir
	Path game;
	@TempDir
	Path map;
	private Runnable takeDown;

	@BeforeEach
	void draw() {
		this.takeDown = new NoDrawing().install();
	}

	@AfterEach
	void stopDrawing() {
		this.takeDown.run();
	}

	private static byte[] tga(final int width) {
		final byte[] file = new byte[18 + (width * 3)];
		file[2] = 2;
		file[12] = (byte) width;
		file[14] = 1;
		file[16] = 24;
		return file;
	}

	private Texture picture() {
		final DataSource own = new FolderDataSource(this.map);
		return MapPreview.of(own, new CompoundDataSource(Arrays.asList(new FolderDataSource(this.game), own)));
	}

	@Test
	void aMapShowsItsPreviewElseItsMinimapElseThatOfTheGame() throws IOException {
		assertNull(picture());
		Files.write(this.game.resolve("war3mapPreview.tga"), tga(OF_THE_GAME));
		assertEquals(OF_THE_GAME, picture().getWidth());
		Files.write(this.map.resolve("war3mapMap.tga"), tga(MINIMAP));
		assertEquals(MINIMAP, picture().getWidth());
		Files.write(this.map.resolve("war3mapPreview.tga"), tga(PREVIEW));
		assertEquals(PREVIEW, picture().getWidth());
	}

	@Test
	void aMapWhosePreviewIsDamagedShowsItsMinimap() throws IOException {
		Files.write(this.map.resolve("war3mapMap.tga"), tga(MINIMAP));
		for (final String name : new String[] { "war3mapPreview.tga", "war3mapPreview.blp", "war3mapPreview.dds" }) {
			for (final byte[] damaged : new byte[][] { new byte[0], new byte[5], new byte[200] }) {
				Files.write(this.map.resolve(name), damaged);
				assertEquals(MINIMAP, picture().getWidth(), name + " of " + damaged.length + " bytes");
			}
			Files.delete(this.map.resolve(name));
		}
	}
}

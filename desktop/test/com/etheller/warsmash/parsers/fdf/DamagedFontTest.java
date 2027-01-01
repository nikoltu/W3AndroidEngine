package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

/** What is written in where a map's own font is missing or does not read. */
class DamagedFontTest {
	private static final BoxFont FONT = new BoxFont(new char[] { ' ', 'l' },
			new int[][] { { 0, 0, 262 }, { 80, 100, 262 } });

	@TempDir
	Path game;
	@TempDir
	Path map;
	private Runnable takeDown;
	private DynamicFontGeneratorHolder gameFonts;
	private DynamicFontGeneratorHolder fonts;

	@BeforeEach
	void open() throws IOException {
		this.takeDown = new NoDrawing().install();
		Files.write(this.game.resolve("main.ttf"), FONT.bytes());
	}

	@AfterEach
	void close() {
		if (this.fonts != null) {
			this.fonts.dispose();
		}
		this.takeDown.run();
	}

	private static Element skin(final String... fields) {
		final Element skin = new Element("Default", new DataTable(null));
		for (int i = 0; i < fields.length; i += 2) {
			skin.setField(fields[i], fields[i + 1]);
		}
		return skin;
	}

	private void fonts(final Element skin) {
		final DataSource gameData = new FolderDataSource(this.game);
		this.fonts = new DynamicFontGeneratorHolder(
				new CompoundDataSource(Arrays.asList(gameData, new FolderDataSource(this.map))), skin,
				() -> this.gameFonts = new DynamicFontGeneratorHolder(gameData, skin("MasterFont", "main.ttf")));
	}

	private static void write(final FontGeneratorHolder font) {
		final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
		parameter.size = 20;
		assertNotNull(font.generateFont(parameter).getData().getGlyph('l'));
	}

	@Test
	void theFontOfAMapIsUsedWhereItReads() throws IOException {
		Files.write(this.map.resolve("own.ttf"), FONT.bytes());
		fonts(skin("MasterFont", "own.ttf"));
		write(this.fonts.getFontGenerator("MasterFont"));
		assertNull(this.gameFonts);
	}

	@Test
	void aMainFontThatIsMissingIsThatOfTheGame() {
		fonts(skin("MasterFont", "lacking.ttf"));
		final FontGeneratorHolder main = this.fonts.getFontGenerator("MasterFont");
		write(main);
		assertSame(main, this.fonts.getFontGenerator("TextTagFont"));
		assertSame(main, this.gameFonts.getFontGenerator("MasterFont"));
	}

	@Test
	void aDamagedFontOverTheGamesOwnIsThatOfTheGame() throws IOException {
		for (final byte[] damaged : new byte[][] { new byte[0], new byte[3], new byte[2000],
				Arrays.copyOf(FONT.bytes(), 100) }) {
			Files.write(this.map.resolve("main.ttf"), damaged);
			fonts(skin("MasterFont", "main.ttf"));
			assertNull(this.fonts.getFontGeneratorForFile("main.ttf"), damaged.length + " bytes");
			write(this.fonts.getFontGenerator("MasterFont"));
			this.fonts.dispose();
		}
	}

	/** Some lengths open as a font that has no letters. */
	@Test
	void aFontCutOffAnywhereIsThatOfTheGame() throws IOException {
		final byte[] whole = FONT.bytes();
		for (int length = 0; length < (whole.length - 32); length++) {
			Files.write(this.map.resolve("main.ttf"), Arrays.copyOf(whole, length));
			fonts(skin("MasterFont", "main.ttf"));
			write(this.fonts.getFontGenerator("MasterFont"));
			this.fonts.dispose();
		}
	}

	@Test
	void aGameWithoutItsFontSaysSo() {
		this.fonts = new DynamicFontGeneratorHolder(new FolderDataSource(this.game), skin("MasterFont", "lacking.ttf"));
		assertThrows(IllegalStateException.class, () -> this.fonts.getFontGenerator("MasterFont"));
	}
}

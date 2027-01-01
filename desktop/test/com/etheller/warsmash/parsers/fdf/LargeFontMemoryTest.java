package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.testing.NoDrawing;

/** What the fonts of large texts hold: a map's script may ask for any size, and for many of them one after another. */
class LargeFontMemoryTest {
	private static final long MB = 1 << 20;
	private static final String TEXT = "Level 12: 0:59";

	@TempDir
	Path folder;
	private Runnable restore;
	private FontGeneratorHolder holder;

	@BeforeEach
	void open() throws IOException {
		GdxNativesLoader.load();
		this.restore = new NoDrawing().install();
		final char[] letters = new char['~' - ' ' + 1];
		final int[][] metrics = new int[letters.length][];
		for (int i = 0; i < letters.length; i++) {
			letters[i] = (char) (' ' + i);
			metrics[i] = i == 0 ? new int[] { 0, 0, 262 } : new int[] { 50, 300 + (i * 5), 400 + (i * 5) };
		}
		final Path file = this.folder.resolve("box.ttf");
		Files.write(file, new BoxFont(letters, metrics).bytes());
		this.holder = new FontGeneratorHolder("box", new UnroundedAdvanceFontGenerator(BoxFont.handle(file.toFile())));
	}

	@AfterEach
	void close() {
		this.holder.dispose();
		this.restore.run();
	}

	private BitmapFont font(final int size) {
		final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
		parameter.size = size;
		return this.holder.generateFont(parameter);
	}

	/** The pages of a font are in the memory of the graphics and once more in that of the game. */
	private static long bytes(final BitmapFont font) {
		long bytes = 0;
		for (final TextureRegion page : font.getRegions()) {
			bytes += 2L * 4 * page.getTexture().getWidth() * page.getTexture().getHeight();
		}
		return bytes;
	}

	@Test
	void aTitleThatGrowsThroughEverySizeTakesLittle() {
		long bytes = 0;
		for (int size = 33; size <= 120; size++) {
			final BitmapFont font = font(size);
			assertTrue(new GlyphLayout(font, TEXT).width > 0);
			bytes += bytes(font);
		}
		System.out.println("AFTER 88 sizes " + (bytes / MB) + " MB");
		assertTrue(bytes < (100 * MB), (bytes / MB) + " MB");
	}

	@Test
	void aTextAcrossTheScreenTakesWhatItsLettersNeed() {
		final BitmapFont font = font(360);
		new GlyphLayout(font, "WON");
		assertTrue(bytes(font) <= (16 * MB), (bytes(font) / MB) + " MB");
	}

	@Test
	void aTextLargerThanAPageIsAsLargeAsAsked() {
		final float half = new GlyphLayout(font(512), TEXT).width;
		final BitmapFont font = font(1536);
		assertEquals(3 * half, new GlyphLayout(font, TEXT).width, half * 0.02f);
		assertEquals(1536, font.getLineHeight(), 0.01f);
	}

	/** The letters that come with the text stand as those made ahead do. */
	@Test
	void theLettersStandWhereTheyDidInALargeFont() {
		for (final int size : new int[] { 33, 48, 90, 200 }) {
			final GlyphLayout layout = new GlyphLayout(font(size), TEXT);
			final GlyphLayout again = new GlyphLayout(font(size), TEXT);
			assertEquals(layout.width, again.width, "size " + size);
			final float reading = new GlyphLayout(font(32), TEXT).width;
			assertEquals(reading * (size / 32f), layout.width, layout.width * 0.03f, "size " + size);
		}
	}
}

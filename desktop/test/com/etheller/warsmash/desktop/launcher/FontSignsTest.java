package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.testing.CountingDrawing;

/** A size of the launcher's font is made with few signs; the others come with the first text that has them. */
class FontSignsTest {
	private static final File FONT = new File("C:/Windows/Fonts/arial.ttf").isFile() ? new File("C:/Windows/Fonts/arial.ttf")
			: new File("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");
	private static final String[] TEXTS = { "Custom Game", "AVATAR To. Ty, Wa", "\u00dcberf\u00fcllt \u2013 T\u00e4ler \u00d6fen",
		"\u00c0 No\u00ebl \u00ab \u00e9t\u00e9 \u00bb\u2026", "Za\u017c\u00f3\u0142\u0107 g\u0119\u015bl\u0105 ja\u017a\u0144",
		"\u041c\u0435\u043d\u044e \u00b7 \u0413\u0443\u0434", "50 % \u00a9 \u201cT\u201d\u2019s" };

	private final Object[] before = { Gdx.graphics, Gdx.gl, Gdx.gl20, Gdx.gl30 };
	private final List<BitmapFont> fonts = new ArrayList<>();
	private FreeTypeFontGenerator generator;

	@BeforeEach
	void open() {
		assumeTrue(FONT.isFile());
		GdxNativesLoader.load();
		final CountingDrawing drawing = new CountingDrawing();
		Gdx.gl = drawing;
		Gdx.gl20 = drawing;
		Gdx.gl30 = drawing;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(FontSignsTest.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null);
		this.generator = new FreeTypeFontGenerator(new FileHandle(FONT));
	}

	@AfterEach
	void close() {
		// what a font leaves is made again in every later test that loses its graphics context
		for (final BitmapFont font : this.fonts) {
			font.dispose();
		}
		if (this.generator != null) {
			this.generator.dispose();
		}
		Gdx.graphics = (Graphics) this.before[0];
		Gdx.gl = (GL20) this.before[1];
		Gdx.gl20 = (GL20) this.before[2];
		Gdx.gl30 = (GL30) this.before[3];
	}

	private BitmapFont launcherFont(final int size) throws ReflectiveOperationException {
		final Method generate = LauncherArt.class.getDeclaredMethod("generate", FreeTypeFontGenerator.class, int.class);
		generate.setAccessible(true);
		return kept((BitmapFont) generate.invoke(null, this.generator, size));
	}

	private BitmapFont kept(final BitmapFont font) {
		this.fonts.add(font);
		return font;
	}

	/** With every sign of the texts drawn before the first of them. */
	private BitmapFont wholeFont(final int size) {
		final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
		parameter.size = size;
		parameter.flip = true;
		parameter.characters = FreeTypeFontGenerator.DEFAULT_CHARS + String.join("", TEXTS);
		parameter.incremental = true;
		return kept(this.generator.generateFont(parameter));
	}

	@Test
	void aSizeIsMadeWithTheSignsOfAPageOnly() throws Exception {
		final BitmapFont.BitmapFontData made = launcherFont(20).getData();
		int signs = 0;
		for (final BitmapFont.Glyph[] page : made.glyphs) {
			for (int i = 0; (page != null) && (i < page.length); i++) {
				signs += page[i] != null ? 1 : 0;
			}
		}
		assertTrue((signs >= 90) && (signs <= 100), "signs drawn: " + signs);
		assertNull(made.missingGlyph);
		assertNotNull(made.getGlyph('\u00fc'));
	}

	@Test
	void theTextsStandAsWithEverySignDrawnBefore() throws Exception {
		for (final int size : new int[] { 14, 27, 60 }) {
			final BitmapFont font = launcherFont(size);
			final BitmapFont whole = wholeFont(size);
			assertEquals(whole.getCapHeight(), font.getCapHeight(), 0);
			assertEquals(whole.getXHeight(), font.getXHeight(), 0);
			assertEquals(whole.getLineHeight(), font.getLineHeight(), 0);
			assertEquals(whole.getAscent(), font.getAscent(), 0);
			for (final String text : TEXTS) {
				final GlyphLayout expected = new GlyphLayout(whole, text);
				final GlyphLayout shown = new GlyphLayout(font, text);
				assertEquals(expected.runs.first().xAdvances, shown.runs.first().xAdvances, text);
				for (int i = 0; i < expected.runs.first().glyphs.size; i++) {
					final BitmapFont.Glyph one = expected.runs.first().glyphs.get(i);
					final BitmapFont.Glyph other = shown.runs.first().glyphs.get(i);
					assertEquals(one.width + "x" + one.height + "+" + one.xoffset + "+" + one.yoffset,
							other.width + "x" + other.height + "+" + other.xoffset + "+" + other.yoffset, text + " " + i);
				}
			}
		}
	}
}

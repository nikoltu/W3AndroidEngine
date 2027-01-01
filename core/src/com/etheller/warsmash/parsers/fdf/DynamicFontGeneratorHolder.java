package com.etheller.warsmash.parsers.fdf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.zip.CRC32;

import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.GraphicsContext;
import com.etheller.warsmash.util.Log;

public class DynamicFontGeneratorHolder {
	private final DataSource dataSource;
	private final Element skin;
	private final Map<String, FontGeneratorHolder> fontNameToGenerator;
	private final List<String> poolKeys = new ArrayList<>();
	private final Set<String> unusableFonts = new HashSet<>();
	private final Set<String> damagedFonts = new HashSet<>();
	private final Supplier<DynamicFontGeneratorHolder> gameFonts;
	/** The fonts of the game itself, once the interface's own font did not read. */
	private DynamicFontGeneratorHolder gameFontsInUse;

	/** The generators in use by any interface of this context, with how many interfaces use each. */
	private static final Map<String, Shared> POOL = new HashMap<>();

	private static final class Shared {
		private final FontGeneratorHolder holder;
		private int users;

		private Shared(final FontGeneratorHolder holder) {
			this.holder = holder;
		}
	}

	public DynamicFontGeneratorHolder(final DataSource dataSource, final Element skin) {
		this(dataSource, skin, null);
	}

	/**
	 * @param gameFonts makes the fonts of the game without the map's files, whose own font serves where the map names
	 *                  one that is not there or brings one that does not read; null when there is no map
	 */
	public DynamicFontGeneratorHolder(final DataSource dataSource, final Element skin,
			final Supplier<DynamicFontGeneratorHolder> gameFonts) {
		this.gameFonts = gameFonts;
		this.dataSource = dataSource;
		this.skin = skin;
		this.fontNameToGenerator = new HashMap<>();
	}

	/**
	 * The generator of a font of a frame: a skin's font name, or the file of a font (the map's own definitions give
	 * "fonts\frizqt__.ttf" directly, with the backslash doubled or not). A font that is not in the skin or the data,
	 * or whose file cannot be read, is the interface's own font, so a frame with such a font is still created.
	 */
	public FontGeneratorHolder getFontGenerator(final String font) {
		final String fontName = this.skin.getField(font);
		final String fileName = ((fontName == null) || fontName.isEmpty() ? font : fontName).replaceAll("\\\\+",
				"\\\\");
		final FontGeneratorHolder fontGenerator = getFontGeneratorForFile(fileName);
		if (fontGenerator == null) {
			if (!"MasterFont".equals(font)) {
				if (this.unusableFonts.add(fileName)) {
					Log.warn("No such font file: " + fileName + " (for \"" + font + "\"), using the interface font");
				}
				return getFontGenerator("MasterFont");
			}
			if (this.gameFonts != null) {
				if (this.gameFontsInUse == null) {
					Log.warn("No such font file: " + fileName + " (for \"" + font + "\"), using the game's font");
					this.gameFontsInUse = this.gameFonts.get();
				}
				return this.gameFontsInUse.getFontGenerator(font);
			}
			throw new IllegalStateException("No such font file: " + fileName + " (for \"" + font + "\")");
		}
		return fontGenerator;
	}

	/**
	 * The generator of a font file of the data (a map script's font), or null when there is no such file or it does not
	 * read. The skin's fonts are mostly one file under several names, and the menu and the game's interface use the
	 * same sizes of it, so a file with the same bytes gets one generator, and its fonts one set of pages, while any of them is alive.
	 */
	public FontGeneratorHolder getFontGeneratorForFile(final String fileName) {
		final String key = "file:" + fileName.replace('\\', '/').toLowerCase(Locale.ROOT);
		FontGeneratorHolder fontGenerator = this.fontNameToGenerator.get(key);
		if ((fontGenerator == null) && !fileName.isEmpty() && !this.damagedFonts.contains(key)
				&& this.dataSource.has(fileName)) {
			try {
				fontGenerator = open(fileName, key);
			}
			catch (final RuntimeException e) {
				this.damagedFonts.add(key);
				Log.warn("Font file " + fileName + " cannot be read: " + e.getMessage());
				return null;
			}
			this.fontNameToGenerator.put(key, fontGenerator);
		}
		return fontGenerator;
	}

	private FontGeneratorHolder open(final String fileName, final String key) {
		final byte[] bytes = new DataSourceFileHandle(this.dataSource, fileName).readBytes();
		final CRC32 crc = new CRC32();
		crc.update(bytes, 0, bytes.length);
		final String poolKey = GraphicsContext.generation() + "|" + key + "|" + bytes.length + "|" + crc.getValue();
		synchronized (POOL) {
			Shared shared = POOL.get(poolKey);
			if (shared == null) {
				final UnroundedAdvanceFontGenerator generator = new UnroundedAdvanceFontGenerator(
						new DataSourceFileHandle(this.dataSource, fileName));
				if (!generator.hasCapitals()) {
					generator.dispose();
					throw new GdxRuntimeException("It has no letters");
				}
				shared = new Shared(new FontGeneratorHolder(fileName, generator));
				POOL.put(poolKey, shared);
			}
			shared.users++;
			this.poolKeys.add(poolKey);
			return shared.holder;
		}
	}

	public void dispose() {
		synchronized (POOL) {
			for (final String poolKey : this.poolKeys) {
				final Shared shared = POOL.get(poolKey);
				if ((shared != null) && (--shared.users <= 0)) {
					POOL.remove(poolKey);
					shared.holder.dispose();
				}
			}
		}
		if (this.gameFontsInUse != null) {
			this.gameFontsInUse.dispose();
			this.gameFontsInUse = null;
		}
		this.poolKeys.clear();
		this.fontNameToGenerator.clear();
	}
}

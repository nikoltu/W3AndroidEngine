package com.etheller.interpreter.ast.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Starting a map parses its scripts twice, once for the lobby's settings and once more for the game. A parse only
 * makes definition blocks, which nothing changes afterwards: defining them builds the state of the program they are
 * defined in. So the game takes the lobby's parse of the same file when its bytes are the same, instead of parsing
 * them again. When all files of a map are the same, it takes what the lobby compiled of them instead. Both are only
 * softly kept, so that memory the game needs is never held for this.
 */
public final class JassParseCache {
	/** The lobby parses common.j, Blizzard.j and the map script; room for a second map's set too. */
	private static final int MAX_ENTRIES = 6;

	private static final class Entry {
		private final byte[] bytes;
		private final List<JassDefinitionBlock> blocks;

		private Entry(final byte[] bytes, final List<JassDefinitionBlock> blocks) {
			this.bytes = bytes;
			this.blocks = blocks;
		}
	}

	private static final class Compiled {
		private final String fingerprint;
		private final CompiledScripts scripts;

		private Compiled(final String fingerprint, final CompiledScripts scripts) {
			this.fingerprint = fingerprint;
			this.scripts = scripts;
		}
	}

	private static SoftReference<Compiled> compiled = new SoftReference<>(null);

	private static final Map<String, SoftReference<Entry>> ENTRIES = new LinkedHashMap<>(16, 0.75f, true);

	private JassParseCache() {
	}

	/**
	 * Parses the script into the program, as {@link SmashJassParser#scanAndParse} does.
	 *
	 * @param keep whether a later load of the same file will want this parse again (the lobby's), or it is the last
	 *             (the game's), which takes a kept parse out of the cache
	 */
	public static void parse(final String path, final InputStream stream, final JassProgram program,
			final boolean keep) throws IOException {
		parse(path, readAll(stream), program, keep);
	}

	public static void parse(final String path, final byte[] bytes, final JassProgram program, final boolean keep)
			throws IOException {
		final List<JassDefinitionBlock> known = take(path, bytes, keep);
		if (known != null) {
			program.addAll(known);
			return;
		}
		final List<JassDefinitionBlock> parts = ScriptParts.parse(path, bytes);
		final List<JassDefinitionBlock> blocks = parts == null ? parseAtOnce(path, bytes) : parts;
		if (keep) {
			put(path, bytes, Collections.unmodifiableList(blocks));
		}
		program.addAll(blocks);
	}

	static List<JassDefinitionBlock> parseAtOnce(final String path, final byte[] bytes) throws IOException {
		final List<JassDefinitionBlock> blocks = new ArrayList<>();
		final JassProgram collector = new JassProgram() {
			@Override
			public void addAll(final List<JassDefinitionBlock> parsed) {
				blocks.addAll(parsed);
			}
		};
		try (Reader reader = JassStrings.readerOf(bytes)) {
			new SmashJassParser(reader).scanAndParse(path, collector);
		}
		return blocks;
	}

	/** The parse of a file is not wanted again. */
	public static synchronized void forget(final String path) {
		ENTRIES.remove(path);
	}

	/**
	 * Keeps what the lobby compiled, softly as the parses, and only of the last map.
	 *
	 * @param fingerprint of the files in the order they were loaded
	 */
	public static synchronized void putCompiled(final String fingerprint, final CompiledScripts scripts) {
		compiled = new SoftReference<>(new Compiled(fingerprint, scripts));
	}

	/** @return what the lobby compiled of the same files, or null */
	public static synchronized CompiledScripts getCompiled(final String fingerprint) {
		final Compiled known = compiled.get();
		return (known != null) && known.fingerprint.equals(fingerprint) ? known.scripts : null;
	}

	/** {@link #getCompiled} for the game: the lobby is over, and nothing of its scripts is kept beside the game's. */
	public static synchronized CompiledScripts takeCompiled(final String fingerprint) {
		final CompiledScripts scripts = getCompiled(fingerprint);
		compiled = new SoftReference<>(null);
		if (scripts != null) {
			ENTRIES.clear();
		}
		return scripts;
	}

	private static synchronized List<JassDefinitionBlock> take(final String path, final byte[] bytes,
			final boolean keep) {
		final SoftReference<Entry> reference = ENTRIES.get(path);
		final Entry entry = reference == null ? null : reference.get();
		if ((entry == null) || !Arrays.equals(entry.bytes, bytes)) {
			return null;
		}
		if (!keep) {
			ENTRIES.remove(path);
		}
		return entry.blocks;
	}

	private static synchronized void put(final String path, final byte[] bytes,
			final List<JassDefinitionBlock> blocks) {
		ENTRIES.put(path, new SoftReference<>(new Entry(bytes, blocks)));
		final Iterator<SoftReference<Entry>> iterator = ENTRIES.values().iterator();
		while ((ENTRIES.size() > MAX_ENTRIES) && iterator.hasNext()) {
			iterator.next();
			iterator.remove();
		}
	}

	private static byte[] readAll(final InputStream stream) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(stream.available(), 8192));
		final byte[] buffer = new byte[8192];
		int read;
		while ((read = stream.read(buffer)) != -1) {
			out.write(buffer, 0, read);
		}
		return out.toByteArray();
	}
}

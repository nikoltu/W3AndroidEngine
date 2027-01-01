package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.viewer5.handlers.blp.TextureTranscoder;

/**
 * The effect files that the models of one map name. What was found out about a file is kept for the whole run, also
 * that the engine cannot show it, up to a number of files that several maps together do not reach.
 */
public final class PkbCache {
	/** Past this many files of all maps played, the one not asked for the longest is read again when it is needed. */
	static final int MAX_ANALYSED = 1024;
	/** By the graphics, the version of the file and its path, as packages and maps can bring files of the same path. */
	private static final Map<String, PkbResults.Result> ANALYSED = Collections
			.synchronizedMap(new LinkedHashMap<String, PkbResults.Result>(16, 0.75f, true) {
				@Override
				protected boolean removeEldestEntry(final Map.Entry<String, PkbResults.Result> eldest) {
					return size() > MAX_ANALYSED;
				}
			});

	private final Map<String, PkbResults.Result> known = new ConcurrentHashMap<>();
	/** Where the results are kept from run to run; null for nowhere. */
	private final Supplier<File> folder;
	private final AtomicInteger readCount = new AtomicInteger();
	private final AtomicLong readNanos = new AtomicLong();

	public PkbCache() {
		this(TextureTranscoder::cacheFolder);
	}

	PkbCache(final Supplier<File> folder) {
		this.folder = folder;
	}

	/**
	 * Reads and analyses the file on a helper thread, which can take many frames; a file that only the thread of the
	 * data source can read is left to {@link #find}.
	 */
	public void prepare(final String path, final DataSource dataSource, final GraphicsSet graphics) {
		final String file = filePath(path);
		this.known.computeIfAbsent(file.toLowerCase(Locale.ROOT), key -> look(file, dataSource, graphics, false));
	}

	/** What the effect draws; empty when it is missing or damaged or the engine's particles cannot show it. */
	public List<PkbDrawn> find(final String path, final DataSource dataSource, final GraphicsSet graphics) {
		return result(path, dataSource, graphics).drawn;
	}

	/** Whether the effect is known to draw nothing, so that nothing is to be shown for it. */
	public boolean isEmptyEffect(final String path, final DataSource dataSource, final GraphicsSet graphics) {
		final PkbResults.Result result = result(path, dataSource, graphics);
		return result.drawn.isEmpty() && result.note.isEmpty();
	}

	private PkbResults.Result result(final String path, final DataSource dataSource, final GraphicsSet graphics) {
		final String file = filePath(path);
		return this.known.computeIfAbsent(file.toLowerCase(Locale.ROOT), key -> look(file, dataSource, graphics, true));
	}

	/** Logs what the effects of the map cost. */
	public void logTotal() {
		Log.debug("Particle effect files read: " + this.readCount.get() + " in "
				+ TimeUnit.NANOSECONDS.toMillis(this.readNanos.get()) + " ms");
	}

	int getReadCount() {
		return this.readCount.get();
	}

	/** Models name the source of an effect (.pkfx), beside which the data has the compiled one. */
	private static String filePath(final String path) {
		final String file = path.replace('\\', '/');
		return file.toLowerCase(Locale.ROOT).endsWith(".pkfx") ? file.substring(0, file.length() - 5) + ".pkb" : file;
	}

	/** Null when only the thread of the data source can read the file and this is not that one. */
	private PkbResults.Result look(final String file, final DataSource dataSource, final GraphicsSet graphics,
			final boolean onOwnThread) {
		final String found = dataSource.findFirst(file, file.replace('/', '\\'));
		if (found == null) {
			return new PkbResults.Result(Collections.emptyList(), " is missing");
		}
		final String key = graphics + "|" + dataSource.originOf(found) + "|" + file.toLowerCase(Locale.ROOT);
		final PkbResults.Result before = ANALYSED.get(key);
		if (before != null) {
			return before;
		}
		final IndependentStream.Opener opener = dataSource.opener(found);
		if ((opener == null) && !onOwnThread) {
			return null;
		}
		final long start = System.nanoTime();
		PkbResults.Result shown = new PkbResults.Result(Collections.emptyList(), " is not read");
		try {
			final ByteBuffer source = opener != null ? read(opener) : dataSource.read(found);
			final File kept = PkbResults.fileFor(source, this.folder.get());
			PkbResults.Result result = PkbResults.read(kept);
			if (result == null) {
				result = findOut(source);
				if (result != null) {
					PkbResults.write(kept, result);
				}
			}
			if (result == null) {
				Log.warn("Particle effect " + file + " is damaged, another one is shown for it");
			}
			else {
				shown = result;
				if (!result.note.isEmpty()) {
					Log.debug("Particle effect " + file + result.note);
				}
			}
		}
		catch (final Exception e) {
			Log.warn("Particle effect " + file + " not read, another one is shown for it: " + e);
		}
		this.readCount.incrementAndGet();
		this.readNanos.addAndGet(System.nanoTime() - start);
		ANALYSED.put(key, shown);
		return shown;
	}

	/** Null when the file is damaged. */
	private static PkbResults.Result findOut(final ByteBuffer source) {
		final PkbEffect effect = PkbEffect.readToShow(source);
		if (effect == null) {
			return null;
		}
		for (final RuntimeException failure : effect.getFailures()) {
			Log.error("A layer of a particle effect is not drawn, as it could not be read", failure);
		}
		final boolean whole = effect.fitsBillboardEngine();
		final boolean partly = !whole && effect.fitsPartly();
		return new PkbResults.Result(
				whole || partly ? PkbDrawn.of(effect.getLayers()) : Collections.emptyList(),
				whole ? "" : (partly ? " is shown in part: " : " is not shown: ") + effect.whyUnfit());
	}

	private static ByteBuffer read(final IndependentStream.Opener opener) throws IOException {
		try (InputStream stream = opener.open()) {
			if (stream == null) {
				throw new FileNotFoundException("The file is gone from its data source");
			}
			return ByteBuffer.wrap(StreamBytes.readAll(stream));
		}
	}
}

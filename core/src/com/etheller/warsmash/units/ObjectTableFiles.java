package com.etheller.warsmash.units;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.util.Log;

/**
 * The tables read from the text of the game's data, kept in files of the app for its next start: the first game of a
 * run spends more on reading that text than on anything else of its objects. A file is known by the content of what the
 * table was read from and by the build that read it, and one that is damaged counts as none; the oldest go when they
 * take too much room.
 */
public final class ObjectTableFiles {
	private static final int MARK = 0x4F544231;
	private static final int HEAD_BYTES = 4 * 4;
	/** A table of less text is read as fast as a file is opened. */
	private static final int SMALLEST_SOURCE = 32 << 10;
	private static final long MOST_BYTES = 64L << 20;
	private static final String ENDING = ".tab";

	private static volatile File directory;
	/** What the running loading has read, by the name of its file, until the loading is over. */
	private static final Map<String, DataTable> WAITING = new LinkedHashMap<>();

	private ObjectTableFiles() {
	}

	/** Keeps the tables in this folder; null keeps none, nor does a build that cannot be told from another one. */
	public static void use(final File folder) {
		directory = BuildInfo.UNKNOWN_COMMIT.equals(BuildInfo.current().getCommit()) ? null : folder;
	}

	private static File fileOf(final File folder, final byte[] content) {
		final byte[] build = BuildInfo.current().getBuildId().getBytes(StandardCharsets.UTF_8);
		final byte[] digest = KeptBetweenGames.digest(build, content);
		final StringBuilder name = new StringBuilder(digest.length * 2);
		for (final byte part : digest) {
			name.append(Character.forDigit((part >> 4) & 15, 16)).append(Character.forDigit(part & 15, 16));
		}
		return new File(folder, name.append(ENDING).toString());
	}

	/** @return the table that was read from this content, or null when none is kept */
	static DataTable find(final byte[] content, final long sourceBytes) {
		final File folder = directory;
		if ((folder == null) || (sourceBytes < SMALLEST_SOURCE)) {
			return null;
		}
		final File file = fileOf(folder, content);
		if (!file.isFile()) {
			return null;
		}
		try {
			final DataTable table = read(ByteBuffer.wrap(Files.readAllBytes(file.toPath())));
			// the ones used last stay when room is made
			file.setLastModified(System.currentTimeMillis());
			return table;
		}
		catch (final IOException e) {
			Log.warn("A kept table is read again: " + e);
			file.delete();
			return null;
		}
	}

	/** The table, which nobody changes any more, is written once the loading is over. */
	static void keep(final byte[] content, final long sourceBytes, final DataTable table) {
		final File folder = directory;
		if ((folder == null) || (sourceBytes < SMALLEST_SOURCE)) {
			return;
		}
		synchronized (WAITING) {
			WAITING.put(fileOf(folder, content).getPath(), table);
		}
	}

	/** Writes what was read since the last time, on a thread of its own: the loading that read it is over. */
	public static void writeWaiting() {
		synchronized (WAITING) {
			if (WAITING.isEmpty()) {
				return;
			}
			final Map<String, DataTable> tables = new LinkedHashMap<>(WAITING);
			WAITING.clear();
			final Thread thread = new Thread(() -> write(tables), "object-table-writer");
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			thread.start();
		}
	}

	private static synchronized void write(final Map<String, DataTable> tables) {
		File folder = null;
		try {
			for (final Map.Entry<String, DataTable> table : tables.entrySet()) {
				final File file = new File(table.getKey());
				folder = file.getParentFile();
				folder.mkdirs();
				final ByteBuffer bytes = bytesOf(table.getValue());
				AtomicFileWrite.write(file, out -> {
					try (BufferedOutputStream buffered = new BufferedOutputStream(out, 1 << 16)) {
						buffered.write(bytes.array(), 0, bytes.limit());
					}
				});
			}
			AtomicFileWrite.sweepFolder(folder);
			makeRoom(folder, MOST_BYTES);
		}
		catch (final IOException e) {
			Log.warn("The tables cannot be kept for the next start: " + e);
		}
	}

	static void makeRoom(final File folder, final long most) {
		final File[] kept = folder.listFiles((dir, name) -> name.endsWith(ENDING));
		if (kept == null) {
			return;
		}
		// asked once: a comparison that sees one change would not be an order
		final Map<File, Long> times = new HashMap<>();
		for (final File file : kept) {
			times.put(file, file.lastModified());
		}
		Arrays.sort(kept, Comparator.comparing(times::get, Comparator.reverseOrder()));
		long bytes = 0;
		for (final File file : kept) {
			bytes += file.length();
			if (bytes > most) {
				file.delete();
			}
		}
	}

	/** Numbers for the things of a table, each thing written once. */
	private static final class Writing {
		private final Map<String, Integer> strings = new HashMap<>();
		private final StringBuilder text = new StringBuilder();
		private final Ints lengths = new Ints();
		private final Map<FieldList, Integer> lists = new IdentityHashMap<>();
		private final Ints listParts = new Ints();
		private final Map<Object, Integer> arrays = new IdentityHashMap<>();
		private final Ints arrayParts = new Ints();
		private final Ints rows = new Ints();

		private int string(final String value) {
			if (value == null) {
				return -1;
			}
			final Integer known = this.strings.get(value);
			if (known != null) {
				return known;
			}
			this.text.append(value);
			this.lengths.add(value.length());
			this.strings.put(value, this.strings.size());
			return this.strings.size() - 1;
		}

		private int list(final FieldList list) {
			final Integer known = this.lists.get(list);
			if (known != null) {
				return known;
			}
			this.listParts.add(list.size());
			for (int i = 0; i < list.size(); i++) {
				this.listParts.add(string(list.get(i)));
			}
			this.lists.put(list, this.lists.size());
			return this.lists.size() - 1;
		}

		private int array(final Object[] array) {
			if (array == null) {
				return -1;
			}
			final Integer known = this.arrays.get(array);
			if (known != null) {
				return known;
			}
			final int[] parts = new int[array.length];
			for (int i = 0; i < parts.length; i++) {
				parts[i] = array[i] instanceof StringKey ? string(((StringKey) array[i]).getString())
						: list((FieldList) array[i]);
			}
			this.arrayParts.add(array instanceof StringKey[] ? 1 : 0);
			this.arrayParts.add(parts.length);
			for (final int part : parts) {
				this.arrayParts.add(part);
			}
			this.arrays.put(array, this.arrays.size());
			return this.arrays.size() - 1;
		}

		private void row(final String key, final Element row) {
			this.rows.add(string(key));
			this.rows.add(string(row.getId()));
			this.rows.add(row instanceof LMUnit ? 1 : 0);
			this.rows.add(array(row.fields.packedKeys()));
			this.rows.add(array(row.fields.packedValues()));
			final List<StringKey> blank = row.blankFields();
			this.rows.add(blank.size());
			for (final StringKey field : blank) {
				this.rows.add(string(field.getString()));
			}
		}
	}

	private static final class Ints {
		private int[] values = new int[1024];
		private int size;

		private void add(final int value) {
			if (this.size == this.values.length) {
				this.values = Arrays.copyOf(this.values, this.size * 2);
			}
			this.values[this.size++] = value;
		}
	}

	static ByteBuffer bytesOf(final DataTable table) {
		final Writing writing = new Writing();
		for (final Map.Entry<StringKey, Element> row : table.dataTable.entrySet()) {
			writing.row(row.getKey().getString(), row.getValue());
		}
		for (final Map.Entry<String, Element> twin : table.getTwins().entrySet()) {
			writing.row(twin.getKey(), twin.getValue());
		}
		final Ints[] parts = { writing.lengths, writing.listParts, writing.arrayParts, writing.rows };
		int ints = 4;
		for (final Ints part : parts) {
			ints += part.size;
		}
		final ByteBuffer bytes = ByteBuffer.allocate(HEAD_BYTES + (ints * 4) + (writing.text.length() * 2));
		bytes.putInt(MARK).putInt(0).putInt(ints).putInt(writing.text.length());
		bytes.putInt(writing.strings.size()).putInt(writing.lists.size()).putInt(writing.arrays.size())
				.putInt(table.dataTable.size());
		for (final Ints part : parts) {
			bytes.asIntBuffer().put(part.values, 0, part.size);
			bytes.position(bytes.position() + (part.size * 4));
		}
		bytes.asCharBuffer().put(writing.text.toString());
		bytes.clear();
		bytes.putInt(4, checksum(bytes));
		return bytes;
	}

	private static int checksum(final ByteBuffer bytes) {
		final CRC32 crc = new CRC32();
		crc.update(bytes.array(), 8, bytes.limit() - 8);
		return (int) crc.getValue();
	}

	static DataTable read(final ByteBuffer bytes) throws IOException {
		if ((bytes.limit() < HEAD_BYTES) || (bytes.getInt(0) != MARK) || (bytes.getInt(4) != checksum(bytes))) {
			throw new IOException("the file is damaged");
		}
		final int[] ints = new int[bytes.getInt(8)];
		final char[] text = new char[bytes.getInt(12)];
		bytes.position(HEAD_BYTES);
		bytes.asIntBuffer().get(ints);
		bytes.position(HEAD_BYTES + (ints.length * 4));
		bytes.asCharBuffer().get(text);
		int at = 4;
		int textAt = 0;
		final String[] strings = new String[ints[0]];
		for (int i = 0; i < strings.length; i++) {
			final int length = ints[at++];
			strings[i] = new String(text, textAt, length);
			textAt += length;
		}
		final FieldList[] lists = new FieldList[ints[1]];
		for (int i = 0; i < lists.length; i++) {
			final String[] values = new String[ints[at++]];
			for (int k = 0; k < values.length; k++) {
				final int value = ints[at++];
				values[k] = value < 0 ? null : strings[value];
			}
			lists[i] = HashedGameObject.sharedList(values);
		}
		final StringKey[] keys = new StringKey[strings.length];
		final Object[] arrays = new Object[ints[2]];
		for (int i = 0; i < arrays.length; i++) {
			final boolean names = ints[at++] != 0;
			final int length = ints[at++];
			final Object[] array = names ? new StringKey[length] : new FieldList[length];
			for (int k = 0; k < length; k++) {
				final int part = ints[at++];
				if (names && (keys[part] == null)) {
					keys[part] = HashedGameObject.sharedKey(strings[part]);
				}
				array[k] = names ? keys[part] : lists[part];
			}
			arrays[i] = array;
		}
		final DataTable table = new DataTable(null);
		for (int row = 0; at < ints.length; row++) {
			final String key = HashedGameObject.sharedValue(strings[ints[at++]]);
			final String id = HashedGameObject.sharedValue(strings[ints[at++]]);
			final Element element = ints[at++] != 0 ? new LMUnit(id, table) : new Element(id, table);
			final int names = ints[at++];
			final int values = ints[at++];
			if (names >= 0) {
				element.fields = FieldMap.packed((StringKey[]) arrays[names], (FieldList[]) arrays[values]);
			}
			final List<StringKey> blank = new ArrayList<>();
			for (int left = ints[at++]; left > 0; left--) {
				blank.add(HashedGameObject.sharedKey(strings[ints[at++]]));
			}
			element.setBlankFields(blank);
			if (row < ints[3]) {
				table.dataTable.put(new StringKey(key), element);
			}
			else {
				table.getTwins().put(key, element);
			}
		}
		return table;
	}
}

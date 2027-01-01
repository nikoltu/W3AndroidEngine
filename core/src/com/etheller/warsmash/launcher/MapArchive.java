package com.etheller.warsmash.launcher;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

/**
 * A downloaded archive, read as a stream one file after another; no file of it is ever held in memory whole. What it
 * says of itself is not trusted: it is refused when it has too many files, unpacks to far more than its own size or
 * needs more memory than a phone has.
 */
abstract class MapArchive implements Closeable {
	static final String ZIP = ".zip";
	static final String SEVEN_ZIP = ".7z";
	static final String RAR = ".rar";
	/** The most files an archive may hold, those the launcher has no use for included. */
	static final int MAX_FILES = 10_000;
	/** The most bytes an archive may unpack to for each of its own, beyond a size that harms nobody. */
	static final int MAX_RATIO = 100;
	static final long RATIO_FREE_BYTES = 32L << 20;
	/** The most an archive's directory may take; it is read whole. */
	private static final long MAX_DIRECTORY_BYTES = 16L << 20;
	/** The fixed part of the record at the end of a zip, which a comment of up to 65535 bytes can follow. */
	private static final int ZIP_END_LENGTH = 22;
	private static final int ZIP64_LOCATOR_LENGTH = 20;
	private static final int ZIP64_END_LENGTH = 56;
	private static final int SEVEN_ZIP_START_LENGTH = 32;

	/** A file as the archive's directory lists it. */
	static final class Entry {
		/** The path in the archive, with slashes. */
		final String path;
		final long size;

		Entry(final String path, final long size) {
			this.path = path;
			this.size = size;
		}
	}

	private final long length;
	private long read;
	private int count;

	private MapArchive(final File file) {
		this.length = file.length();
	}

	/** The ending of the archive kind the bytes begin as, or null when they are no archive's. */
	static String kindOf(final File file) throws IOException {
		final byte[] head = new byte[6];
		try (InputStream in = new FileInputStream(file)) {
			for (int n, at = 0; (at < head.length) && ((n = in.read(head, at, head.length - at)) > 0);) {
				at += n;
			}
		}
		if ((head[0] == 'P') && (head[1] == 'K') && (((head[2] == 3) && (head[3] == 4)) || ((head[2] == 5) && (head[3] == 6)))) {
			return ZIP;
		}
		if ((head[0] == '7') && (head[1] == 'z') && (head[2] == (byte) 0xBC) && (head[3] == (byte) 0xAF)
				&& (head[4] == 0x27) && (head[5] == 0x1C)) {
			return SEVEN_ZIP;
		}
		if ((head[0] == 'R') && (head[1] == 'a') && (head[2] == 'r') && (head[3] == '!') && (head[4] == 0x1A)
				&& (head[5] == 7)) {
			return RAR;
		}
		return null;
	}

	/** Opens an archive by what its bytes are, whatever its name says. */
	static MapArchive open(final File file) throws IOException {
		final String kind = kindOf(file);
		if (kind == null) {
			throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
		}
		switch (kind) {
		case ZIP:
			return new Zip(file);
		case SEVEN_ZIP:
			return new SevenZip(file);
		default:
			throw refused(new IOException("No way to open " + kind));
		}
	}

	static CustomContent.ImportException refused(final IOException why) {
		return new CustomContent.ImportException(CustomContent.Problem.UNSUPPORTED_ARCHIVE, why);
	}

	/** The files of the archive's directory, or null when it cannot be read; the files are then taken as they come. */
	abstract List<Entry> files();

	/** Goes on to the next file, whether or not the one before was read; its path with slashes, null after the last. */
	final String next() throws IOException {
		final String path;
		try {
			path = advance();
		}
		catch (final IOException | RuntimeException e) {
			throw fault(e);
		}
		if ((path != null) && (++this.count > MAX_FILES)) {
			throw refused(new IOException("Too many files"));
		}
		return path;
	}

	abstract String advance() throws IOException;

	abstract int readFile(byte[] buffer) throws IOException;

	/** Reads on in the file {@link #next} went to; negative at its end. */
	final int read(final byte[] buffer) throws IOException {
		final int n;
		try {
			n = readFile(buffer);
		}
		catch (final IOException | RuntimeException e) {
			throw fault(e);
		}
		if (n > 0) {
			this.read += n;
			checkRatio(this.read);
		}
		return n;
	}

	/** The archive is damaged, locked with a password or packed in a way that is not known here. */
	private static IOException fault(final Exception e) {
		return e instanceof CustomContent.ImportException ? (CustomContent.ImportException) e
				: refused(new IOException("The archive cannot be read", e));
	}

	final void checkRatio(final long unpacked) throws IOException {
		if ((unpacked > RATIO_FREE_BYTES) && ((unpacked / MAX_RATIO) > this.length)) {
			throw refused(new IOException("Unpacks to more than " + MAX_RATIO + " times its size"));
		}
	}

	private static final class Zip extends MapArchive {
		private final List<Entry> files;
		private final ZipInputStream in;
		private boolean open;

		Zip(final File file) throws IOException {
			super(file);
			checkEnd(file);
			// Archives made by older programs have their names in the writing of the country they come from.
			Charset names = StandardCharsets.UTF_8;
			List<Entry> listed = null;
			for (final Charset charset : new Charset[] { StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1 }) {
				try (ZipFile zip = new ZipFile(file, charset)) {
					listed = list(zip);
					names = charset;
					break;
				}
				catch (final IOException | RuntimeException e) {
					LauncherLog.w("The directory of the archive cannot be read as " + charset + ": " + file, e);
				}
			}
			this.files = listed;
			this.in = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)), names);
		}

		private static List<Entry> list(final ZipFile zip) {
			final List<Entry> files = new ArrayList<>();
			for (final Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
				final ZipEntry entry = entries.nextElement();
				final String path = entry.getName().replace('\\', '/');
				if (!path.endsWith("/")) {
					files.add(new Entry(path, Math.max(0, entry.getSize())));
				}
			}
			return files;
		}

		/**
		 * Whether the archive has its end, which one that was cut off has not, whatever can still be read of it; and
		 * whether the directory the end tells of is one to be read.
		 */
		private static void checkEnd(final File zip) throws IOException {
			try (RandomAccessFile file = new RandomAccessFile(zip, "r")) {
				final ByteBuffer end = bytesAt(file, Math.max(0, file.length() - ZIP_END_LENGTH - 0xFFFF - ZIP64_LOCATOR_LENGTH),
						ZIP_END_LENGTH + 0xFFFF + ZIP64_LOCATOR_LENGTH);
				for (int i = end.limit() - ZIP_END_LENGTH; i >= 0; i--) {
					if (end.getInt(i) == 0x06054b50) {
						long count = end.getShort(i + 10) & 0xFFFF;
						long bytes = end.getInt(i + 12) & 0xFFFFFFFFL;
						final int locator = i - ZIP64_LOCATOR_LENGTH;
						if ((locator >= 0) && (end.getInt(locator) == 0x07064b50)) {
							final long at = end.getLong(locator + 8);
							final ByteBuffer large = (at < 0) || (at > file.length()) ? ByteBuffer.allocate(0)
									: bytesAt(file, at, ZIP64_END_LENGTH);
							if (large.limit() < ZIP64_END_LENGTH) {
								throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
							}
							count = large.getLong(32);
							bytes = large.getLong(40);
						}
						if ((count < 0) || (count > MAX_FILES) || (bytes < 0) || (bytes > MAX_DIRECTORY_BYTES)) {
							throw refused(new IOException("A directory of " + count + " files and " + bytes + " bytes"));
						}
						return;
					}
				}
			}
			throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
		}

		@Override
		List<Entry> files() {
			return this.files;
		}

		@Override
		String advance() throws IOException {
			if (this.open) {
				// A file that is left out is unpacked all the same, so it counts like the others.
				final byte[] rest = new byte[32768];
				while (read(rest) >= 0) {
				}
				this.open = false;
			}
			ZipEntry entry;
			while ((entry = this.in.getNextEntry()) != null) {
				final String path = entry.getName().replace('\\', '/');
				if (!path.endsWith("/")) {
					this.open = true;
					return path;
				}
			}
			return null;
		}

		@Override
		int readFile(final byte[] buffer) throws IOException {
			return this.in.read(buffer);
		}

		@Override
		public void close() throws IOException {
			this.in.close();
		}
	}

	private static final class SevenZip extends MapArchive {
		private final List<Entry> files = new ArrayList<>();
		private final SevenZFile archive;

		SevenZip(final File file) throws IOException {
			super(file);
			checkStart(file);
			// The dictionary of an archive is a buffer in the heap: 64 MB for the strongest usual setting.
			final long memory = Math.min(Runtime.getRuntime().maxMemory() / 2, 1L << 30);
			try {
				this.archive = SevenZFile.builder().setFile(file).setMaxMemoryLimitKiB((int) (memory >> 10)).get();
			}
			catch (final IOException | RuntimeException e) {
				throw fault(e);
			}
			boolean fine = false;
			try {
				long bytes = 0;
				for (final SevenZArchiveEntry entry : this.archive.getEntries()) {
					if (isFile(entry)) {
						this.files.add(new Entry(path(entry), entry.getSize()));
						bytes += entry.getSize();
						// Each time, so that made-up sizes cannot run over.
						checkRatio(bytes);
					}
				}
				if (this.files.size() > MAX_FILES) {
					throw refused(new IOException("Too many files"));
				}
				fine = true;
			}
			finally {
				if (!fine) {
					this.archive.close();
				}
			}
		}

		/** The start tells where the directory at the end is; an archive that was cut off is shorter than that. */
		private static void checkStart(final File file) throws IOException {
			try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
				final ByteBuffer start = bytesAt(in, 0, SEVEN_ZIP_START_LENGTH);
				if (start.limit() < SEVEN_ZIP_START_LENGTH) {
					throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
				}
				final long after = in.length() - SEVEN_ZIP_START_LENGTH;
				final long at = start.getLong(12);
				final long bytes = start.getLong(20);
				if ((at < 0) || (at > after) || (bytes < 0) || (bytes > (after - at))) {
					throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
				}
				if (bytes > MAX_DIRECTORY_BYTES) {
					throw refused(new IOException("A directory of " + bytes + " bytes"));
				}
			}
		}

		private static boolean isFile(final SevenZArchiveEntry entry) {
			return !entry.isDirectory() && !entry.isAntiItem() && (entry.getName() != null);
		}

		private static String path(final SevenZArchiveEntry entry) {
			return entry.getName().replace('\\', '/');
		}

		@Override
		List<Entry> files() {
			return this.files;
		}

		@Override
		String advance() throws IOException {
			SevenZArchiveEntry entry;
			while ((entry = this.archive.getNextEntry()) != null) {
				if (isFile(entry)) {
					return path(entry);
				}
			}
			return null;
		}

		@Override
		int readFile(final byte[] buffer) throws IOException {
			return this.archive.read(buffer);
		}

		@Override
		public void close() throws IOException {
			this.archive.close();
		}
	}

	/** What the file has at the place, at most the length, as numbers of the byte order archives use. */
	private static ByteBuffer bytesAt(final RandomAccessFile file, final long at, final int length) throws IOException {
		final byte[] bytes = new byte[(int) Math.min(length, file.length() - at)];
		file.seek(at);
		file.readFully(bytes);
		return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
	}
}

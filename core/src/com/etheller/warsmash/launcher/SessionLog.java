package com.etheller.warsmash.launcher;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The session log: everything the program logs while it runs, kept on the device for a bug report. Each start of the
 * program writes a file of its own; the newest {@link #SESSIONS} stay, each at most {@link #SESSION_LIMIT} (a longer one
 * loses its oldest lines, its header stays). What was written is in the file as soon as it is flushed, so the log of a
 * process the system killed is there at the next start. Nothing is sent anywhere.
 */
public final class SessionLog implements Closeable {
	public static final int SESSIONS = 5;
	public static final int SESSION_LIMIT = 2 << 20;
	public static final long TOTAL_LIMIT = (long) SESSIONS * SESSION_LIMIT;
	/** The folder's name under the program's own files. */
	public static final String FOLDER = "session-logs";
	static final String UNWRITTEN = "[lines are missing here: the storage was full or could not be written]";
	static final String DROPPED = "[earlier lines of this session were dropped to keep it under 2 MB]";
	private static final String PREFIX = "session-";
	private static final String SUFFIX = ".log";
	/** Present while the player has the session logs off; they are on by default. */
	private static final String OFF = "off";
	private static final int PENDING_LIMIT = 64 << 10;
	private static final DateTimeFormatter NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

	/** Opens the file of a session for lines at its end. */
	interface Opener {
		OutputStream open(File file) throws IOException;
	}

	private final File file;
	private final byte[] header;
	private final Opener opener;
	private final ByteArrayOutputStream pending = new ByteArrayOutputStream(8192);
	/** Null when closed, and after the storage refused the last lines. */
	private OutputStream out;
	private boolean closed;
	private boolean missing;
	private long size;

	SessionLog(final File file, final byte[] header, final Opener opener) throws IOException {
		this.file = file;
		this.header = header;
		this.opener = opener;
		this.out = opener.open(file);
		this.out.write(header);
		this.out.flush();
		this.size = header.length;
	}

	public static boolean isOn(final File folder) {
		return !new File(folder, OFF).exists();
	}

	/** Turned off, the logs already kept are deleted. */
	public static void setOn(final File folder, final boolean on) throws IOException {
		final File off = new File(folder, OFF);
		if (on) {
			off.delete();
			return;
		}
		if (!folder.isDirectory() && !folder.mkdirs()) {
			throw new IOException("The folder " + folder + " cannot be made");
		}
		new FileOutputStream(off).close();
		for (final File session : sessions(folder)) {
			session.delete();
		}
		slowness(folder).delete();
	}

	/** Beside the session logs: what the last game spent its time on. */
	public static File slowness(final File folder) {
		return new File(folder, "slowness.txt");
	}

	private static String name(final long timeMillis, final ZoneId zone) {
		return PREFIX + NAME_TIME.format(Instant.ofEpochMilli(timeMillis).atZone(zone)) + SUFFIX;
	}

	public static boolean isSession(final String name) {
		return (name != null) && name.startsWith(PREFIX) && name.endsWith(SUFFIX) && (name.indexOf('/') < 0)
				&& (name.indexOf('\\') < 0) && (name.length() > (PREFIX.length() + SUFFIX.length()));
	}

	/** The kept session logs, newest first. */
	public static List<File> sessions(final File folder) {
		return sessions(folder, name(System.currentTimeMillis(), ZoneId.systemDefault()));
	}

	/** @param now the name of a session begun now */
	private static List<File> sessions(final File folder, final String now) {
		final List<String> names = new ArrayList<>();
		final String[] listed = folder.list();
		if (listed != null) {
			for (final String name : listed) {
				if (isSession(name)) {
					names.add(name);
				}
			}
		}
		DatedNames.newestFirst(names, now);
		final List<File> files = new ArrayList<>(names.size());
		for (final String name : names) {
			files.add(new File(folder, name));
		}
		return files;
	}

	/**
	 * Starts the log of a new session; the oldest ones go, so that with this one at most {@link #SESSIONS} stay and
	 * all of them fit in {@link #TOTAL_LIMIT}.
	 *
	 * @param header the first lines, kept when the session grows past its limit
	 */
	public static SessionLog begin(final File folder, final long timeMillis, final ZoneId zone, final String header)
			throws IOException {
		if (!folder.isDirectory() && !folder.mkdirs()) {
			throw new IOException("The folder " + folder + " cannot be made");
		}
		final String name = name(timeMillis, zone);
		File file = new File(folder, name);
		final List<File> kept = sessions(folder, file.getName());
		long total = 0;
		for (int i = 0; i < kept.size(); i++) {
			final File session = kept.get(i);
			total += session.length();
			if ((i >= (SESSIONS - 1)) || (total > (TOTAL_LIMIT - SESSION_LIMIT))) {
				session.delete();
			}
		}
		for (int n = 2; file.exists(); n++) {
			file = new File(folder, name.substring(0, name.length() - SUFFIX.length()) + "-" + n + SUFFIX);
		}
		String text = header == null ? "" : header;
		if (!text.isEmpty() && !text.endsWith("\n")) {
			text += "\n";
		}
		return new SessionLog(file, text.getBytes(StandardCharsets.UTF_8), at -> new FileOutputStream(at, true));
	}

	public File file() {
		return this.file;
	}

	/** Adds text as it came; it reaches the file at the next {@link #flush()}, or once enough is waiting. */
	public synchronized void write(final byte[] bytes, final int offset, final int length) {
		if (this.closed) {
			return;
		}
		this.pending.write(bytes, offset, length);
		if (this.pending.size() >= PENDING_LIMIT) {
			flush();
		}
	}

	/** Adds one line. */
	public synchronized void line(final String text) {
		final byte[] bytes = (text + "\n").getBytes(StandardCharsets.UTF_8);
		write(bytes, 0, bytes.length);
	}

	/**
	 * Puts what is waiting into the file; a session past its limit keeps its header and its newest lines. Lines that a
	 * full storage refuses are left out without a word (one in the program's output would be a line of the log again),
	 * and the log goes on when there is room.
	 */
	public synchronized void flush() {
		if (this.closed || (this.pending.size() == 0)) {
			return;
		}
		final byte[] bytes = this.pending.toByteArray();
		this.pending.reset();
		try {
			if (this.out == null) {
				this.out = this.opener.open(this.file);
			}
			if (this.missing) {
				append(("\n" + UNWRITTEN + "\n").getBytes(StandardCharsets.UTF_8));
				this.missing = false;
			}
			append(bytes);
		}
		catch (final IOException e) {
			this.missing = true;
			closeQuietly();
			this.size = this.file.length();
		}
	}

	private void closeQuietly() {
		final OutputStream closing = this.out;
		this.out = null;
		if (closing != null) {
			try {
				closing.close();
			}
			catch (final IOException e) {
				// What did not reach the file is told of with the next lines that do.
			}
		}
	}

	private void append(final byte[] bytes) throws IOException {
		if ((this.size + bytes.length) <= SESSION_LIMIT) {
			this.out.write(bytes);
			this.out.flush();
			this.size += bytes.length;
			return;
		}
		final byte[] old = java.nio.file.Files.readAllBytes(this.file.toPath());
		final byte[] body = new byte[(old.length - Math.min(old.length, this.header.length)) + bytes.length];
		final int oldBody = old.length - Math.min(old.length, this.header.length);
		System.arraycopy(old, old.length - oldBody, body, 0, oldBody);
		System.arraycopy(bytes, 0, body, oldBody, bytes.length);
		final byte[] dropped = (DROPPED + "\n").getBytes(StandardCharsets.UTF_8);
		// Half the limit stays, so that the file is not cut again at every flush.
		final byte[] kept = ProblemReport.tail(body,
				Math.max(0, (SESSION_LIMIT / 2) - this.header.length - dropped.length));
		closeQuietly();
		// Written over in place: emptied first, a full storage or the end of the process would take the whole log.
		try (RandomAccessFile over = new RandomAccessFile(this.file, "rw")) {
			over.write(this.header);
			over.write(dropped);
			over.write(kept);
			over.setLength(over.getFilePointer());
			this.size = over.getFilePointer();
		}
		this.out = this.opener.open(this.file);
	}

	@Override
	public synchronized void close() throws IOException {
		if (this.closed) {
			return;
		}
		flush();
		this.closed = true;
		if (this.out != null) {
			this.out.close();
			this.out = null;
		}
	}

	/** The lines at the end of a session log, about so many bytes of them. */
	public static List<String> lastLines(final File session, final int bytes) throws IOException {
		final byte[] end = ProblemReport.tail(java.nio.file.Files.readAllBytes(session.toPath()), bytes);
		return java.util.Arrays.asList(new String(end, StandardCharsets.UTF_8).split("\r?\n"));
	}

	/**
	 * Adds lines to a session log written earlier (what the system recorded about how that session ended); the file
	 * stays within {@link #SESSION_LIMIT}.
	 */
	public static void append(final File session, final String text) throws IOException {
		final byte[] bytes = (text.endsWith("\n") ? text : text + "\n").getBytes(StandardCharsets.UTF_8);
		if ((session.length() + bytes.length) <= SESSION_LIMIT) {
			try (OutputStream out = new FileOutputStream(session, true)) {
				out.write(bytes);
			}
			return;
		}
		final byte[] old = java.nio.file.Files.readAllBytes(session.toPath());
		final byte[] dropped = (DROPPED + "\n").getBytes(StandardCharsets.UTF_8);
		final byte[] all = new byte[old.length + bytes.length];
		System.arraycopy(old, 0, all, 0, old.length);
		System.arraycopy(bytes, 0, all, old.length, bytes.length);
		final byte[] kept = ProblemReport.tail(all, (SESSION_LIMIT / 2) - dropped.length);
		try (OutputStream out = new FileOutputStream(session, false)) {
			out.write(dropped);
			out.write(kept);
		}
	}
}

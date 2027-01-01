package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.Properties;

/**
 * The file a download is written to, with a note beside it of what it is a part of, so that the download can go on
 * after the connection or the app has ended. The note has the site's host and its mark of the file's version; the
 * address and the cookies are not kept.
 */
final class DownloadPart {
	private static final String NOTE = ".from";
	private static final String HOST = "host";
	private static final String NAME = "name";
	private static final String VERSION = "version";
	private static final String TOTAL = "total";

	final File file;
	private final File note;
	private final Properties from = new Properties();

	DownloadPart(final File file) {
		this.file = file;
		this.note = new File(file.getPath() + NOTE);
		if (this.note.isFile()) {
			try (InputStream in = new FileInputStream(this.note)) {
				this.from.load(in);
			}
			catch (final IOException | IllegalArgumentException e) {
				LauncherLog.w("The note of the download cannot be read", e);
				this.from.clear();
			}
		}
	}

	long length() {
		return this.file.length();
	}

	long free() {
		return this.file.getAbsoluteFile().getParentFile().getUsableSpace();
	}

	boolean isOwn(final File other) {
		return other.getName().equals(this.file.getName()) || other.getName().equals(this.note.getName());
	}

	/** The length of the whole file, 0 when the note tells none. */
	long total() {
		try {
			return Long.parseLong(this.from.getProperty(TOTAL, "0"));
		}
		catch (final NumberFormatException e) {
			return 0;
		}
	}

	/** Whether there is a true part of a file that the site can be asked for the rest of. */
	boolean canGoOn() {
		return (length() > 0) && (length() < total()) && (this.from.getProperty(VERSION) != null);
	}

	boolean isFrom(final String host) {
		return host.equalsIgnoreCase(this.from.getProperty(HOST));
	}

	/** Asks for the rest, or for the whole file when it is not the same version any more. */
	void ask(final HttpURLConnection connection) {
		connection.setRequestProperty("Range", "bytes=" + length() + "-");
		connection.setRequestProperty("If-Range", this.from.getProperty(VERSION));
	}

	/** Whether the answer is the rest of this file; there are sites that do not look at the version. */
	boolean isAnswer(final HttpURLConnection connection, final String name) {
		final String version = version(connection);
		return ("bytes " + length() + "-" + (total() - 1) + "/" + total()).equals(connection.getHeaderField("Content-Range"))
				&& name.equals(this.from.getProperty(NAME))
				&& ((version == null) || version.equals(this.from.getProperty(VERSION)));
	}

	/** Notes the file an answer begins with; without a length or a version there is nothing to go on by. */
	void begin(final String host, final String name, final HttpURLConnection connection) throws IOException {
		final String version = version(connection);
		final long total = connection.getContentLengthLong();
		if ((version == null) || (total <= 0) || "none".equalsIgnoreCase(connection.getHeaderField("Accept-Ranges"))) {
			return;
		}
		this.from.setProperty(HOST, host);
		this.from.setProperty(NAME, name);
		this.from.setProperty(VERSION, version);
		this.from.setProperty(TOTAL, Long.toString(total));
		try (OutputStream out = new FileOutputStream(this.note)) {
			this.from.store(out, null);
		}
	}

	/** The mark of the file's version that a site can be asked by: a weak one does not promise the same bytes. */
	private static String version(final HttpURLConnection connection) {
		final String tag = connection.getHeaderField("ETag");
		return (tag != null) && tag.startsWith("\"") ? tag : connection.getHeaderField("Last-Modified");
	}

	/** The file is whole. */
	void finished() {
		this.from.clear();
		MapDownloads.discard(this.note);
	}

	void delete() {
		// The note first: without it the rest is no part of anything.
		finished();
		MapDownloads.discard(this.file);
	}
}

package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.Log;

/**
 * The crash log the player can keep and attach to a bug report: the file names and how many are kept, and the text. It
 * holds what the player was told it holds, and nothing the player typed or owns (no names, no folders of the data).
 */
public final class CrashReport {
	/** How many crash logs are kept; the older ones are deleted when a new one is written. */
	public static final int KEEP = 5;
	/** The lines of the app's own log that a report carries. */
	public static final int LOG_LINES = 2000;
	private static final String PREFIX = "crash-";
	private static final String SUFFIX = ".txt";
	private static final String RENDERER_MARK = "Renderer: ";
	private static final DateTimeFormatter NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
	private static final DateTimeFormatter TEXT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z",
			Locale.ROOT);

	/** What is known when the program crashes; any text may be null when it could not be found out. */
	public static final class Details {
		public long time;
		public String thread;
		public Throwable error;
		/** The last error the engine logged and recovered from, as its message and exception. */
		public String lastLoggedMessage;
		public Throwable lastLogged;
		public String appVersion;
		public String commit;
		public String device;
		public String androidVersion;
		public String renderer;
		public String graphics;
		public String map;
		/** What the system and the process held at the last moments before, one line each; see the Android app's memory notes. */
		public String memory;
		public List<String> log;
		/** The last things the program did, one a line; see {@link com.etheller.warsmash.util.LastDeeds}. */
		public String deeds;
		/** Set when the system ended the process without an exception: what Android recorded about that exit. */
		public String exit;
		/** The system's trace of that exit (a native crash or an application-not-responding), if it kept one. */
		public String exitTrace;
	}

	private CrashReport() {
	}

	/** The name of a log written at this time, which sorts by time. */
	public static String fileName(final long timeMillis, final ZoneId zone) {
		return PREFIX + NAME_TIME.format(Instant.ofEpochMilli(timeMillis).atZone(zone)) + SUFFIX;
	}

	public static boolean isCrashLog(final String name) {
		return isPlainName(name, PREFIX);
	}

	/** Every file the share provider may serve as a text file. */
	public static boolean isShareable(final String name) {
		return isCrashLog(name);
	}

	private static boolean isPlainName(final String name, final String prefix) {
		return (name != null) && name.startsWith(prefix) && name.endsWith(SUFFIX) && (name.indexOf('/') < 0)
				&& (name.indexOf('\\') < 0) && (name.length() > (prefix.length() + SUFFIX.length()));
	}

	/** The names that go once only the newest {@code keep} crash logs may stay; other files are never listed. */
	public static List<String> expired(final Collection<String> names, final int keep) {
		return expired(names, keep, fileName(System.currentTimeMillis(), ZoneId.systemDefault()));
	}

	static List<String> expired(final Collection<String> names, final int keep, final String now) {
		final List<String> logs = new ArrayList<>();
		for (final String name : names) {
			if (isCrashLog(name)) {
				logs.add(name);
			}
		}
		DatedNames.newestFirst(logs, now);
		final List<String> expired = new ArrayList<>(logs.subList(Math.min(logs.size(), Math.max(0, keep)), logs.size()));
		Collections.reverse(expired);
		return expired;
	}

	/** The crash logs of a folder, newest first. */
	public static List<File> logs(final File folder) {
		final List<String> names = new ArrayList<>();
		final String[] listed = folder.list();
		if (listed != null) {
			for (final String name : listed) {
				if (isCrashLog(name)) {
					names.add(name);
				}
			}
		}
		DatedNames.newestFirst(names, fileName(System.currentTimeMillis(), ZoneId.systemDefault()));
		final List<File> files = new ArrayList<>();
		for (final String name : names) {
			files.add(new File(folder, name));
		}
		return files;
	}

	/** The newest of the names that are crash logs, or null. */
	public static String newest(final Collection<String> names) {
		return newest(names, fileName(System.currentTimeMillis(), ZoneId.systemDefault()));
	}

	static String newest(final Collection<String> names, final String now) {
		final List<String> logs = new ArrayList<>();
		for (final String name : names) {
			if (isCrashLog(name)) {
				logs.add(name);
			}
		}
		DatedNames.newestFirst(logs, now);
		return logs.isEmpty() ? null : logs.get(0);
	}

	/** The graphics card the engine named in its own log (it logs it when the menu and a map start), or null. */
	public static String rendererFrom(final List<String> logLines) {
		if (logLines == null) {
			return null;
		}
		for (int i = logLines.size() - 1; i >= 0; i--) {
			final String line = logLines.get(i);
			final int at = line.lastIndexOf(RENDERER_MARK);
			// Android's own "OpenGLRenderer: " lines end with the same text.
			if ((at >= 0) && ((at == 0) || !Character.isLetter(line.charAt(at - 1)))) {
				return line.substring(at + RENDERER_MARK.length()).trim();
			}
		}
		return null;
	}

	public static String text(final Details details, final ZoneId zone) {
		final StringBuilder out = new StringBuilder(8192);
		out.append("Warsmash crash log\n");
		line(out, "Time", TEXT_TIME.format(Instant.ofEpochMilli(details.time).atZone(zone)));
		line(out, "App version", details.appVersion);
		line(out, "Commit", details.commit);
		line(out, "Device", details.device);
		if (details.androidVersion != null) {
			line(out, "Android", details.androidVersion);
		}
		line(out, "GPU", details.renderer);
		line(out, "Graphics", details.graphics);
		line(out, "Map", details.map);
		line(out, "Thread", details.thread);
		if ((details.memory != null) && !details.memory.isEmpty()) {
			out.append("\nMemory (newest last)\n").append(details.memory).append('\n');
		}
		if (details.exit != null) {
			out.append("\nProcess exit (the system ended the process; there is no crash log of the program's own)\n");
			out.append(details.exit).append('\n');
			if ((details.exitTrace != null) && !details.exitTrace.isEmpty()) {
				out.append("\nSystem trace of the exit\n").append(details.exitTrace).append('\n');
			}
			if (details.log != null) {
				log(out, details.log);
			}
			return out.toString();
		}
		out.append("\nError\n");
		out.append(trace(details.error)).append('\n');
		if ((details.lastLogged != null) || (details.lastLoggedMessage != null)) {
			out.append("\nLast error the game logged before\n");
			if (details.lastLoggedMessage != null) {
				out.append(details.lastLoggedMessage).append('\n');
			}
			if (details.lastLogged != null) {
				out.append(trace(details.lastLogged)).append('\n');
			}
		}
		if ((details.deeds != null) && !details.deeds.isEmpty()) {
			out.append("\nLast things done (newest last)\n").append(details.deeds);
		}
		log(out, details.log);
		return out.toString();
	}

	private static void log(final StringBuilder out, final List<String> lines) {
		out.append("\nApp log (newest last)\n");
		if (lines != null) {
			for (int i = Math.max(0, lines.size() - LOG_LINES); i < lines.size(); i++) {
				out.append(lines.get(i)).append('\n');
			}
		}
	}

	/**
	 * Writes a crash log and drops the oldest ones. One of the same name, which holds less, stays whole until this one is;
	 * on a full storage the older logs make room first.
	 */
	public static void store(final File folder, final String name, final String text) throws IOException {
		store(folder, name, text, AtomicFileWrite::write);
	}

	/** How the bytes of a file are written; a test's storage is full. */
	interface Storage {
		void write(File file, byte[] bytes) throws IOException;
	}

	static void store(final File folder, final String name, final String text, final Storage storage)
			throws IOException {
		Files.createDirectories(folder.toPath());
		final File file = new File(folder, name);
		final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		final List<File> older = logs(folder);
		older.remove(file);
		while (true) {
			try {
				storage.write(file, bytes);
				break;
			}
			catch (final IOException e) {
				if (older.isEmpty() || !older.remove(older.size() - 1).delete()) {
					throw e;
				}
			}
		}
		final String[] kept = folder.list();
		if (kept != null) {
			for (final String old : expired(Arrays.asList(kept), KEEP)) {
				new File(folder, old).delete();
			}
		}
	}

	/**
	 * The text of a system trace: plain text as it is, a binary one (a native crash from Android 12 on is a protocol
	 * buffer) as the runs of readable characters in it.
	 */
	public static String traceText(final byte[] bytes, final int length) {
		boolean binary = false;
		for (int i = 0; i < Math.min(length, 512); i++) {
			if (bytes[i] == 0) {
				binary = true;
				break;
			}
		}
		if (!binary) {
			return new String(bytes, 0, length, java.nio.charset.StandardCharsets.UTF_8);
		}
		final StringBuilder out = new StringBuilder();
		int start = -1;
		for (int i = 0; i <= length; i++) {
			final boolean readable = (i < length) && (((bytes[i] >= 32) && (bytes[i] < 127)) || (bytes[i] == '\t'));
			if (readable) {
				if (start < 0) {
					start = i;
				}
			}
			else if (start >= 0) {
				if ((i - start) >= 4) {
					out.append(new String(bytes, start, i - start, java.nio.charset.StandardCharsets.US_ASCII))
							.append('\n');
				}
				start = -1;
			}
		}
		return out.toString();
	}

	private static void line(final StringBuilder out, final String name, final String value) {
		out.append(name).append(": ").append((value == null) || value.isEmpty() ? "unknown" : value).append('\n');
	}

	/** The exception with its causes and stack, as Java prints it; never fails for what the exception says of itself. */
	public static String trace(final Throwable error) {
		if (error == null) {
			return "none";
		}
		final String text = printed(error);
		Throwable last = error;
		for (int depth = 0; (depth < 50) && (last.getStackTrace().length > 0); depth++) {
			final Throwable cause = causeOf(last);
			if (cause == null) {
				return text;
			}
			last = cause;
		}
		if (last.getStackTrace().length > 0) {
			return text;
		}
		final Throwable earlier = Log.getEarlierWithStack(last);
		return text + "\nThe machine left out the stack of " + last.getClass().getName() + (earlier == null
				? "; none was logged with its stack before"
				: "; the last one logged with a stack was:\n" + printed(earlier));
	}

	private static Throwable causeOf(final Throwable error) {
		try {
			return error.getCause();
		}
		catch (final RuntimeException | StackOverflowError e) {
			return null;
		}
	}

	private static String printed(final Throwable error) {
		final StringWriter text = new StringWriter();
		try (PrintWriter writer = new PrintWriter(text)) {
			error.printStackTrace(writer);
			return text.toString().trim();
		}
		catch (final RuntimeException | StackOverflowError e) {
			// its message is made by code of its own, which fails as what it tells of did
			final StringBuilder out = new StringBuilder(error.getClass().getName()).append(" (its message fails with ")
					.append(e.getClass().getName()).append(')');
			for (final StackTraceElement at : error.getStackTrace()) {
				out.append("\n\tat ").append(at);
			}
			final Throwable cause = causeOf(error);
			return (cause == null) || (cause == error) ? out.toString() : out + "\nCaused by: " + printed(cause);
		}
	}
}

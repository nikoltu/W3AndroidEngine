package com.etheller.warsmash.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.launcher.CrashHandler;
import com.etheller.warsmash.launcher.CrashReport;
import com.etheller.warsmash.launcher.LauncherStarts;
import com.etheller.warsmash.util.LastDeeds;
import com.etheller.warsmash.util.Log;

/**
 * The crash logs on a computer, beside the session logs and under the same switch: one file for each exception that
 * ended the program. The program goes on without a worker thread that failed, so that is no crash; its exception is only
 * printed.
 */
public final class DesktopCrashLogs implements CrashHandler.Writer {
	/** Freed when a log is written, so that writing it after an OutOfMemoryError has room. */
	private static final int RESERVE_BYTES = 2 << 20;
	private static final Pattern NATIVE_CRASH = Pattern.compile("hs_err_pid\\d+\\.log");
	private static final int NATIVE_CRASH_LENGTH = 64 << 10;
	/** The session that ended in the crash wrote its last line about then. */
	private static final long NATIVE_CRASH_MILLIS = 120_000;

	private final File folder;
	private final Predicate<Thread> endsProgram;
	private final Supplier<String> map;
	private final Supplier<File> sessionLog;
	private byte[] reserve = new byte[RESERVE_BYTES];

	DesktopCrashLogs(final File folder, final Predicate<Thread> endsProgram, final Supplier<String> map,
			final Supplier<File> sessionLog) {
		this.folder = folder;
		this.endsProgram = endsProgram;
		this.map = map;
		this.sessionLog = sessionLog;
	}

	public static File folder() {
		return new File("Logs", "crash-logs");
	}

	/** Called on the thread that starts the program, once the standard streams go where they go for this run. */
	static void watch() {
		final Thread starter = Thread.currentThread();
		final DesktopCrashLogs logs = new DesktopCrashLogs(folder(), thread -> endsProgram(thread, starter),
				DesktopCrashLogs::currentMap, DesktopSessionLog::current);
		install(logs);
	}

	/** A crash of the launcher's start is counted, with the logs on or off. */
	static void watch(final LauncherStarts starts) {
		final Thread starter = Thread.currentThread();
		install((thread, error) -> {
			if (endsProgram(thread, starter)) {
				starts.crashed();
			}
		});
	}

	private static void install(final CrashHandler.Writer writer) {
		final Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler(
				new CrashHandler(writer, before != null ? before : DesktopCrashLogs::print));
	}

	/** Until the window's loop runs the starting thread carries the program, then the loop's thread does. */
	private static boolean endsProgram(final Thread thread, final Thread starter) {
		final Thread loop = Gdx.app instanceof LwjglApplication ? ((LwjglApplication) Gdx.app).getMainLoopThread() : null;
		return thread == (loop != null ? loop : starter);
	}

	/** What Java does itself while no handler is set. */
	private static void print(final Thread thread, final Throwable error) {
		System.err.print("Exception in thread \"" + thread.getName() + "\" ");
		error.printStackTrace();
	}

	private static String currentMap() {
		if ((Gdx.app == null) || !(Gdx.app.getApplicationListener() instanceof WarsmashGdxMultiScreenGame)) {
			return null;
		}
		final Screen screen = ((WarsmashGdxMultiScreenGame) Gdx.app.getApplicationListener()).getScreen();
		if (screen instanceof WarsmashGdxMenuScreen) {
			return ((WarsmashGdxMenuScreen) screen).getLoadingMap();
		}
		return (screen instanceof WarsmashGdxMapScreen) && (((WarsmashGdxMapScreen) screen).getViewer() != null)
				? ((WarsmashGdxMapScreen) screen).getViewer().getMapFileName()
				: null;
	}

	@Override
	public void write(final Thread thread, final Throwable error) {
		if (!this.endsProgram.test(thread) || !DesktopSessionLog.enabled()) {
			return;
		}
		this.reserve = null;
		try {
			final CrashReport.Details details = new CrashReport.Details();
			details.time = System.currentTimeMillis();
			details.thread = thread.getName();
			details.error = error;
			if (Log.getLastError() != error) {
				details.lastLogged = Log.getLastError();
				details.lastLoggedMessage = Log.getLastErrorMessage();
			}
			final BuildInfo build = BuildInfo.current();
			details.appVersion = build.getVersionName();
			details.commit = build.getBuildId();
			details.device = System.getProperty("os.name") + " " + System.getProperty("os.version") + " ("
					+ System.getProperty("os.arch") + "), Java " + System.getProperty("java.version");
			details.map = this.map.get();
			details.deeds = LastDeeds.text();
			final String name = CrashReport.fileName(details.time, ZoneId.systemDefault());
			// The short log first: if the rest runs out of room again, this one is already on disk.
			store(name, details);
			details.log = lines(this.sessionLog.get());
			details.renderer = CrashReport.rendererFrom(details.log);
			store(name, details);
		}
		catch (final Throwable e) {
			System.err.println("The crash log could not be written: " + e);
		}
	}

	private static List<String> lines(final File log) throws IOException {
		// A session cut to its size may start in the middle of a character, which readAllLines refuses.
		return log == null ? null
				: Arrays.asList(new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8).split("\r?\n"));
	}

	private void store(final String name, final CrashReport.Details details) throws IOException {
		CrashReport.store(this.folder, name, CrashReport.text(details, ZoneId.systemDefault()));
	}

	/**
	 * For the start: a crash of Java itself or of a library in native code leaves no crash log, but a file of Java's own
	 * beside the program, of which the next start makes one.
	 */
	static void recordNativeCrash(final File program, final File logs, final List<File> sessions) {
		final File[] files = program.listFiles((folder, name) -> NATIVE_CRASH.matcher(name).matches());
		if ((files == null) || (files.length == 0)) {
			return;
		}
		Arrays.sort(files, Comparator.comparingLong(File::lastModified));
		final File newest = files[files.length - 1];
		final CrashReport.Details details = new CrashReport.Details();
		details.time = newest.lastModified();
		final String name = CrashReport.fileName(details.time, ZoneId.systemDefault());
		final List<File> kept = CrashReport.logs(logs);
		if (new File(logs, name).exists() || ((kept.size() >= CrashReport.KEEP)
				&& (kept.get(kept.size() - 1).lastModified() > details.time))) {
			return;
		}
		try {
			details.exit = "A crash in native code, as Java tells of it:";
			details.exitTrace = nativeCrash(lines(newest));
			for (final File session : sessions) {
				if (Math.abs(session.lastModified() - details.time) < NATIVE_CRASH_MILLIS) {
					details.log = lines(session);
					details.renderer = CrashReport.rendererFrom(details.log);
					break;
				}
			}
			CrashReport.store(logs, name, CrashReport.text(details, ZoneId.systemDefault()));
		}
		catch (final IOException | RuntimeException e) {
			Log.warn("The crash in native code is not in the crash logs: " + e);
		}
	}

	/** What crashed and where: the rest of the file tells of the computer and its user. */
	static String nativeCrash(final List<String> lines) {
		final StringBuilder out = new StringBuilder();
		for (final String line : lines) {
			if (line.startsWith("---------------  P R O C E S S")) {
				break;
			}
			if (!line.startsWith("Command Line:") && !line.startsWith("Host:")) {
				out.append(line).append('\n');
			}
			if (out.length() > NATIVE_CRASH_LENGTH) {
				break;
			}
		}
		return out.toString();
	}
}

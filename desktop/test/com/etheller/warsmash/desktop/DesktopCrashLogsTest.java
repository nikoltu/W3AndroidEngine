package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.launcher.CrashHandler;
import com.etheller.warsmash.launcher.CrashReport;
import com.etheller.warsmash.launcher.ProblemReport;

/** The crash logs of the desktop: an exception that ends the program, and none of a worker thread's. */
class DesktopCrashLogsTest {
	@TempDir
	File temp;

	/** A program that dies on its starting thread, after a worker thread of it failed. */
	public static void main(final String[] arguments) throws InterruptedException {
		DesktopCrashLogs.watch();
		final Thread worker = new Thread(() -> {
			throw new IllegalStateException("only a worker");
		}, "worker");
		worker.start();
		worker.join();
		if (arguments.length > 0) {
			throw new IllegalArgumentException("the end");
		}
	}

	private String run(final int exit, final String... arguments) throws Exception {
		final List<String> command = new ArrayList<>();
		Collections.addAll(command, new File(System.getProperty("java.home"), "bin/java").getPath(), "-cp",
				System.getProperty("java.class.path"), DesktopCrashLogsTest.class.getName());
		Collections.addAll(command, arguments);
		final File out = new File(this.temp, "out.txt");
		final Process process = new ProcessBuilder(command).directory(this.temp).redirectErrorStream(true)
				.redirectOutput(out).start();
		assertTrue(process.waitFor(60, TimeUnit.SECONDS));
		final String text = new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8);
		assertEquals(exit, process.exitValue(), text);
		return text;
	}

	private List<File> logs() {
		return CrashReport.logs(new File(this.temp, "Logs/crash-logs"));
	}

	@Test
	void aFailedWorkerIsNoCrash() throws Exception {
		final String out = run(0);
		assertTrue(out.contains("Exception in thread \"worker\" java.lang.IllegalStateException: only a worker"), out);
		assertTrue(logs().isEmpty());
	}

	@Test
	void theExceptionThatEndsTheProgramLeavesALog() throws Exception {
		final String out = run(1, "crash");
		assertTrue(out.contains("Exception in thread \"main\" java.lang.IllegalArgumentException: the end"), out);
		assertEquals(1, logs().size());
		final String log = new String(Files.readAllBytes(logs().get(0).toPath()), StandardCharsets.UTF_8)
				.replace("\r\n", "\n");
		assertTrue(log.contains("java.lang.IllegalArgumentException: the end\n\tat " + DesktopCrashLogsTest.class.getName()
				+ ".main"), log);
		assertTrue(log.contains("App version: " + BuildInfo.current().getVersionName() + "\n"), log);
		assertFalse(log.contains("Android"), log);
	}

	@Test
	void theLogNamesTheMapAndTheFiveNewestStayFirstInTheReport() throws Exception {
		final File folder = new File(this.temp, "crash");
		folder.mkdir();
		for (int i = 1; i <= 6; i++) {
			Files.write(new File(folder, "crash-2020010" + i + "-000000.txt").toPath(), new byte[] { 'x' });
		}
		final File session = new File(this.temp, "session-1.log");
		Files.write(session.toPath(), "[WARN] Renderer: Some Card\nthe last line\n".getBytes(StandardCharsets.UTF_8));
		final DesktopCrashLogs logs = new DesktopCrashLogs(folder, thread -> true, () -> "Maps\\Some.w3x", () -> session);
		final List<Throwable> handed = new ArrayList<>();
		final Error error = new Error("broken");
		new CrashHandler(logs, (thread, e) -> handed.add(e)).uncaughtException(Thread.currentThread(), error);
		assertEquals(Collections.singletonList(error), handed);

		final List<File> kept = CrashReport.logs(folder);
		assertEquals(CrashReport.KEEP, kept.size());
		assertEquals("crash-20200103-000000.txt", kept.get(4).getName());
		final String log = new String(Files.readAllBytes(kept.get(0).toPath()), StandardCharsets.UTF_8);
		assertTrue(log.contains("Map: Maps\\Some.w3x\n"), log);
		assertTrue(log.contains("GPU: Some Card\n"), log);
		assertTrue(log.contains("the last line"), log);

		final ProblemReport.Request request = new ProblemReport.Request();
		request.sessionLogs.add(session);
		request.crashLogs.addAll(kept);
		final ProblemReport.Result report = ProblemReport.write(request, this.temp, ZoneOffset.UTC);
		final List<String> names = new ArrayList<>();
		try (ZipFile zip = new ZipFile(report.file)) {
			final Enumeration<? extends ZipEntry> entries = zip.entries();
			while (entries.hasMoreElements()) {
				names.add(entries.nextElement().getName());
			}
		}
		assertEquals(ProblemReport.CRASH_FOLDER + kept.get(0).getName(), names.get(0));
	}

	@Test
	void aCrashInNativeCodeIsInTheLogsOfTheNextStart() throws Exception {
		final File own = new File(this.temp, "hs_err_pid42.log");
		Files.write(own.toPath(), ("# A fatal error has been detected by the Java Runtime Environment:\n# C  [driver.so+0x1]\n"
				+ "Command Line: -ini /home/someone/warsmash.ini\nHost: someones-pc\nStack: [0x1,0x2]\n"
				+ "---------------  P R O C E S S  ---------------\nUSERNAME=someone\n").getBytes(StandardCharsets.UTF_8));
		final File session = new File(this.temp, "session-1.log");
		Files.write(session.toPath(), "the last line\n".getBytes(StandardCharsets.UTF_8));
		final File folder = new File(this.temp, "crash");
		DesktopCrashLogs.recordNativeCrash(this.temp, folder, Collections.singletonList(session));
		DesktopCrashLogs.recordNativeCrash(this.temp, folder, Collections.singletonList(session));
		assertEquals(1, CrashReport.logs(folder).size());
		final String log = new String(Files.readAllBytes(CrashReport.logs(folder).get(0).toPath()), StandardCharsets.UTF_8);
		assertTrue(log.contains("# C  [driver.so+0x1]"), log);
		assertTrue(log.contains("Stack: [0x1,0x2]"), log);
		assertTrue(log.contains("the last line"), log);
		assertFalse(log.contains("someone"), log);
	}

	@Test
	void aCrashForWantOfMemoryLeavesItsStack() {
		final File folder = new File(this.temp, "crash");
		final DesktopCrashLogs logs = new DesktopCrashLogs(folder, thread -> true, () -> null, () -> null);
		logs.write(new Thread("LWJGL Application"), new OutOfMemoryError("Java heap space"));
		logs.write(new Thread("LWJGL Application"), new StackOverflowError());
		assertFalse(CrashReport.logs(folder).isEmpty());
	}
}

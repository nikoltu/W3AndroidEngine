package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The crash log's file names, how many are kept and the text the player was told it holds. */
class CrashReportTest {
	private static final ZoneId UTC = ZoneId.of("UTC");

	@Test
	void namesSortByTime() {
		final String early = CrashReport.fileName(1762650000000L, UTC);
		final String late = CrashReport.fileName(1762650000000L + 86_400_000L, UTC);
		assertEquals("crash-20251109-010000.txt", early);
		assertTrue(early.compareTo(late) < 0);
		assertTrue(CrashReport.isCrashLog(early));
	}

	@Test
	void onlyCrashLogsAreListedAndNeverPaths() {
		assertFalse(CrashReport.isCrashLog("notes.txt"));
		assertFalse(CrashReport.isCrashLog("crash-.txt"));
		assertFalse(CrashReport.isCrashLog("crash-../x.txt"));
		assertFalse(CrashReport.isCrashLog(null));
	}

	@Test
	void oldestLogsExpireAndOtherFilesStay() {
		final List<String> names = new ArrayList<>();
		for (int day = 11; day <= 17; day++) {
			names.add("crash-202611" + day + "-100000.txt");
		}
		names.add("other.txt");
		Collections.shuffle(names);
		final List<String> expired = CrashReport.expired(names, CrashReport.KEEP);
		assertEquals(Arrays.asList("crash-20261111-100000.txt", "crash-20261112-100000.txt"), expired);
		assertEquals("crash-20261117-100000.txt", CrashReport.newest(names));
		assertTrue(CrashReport.expired(names, 10).isEmpty());
		assertNull(CrashReport.newest(Collections.singletonList("other.txt")));
	}

	/** A clock that was ahead, or lost its battery, leaves logs of a time to come. */
	@Test
	void aLogMadeAfterTheClockWasSetBackStaysAndThoseOfTheTimeToComeGoFirst() {
		final List<String> names = Arrays.asList("crash-20260101-100000.txt", "crash-20260102-100000.txt",
				"crash-20310101-100000.txt", "crash-20310102-100000.txt", "crash-20310103-100000.txt");
		assertEquals(Arrays.asList("crash-20310101-100000.txt", "crash-20310102-100000.txt"),
				CrashReport.expired(names, 3, "crash-20260102-100000.txt"));
		assertEquals("crash-20260102-100000.txt", CrashReport.newest(names, "crash-20260102-100000.txt"));
	}

	@Test
	void rendererIsTheNewestNamedInTheLog() {
		final List<String> log = Arrays.asList("I/x: Renderer: Mali-A", "W/System.err: noise",
				"W/System.err: Renderer: Adreno (TM) 740 ",
				"D OpenGLRenderer: setSurface called with nullptr");
		assertEquals("Adreno (TM) 740", CrashReport.rendererFrom(log));
		assertNull(CrashReport.rendererFrom(Collections.singletonList("nothing")));
		assertNull(CrashReport.rendererFrom(null));
	}

	@Test
	void textHasEverythingTheConsentNamesAndKeepsTheNewestLogLines() {
		final CrashReport.Details details = new CrashReport.Details();
		details.time = 1762650000000L;
		details.thread = "GLThread 12";
		details.error = new OutOfMemoryError("heap");
		details.lastLoggedMessage = "Could not load";
		details.lastLogged = new IllegalStateException("map");
		details.appVersion = "0.3.72";
		details.commit = "abc1234";
		details.device = "Samsung SM-X900";
		details.androidVersion = "14 (API 34)";
		details.renderer = "Adreno";
		details.graphics = "set=HD, textureSize=1024";
		details.map = "Maps\\Test.w3x";
		details.log = new ArrayList<>();
		for (int i = 0; i < CrashReport.LOG_LINES + 5; i++) {
			details.log.add("line " + i);
		}
		final String text = CrashReport.text(details, UTC);
		for (final String part : new String[] { "App version: 0.3.72", "Commit: abc1234", "Device: Samsung SM-X900",
			"Android: 14 (API 34)", "GPU: Adreno", "Graphics: set=HD, textureSize=1024", "Map: Maps\\Test.w3x",
			"java.lang.OutOfMemoryError: heap", "Could not load", "java.lang.IllegalStateException: map",
			"line " + (CrashReport.LOG_LINES + 4) }) {
			assertTrue(text.contains(part), part);
		}
		assertFalse(text.contains("line 4\n"));
		assertTrue(text.contains("line 5\n"));
	}

	@Test
	void unknownPartsAreSaidSo() {
		final String text = CrashReport.text(new CrashReport.Details(), UTC);
		assertTrue(text.contains("GPU: unknown"));
		assertTrue(text.contains("Error\nnone"));
		assertFalse(text.contains("Last error the game logged"));
	}

	@Test
	void onlyCrashLogsAreShareable() {
		assertTrue(CrashReport.isShareable("crash-20251109-010000.txt"));
		assertFalse(CrashReport.isShareable("log-20251109-010000.txt"));
		assertFalse(CrashReport.isShareable("crash-../x.txt"));
		assertFalse(CrashReport.isShareable("other.txt"));
	}

	@Test
	void processExitHasItsOwnSections() {
		final CrashReport.Details details = new CrashReport.Details();
		details.time = 1762650000000L;
		details.exit = "Reason: LOW_MEMORY\nStatus or signal: 9";
		details.exitTrace = "backtrace";
		final String text = CrashReport.text(details, UTC);
		assertTrue(text.contains("Reason: LOW_MEMORY"));
		assertTrue(text.contains("backtrace"));
		assertFalse(text.contains("\nError\n"));
	}

	@Test
	void memoryNotesAreInBothKindsOfLog() {
		final CrashReport.Details details = new CrashReport.Details();
		details.time = 1762650000000L;
		details.memory = "10:00:00.000 load start | avail=900MB threshold=200MB low=false";
		details.exit = "Reason: LOW_MEMORY";
		assertTrue(CrashReport.text(details, UTC).contains("Memory (newest last)\n10:00:00.000 load start"));
		details.exit = null;
		details.error = new IllegalStateException("x");
		assertTrue(CrashReport.text(details, UTC).contains("threshold=200MB"));
		details.memory = null;
		assertFalse(CrashReport.text(details, UTC).contains("Memory (newest last)"));
	}

	@Test
	void binaryTraceKeepsReadableRuns() {
		final byte[] bytes = { 0, 1, 'a', 'b', 'c', 'd', 'e', 0, 'x', 'y', 0 };
		assertEquals("abcde\n", CrashReport.traceText(bytes, bytes.length));
		final byte[] plain = "hello".getBytes();
		assertEquals("hello", CrashReport.traceText(plain, plain.length));
	}

	@Test
	void anExceptionWhoseMessageFailsStillHasItsStackAndItsCause() {
		final Throwable error = new RuntimeException("x", new IllegalStateException("the cause")) {
			private static final long serialVersionUID = 1L;

			@Override
			public String getMessage() {
				throw new NullPointerException();
			}
		};
		final String trace = CrashReport.trace(error);
		assertTrue(trace.contains("anExceptionWhoseMessageFails"), trace);
		assertTrue(trace.contains("Caused by: java.lang.IllegalStateException: the cause"), trace);
	}

	/** The machine leaves the stack out of an exception it throws often; the log told it with its stack before. */
	@Test
	void anExceptionWithoutAStackIsToldWithTheLastStackOfItsKind() {
		final ArrayStoreException bare = new ArrayStoreException("bare");
		bare.setStackTrace(new StackTraceElement[0]);
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final PrintStream before = System.err;
		System.setErr(new PrintStream(out, true));
		try {
			assertTrue(CrashReport.trace(bare).contains("none was logged with its stack before"));
			com.etheller.warsmash.util.Log.warn("one", new ArrayStoreException("whole"));
			out.reset();
			com.etheller.warsmash.util.Log.warn("two", bare);
			assertTrue(out.toString().contains("anExceptionWithoutAStackIsTold"), out.toString());
			out.reset();
			com.etheller.warsmash.util.Log.warn("three", bare);
			assertFalse(out.toString().contains("anExceptionWithoutAStackIsTold"), "told once: " + out);
		}
		finally {
			System.setErr(before);
		}
		final String trace = CrashReport.trace(new RuntimeException("outer", bare));
		assertTrue(trace.contains("java.lang.ArrayStoreException: whole"), trace);
		assertTrue(trace.contains("anExceptionWithoutAStackIsTold"), trace);
	}

	@Test
	void aStackOverflowIsToldWithItsStack() {
		try {
			deeper(0);
		}
		catch (final StackOverflowError e) {
			final String trace = CrashReport.trace(e);
			assertTrue(trace.contains("CrashReportTest.deeper"), trace);
			return;
		}
		throw new AssertionError("no overflow");
	}

	private static int deeper(final int depth) {
		return deeper(depth + 1) + 1;
	}

	@Test
	void aFullStorageMakesRoomByTheOldestLogAndKeepsTheShortOneUntilThen(@TempDir final File folder) throws Exception {
		for (int day = 1; day <= 4; day++) {
			Files.write(new File(folder, "crash-2026010" + day + "-000000.txt").toPath(), new byte[] { 'x' });
		}
		final String name = "crash-20260105-000000.txt";
		CrashReport.store(folder, name, "short");
		final int[] refused = { 2 };
		CrashReport.store(folder, name, "whole", (file, bytes) -> {
			assertEquals("short", new String(Files.readAllBytes(file.toPath())));
			if (refused[0]-- > 0) {
				throw new IOException("No space left on device");
			}
			Files.write(file.toPath(), bytes);
		});
		assertEquals("whole", new String(Files.readAllBytes(new File(folder, name).toPath())));
		assertEquals(3, CrashReport.logs(folder).size());
		assertFalse(new File(folder, "crash-20260102-000000.txt").exists());
		assertTrue(new File(folder, "crash-20260103-000000.txt").exists());
		org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> CrashReport.store(folder, name, "more", (file, bytes) -> {
			throw new IOException("No space left on device");
		}));
		assertEquals("whole", new String(Files.readAllBytes(new File(folder, name).toPath())));
	}

	@Test
	void aLogOfAnExitHoldsTheLastLinesOfItsSession(@TempDir final File folder) throws Exception {
		final File session = new File(folder, "session.log");
		Files.write(session.toPath(), "early\nCRASH on thread GLThread\n\tat a.B.c(B.java:1)\n".getBytes());
		final CrashReport.Details details = new CrashReport.Details();
		details.exit = "Reason: CRASH";
		details.log = SessionLog.lastLines(session, 50);
		final String text = CrashReport.text(details, UTC);
		assertTrue(text.contains("App log (newest last)\nCRASH on thread GLThread\n\tat a.B.c(B.java:1)\n"), text);
		assertFalse(text.contains("early"), text);
		assertFalse(text.contains("no exception was caught"), text);
	}

	@Test
	void theLastThingsDoneAreInTheLog() {
		final CrashReport.Details details = new CrashReport.Details();
		details.error = new IllegalStateException("x");
		details.deeds = "10:00:00.000 loading a.w3x\n";
		assertTrue(CrashReport.text(details, UTC).contains("Last things done (newest last)\n10:00:00.000 loading a.w3x\n"));
	}
}

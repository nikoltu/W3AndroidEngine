package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionLogTest {
	private static final ZoneId UTC = ZoneId.of("UTC");
	private static final long START = 1_700_000_000_000L;

	@TempDir
	Path folder;

	private File logs() {
		return this.folder.resolve(SessionLog.FOLDER).toFile();
	}

	private static String read(final File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}

	@Test
	void onlyTheNewestSessionsStay() throws IOException {
		final List<String> names = new ArrayList<>();
		for (int i = 0; i < (SessionLog.SESSIONS + 2); i++) {
			try (SessionLog log = SessionLog.begin(logs(), START + (i * 60_000L), UTC, "Header " + i)) {
				log.line("session " + i);
				names.add(log.file().getName());
			}
		}
		final List<File> kept = SessionLog.sessions(logs());
		assertEquals(SessionLog.SESSIONS, kept.size());
		assertEquals(names.get(names.size() - 1), kept.get(0).getName());
		assertEquals(names.get(2), kept.get(kept.size() - 1).getName());
		assertEquals("Header 6\nsession 6\n", read(kept.get(0)));
		assertEquals("session-20231114-221320.log", names.get(0));
	}

	@Test
	void theSessionsSinceTheClockWasSetBackStay() throws IOException {
		final long year = 365L * 24 * 60 * 60 * 1000;
		for (int i = 0; i < SessionLog.SESSIONS; i++) {
			SessionLog.begin(logs(), START + year + (i * 60_000L), UTC, "Ahead " + i).close();
		}
		for (int i = 0; i < 3; i++) {
			SessionLog.begin(logs(), START + (i * 60_000L), UTC, "Back " + i).close();
		}
		final List<String> texts = new ArrayList<>();
		for (final File kept : SessionLog.sessions(logs())) {
			texts.add(read(kept).trim());
		}
		assertEquals(List.of("Ahead 4", "Ahead 3", "Back 2", "Back 1", "Back 0"), texts);
	}

	@Test
	void aLongSessionKeepsItsHeaderAndItsNewestLinesUnderTheLimit() throws IOException {
		final String line = "0123456789".repeat(9) + "\n";
		final File file;
		try (SessionLog log = SessionLog.begin(logs(), START, UTC, "Warsmash session log\nDevice: test\n")) {
			file = log.file();
			for (int i = 0; i < 60_000; i++) {
				log.write(("#" + i + " " + line).getBytes(StandardCharsets.UTF_8), 0, line.length() + 2
						+ Integer.toString(i).length());
				if ((i % 100) == 0) {
					log.flush();
				}
				assertTrue(file.length() <= SessionLog.SESSION_LIMIT, "at line " + i + ": " + file.length());
			}
			log.line("the last line");
		}
		assertTrue(file.length() <= SessionLog.SESSION_LIMIT, Long.toString(file.length()));
		final String text = read(file);
		assertTrue(text.startsWith("Warsmash session log\nDevice: test\n" + SessionLog.DROPPED + "\n#"), text.substring(0, 120));
		assertTrue(text.endsWith("#59999 " + line + "the last line\n"));
		assertFalse(text.contains("\n#0 "));
	}

	@Test
	void allSessionsTogetherStayUnderTheTotalLimit() throws IOException {
		final byte[] chunk = ("x".repeat(999) + "\n").getBytes(StandardCharsets.UTF_8);
		for (int i = 0; i < (SessionLog.SESSIONS + 3); i++) {
			try (SessionLog log = SessionLog.begin(logs(), START + (i * 60_000L), UTC, "Header")) {
				for (int j = 0; j < 3000; j++) {
					log.write(chunk, 0, chunk.length);
				}
			}
		}
		long total = 0;
		for (final File session : SessionLog.sessions(logs())) {
			total += session.length();
		}
		assertTrue(total <= SessionLog.TOTAL_LIMIT, Long.toString(total));
		assertTrue(SessionLog.TOTAL_LIMIT <= (10L << 20));
	}

	@Test
	void whatWasFlushedSurvivesAProcessThatDiedAndTheNextStartAddsHowItEnded() throws IOException {
		// Never closed: the process was killed.
		final SessionLog killed = SessionLog.begin(logs(), START, UTC, "Header");
		killed.line("loading map");
		killed.flush();
		killed.line("never flushed");
		final File earlier = killed.file();

		final List<File> before = SessionLog.sessions(logs());
		try (SessionLog next = SessionLog.begin(logs(), START + 60_000L, UTC, "Header")) {
			SessionLog.append(before.get(0), "PROCESS EXIT LOW_MEMORY (status 0)");
			next.line("The earlier session ended: LOW_MEMORY");
			next.flush();
			final List<File> kept = SessionLog.sessions(logs());
			assertEquals(2, kept.size());
			assertEquals(earlier, kept.get(1));
			assertEquals("Header\nloading map\nPROCESS EXIT LOW_MEMORY (status 0)\n", read(earlier));
			assertEquals("Header\nThe earlier session ended: LOW_MEMORY\n", read(next.file()));
		}
		finally {
			// Only so that the test's folder can be deleted.
			killed.close();
		}
	}

	/** A storage that has room for so many bytes more. */
	private static final class Storage implements SessionLog.Opener {
		private int room;

		@Override
		public OutputStream open(final File file) throws IOException {
			final OutputStream out = new FileOutputStream(file, true);
			return new OutputStream() {
				@Override
				public void write(final int b) throws IOException {
					write(new byte[] { (byte) b }, 0, 1);
				}

				@Override
				public void write(final byte[] bytes, final int offset, final int length) throws IOException {
					final int fits = Math.min(length, Storage.this.room);
					out.write(bytes, offset, fits);
					Storage.this.room -= fits;
					if (fits < length) {
						throw new IOException("No space left on device");
					}
				}

				@Override
				public void close() throws IOException {
					out.close();
				}
			};
		}
	}

	@Test
	void aFullStorageLeavesOutLinesAndTheLogGoesOnWhenThereIsRoom() throws IOException {
		final Storage storage = new Storage();
		storage.room = 100;
		final File file = this.folder.resolve("session-20260101-000000.log").toFile();
		try (SessionLog log = new SessionLog(file, "header\n".getBytes(StandardCharsets.UTF_8), storage)) {
			log.line("before");
			log.flush();
			storage.room = 3;
			for (int i = 0; i < 50; i++) {
				log.line("full " + i);
				log.flush();
			}
			storage.room = 1000;
			log.line("after");
			log.flush();
			log.line("and on");
		}
		assertEquals("header\nbefore\nful\n" + SessionLog.UNWRITTEN + "\nafter\nand on\n",
				read(file));
	}

	@Test
	void aLongSessionThatCannotGoOnKeepsItsLines() throws IOException {
		final Storage storage = new Storage();
		storage.room = Integer.MAX_VALUE;
		final File file = this.folder.resolve("session-20260101-000000.log").toFile();
		final byte[] block = new byte[1000];
		Arrays.fill(block, (byte) 'x');
		block[999] = '\n';
		try (SessionLog log = new SessionLog(file, "header\n".getBytes(StandardCharsets.UTF_8), storage)) {
			for (int i = 0; i < (SessionLog.SESSION_LIMIT / 1000); i++) {
				log.write(block, 0, block.length);
			}
			log.line("the newest");
			log.flush();
			storage.room = 0;
			log.write(block, 0, block.length);
			log.flush();
			assertTrue(file.length() > (SessionLog.SESSION_LIMIT / 4), "only " + file.length() + " bytes are left");
			storage.room = Integer.MAX_VALUE;
			log.line("later");
		}
		final String text = read(file);
		assertTrue(text.startsWith("header\n" + SessionLog.DROPPED));
		assertTrue(text.contains("the newest\n"));
		assertTrue(text.endsWith("later\n"));
	}

	@Test
	void turnedOffTheLogsAreDeletedAndNoneStart() throws IOException {
		assertTrue(SessionLog.isOn(logs()));
		try (SessionLog log = SessionLog.begin(logs(), START, UTC, "Header")) {
			log.line("x");
		}
		SessionLog.setOn(logs(), false);
		assertFalse(SessionLog.isOn(logs()));
		assertTrue(SessionLog.sessions(logs()).isEmpty());
		SessionLog.setOn(logs(), true);
		assertTrue(SessionLog.isOn(logs()));
		assertFalse(SessionLog.isSession("../session-1.log"));
		assertFalse(SessionLog.isSession("off"));
	}
}

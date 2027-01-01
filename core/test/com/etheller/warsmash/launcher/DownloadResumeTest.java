package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A download goes on from where it was after the connection was lost, and after the app was closed. */
class DownloadResumeTest {
	private static final long LIMIT = MapDownloads.MAX_CAMPAIGN_BYTES;

	@TempDir
	File temp;
	private File to;
	private Site site;

	/** A site that ends the connection after so many bytes of each answer. */
	private static final class Site implements AutoCloseable {
		final ServerSocket socket = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
		final List<Long> ranges = Collections.synchronizedList(new ArrayList<>());
		volatile byte[] body = new byte[400_000];
		volatile String version = "\"v1\"";
		volatile String name = "Story.w3n";
		volatile int sent = 150_000;
		volatile boolean knowsRanges = true;
		volatile boolean looksAtVersion = true;
		volatile int refuses;

		Site() throws IOException {
			new Random(5).nextBytes(this.body);
			final Thread thread = new Thread(() -> {
				while (!this.socket.isClosed()) {
					try (Socket connection = this.socket.accept()) {
						answer(connection);
					}
					catch (final IOException e) {
						// the launcher or the test hung up
					}
				}
			});
			thread.setDaemon(true);
			thread.start();
		}

		private void answer(final Socket connection) throws IOException {
			final BufferedReader in = new BufferedReader(
					new InputStreamReader(connection.getInputStream(), StandardCharsets.ISO_8859_1));
			long from = 0;
			String wanted = null;
			for (String line; ((line = in.readLine()) != null) && !line.isEmpty();) {
				final String lower = line.toLowerCase(Locale.ROOT);
				if (lower.startsWith("range: bytes=")) {
					from = Long.parseLong(line.substring("range: bytes=".length(), line.length() - 1));
				}
				else if (lower.startsWith("if-range: ")) {
					wanted = line.substring("if-range: ".length());
				}
			}
			this.ranges.add(from);
			final OutputStream out = connection.getOutputStream();
			if (this.refuses > 0) {
				out.write(("HTTP/1.1 " + this.refuses + " No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
						.getBytes(StandardCharsets.ISO_8859_1));
				return;
			}
			if (!this.knowsRanges || (this.looksAtVersion && (wanted != null) && !wanted.equals(this.version))) {
				from = 0;
			}
			final int length = this.body.length;
			out.write(((from > 0 ? "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes " + from + "-" + (length - 1) + "/"
					+ length : "HTTP/1.1 200 OK") + "\r\nContent-Length: " + (length - from)
					+ (this.version == null ? "" : "\r\nETag: " + this.version)
					+ "\r\nContent-Disposition: attachment; filename=\"" + this.name + "\"\r\nConnection: close\r\n\r\n")
							.getBytes(StandardCharsets.ISO_8859_1));
			out.write(this.body, (int) from, (int) Math.min(this.sent, length - from));
			out.flush();
		}

		@Override
		public void close() throws IOException {
			this.socket.close();
		}
	}

	@BeforeEach
	void open() throws IOException {
		this.site = new Site();
		this.to = new File(this.temp, "dl/download.part");
	}

	@AfterEach
	void close() throws IOException {
		this.site.close();
	}

	private String download() throws IOException {
		return MapDownloads.download("http://127.0.0.1:" + this.site.socket.getLocalPort() + "/a?token=secret", null,
				this.to, () -> false, null, LIMIT, 1);
	}

	/** The connection is lost for good after the first bytes, as when the app is closed or the phone leaves the net. */
	private void loseIt() {
		final int port = this.site.socket.getLocalPort();
		final int[] seen = new int[1];
		assertThrows(MapSources.Unavailable.class, () -> MapDownloads.download("http://127.0.0.1:" + port + "/a", null,
				this.to, () -> false, (done, total) -> {
					if (seen[0]++ == 0) {
						this.site.refuses = 503;
					}
				}, LIMIT, 1));
		this.site.refuses = 0;
		this.site.ranges.clear();
	}

	private void assertWhole() throws IOException {
		assertArrayEquals(this.site.body, Files.readAllBytes(this.to.toPath()));
		assertEquals(Collections.singletonList("download.part"), Arrays.asList(this.to.getParentFile().list()));
	}

	@Test
	void aLostConnectionIsTakenUpAgainByItself() throws IOException {
		final List<Long> told = new ArrayList<>();
		assertEquals("Story.w3n", MapDownloads.download("http://127.0.0.1:" + this.site.socket.getLocalPort() + "/a", null,
				this.to, () -> false, (done, total) -> {
					told.add(done);
					assertEquals(400_000, total);
				}, LIMIT, 1));
		assertEquals(Arrays.asList(0L, 150_000L, 300_000L), this.site.ranges);
		final List<Long> sorted = new ArrayList<>(told);
		Collections.sort(sorted);
		assertEquals(sorted, told, "The progress never goes back");
		assertWhole();
	}

	@Test
	void theNextDownloadOfTheFileGoesOnAfterTheAppWasClosed() throws IOException {
		loseIt();
		assertEquals(150_000, this.to.length());
		final String note = new String(Files.readAllBytes(new File(this.to.getPath() + ".from").toPath()),
				StandardCharsets.ISO_8859_1);
		assertFalse(note.contains("/a"), "The address is nobody's business: " + note);
		// The start of the app leaves it, and clears what the last one was unpacking.
		final File unpacking = new File(this.to.getParentFile(), "download.part.x.entry");
		Files.write(unpacking.toPath(), new byte[1]);
		MapDownloads.sweepDownloads(this.to);
		assertFalse(unpacking.exists());
		this.site.sent = 400_000;
		assertEquals("Story.w3n", download());
		assertEquals(Collections.singletonList(150_000L), this.site.ranges);
		assertWhole();
	}

	@Test
	void anotherFileOrVersionIsFetchedFromItsStart() throws IOException {
		for (int i = 0; i < 4; i++) {
			this.site.sent = 150_000;
			this.site.looksAtVersion = true;
			loseIt();
			this.site.sent = 1_000_000;
			this.site.body = Arrays.copyOf(this.site.body, i == 1 ? 390_000 : 400_000);
			this.site.body[0]++;
			// A site that looks at the version, and three that send the rest of whatever they have.
			this.site.looksAtVersion = i == 0;
			this.site.version = i == 1 ? null : i == 2 ? this.site.version : "\"v" + (i + 2) + "\"";
			this.site.name = "Story" + (i == 2 ? 2 : "") + ".w3n";
			download();
			assertWhole();
			this.site.version = "\"w" + i + "\"";
		}
	}

	@Test
	void withoutAVersionOrRangesNoPartIsKept() throws IOException {
		this.site.version = null;
		assertThrows(MapSources.Unavailable.class, this::download);
		assertEquals(0, this.to.getParentFile().list().length);
		assertEquals(1, this.site.ranges.size(), "Not fetched from the start again and again");
		// A site that names a version but always sends everything.
		this.site.version = "\"v1\"";
		loseIt();
		this.site.knowsRanges = false;
		this.site.sent = 1_000_000;
		download();
		assertWhole();
	}

	@Test
	void aConnectionThatStaysLostIsToldAsSuch() {
		loseIt();
		this.site.refuses = 503;
		final MapSources.Unavailable e = assertThrows(MapSources.Unavailable.class, this::download);
		assertEquals(MapSources.Why.NETWORK, e.why);
		assertEquals(1, this.site.ranges.size(), "Told at once when nothing came");
		this.site.refuses = 404;
		assertEquals(MapSources.Why.REFUSED, assertThrows(MapSources.Unavailable.class, this::download).why);
		assertEquals(150_000, this.to.length(), "Still there for a site that is back later");
	}

	@Test
	void aCancelWhileWaitingForTheConnectionLeavesNothing() {
		final boolean[] stop = new boolean[1];
		assertThrows(MapDownloads.Cancelled.class, () -> MapDownloads.download(
				"http://127.0.0.1:" + this.site.socket.getLocalPort() + "/a", null, this.to, () -> stop[0],
				(done, total) -> {
					this.site.refuses = 503;
					new Thread(() -> {
						try {
							Thread.sleep(300);
						}
						catch (final InterruptedException e) {
							return;
						}
						stop[0] = true;
					}).start();
				}, LIMIT, 60_000));
		assertEquals(0, this.to.getParentFile().list().length);
	}

	@Test
	void aPartNobodyWentOnWithIsClearedAtTheStart() throws IOException {
		loseIt();
		assertTrue(this.to.setLastModified(System.currentTimeMillis() - (8L * 24 * 60 * 60 * 1000)));
		MapDownloads.sweepDownloads(this.to);
		assertEquals(0, this.to.getParentFile().list().length);
		// One without a note could never be gone on with.
		Files.write(this.to.toPath(), new byte[10]);
		MapDownloads.sweepDownloads(this.to);
		assertEquals(0, this.to.getParentFile().list().length);
	}

	@Test
	void aFileLargerThanTheFreeSpaceIsToldBeforeItIsFetched() throws IOException {
		try (ServerSocket huge = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			final Thread thread = new Thread(() -> {
				try (Socket connection = huge.accept()) {
					connection.getInputStream().read(new byte[4096]);
					connection.getOutputStream().write(("HTTP/1.1 200 OK\r\nETag: \"a\"\r\nContent-Length: " + (1L << 60)
							+ "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
				}
				catch (final IOException e) {
					// the launcher hung up
				}
			});
			thread.setDaemon(true);
			thread.start();
			final CustomContent.ImportException e = assertThrows(CustomContent.ImportException.class,
					() -> MapDownloads.download("http://127.0.0.1:" + huge.getLocalPort() + "/a", null, this.to,
							() -> false, null, Long.MAX_VALUE, 1));
			assertEquals(CustomContent.Problem.NO_SPACE, e.problem);
			assertEquals(1L << 60, e.needed);
			assertTrue(e.free > 0);
			assertEquals(0, this.to.getParentFile().list().length);
		}
	}
}

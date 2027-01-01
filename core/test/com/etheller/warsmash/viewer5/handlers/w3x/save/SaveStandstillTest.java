package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.Deflater;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

class SaveStandstillTest {
	@Test
	void theGameDoesNotWaitForTheCompressionOfItsSave(@TempDir final Path folder) throws Exception {
		final StepBenchWorld world = new StepBenchWorld(100);
		for (int i = 0; i < 40; i++) {
			world.step();
		}
		final SavingViewer viewer = SavingViewer.of(world.game);
		final File file = folder.resolve("save.w3z").toFile();
		final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
		final long self = Thread.currentThread().getId();
		long waits = Long.MAX_VALUE;
		byte[] first = null;
		// The least of a few: handing a chunk over may meet the other thread at the queue's lock.
		for (int i = 0; i < 10; i++) {
			final long before = threads.getThreadInfo(self).getWaitedCount();
			viewer.saveTo(file);
			waits = Math.min(waits, threads.getThreadInfo(self).getWaitedCount() - before);
			SavingViewer.finishWriting();
			final byte[] written = Files.readAllBytes(file.toPath());
			assertTrue(written.length > 50000, "only " + written.length + " bytes");
			if (first == null) {
				first = written;
			}
			assertEquals(first.length, written.length);
		}
		assertEquals(0, waits);
	}

	@Test
	void theBodiesWaitInTheHeapOnlyWhenItHasTheRoom() {
		assertEquals(5, SavedObjectGraph.GzipPipe.chunksFor(0));
		assertEquals(5, SavedObjectGraph.GzipPipe.chunksFor(16L << 20));
		assertEquals(40, SavedObjectGraph.GzipPipe.chunksFor(160L << 20));
		assertEquals(128, SavedObjectGraph.GzipPipe.chunksFor(4096L << 20));
	}

	/** What the game waits for is compressed in the quickest way, and is the same save when it is read. */
	@Test
	void aSaveTheHeapHasNoRoomForIsCompressedQuickly() throws Exception {
		final ByteArrayOutputStream plain = new ByteArrayOutputStream();
		for (int i = 0; plain.size() < 3000000; i++) {
			plain.write(("unit " + ((i * 7919) % 10007) + " stands at " + (i % 97) + "\n").getBytes(StandardCharsets.US_ASCII));
		}
		final byte[] roomy = compressed(plain.toByteArray(), 64);
		final byte[] hurried = compressed(plain.toByteArray(), 2);
		assertArrayEquals(compressedAt(plain.toByteArray(), Deflater.DEFAULT_COMPRESSION), roomy);
		assertArrayEquals(compressedAt(plain.toByteArray(), Deflater.BEST_SPEED), hurried);
		assertArrayEquals(plain.toByteArray(), new GZIPInputStream(new ByteArrayInputStream(hurried)).readAllBytes());
	}

	private static byte[] compressed(final byte[] bytes, final int chunks) throws Exception {
		final SavedObjectGraph.Bytes streamed = new SavedObjectGraph.Bytes(1 << 18);
		final SavedObjectGraph.GzipPipe pipe = new SavedObjectGraph.GzipPipe(chunks);
		try {
			streamed.streamTo(pipe);
			for (int at = 0; at < bytes.length; at += 1000) {
				streamed.write(bytes, at, Math.min(1000, bytes.length - at));
			}
			streamed.finishStream();
			return pipe.finish().toByteArray();
		}
		finally {
			pipe.abort();
		}
	}

	private static byte[] compressedAt(final byte[] bytes, final int level) throws Exception {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (GZIPOutputStream packed = new GZIPOutputStream(out, 1 << 16) {
			{
				this.def.setLevel(level);
			}
		}) {
			packed.write(bytes);
		}
		return out.toByteArray();
	}
}

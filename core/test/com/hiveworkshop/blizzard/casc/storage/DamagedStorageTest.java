package com.hiveworkshop.blizzard.casc.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.hiveworkshop.blizzard.casc.Key;
import com.hiveworkshop.blizzard.casc.info.Info;
import com.hiveworkshop.blizzard.casc.nio.MalformedCASCStructureException;

/** Storages an update, a copy or a power loss left with files that are not whole, or with files of others. */
class DamagedStorageTest {
	private static final int BUCKETS = 16;
	private static final int FILES = 200;

	@TempDir
	Path data;
	private Path folder;
	/** Where each file is: its place and its stored size. */
	private final Map<Integer, long[]> places = new TreeMap<>();

	@BeforeEach
	void write() throws IOException {
		this.folder = Files.createDirectories(this.data.resolve("data"));
		final ByteBuffer store = ByteBuffer.allocate(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
		for (int file = 0; file < FILES; file++) {
			final byte[] key = key(file);
			final byte[] content = content(file);
			final int start = store.position();
			final int size = 30 + 8 + 1 + content.length;
			for (int i = 15; i >= 0; i--) {
				store.put(key[i]);
			}
			store.putInt(size).putShort((short) 0).putInt(0).putInt(0);
			store.put("BLTE".getBytes(StandardCharsets.US_ASCII)).putInt(0).put(content).put((byte) 0);
			this.places.put(file, new long[] { start, size });
		}
		Files.write(this.folder.resolve("data.000"), Arrays.copyOf(store.array(), store.position()));
		index(1, 0);
	}

	private static byte[] key(final int file) {
		final byte[] key = new byte[16];
		Arrays.fill(key, (byte) (file + 1));
		key[0] = (byte) (file * 7);
		key[1] = (byte) file;
		return key;
	}

	private static byte[] content(final int file) {
		return ("the file " + file).getBytes(StandardCharsets.US_ASCII);
	}

	/** Writes an index of every bucket, whose entries are a number of bytes off. */
	private void index(final int version, final long off) throws IOException {
		for (int bucket = 0; bucket < BUCKETS; bucket++) {
			final List<Integer> files = new ArrayList<>();
			for (final Integer file : this.places.keySet()) {
				if (Storage.getBucketIndex(key(file), 9) == bucket) {
					files.add(file);
				}
			}
			files.sort((a, b) -> ByteBuffer.wrap(unsigned(key(a))).compareTo(ByteBuffer.wrap(unsigned(key(b)))));
			final ByteBuffer index = ByteBuffer.allocate(40 + (files.size() * 18)).order(ByteOrder.LITTLE_ENDIAN);
			index.putInt(16).putInt(0).putShort((short) 7).put((byte) bucket).put((byte) 0).put((byte) 4).put((byte) 5)
					.put((byte) 9).put((byte) 30).putLong(1L << 30);
			index.position(32);
			index.putInt(files.size() * 18).putInt(0);
			for (final Integer file : files) {
				index.put(key(file), 0, 9);
				final long offset = this.places.get(file)[0] + off;
				index.put((byte) (offset >> 32));
				index.order(ByteOrder.BIG_ENDIAN).putInt((int) offset).order(ByteOrder.LITTLE_ENDIAN);
				index.putInt((int) this.places.get(file)[1]);
			}
			Files.write(name(bucket, version), index.array());
		}
	}

	private static byte[] unsigned(final byte[] key) {
		final byte[] flipped = Arrays.copyOf(key, 9);
		for (int i = 0; i < flipped.length; i++) {
			flipped[i] ^= (byte) 0x80;
		}
		return flipped;
	}

	private Path name(final int bucket, final int version) {
		return this.folder.resolve(String.format("%02x%08x.idx", bucket, version));
	}

	private void assertAllRead() throws IOException {
		try (Storage storage = new Storage(this.data, false, false)) {
			for (int file = 0; file < FILES; file++) {
				final ByteBuffer read = storage.getBanks(new Key(Arrays.copyOf(key(file), 9))).getBank(null);
				assertArrayEquals(content(file), Arrays.copyOf(read.array(), content(file).length), "file " + file);
			}
		}
	}

	@Test
	void aWholeStorageIsRead() throws IOException {
		assertAllRead();
	}

	@Test
	void aFileThatIsNoIndexDoesNotStopTheGame() throws IOException {
		for (final String name : new String[] { "a.idx", "._0000000001.idx", "0000000001 (1).idx", "backup of all.idx",
				"0000000002.idx.idx" }) {
			Files.write(this.folder.resolve(name), new byte[10]);
		}
		assertAllRead();
		assertEquals(Collections.emptyList(), Storage.missingDataFiles(this.data));
	}

	@Test
	void theIndexBeforeADamagedOneIsUsed() throws IOException {
		final byte[] whole = Files.readAllBytes(name(3, 1));
		for (final int length : new int[] { 0, 3, 8, 20, 24, 33, 40, 50, whole.length - 1 }) {
			Files.write(name(3, 2), Arrays.copyOf(whole, length));
			assertAllRead();
			assertEquals(Collections.emptyList(), Storage.missingDataFiles(this.data));
			Files.write(name(3, 2), Arrays.copyOf(Arrays.copyOf(whole, length), whole.length));
			assertAllRead();
		}
		Files.write(name(3, 2), new byte[1 << 16]);
		assertAllRead();
	}

	@Test
	void anIndexDamagedAnywhereIsReadOrRefused() throws IOException {
		final byte[] whole = Files.readAllBytes(name(3, 1));
		for (int at = 0; at < 60; at++) {
			for (final int value : new int[] { 0, 1, 0x7F, 0x80, 0xFF }) {
				final byte[] damaged = whole.clone();
				damaged[at] = (byte) value;
				Files.write(name(3, 1), damaged);
				try (Storage storage = new Storage(this.data, false, false)) {
					for (int file = 0; file < FILES; file++) {
						try {
							storage.getBanks(new Key(Arrays.copyOf(key(file), 9))).getBank(null);
						}
						catch (final IOException e) {
							// this file alone
						}
					}
				}
				catch (final IOException e) {
					// refused
				}
			}
		}
	}

	@Test
	void aFileThatTheNewestIndexHasPastTheEndIsReadWhereTheOneBeforeHasIt() throws IOException {
		index(2, 1 << 20);
		assertAllRead();
		index(2, 5L << 30);
		assertAllRead();
	}

	@Test
	void theNewestOfTwoIndexesIsUsedHoweverFarApartTheyAre() throws IOException {
		index(2, 1 << 20);
		for (int bucket = 0; bucket < BUCKETS; bucket++) {
			Files.move(name(bucket, 1), this.folder.resolve(String.format("%02xf0000000.idx", bucket)));
		}
		Files.delete(this.folder.resolve("data.000"));
		index(2, 5L << 30);
		assertEquals(Collections.singletonList("data.000"), Storage.missingDataFiles(this.data));
	}

	@Test
	void aMissingBucketIsRefused() throws IOException {
		Files.delete(name(5, 1));
		assertThrows(MalformedCASCStructureException.class, () -> new Storage(this.data, false, false));
	}

	@Test
	void anIndexThatNamesAHugeFileReservesNoMemoryForIt() throws IOException {
		this.places.get(7)[1] = Integer.MAX_VALUE - 8;
		index(1, 0);
		try (Storage storage = new Storage(this.data, false, false)) {
			assertThrows(EOFException.class, () -> storage.getBanks(new Key(Arrays.copyOf(key(7), 9))));
		}
	}

	@Test
	void aHeaderThatClaimsMillionsOfBlocksIsRefused() {
		final ByteBuffer header = ByteBuffer.allocate(64);
		header.put("BLTE".getBytes(StandardCharsets.US_ASCII)).putInt(36).putInt(0x0FFFFFFF);
		header.rewind();
		assertThrows(MalformedCASCStructureException.class, () -> BLTEContent.decodeContent(header));
	}

	@Test
	void theBuildsOfAnInstallMayHaveEmptyLinesAndFields() throws IOException {
		final Info info = new Info(ByteBuffer.wrap(("Branch!STRING:0|Active!DEC:1|Tags!STRING:0|Product!STRING:0\n"
				+ "eu|1|x|w3\n\nus|0||\n").getBytes(StandardCharsets.UTF_8)));
		assertEquals(2, info.getRecordCount());
		assertEquals("w3", info.getField(0, 3));
		assertEquals("", info.getField(1, 3));
	}
}

package mpq;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.NoSuchFileException;
import java.nio.file.FileSystemException;
import java.nio.file.AccessDeniedException;
import java.io.FileNotFoundException;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.datasources.MpqDataSourceDescriptor;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.TestArchive;

import mpq.DamagedArchiveTest.Plain;
import mpq.DamagedArchiveTest.Stored;

/** Archives as map protectors and broken downloads leave them: what is there reads, or the refusal names the archive. */
class UnusualArchivesTest {
	private static final int SECTOR = 512;

	private static ByteBuffer numbers(final byte[] bytes) {
		return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
	}

	private static MpqDataSource source(final byte[] archive) throws Exception {
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(archive);
		return new MpqDataSource(new MPQArchive(channel), channel);
	}

	private static void readsAll(final String what, final byte[] archive, final List<Stored> files) {
		final Map<String, Object> read = DamagedArchiveTest.readAll(archive, files);
		for (final Stored file : files) {
			if ((file.content != null) && !file.name.equals("many.txt")) {
				assertTrue(DamagedArchiveTest.same(file.content, read.getOrDefault(file.name, "no archive")),
						() -> what + ": " + file.name + " " + read.getOrDefault(file.name, read));
			}
		}
	}

	private static byte[] behind(final byte[] before, final int length, final byte[] archive) {
		final byte[] bytes = Arrays.copyOf(before, length + archive.length);
		System.arraycopy(archive, 0, bytes, length, archive.length);
		return bytes;
	}

	@Test
	void theVersionAndSizesOfAProtectedHeaderDoNotMatter() throws Exception {
		final List<Stored> files = DamagedArchiveTest.files();
		final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
		for (final int version : new int[] { 0, 1, 2, 3, 4, 0x1234, 0x7FFF, 0x8000, 0xFFFF }) {
			for (final int size : new int[] { 32, 0, -1, 0x200000 }) {
				final byte[] bytes = plain.encrypted(plain.bytes);
				numbers(bytes).putInt(4, size).putInt(8, size).putShort(12, (short) version);
				final Map<String, Object> read = DamagedArchiveTest.readAll(bytes, files);
				final Map<String, Object> usual = DamagedArchiveTest.readAll(plain.encrypted(plain.bytes), files);
				for (final String name : usual.keySet()) {
					assertTrue(DamagedArchiveTest.same(usual.get(name), read.getOrDefault(name, "no archive")),
							"version " + version + ", size " + size + ": " + name + " " + read.get(name));
				}
			}
		}
	}

	@Test
	void anArchiveBehindOtherBlocksIsFound() throws Exception {
		final List<Stored> files = DamagedArchiveTest.files();
		final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
		final byte[] archive = plain.encrypted(plain.bytes);
		for (final int blocks : new int[] { 0, 1, 2, 3, 127, 128, 129, 2000 }) {
			readsAll("empty blocks " + blocks, behind(new byte[0], blocks * 512, archive), files);
		}
	}

	/** A copy of the true header has tables that fit in the file, but there are none where it says. */
	@Test
	void aCopyOfTheHeaderAheadOfItIsPassedOver() throws Exception {
		final List<Stored> files = DamagedArchiveTest.files();
		final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
		final byte[] archive = plain.encrypted(plain.bytes);
		for (final int blocks : new int[] { 1, 2, 5 }) {
			final byte[] copies = new byte[blocks * 512];
			for (int i = 0; i < blocks; i++) {
				System.arraycopy(archive, 0, copies, i * 512, 32);
			}
			readsAll("copies " + blocks, behind(copies, copies.length, archive), files);
			final byte[] raised = archive.clone();
			numbers(raised).putInt(28, 0x7FFFFFF);
			for (int i = 0; i < blocks; i++) {
				System.arraycopy(raised, 0, copies, i * 512, 32);
			}
			readsAll("raised copies " + blocks, behind(copies, copies.length, raised), files);
		}
	}

	private static Stored checked(final int size, final boolean table, final int lastOffset) throws IOException {
		final byte[] content = DamagedArchiveTest.content(size);
		final Stored file = DamagedArchiveTest.packed("checked.bin", content, SECTOR,
				DamagedArchiveTest.COMPRESS | (table ? DamagedArchiveTest.SECTOR_CRC : 0), DamagedArchiveTest::deflated);
		if (table) {
			numbers(file.bytes).putInt(numbers(file.bytes).getInt(0) - 4, lastOffset);
		}
		return new Stored(file.name, content, file.bytes, size,
				DamagedArchiveTest.COMPRESS | DamagedArchiveTest.SECTOR_CRC, 0);
	}

	@Test
	void theChecksumsOfAFileMayBeMissingOrAnywhere() throws Exception {
		for (final Stored file : new Stored[] { checked(1100, false, 0), checked(1100, true, 0), checked(1100, true, -1),
				checked(1100, true, Integer.MAX_VALUE) }) {
			final List<Stored> files = Arrays.asList(file);
			final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
			readsAll("checksums", plain.encrypted(plain.bytes), files);
		}
	}

	@Test
	void aSectorPackedTwiceIsUnpackedTwice() throws Exception {
		final byte[] content = DamagedArchiveTest.content(1300);
		final List<Stored> files = new ArrayList<>();
		// the sector is deflated first, and what that gives packed again
		files.add(DamagedArchiveTest.packed("twice.bin", content, SECTOR, DamagedArchiveTest.COMPRESS, sector -> {
			final byte[] once = DamagedArchiveTest.deflated(sector);
			final byte[] twice = DamagedArchiveTest.bzipped(Arrays.copyOfRange(once, 1, once.length));
			twice[0] = 0x12;
			return twice;
		}));
		final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
		readsAll("twice", plain.encrypted(plain.bytes), files);
	}

	@Test
	void everyWayOfEncryptionReadsUnderEveryName() throws Exception {
		final byte[] content = DamagedArchiveTest.content(1300);
		final int encrypted = DamagedArchiveTest.COMPRESS | DamagedArchiveTest.ENCRYPTED;
		for (final int flags : new int[] { encrypted, encrypted | DamagedArchiveTest.FIX_KEY }) {
			final List<Stored> files = Arrays.asList(DamagedArchiveTest.packed("Folder\\secret.bin", content, SECTOR, flags,
					DamagedArchiveTest::deflated));
			final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
			final byte[] archive = plain.encrypted(plain.bytes);
			readsAll("encrypted", archive, files);
			assertArrayEquals(content, source(archive).read("FOLDER/Secret.BIN").array());
		}
	}

	@Test
	void aSectorTableThatRunsBackwardsAndFilesOfAnySizeRefuseThatFileAlone() throws Exception {
		final byte[] content = DamagedArchiveTest.content(1300);
		final Stored back = DamagedArchiveTest.packed("back.bin", content, SECTOR, DamagedArchiveTest.COMPRESS,
				DamagedArchiveTest::deflated);
		final int second = numbers(back.bytes).getInt(4);
		numbers(back.bytes).putInt(4, numbers(back.bytes).getInt(8)).putInt(8, second);
		final byte[] empty = new byte[0];
		final List<Stored> files = Arrays.asList(back, new Stored("empty.bin", empty, empty, 0, 0, 0),
				new Stored("huge.bin", null, content, -1, 0, 0),
				new Stored("big.bin", null, content, Integer.MAX_VALUE, DamagedArchiveTest.COMPRESS, 0),
				new Stored("emptyPacked.bin", empty, empty, 0, DamagedArchiveTest.COMPRESS, 0),
				new Stored("Folder\\Plain.bin", content, content, content.length, 0, 0));
		final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
		final byte[] archive = plain.encrypted(plain.bytes);
		final Map<String, Object> read = DamagedArchiveTest.readAll(archive, files);
		assertEquals("refused", read.get("back.bin"));
		assertEquals("refused", read.get("huge.bin"));
		assertEquals("refused", read.get("big.bin"));
		assertArrayEquals(empty, (byte[]) read.get("empty.bin"));
		assertArrayEquals(empty, (byte[]) read.get("emptyPacked.bin"));
		for (final String name : new String[] { "folder\\plain.bin", "FOLDER/PLAIN.BIN", "Folder/plain.Bin" }) {
			assertArrayEquals(content, source(archive).read(name).array());
		}
	}

	/** How many handles this process has on a file; -1 where the system does not tell. */
	/** A few kilobytes that unpack to more than a phone has are refused before memory is taken for them. */
	@Test
	void aFileThatUnpacksWithoutEndIsRefusedAlone() throws Exception {
		final int size = 256 << 20;
		final byte[] sector = DamagedArchiveTest.bzipped(new byte[1 << 20]);
		final int sectors = size >> 20;
		final ByteBuffer stored = ByteBuffer.allocate((4 * (sectors + 1)) + (sectors * sector.length))
				.order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i <= sectors; i++) {
			stored.putInt((4 * (sectors + 1)) + (i * sector.length));
		}
		for (int i = 0; i < sectors; i++) {
			stored.put(sector);
		}
		final Stored plain = DamagedArchiveTest.packed("war3map.j", DamagedArchiveTest.content(5000), 1 << 20,
				DamagedArchiveTest.COMPRESS, DamagedArchiveTest::deflated);
		final List<Stored> files = Arrays.asList(
				new Stored("bomb.blp", null, stored.array(), size, DamagedArchiveTest.COMPRESS, 0),
				new Stored("(listfile)", null, stored.array(), size, DamagedArchiveTest.COMPRESS, 0), plain);
		final DamagedArchiveTest.Plain archive = DamagedArchiveTest.archive(files, 0, 11);
		final MpqDataSource source = source(archive.encrypted(archive.bytes));
		assertThrows(IOException.class, () -> source.getResourceAsStream("bomb.blp"));
		assertThrows(IOException.class, () -> source.read("bomb.blp"));
		assertTrue(source.getListfile().isEmpty());
		assertArrayEquals(plain.content, source.read("war3map.j").array());
	}

	@Test
	void filesUnpackedByAnEarlierStartAreCleared() throws Exception {
		final File folder = new File(System.getProperty("java.io.tmpdir"), "RMSExtract/unusual");
		folder.mkdirs();
		final long day = 24 * 3600 * 1000L;
		final long[] ages = { 2 * day, -2 * day, day / 2 };
		for (int i = 0; i < ages.length; i++) {
			final File left = new File(folder, "left" + i + ".mp3");
			Files.write(left.toPath(), new byte[] { 1 });
			assertTrue(left.setLastModified(System.currentTimeMillis() - ages[i]));
		}
		final Stored song = whole("unusual\\song.mp3", DamagedArchiveTest.content(3000));
		final DamagedArchiveTest.Plain archive = DamagedArchiveTest.archive(Arrays.asList(song), 0, 3);
		final File unpacked = source(archive.encrypted(archive.bytes)).getFile("unusual\\song.mp3");
		assertArrayEquals(song.content, Files.readAllBytes(unpacked.toPath()));
		final String[] there = folder.list();
		Arrays.sort(there);
		assertEquals(Arrays.asList("left2.mp3", "song.mp3"), Arrays.asList(there));
		new File(folder, "left2.mp3").delete();
	}

	private static int handles(final Path file) throws IOException {
		final Path all = Paths.get("/proc/self/fd");
		if (!Files.isDirectory(all)) {
			return -1;
		}
		int count = 0;
		try (DirectoryStream<Path> open = Files.newDirectoryStream(all)) {
			for (final Path handle : open) {
				try {
					count += Files.readSymbolicLink(handle).equals(file.toRealPath()) ? 1 : 0;
				}
				catch (final IOException e) {
					// closed in the meantime
				}
			}
		}
		return count;
	}

	/** Counts what is read of a file of zeros behind some bytes. */
	private static final class Counted extends SeekableInMemoryByteChannel {
		private long read;

		Counted(final byte[] bytes) {
			super(bytes);
		}

		@Override
		public int read(final ByteBuffer buffer) throws IOException {
			final int count = super.read(buffer);
			this.read += Math.max(0, count);
			return count;
		}
	}

	/** A map of hundreds of megabytes that came only in part must not hold up the list of maps for minutes. */
	@Test
	void halfADownloadIsSearchedForItsArchiveOnce() throws Exception {
		final Counted half = new Counted(Arrays.copyOf(
				TestArchive.archive(Collections.singletonMap("war3mapImported\\film.mpq", new byte[4 << 20])), 2 << 20));
		new MPQArchive(half);
		assertTrue(half.read < (half.size() + (half.size() / 4)), half.read + " bytes read of " + half.size());
	}

	@Test
	void aLargeFileThatIsNoArchiveIsNotReadToItsEnd() {
		final Counted film = new Counted(new byte[64 << 20]);
		assertThrows(MPQException.class, () -> new MPQArchive(film));
		assertTrue(film.read <= ((16 << 20) + (1 << 16)), film.read + " bytes read of " + film.size());
	}

	private interface Opening {
		void open() throws Exception;
	}

	@Test
	void aFileThatIsNoArchiveIsRefusedByNameAndNotKeptOpen(@TempDir final Path folder) throws Exception {
		final byte[] noTables = DamagedArchiveTest.archive(DamagedArchiveTest.files(), 0, 0).bytes.clone();
		numbers(noTables).putInt(24, 3).putInt(16, Integer.MAX_VALUE);
		final byte[] archive;
		{
			final Plain plain = DamagedArchiveTest.archive(DamagedArchiveTest.files(), 0, 0);
			archive = plain.encrypted(plain.bytes);
		}
		int number = 0;
		for (final byte[] content : new byte[][] { new byte[0], "no map".getBytes(StandardCharsets.UTF_8),
				new byte[5000], noTables, Arrays.copyOf(archive, 20) }) {
			final String name = "Broken" + number++;
			final Path map = Files.write(folder.resolve(name + ".w3x"), content);
			final Path campaign = Files.write(folder.resolve(name + ".w3n"), content);
			final FolderDataSource data = new FolderDataSource(folder);
			final Opening descriptor = () -> new MpqDataSourceDescriptor(map.toString()).createDataSource();
			for (final Opening opening : new Opening[] { () -> new War3Map(data, name + ".w3x"),
					() -> new War3Map(data, name + ".w3x", true), () -> new War3Map(data, map.toFile()),
					descriptor,
					() -> War3Campaign.open(campaign.toFile()) }) {
				final Exception refusal = assertThrows(Exception.class, opening::open);
				// the menu shows the deepest cause of a failure
				final String shown = opening == descriptor ? refusal.getMessage() : GameResult.describeFailure(refusal);
				assertTrue(shown.contains(name), shown);
			}
			assertTrue(handles(map) <= 0, name);
			assertTrue(handles(campaign) <= 0, name);
			Files.delete(map);
			Files.delete(campaign);
		}
	}

	@Test
	void aFileThatCannotBeReadIsNamedOnceWithTheReason(@TempDir final Path folder) throws Exception {
		final String path = "Maps\\Arena.w3x";
		final String[] shown = { "access to the file was denied", "the file is not there any more",
				"another program is using the file", "there is not enough free space",
				"access to the file was denied", "the file cannot be read", "Too many open files" };
		final IOException[] failures = { new AccessDeniedException(path), new NoSuchFileException(path),
				new FileSystemException(path, null,
						"The process cannot access the file because it is being used by another process"),
				new IOException("No space left on device"), new FileNotFoundException(path + " (Permission denied)"),
				new IOException(), new FileSystemException(path, null, "Too many open files") };
		for (int i = 0; i < failures.length; i++) {
			final IOException failure = failures[i];
			final FolderDataSource data = new FolderDataSource(folder) {
				@Override
				public ByteBuffer read(final String file) throws IOException {
					throw failure;
				}
			};
			final Exception refusal = assertThrows(RuntimeException.class, () -> new War3Map(data, path));
			assertEquals("Arena.w3x cannot be opened: " + shown[i] + (failure == failures[6] ? "" : "."),
					GameResult.describeFailure(refusal));
		}
		final Exception campaign = assertThrows(IOException.class,
				() -> War3Campaign.open(folder.resolve("Tale.w3n").toFile()));
		assertEquals("Tale.w3n cannot be opened: the file is not there any more.", GameResult.describeFailure(campaign));
		final String archiveFile = folder.resolve("Data.mpq").toString();
		final Exception archive = assertThrows(RuntimeException.class,
				() -> new MpqDataSourceDescriptor(archiveFile).createDataSource());
		assertEquals(archiveFile + ": NoSuchFileException", archive.getMessage());
	}

	@Test
	void aMapThatIsClosedIsNotKeptOpen(@TempDir final Path folder) throws Exception {
		final Plain plain = DamagedArchiveTest.archive(DamagedArchiveTest.files(), 0, 0);
		final Path file = Files.write(folder.resolve("map.w3x"), plain.encrypted(plain.bytes));
		final War3Map map = new War3Map(new FolderDataSource(folder), "map.w3x", true);
		assertTrue(handles(file) != 0);
		assertNull(map.getResourceAsStream("none.txt"));
		map.getResourceAsStream("zip.bin").close();
		map.close();
		assertTrue(handles(file) <= 0);
		Files.delete(file);
	}

	private static Stored whole(final String name, final byte[] content) {
		return new Stored(name, content, content, content.length, 0, 0);
	}

	@Test
	void theMapsOfACampaignAreReadByTwoThreadsAndABrokenOneIsNamed(@TempDir final Path folder) throws Exception {
		final List<Stored> files = DamagedArchiveTest.files();
		final Plain plain = DamagedArchiveTest.archive(files, 0, 0);
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write("Tale".getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4 + 8 + 2 + 4 + 1 + 16 + 4 + 4 + 4 + 4]);
		final Plain tale = DamagedArchiveTest.archive(Arrays.asList(whole("war3campaign.w3f", info.toByteArray()),
				whole("One.w3x", plain.encrypted(plain.bytes)), whole("Two.w3x", new byte[3000])), 0, 3);
		final Path file = Files.write(folder.resolve("Tale.w3n"), tale.encrypted(tale.bytes));
		War3Campaign.play(file.toFile());
		try {
			final FolderDataSource data = new FolderDataSource(folder);
			final War3Map map = new War3Map(data, "One.w3x");
			final Callable<Void> reading = () -> {
				for (int round = 0; round < 50; round++) {
					for (final Stored stored : files) {
						if ((stored.content != null) && !stored.name.equals("many.txt")) {
							assertArrayEquals(stored.content, map.read(stored.name).array(), stored.name);
						}
					}
				}
				return null;
			};
			final ExecutorService threads = Executors.newFixedThreadPool(2);
			try {
				for (final Future<Void> done : threads.invokeAll(Arrays.asList(reading, reading))) {
					done.get();
				}
			}
			finally {
				threads.shutdownNow();
			}
			map.close();
			final Exception refusal = assertThrows(RuntimeException.class, () -> new War3Map(data, "Two.w3x"));
			assertTrue(GameResult.describeFailure(refusal).contains("Two.w3x"), GameResult.describeFailure(refusal));
		}
		finally {
			War3Campaign.stopPlaying();
		}
		assertTrue(handles(file) <= 0);
		Files.delete(file);
	}
}

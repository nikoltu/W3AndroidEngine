package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The same rules for every kind of archive a map can come in. */
class MapArchiveTest {
	private static final String[] KINDS = { ".zip", ".7z" };

	@TempDir
	File temp;
	private File root;
	private File downloads;

	@BeforeEach
	void folders() {
		this.root = new File(this.temp, "content");
		this.downloads = new File(this.temp, "download");
		assertTrue(this.root.mkdirs() && this.downloads.mkdirs());
	}

	private static byte[] bytes(final Object content) {
		return content instanceof byte[] ? (byte[]) content : ((String) content).getBytes(StandardCharsets.UTF_8);
	}

	/** An archive of the kind, given as names and contents by turns. */
	private File archive(final String kind, final Object... entries) throws IOException {
		final File file = new File(this.downloads, "pack" + kind);
		Files.deleteIfExists(file.toPath());
		if (kind.equals(".zip")) {
			try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
				for (int i = 0; i < entries.length; i += 2) {
					out.putNextEntry(new ZipEntry((String) entries[i]));
					out.write(bytes(entries[i + 1]));
					out.closeEntry();
				}
			}
			return file;
		}
		return sevenZip(file, SevenZMethod.LZMA2, entries);
	}

	private static File sevenZip(final File file, final SevenZMethod method, final Object... entries) throws IOException {
		try (SevenZOutputFile out = new SevenZOutputFile(file)) {
			out.setContentCompression(method);
			write(out, entries);
		}
		return file;
	}

	private static void write(final SevenZOutputFile out, final Object... entries) throws IOException {
		for (int i = 0; i < entries.length; i += 2) {
			final SevenZArchiveEntry entry = new SevenZArchiveEntry();
			entry.setName((String) entries[i]);
			out.putArchiveEntry(entry);
			out.write(bytes(entries[i + 1]));
			out.closeArchiveEntry();
		}
	}

	private List<String> install(final File file) throws IOException {
		return MapDownloads.install(this.root, file, file.getName()).stream().map(MapDownloads.Installed::name)
				.collect(Collectors.toList());
	}

	private CustomContent.Problem refused(final File file) {
		return assertThrows(CustomContent.ImportException.class, () -> install(file)).problem;
	}

	/** Every file there is but the archive itself, by its path. */
	private List<String> left() throws IOException {
		try (Stream<java.nio.file.Path> files = Files.walk(this.temp.toPath())) {
			return files.filter(Files::isRegularFile).map(file -> this.temp.toPath().relativize(file).toString())
					.filter(name -> !name.matches("download.pack\\.\\w+")).sorted().collect(Collectors.toList());
		}
	}

	private void assertNothingLeft() throws IOException {
		assertEquals(Collections.emptyList(), left());
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void severalMapsOfOneArchiveAreAllInstalled(final String kind) throws IOException {
		final byte[] sound = new byte[300_000];
		new Random(1).nextBytes(sound);
		final List<String> made = install(archive(kind, "readme.txt", "read me", "One.w3x/war3map.w3i",
				MapDownloadsTest.information(), "One.w3x/war3mapImported/a.mp3", sound, "One.w3x/empty.txt", "",
				"maps/Two.w3m/war3map.w3i", MapDownloadsTest.information(), "maps\\Three.w3x\\war3map.w3i",
				MapDownloadsTest.information()));
		Collections.sort(made);
		assertEquals(Arrays.asList("One.w3x", "Three.w3x", "Two.w3m"), made);
		final File one = new File(this.root, CustomContent.DOWNLOAD_FOLDER + "/One.w3x");
		assertArrayEquals(sound, Files.readAllBytes(new File(one, "war3mapImported/a.mp3").toPath()));
		assertEquals(0, new File(one, "empty.txt").length());
		assertEquals(5, left().size(), left().toString());
	}

	@ParameterizedTest
	@EnumSource(value = SevenZMethod.class, names = { "COPY", "LZMA", "LZMA2", "BZIP2", "DEFLATE" })
	void aSevenZipOfEveryUsualMethodIsRead(final SevenZMethod method) throws IOException {
		assertEquals(Collections.singletonList("A.w3x"), install(sevenZip(new File(this.downloads, "pack.7z"), method,
				"A.w3x/war3map.w3i", MapDownloadsTest.information())));
	}

	@Test
	void anArchiveIsToldByItsBytesAndNotByItsName() throws IOException {
		final File seven = archive(".7z", "A.w3x/war3map.w3i", MapDownloadsTest.information());
		assertEquals("Map.7z", MapDownloads.typedName(seven, "Map"));
		final File misnamed = new File(this.downloads, "pack.zip");
		assertTrue(seven.renameTo(misnamed));
		assertEquals(Collections.singletonList("A.w3x"), install(misnamed));
		final File rar = new File(this.temp, "Unnamed");
		Files.write(rar.toPath(), new byte[] { 'R', 'a', 'r', '!', 0x1A, 7, 1, 0, 0, 0 });
		assertEquals("Unnamed.rar", MapDownloads.typedName(rar, "Unnamed"));
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(rar));
		Files.copy(rar.toPath(), misnamed.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(misnamed));
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void noPathOfAnArchiveLeadsOutOfTheFolder(final String kind) throws IOException {
		for (final String path : new String[] { "../x", "a/../../../../x", "/x", "..\\..\\x", "C:/../x/../.." }) {
			assertEquals(CustomContent.Problem.UNREADABLE,
					refused(archive(kind, "A.w3x/war3map.w3i", MapDownloadsTest.information(), "A.w3x/" + path, "x")), path);
			assertNothingLeft();
		}
		refused(archive(kind, "../../escaped.w3x", "no map", "/abs/evil.w3x", "no map"));
		assertNothingLeft();
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void anArchiveInsideAnArchiveIsNotOpened(final String kind) throws IOException {
		for (final String inside : KINDS) {
			final byte[] inner = Files
					.readAllBytes(archive(inside, "A.w3x/war3map.w3i", MapDownloadsTest.information()).toPath());
			assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(archive(kind, "inner" + inside, inner)));
			assertNothingLeft();
			// What lies beside it is installed all the same.
			assertEquals(Collections.singletonList("B.w3x"), install(archive(kind, "inner" + inside, inner,
					"B.w3x/war3map.w3i", MapDownloadsTest.information())));
			assertTrue(CustomContent.deleteMap(new File(this.root, CustomContent.DOWNLOAD_FOLDER + "/B.w3x")));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void anArchiveOfTooManyFilesIsRefused(final String kind) throws IOException {
		final List<Object> entries = new ArrayList<>(
				Arrays.asList("A.w3x/war3map.w3i", MapDownloadsTest.information()));
		while (entries.size() < (2 * MapArchive.MAX_FILES)) {
			entries.add("A.w3x/" + entries.size());
			entries.add("");
		}
		assertEquals(Collections.singletonList("A.w3x"), install(archive(kind, entries.toArray())));
		assertTrue(CustomContent.deleteMap(new File(this.root, CustomContent.DOWNLOAD_FOLDER + "/A.w3x")));
		entries.add("one more.txt");
		entries.add("");
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(archive(kind, entries.toArray())));
		assertNothingLeft();
	}

	/** Also when the file that swells is one that is not taken out: it has to be unpacked to get past it. */
	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void anArchiveThatSwellsBeyondReasonIsRefused(final String kind) throws IOException {
		final byte[] zeros = new byte[(int) MapArchive.RATIO_FREE_BYTES + 1];
		for (final String name : new String[] { "A.w3x/war3map.wpm", "big.txt" }) {
			assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(archive(kind, name, zeros,
					"A.w3x/war3map.w3i", MapDownloadsTest.information())), name);
			assertNothingLeft();
		}
		assertEquals(1, install(archive(kind, "A.w3x/war3map.wpm", new byte[1 << 20], "A.w3x/war3map.w3i",
				MapDownloadsTest.information())).size(), "A small file of zeros harms nobody");
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void theWholeSizeIsLimited(final String kind) throws IOException {
		final File file = archive(kind, "A.w3x/war3map.w3i", MapDownloadsTest.information(), "A.w3x/war3map.j",
				new byte[100_000]);
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(this.root, file, file.getName(), 100_000, () -> false)).problem);
		assertNothingLeft();
		assertEquals(1, MapDownloads.install(this.root, file, file.getName(), 200_000, () -> false).size());
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void aCancelWhileUnpackingLeavesNothing(final String kind) throws IOException {
		final byte[] sound = new byte[1 << 20];
		new Random(1).nextBytes(sound);
		final File file = archive(kind, "A.w3x/war3map.w3i", MapDownloadsTest.information(), "A.w3x/a.mp3", sound,
				"B.w3x", sound);
		for (final int after : new int[] { 0, 1, 10, 40 }) {
			final int[] asked = new int[1];
			assertThrows(MapDownloads.Cancelled.class,
					() -> MapDownloads.install(this.root, file, file.getName(), () -> asked[0]++ >= after));
			assertNothingLeft();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { ".zip", ".7z" })
	void anArchiveThatWasCutOffOrDamagedChangesNothing(final String kind) throws IOException {
		final byte[] sound = new byte[100_000];
		new Random(1).nextBytes(sound);
		final File file = archive(kind, "A.w3x/war3map.w3i", MapDownloadsTest.information(), "A.w3x/a.mp3", sound);
		final byte[] whole = Files.readAllBytes(file.toPath());
		for (final int length : new int[] { 7, 40, 50_000, whole.length - 1 }) {
			Files.write(file.toPath(), Arrays.copyOf(whole, length));
			assertEquals(CustomContent.Problem.UNREADABLE, refused(file), "cut to " + length);
			assertNothingLeft();
		}
		final byte[] damaged = whole.clone();
		damaged[60_000] ^= 0x55;
		Files.write(file.toPath(), damaged);
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(file));
		assertNothingLeft();
	}

	@Test
	void anArchiveWithAPasswordIsToldAsOneThatCannotBeOpened() throws IOException {
		final File seven = new File(this.downloads, "pack.7z");
		try (SevenZOutputFile out = new SevenZOutputFile(seven, "secret".toCharArray())) {
			write(out, "A.w3x/war3map.w3i", MapDownloadsTest.information());
		}
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(seven));
		final File zip = archive(".zip", "A.w3x/war3map.w3i", MapDownloadsTest.information());
		final byte[] bytes = Files.readAllBytes(zip.toPath());
		for (int i = 0; i < (bytes.length - 10); i++) {
			// The mark of a locked file in its own head and in the directory.
			if ((bytes[i] == 'P') && (bytes[i + 1] == 'K') && ((bytes[i + 2] == 3) || (bytes[i + 2] == 1))) {
				bytes[i + (bytes[i + 2] == 3 ? 6 : 8)] |= 1;
			}
		}
		Files.write(zip.toPath(), bytes);
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(zip));
		assertNothingLeft();
	}

	/** The start of a 7z can state any dictionary and any directory; neither is made room for. */
	@Test
	void anArchiveThatWantsMoreMemoryThanThereIsIsRefused() throws IOException {
		final File file = new File(this.downloads, "pack.7z");
		try (SevenZOutputFile out = new SevenZOutputFile(file)) {
			out.setContentMethods(Collections.singletonList(new SevenZMethodConfiguration(SevenZMethod.LZMA2, 8 << 20)));
			write(out, "A.w3x/war3map.w3i", MapDownloadsTest.information());
		}
		final byte[] bytes = Files.readAllBytes(file.toPath());
		int found = 0;
		for (int i = 32; i < (bytes.length - 2); i++) {
			// The coder: its id of one byte with a property of one byte, which is the size of the dictionary.
			if ((bytes[i] == 0x21) && (bytes[i + 1] == 0x21) && (bytes[i + 2] == 1) && (bytes[i + 3] == 22)) {
				bytes[i + 3] = 37; // 1.5 GB
				found++;
			}
		}
		assertEquals(1, found);
		final java.util.zip.CRC32 sum = new java.util.zip.CRC32();
		final java.nio.ByteBuffer start = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
		sum.update(bytes, 32 + (int) start.getLong(12), (int) start.getLong(20));
		start.putInt(28, (int) sum.getValue());
		sum.reset();
		sum.update(bytes, 12, 20);
		start.putInt(8, (int) sum.getValue());
		Files.write(file.toPath(), bytes);
		assertEquals(CustomContent.Problem.UNSUPPORTED_ARCHIVE, refused(file));

		start.putLong(20, 1L << 30);
		sum.reset();
		sum.update(bytes, 12, 20);
		start.putInt(8, (int) sum.getValue());
		Files.write(file.toPath(), bytes);
		try (RandomAccessFile large = new RandomAccessFile(file, "rw")) {
			large.setLength((2L << 30) - 1);
		}
		// Refused for what the start says, before any of the directory is read.
		assertTrue(assertThrows(CustomContent.ImportException.class, () -> install(file)).getCause().getMessage()
				.startsWith("A directory of 1073741824"));
		assertNothingLeft();
	}

	/** An app that was closed while it unpacked leaves the files it had; the next archive, whatever its name, clears them. */
	@Test
	void whatAStoppedProcessLeftIsCleared() throws IOException {
		final File old = new File(this.downloads, "other.7z." + UUID.randomUUID() + ".entry");
		final File fresh = new File(this.downloads, "other.7z." + UUID.randomUUID() + ".entry");
		final File own = new File(this.downloads, "mine.entry");
		for (final File file : new File[] { old, fresh, own }) {
			Files.write(file.toPath(), new byte[10]);
			assertTrue(file.setLastModified(System.currentTimeMillis() - (file == fresh ? 0 : 3L * 24 * 60 * 60 * 1000)));
		}
		install(archive(".7z", "A.w3x/war3map.w3i", MapDownloadsTest.information()));
		assertFalse(old.exists());
		assertTrue(fresh.exists(), "Another launcher may be writing it");
		assertTrue(own.exists(), "Not one of ours");
	}
}

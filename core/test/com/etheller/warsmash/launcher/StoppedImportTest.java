package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FilenameFilter;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.util.ProgramLockTest;

/** An import that ends in the middle leaves the old data or the new, whole, and nothing beside it. */
public class StoppedImportTest {
	private static final int SET_FILES = 3000;

	@TempDir
	File temp;

	/** Another program that imports a package: it says when it has begun and goes on until it is done or killed. */
	public static void main(final String[] arguments) throws Exception {
		try (DataPackage dataPackage = DataPackage.open(new File(arguments[0]))) {
			dataPackage.importInto(new File(arguments[1]), (bytes, total, files, count) -> {
				if (files == 1) {
					System.out.println("begun");
				}
				if ((files == 1) && "wait".equals(arguments[2])) {
					try {
						Thread.sleep(60_000);
					}
					catch (final InterruptedException e) {
						throw new IllegalStateException(e);
					}
				}
			}, () -> false);
		}
	}

	private File target() {
		return new File(this.temp, "data");
	}

	private static Map<String, String> classic(final String version, final int more) {
		final Map<String, String> files = new LinkedHashMap<>();
		files.put("ui/WorldEditGameStrings.txt", "[WorldEditStrings]\n");
		files.put("units/UnitData.slk", "ID;PWXL;N;E " + version + "\n");
		for (int i = 0; i < more; i++) {
			files.put("units/f" + (i % 20) + "/a" + i + ".mdx", version + i);
		}
		files.put(DataPackage.MARKER, "tool=T\ngameVersion=" + version + "\nentries=" + (files.size() + 1) + "\n");
		return files;
	}

	/** Half of the set's files replace one that is there and half are new. */
	private static Map<String, String> set(final String content, final int count) {
		final Map<String, String> files = new LinkedHashMap<>();
		for (int i = 0; i < count; i++) {
			files.put("_de.w3mod/f" + (i % 20) + "/a" + i + ".blp", content + i);
		}
		return files;
	}

	private File zip(final String name, final Map<String, String> files) throws IOException {
		final File zip = new File(this.temp, name);
		try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
			for (final Map.Entry<String, String> file : files.entrySet()) {
				out.putNextEntry(new ZipEntry(file.getKey()));
				out.write(file.getValue().getBytes(StandardCharsets.UTF_8));
				out.closeEntry();
			}
		}
		return zip;
	}

	private void importZip(final File zip) throws IOException {
		try (DataPackage dataPackage = DataPackage.open(zip)) {
			dataPackage.importInto(target(), (bytes, total, files, count) -> {
			}, () -> false);
		}
	}

	/** Imports a package that can go on later, and stops it once so many of its files are there. */
	private void stopAfter(final File zip, final int stopAt) throws IOException {
		try (DataPackage dataPackage = DataPackage.open(zip)) {
			dataPackage.noteResumable(target(), zip.getName(), zip.getPath());
			final int[] done = new int[1];
			assertEquals(DataPackage.Problem.STOPPED, assertThrows(DataPackage.ImportException.class,
					() -> dataPackage.importInto(target(), (bytes, total, files, count) -> done[0] = files,
							() -> false, () -> done[0] >= stopAt)).problem);
		}
	}

	private static long unpacked(final File folder) throws IOException {
		return folder.isDirectory() ? contents(folder).size() : 0;
	}

	@Test
	void aStoppedImportGoesOnWithWhatItHasUnpacked() throws IOException {
		final File staging = new File(this.temp, "data.import-unpacking");
		importZip(zip("one.zip", classic("1", 10)));
		final Map<String, String> before = contents(target());
		final File two = zip("two.zip", classic("2", 400));
		stopAfter(two, 300);
		assertEquals(before, contents(target()));
		assertTrue(unpacked(staging) >= 300);

		// the next start of the launcher
		DataPackage.recover(target());
		final DataPackage.Stopped stopped = DataPackage.stoppedImport(target());
		assertEquals("two.zip", stopped.name);
		assertEquals(two.getPath(), stopped.source);
		// a file the power loss left without its bytes, and one that is the import's own
		final File broken = new File(staging, "units/f0/a0.mdx");
		Files.write(broken.toPath(), new byte[(int) broken.length()]);
		final File whole = new File(staging, "units/f1/a1.mdx");
		assertTrue(whole.setLastModified(1_000_000_000_000L));
		try (DataPackage dataPackage = DataPackage.open(new File(stopped.source))) {
			dataPackage.noteResumable(target(), stopped.name, stopped.source);
			dataPackage.importInto(target(), (bytes, total, files, count) -> {
			}, () -> false, () -> false);
		}
		assertEquals(1_000_000_000_000L, new File(target(), "units/f1/a1.mdx").lastModified(), "it was unpacked again");
		assertEquals(classic("2", 400), new LinkedHashMap<>(contents(target())));
		assertNull(DataPackage.stoppedImport(target()));
		assertFalse(staging.exists());
	}

	@Test
	void anotherPackageDoesNotGoOnWithTheFilesOfAStoppedOne() throws IOException {
		stopAfter(zip("one.zip", classic("1", 400)), 300);
		final File two = zip("two.zip", classic("2", 5));
		importZip(two);
		assertEquals(classic("2", 5), new LinkedHashMap<>(contents(target())));
		assertFalse(new File(this.temp, "data.import-unpacking").exists());
	}

	@Test
	void aStoppedGraphicsSetGoesOnToo() throws IOException {
		importZip(zip("one.zip", classic("1", 10)));
		final File set = zip("set.zip", set("new", 200));
		stopAfter(set, 150);
		DataPackage.recover(target());
		assertTrue(unpacked(new File(this.temp, "data.import-unpacking")) >= 150);
		try (DataPackage dataPackage = DataPackage.open(set)) {
			dataPackage.noteResumable(target(), "set.zip", set.getPath());
			dataPackage.importInto(target(), (bytes, total, files, count) -> {
			}, () -> false, () -> false);
		}
		final Map<String, String> expected = new TreeMap<>(classic("1", 10));
		expected.putAll(set("new", 200));
		assertEquals(expected, contents(target()));
	}

	@Test
	void aCancelledImportLeavesNothingToGoOnWith() throws IOException {
		final File one = zip("one.zip", classic("1", 50));
		try (DataPackage dataPackage = DataPackage.open(one)) {
			dataPackage.noteResumable(target(), "one.zip", one.getPath());
			assertThrows(DataPackage.ImportException.class,
					() -> dataPackage.importInto(target(), (bytes, total, files, count) -> {
					}, () -> true, () -> true));
		}
		assertFalse(new File(this.temp, "data.import-unpacking").exists());
	}

	private DataPackage.Problem problem(final File zip) {
		return assertThrows(DataPackage.ImportException.class, () -> importZip(zip)).problem;
	}

	/** Every file below a folder with what it holds. */
	private static Map<String, String> contents(final File folder) throws IOException {
		final Map<String, String> found = new TreeMap<>();
		collect(folder, "", found);
		return found;
	}

	private static void collect(final File folder, final String prefix, final Map<String, String> found)
			throws IOException {
		final File[] children = folder.listFiles();
		if (children != null) {
			for (final File child : children) {
				if (child.isDirectory()) {
					collect(child, prefix + child.getName() + "/", found);
				}
				else if (child.getName().endsWith(".lock")) {
					// Windows lets nobody read a file that is locked.
					found.put(prefix + child.getName(), "");
				}
				else {
					found.put(prefix + child.getName(),
							new String(Files.readAllBytes(child.toPath()), StandardCharsets.UTF_8));
				}
			}
		}
	}

	/** Only the target and the zips are there; what is left over is removed in the background. */
	private void assertNothingBeside() throws InterruptedException {
		final FilenameFilter beside = (folder, name) -> !name.endsWith(".zip") && !name.equals("data");
		assertTrue(Waiting.until(() -> this.temp.list(beside).length == 0),
				() -> Arrays.toString(this.temp.list(beside)));
	}

	@Test
	void aSetThatCannotBeAddedToItsEndIsTakenOutAgain() throws Exception {
		importZip(zip("classic.zip", classic("1", 0)));
		importZip(zip("set.zip", set("old", 40)));
		// A folder where the new set has a file: the set stops there, whatever came before it.
		new File(target(), "_de.w3mod/z.blp/x").mkdirs();
		final Map<String, String> before = contents(target());
		final Map<String, String> files = set("new", 80);
		files.put("_de.w3mod/z.blp", "file");
		files.put("_de.w3mod/zz/only.blp", "new folder");
		assertEquals(DataPackage.Problem.IO, problem(zip("bad.zip", files)));
		assertEquals(before, contents(target()));
		assertFalse(new File(target(), "_de.w3mod/zz").exists());
		assertNothingBeside();
	}

	@Test
	void aSetWhoseProgramIsKilledIsWholeOrNotThereAfterTheNextStart() throws Exception {
		importZip(zip("classic.zip", classic("1", 0)));
		importZip(zip("old.zip", set("old", SET_FILES / 2)));
		final Map<String, String> before = contents(target());
		final Map<String, String> after = new TreeMap<>(before);
		after.putAll(set("new", SET_FILES));
		final File set = zip("new.zip", set("new", SET_FILES));
		int cutOff = 0;
		for (int round = 0; round < 12; round++) {
			final Process other = ProgramLockTest.start(StoppedImportTest.class, set.getPath(), target().getPath(), "go");
			assertEquals("begun", ProgramLockTest.firstLine(other));
			// The files go in once they are all unpacked; the folder of the first replaced ones tells so.
			while (other.isAlive() && (this.temp.list((folder, name) -> name.contains("undo")).length == 0)) {
				Thread.sleep(1);
			}
			Thread.sleep(round * 2);
			other.destroyForcibly().waitFor();
			final Map<String, String> left = contents(target());
			if (!left.equals(before) && !left.equals(after)) {
				cutOff++;
			}
			DataPackage.recover(target());
			final Map<String, String> now = contents(target());
			assertTrue(now.equals(before) || now.equals(after), "round " + round);
			assertNothingBeside();
			DataPackage.deleteTree(target());
			importZip(new File(this.temp, "classic.zip"));
			importZip(new File(this.temp, "old.zip"));
		}
		assertTrue(cutOff > 0, "no program was killed in the middle of the files");
	}

	@Test
	void aPackageWhoseProgramIsKilledLeavesTheOldOrTheNewDataAndNothingElse() throws Exception {
		final Map<String, String> before = classic("1", 0);
		final Map<String, String> after = classic("2", 1500);
		importZip(zip("one.zip", before));
		final File two = zip("two.zip", after);
		for (int round = 0; round < 12; round++) {
			final Process other = ProgramLockTest.start(StoppedImportTest.class, two.getPath(), target().getPath(), "go");
			assertEquals("begun", ProgramLockTest.firstLine(other));
			Thread.sleep(round * 12);
			other.destroyForcibly().waitFor();
			DataPackage.recover(target());
			final Map<String, String> now = contents(target());
			assertTrue(now.equals(new TreeMap<>(before)) || now.equals(new TreeMap<>(after)), "round " + round);
			assertNothingBeside();
			importZip(new File(this.temp, "one.zip"));
		}
	}

	@Test
	void anImportThatAnotherProgramRunsIsLeftAlone() throws Exception {
		importZip(zip("one.zip", classic("1", 0)));
		final File two = zip("two.zip", classic("2", 10));
		final Process other = ProgramLockTest.start(StoppedImportTest.class, two.getPath(), target().getPath(), "wait");
		try {
			assertEquals("begun", ProgramLockTest.firstLine(other));
			final Map<String, String> held = contents(this.temp);
			assertEquals(DataPackage.Problem.BUSY, problem(two));
			DataPackage.recover(target());
			assertEquals(held.keySet(), contents(this.temp).keySet());
		}
		finally {
			other.destroyForcibly().waitFor();
		}
		importZip(two);
		assertEquals(new TreeMap<>(classic("2", 10)), contents(target()));
		assertNothingBeside();
	}

	/** Stops the import at each of the moments it can be stopped, until one of them is past its end. */
	private void cancelledAtEveryMoment(final File zip) throws Exception {
		final Map<String, String> before = contents(this.temp);
		for (int moment = 1;; moment++) {
			final int[] asked = { 0 };
			final int last = moment;
			try (DataPackage dataPackage = DataPackage.open(zip)) {
				dataPackage.importInto(target(), (bytes, total, files, count) -> {
				}, () -> ++asked[0] >= last);
			}
			catch (final DataPackage.ImportException e) {
				assertEquals(DataPackage.Problem.CANCELLED, e.problem, "moment " + moment);
				assertEquals(before, contents(this.temp), "moment " + moment);
				continue;
			}
			assertTrue(moment > 5, "only " + moment);
			assertTrue(asked[0] < moment, "asked and not heard at " + moment);
			return;
		}
	}

	@Test
	void anImportCancelledAtAnyMomentLeavesTheOldDataAndNothingElse() throws Exception {
		importZip(zip("old.zip", classic("1", 20)));
		importZip(zip("oldset.zip", set("old", 10)));
		cancelledAtEveryMoment(zip("newset.zip", set("new", 20)));
		assertEquals("new19", contents(target()).get("_de.w3mod/f19/a19.blp"));
		cancelledAtEveryMoment(zip("new.zip", classic("2", 20)));
		assertTrue(contents(target()).get("units/UnitData.slk").contains("2"));
	}

	@Test
	void aZipThatVanishesLeavesTheOldData() throws Exception {
		importZip(zip("one.zip", classic("1", 0)));
		final Map<String, String> before = contents(target());
		final boolean[] gone = new boolean[1];
		final FileChannel file = FileChannel.open(zip("two.zip", classic("2", 50)).toPath(), StandardOpenOption.READ);
		try (DataPackage dataPackage = DataPackage.open(new Vanishing(file, gone))) {
			final DataPackage.ImportException e = assertThrows(DataPackage.ImportException.class,
					() -> dataPackage.importInto(target(), (bytes, total, files, count) -> gone[0] = files > 10,
							() -> false));
			assertEquals(DataPackage.Problem.SOURCE_LOST, e.problem);
		}
		assertEquals(before, contents(target()));
		assertNothingBeside();
	}

	/** A file on a card that is taken out. */
	private static final class Vanishing implements SeekableByteChannel {
		private final FileChannel file;
		private final boolean[] gone;

		Vanishing(final FileChannel file, final boolean[] gone) {
			this.file = file;
			this.gone = gone;
		}

		@Override
		public int read(final ByteBuffer to) throws IOException {
			if (this.gone[0]) {
				throw new IOException("Input/output error");
			}
			return this.file.read(to);
		}

		@Override
		public int write(final ByteBuffer from) {
			throw new UnsupportedOperationException();
		}

		@Override
		public long position() throws IOException {
			return this.file.position();
		}

		@Override
		public SeekableByteChannel position(final long position) throws IOException {
			this.file.position(position);
			return this;
		}

		@Override
		public long size() throws IOException {
			return this.file.size();
		}

		@Override
		public SeekableByteChannel truncate(final long size) {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean isOpen() {
			return this.file.isOpen();
		}

		@Override
		public void close() throws IOException {
			this.file.close();
		}
	}

	@Test
	void aDamagedZipIsSaidToBeDamagedAndLeavesTheOldData() throws Exception {
		importZip(zip("one.zip", classic("1", 0)));
		final Map<String, String> before = contents(target());
		final byte[] whole = Files.readAllBytes(zip("two.zip", classic("2", 50)).toPath());
		final File cut = new File(this.temp, "cut.zip");
		Files.write(cut.toPath(), Arrays.copyOf(whole, whole.length - 200));
		assertEquals(DataPackage.Problem.NOT_ZIP, problem(cut));
		// The packed bytes of a file in the middle, which then cannot be unpacked at all.
		final byte[] bad = whole.clone();
		final int name = new String(whole, StandardCharsets.ISO_8859_1).indexOf("units/f5/a5.mdx");
		Arrays.fill(bad, name + "units/f5/a5.mdx".length(), name + "units/f5/a5.mdx".length() + 4, (byte) 0xFF);
		final File broken = new File(this.temp, "broken.zip");
		Files.write(broken.toPath(), bad);
		assertEquals(DataPackage.Problem.DAMAGED, problem(broken));
		assertEquals(before, contents(target()));
		assertNothingBeside();
	}

	@Test
	void aFileLargerThanTheZipSaysIsNotUnpackedToItsEnd() throws Exception {
		final Map<String, String> files = classic("1", 0);
		final char[] large = new char[4 << 20];
		Arrays.fill(large, 'x');
		files.put("units/UnitData.slk", new String(large));
		final byte[] bytes = Files.readAllBytes(zip("p.zip", files).toPath());
		// The size in the table at the zip's end, 24 bytes into the entry whose name starts at 46.
		final int entry = new String(bytes, StandardCharsets.ISO_8859_1).lastIndexOf("units/UnitData.slk") - 46;
		ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(entry + 24, 100);
		final File lying = new File(this.temp, "lying.zip");
		Files.write(lying.toPath(), bytes);
		final long[] most = new long[1];
		try (DataPackage dataPackage = DataPackage.open(lying)) {
			assertTrue(dataPackage.totalBytes < 1000);
			final DataPackage.ImportException e = assertThrows(DataPackage.ImportException.class,
					() -> dataPackage.importInto(target(), (done, total, count, all) -> most[0] = Math.max(most[0], done),
							() -> false));
			assertEquals(DataPackage.Problem.DAMAGED, e.problem);
		}
		assertTrue(most[0] <= (1 << 17), most[0] + " bytes were unpacked");
		assertNothingBeside();
	}

	@Test
	void aZipWithAFileTwiceIsRefused() throws Exception {
		final File zip = new File(this.temp, "twice.zip");
		try (ZipArchiveOutputStream out = new ZipArchiveOutputStream(zip)) {
			for (final Map.Entry<String, String> file : classic("1", 1).entrySet()) {
				final String[] names = file.getKey().endsWith(".slk") ? new String[] { file.getKey(), file.getKey() }
						: new String[] { file.getKey() };
				for (final String name : names) {
					if (!name.endsWith("a0.mdx")) {
						out.putArchiveEntry(new ZipArchiveEntry(name));
						out.write(file.getValue().getBytes(StandardCharsets.UTF_8));
						out.closeArchiveEntry();
					}
				}
			}
		}
		assertEquals(DataPackage.Problem.DAMAGED, problem(zip));
	}

	@Test
	void aStoppedBuildOutlivesAnImportThatFailsAndNotOneThatIsDone() throws Exception {
		final File game = new File(this.temp, "game.zip.d");
		final File staging = GameImport.staging(target());
		new File(staging, "units").mkdirs();
		Files.write(new File(staging, ".w3-build-plan").toPath(), new byte[] { 1 });
		GameImport.rememberSource(target(), game);
		final Map<String, String> files = classic("1", 0);
		files.remove("units/UnitData.slk");
		files.remove("ui/WorldEditGameStrings.txt");
		files.put(DataPackage.MARKER, "tool=T\nentries=1\n");
		assertEquals(DataPackage.Problem.NO_GAME_DATA, problem(zip("bad.zip", files)));
		assertEquals(game.getAbsoluteFile(), GameImport.stoppedBuild(target()));
		DataPackage.recover(target());
		assertEquals(game.getAbsoluteFile(), GameImport.stoppedBuild(target()));
		importZip(zip("good.zip", classic("1", 0)));
		assertNothingBeside();
	}

	@Test
	void whatAnImportLeftBesideTheDataIsRemovedAtTheNextStart() throws Exception {
		importZip(zip("one.zip", classic("1", 0)));
		for (final String left : new String[] { "data.import-unpacking", "data.importing", "data.import-replaced",
				"data.import-removing-1" }) {
			new File(this.temp, left + "/units").mkdirs();
			Files.write(new File(this.temp, left + "/units/x.slk").toPath(), new byte[] { 1 });
		}
		Files.write(new File(this.temp, "data.import-source").toPath(), "gone".getBytes(StandardCharsets.UTF_8));
		Files.write(new File(this.temp, "data.import-merging.0c6f5bd1-7a3b-4a3e-9a55-0d3c0b6f1a2e.tmp").toPath(),
				new byte[] { 1 });
		// A folder of the player's own that is only named like one of an older build.
		new File(this.temp, "data.old").mkdirs();
		DataPackage.recover(target());
		assertTrue(new File(this.temp, "data.old").delete());
		assertNothingBeside();
		assertEquals(new TreeMap<>(classic("1", 0)), contents(target()));
	}
}

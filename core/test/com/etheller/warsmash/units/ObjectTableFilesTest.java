package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.KeptBetweenGames;

/** The tables one run of the program has read are there for the next, just as if they had been read again. */
class ObjectTableFilesTest {
	private static final int ROWS = 3000;

	@TempDir
	File folder;
	private BuildInfo before;

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		this.before = BuildInfo.current();
		setBuild("abc1234");
		ObjectTableFiles.use(this.folder);
		KeptBetweenGames.release();
	}

	@AfterEach
	void tearDown() throws ReflectiveOperationException {
		ObjectTableFiles.use(null);
		put(this.before);
		KeptBetweenGames.release();
	}

	private static Field field(final Class<?> of, final String name) throws ReflectiveOperationException {
		final Field field = of.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static void put(final BuildInfo build) throws ReflectiveOperationException {
		field(BuildInfo.class, "current").set(null, build);
	}

	private static void setBuild(final String commit) throws ReflectiveOperationException {
		final Properties properties = new Properties();
		properties.setProperty("commit", commit);
		put(BuildInfo.parse(properties));
	}

	private static byte[] slk(final int rows) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\r\nB;X4;Y" + (rows + 1) + ";D0\r\n"
				+ "C;Y1;X1;K\"unitID\"\r\nC;X2;K\"prio\"\r\nC;X3;K\"Name\"\r\nC;X4;K\"list\"\r\n");
		for (int i = 0; i < rows; i++) {
			text.append("C;Y").append(i + 2).append(";X1;K\"").append((i % 2) == 0 ? 'h' : 'H')
					.append(Integer.toString(1296 + (i / 2), 36)).append("\"\r\nC;X2;K").append(i % 9).append("\r\n");
			if ((i % 5) != 0) {
				text.append("C;X3;K\"N\u00e4me ").append(i).append(" \u5175\"\r\n");
			}
			text.append("C;X4;K\"a,,b").append(i % 11).append("\"\r\n");
		}
		return text.append("E\r\n").toString().getBytes(StandardCharsets.UTF_8);
	}

	private static byte[] txt() {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < ROWS; i++) {
			text.append('[').append(i % 2 == 0 ? "ab" : "aB").append(10 + (i / 2)).append("]\nTip=one,\"two, three\",")
					.append(i).append("\nHotkey=\nUbertip=").append(i % 4 == 0 ? "" : "\"A long, long text\"").append("\n");
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	private static DataTable slkTable(final byte[] text) throws IOException {
		return KeptTables.slk("Units\\UnitData.slk", new ByteArrayInputStream(text));
	}

	private static DataTable txtTable(final byte[] text) throws IOException {
		return KeptTables.txt(new String[] { "a.txt", "none.txt" },
				new InputStream[] { new ByteArrayInputStream(text), null });
	}

	/** All there is of a table in the order it is in: a random choice of the game hangs on the order. */
	private static List<String> everythingOf(final DataTable table) {
		final List<String> all = new ArrayList<>();
		all.add(table.keySet().toString());
		for (final Map.Entry<StringKey, Element> row : table.dataTable.entrySet()) {
			all.add(row.getKey().getString() + everythingOf(row.getValue()));
		}
		for (final Map.Entry<String, Element> twin : table.getTwins().entrySet()) {
			all.add("twin " + twin.getKey() + everythingOf(twin.getValue()));
		}
		return all;
	}

	private static String everythingOf(final Element row) {
		final StringBuilder text = new StringBuilder(" " + row.getClass().getSimpleName() + " " + row.getId());
		for (final StringKey key : row.fields.keyList()) {
			final FieldList values = row.fields.get(key);
			text.append(' ').append(key.getString()).append('=').append(values.size()).append(values);
		}
		for (final StringKey key : row.blankFields()) {
			text.append(" blank ").append(key.getString());
		}
		return text.append(row.keySet()).toString();
	}

	private File[] written(final int count) throws InterruptedException {
		ObjectTableFiles.writeWaiting();
		File[] files = {};
		for (int i = 0; (i < 1000) && (files.length < count); i++) {
			Thread.sleep(10);
			files = this.folder.listFiles((dir, name) -> name.endsWith(".tab"));
		}
		assertEquals(count, files.length);
		return files;
	}

	/** Another start of the program has nothing in memory. */
	private static void restart() {
		KeptBetweenGames.release();
		HashedGameObject.releaseSharedValues();
	}

	@Test
	void theNextStartHasTheSameTablesInTheSameOrder() throws Exception {
		final List<String> slk = everythingOf(slkTable(slk(ROWS)));
		final List<String> txt = everythingOf(txtTable(txt()));
		assertTrue(slk.stream().anyMatch(row -> row.startsWith("twin")), "ids that differ in case");
		assertTrue(txt.stream().anyMatch(row -> row.contains(" blank ")), "fields left empty");
		written(2);
		restart();
		assertEquals(slk, everythingOf(slkTable(slk(ROWS))));
		assertEquals(txt, everythingOf(txtTable(txt())));
		assertEquals(slk, everythingOf(slkTable(slk(ROWS))), "the one kept in memory");
		ObjectTableFiles.writeWaiting();
		assertEquals(0, ((Map<?, ?>) field(ObjectTableFiles.class, "WAITING").get(null)).size());
	}

	@Test
	void aDamagedFileIsReadAgainAndGoes() throws Exception {
		final List<String> expected = everythingOf(slkTable(slk(ROWS)));
		final Path file = written(1)[0].toPath();
		final byte[] whole = Files.readAllBytes(file);
		for (final int length : new int[] { 0, 3, 20, whole.length / 2, whole.length - 1, whole.length }) {
			final byte[] damaged = Arrays.copyOf(whole, length);
			if (length == whole.length) {
				damaged[length / 3] ^= 4;
			}
			Files.write(file, damaged);
			restart();
			assertEquals(expected, everythingOf(slkTable(slk(ROWS))), "cut to " + length);
			assertFalse(Files.exists(file));
		}
	}

	@Test
	void anotherTableOrAnotherBuildHasNoneOfIt() throws Exception {
		slkTable(slk(ROWS));
		written(1);
		final byte[] content = KeptBetweenGames.digest(new byte[] { 1 }, KeptBetweenGames.digest(slk(ROWS)));
		assertNotNull(ObjectTableFiles.find(content, 1 << 20));
		assertNull(ObjectTableFiles.find(KeptBetweenGames.digest(new byte[] { 1 }, KeptBetweenGames.digest(slk(ROWS + 1))),
				1 << 20));
		assertNull(ObjectTableFiles.find(KeptBetweenGames.digest(new byte[] { 2 }, KeptBetweenGames.digest(slk(ROWS))),
				1 << 20));
		setBuild("def5678");
		assertNull(ObjectTableFiles.find(content, 1 << 20));
	}

	@Test
	void theOldestGoWhenTheyTakeTooMuchRoom() throws Exception {
		for (int i = 0; i < 5; i++) {
			final File file = new File(this.folder, i + ".tab");
			Files.write(file.toPath(), new byte[1000]);
			assertTrue(file.setLastModified(1_000_000_000_000L + (((i * 3) % 5) * 100_000L)));
		}
		ObjectTableFiles.makeRoom(this.folder, 3500);
		final String[] left = this.folder.list();
		Arrays.sort(left);
		// the times rise in the order 0, 2, 4, 1, 3
		assertEquals(Arrays.asList("1.tab", "3.tab", "4.tab"), Arrays.asList(left));
	}

	/** The name of a file says nothing of the size and time of what it was read from, only of its content. */
	@Test
	void dataChangedToAsManyBytesOrToAnotherLanguageIsReadAgain() throws Exception {
		final byte[] text = slk(ROWS);
		slkTable(text);
		written(1);
		final byte[] changed = text.clone();
		int at = 0;
		while ((changed[at] != 'N') || (changed[at + 1] != (byte) 0xC3)) {
			at++;
		}
		changed[at] = 'M';
		restart();
		final List<String> read = everythingOf(slkTable(changed));
		assertEquals(changed.length, text.length);
		assertTrue(read.stream().anyMatch(row -> row.contains("M\u00e4me")), "the changed name");
		written(2);
		restart();
		assertEquals(read, everythingOf(slkTable(changed)));
		restart();
		assertFalse(everythingOf(slkTable(text)).stream().anyMatch(row -> row.contains("M\u00e4me")));
	}

	/** The desktop's folder is the same for every engine that runs from it. */
	@Test
	void anotherProgramCanWriteAndDeleteTheFileWhileItIsRead() throws Exception {
		final List<String> expected = everythingOf(slkTable(slk(ROWS)));
		final File file = written(1)[0];
		final byte[] whole = Files.readAllBytes(file.toPath());
		final AtomicBoolean over = new AtomicBoolean();
		final AtomicInteger writes = new AtomicInteger();
		final Thread[] others = new Thread[2];
		for (int i = 0; i < others.length; i++) {
			others[i] = new Thread(() -> {
				while (!over.get()) {
					try {
						AtomicFileWrite.write(file, whole);
						writes.incrementAndGet();
					}
					catch (final IOException e) {
						// refused for a moment, as the real one is, which goes on without the file then
					}
					file.delete();
				}
			});
			others[i].start();
		}
		try {
			for (int i = 0; (i < 40) || (writes.get() < 40); i++) {
				restart();
				assertEquals(expected, everythingOf(slkTable(slk(ROWS))));
			}
		}
		finally {
			over.set(true);
			for (final Thread other : others) {
				other.join();
			}
		}
	}

	@Test
	void aGameStartsWithoutThemWhereTheyCannotBeWritten() throws Exception {
		final File taken = new File(this.folder, "a file");
		Files.write(taken.toPath(), new byte[] { 1 });
		ObjectTableFiles.use(new File(taken, "object-tables"));
		final List<String> expected = everythingOf(slkTable(slk(ROWS)));
		ObjectTableFiles.writeWaiting();
		for (int i = 0; i < 2; i++) {
			restart();
			assertEquals(expected, everythingOf(slkTable(slk(ROWS))));
		}
		assertEquals(Arrays.asList("a file"), Arrays.asList(this.folder.list()));
	}

	/** The files of the build before an update are of no use any more and are the first to go. */
	@Test
	void theFilesOfTheBuildBeforeAnUpdateGoFirst() throws Exception {
		slkTable(slk(ROWS));
		final File former = written(1)[0];
		assertTrue(former.setLastModified(1_000_000_000_000L));
		setBuild("def5678");
		restart();
		slkTable(slk(ROWS));
		written(2);
		ObjectTableFiles.makeRoom(this.folder, former.length() + 1);
		assertFalse(former.exists());
		assertEquals(1, written(1).length);
	}
}

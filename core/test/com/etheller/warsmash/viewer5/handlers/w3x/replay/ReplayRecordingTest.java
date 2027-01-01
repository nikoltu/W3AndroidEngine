package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** A game that ends leaves, also when its replay cannot be put where replays are kept. */
class ReplayRecordingTest {
	@AfterEach
	void restoreDisk() {
		CGameCache.setDisk(null);
	}

	private static ReplayRecording recording(final FileHandle written, final FileHandle target) throws IOException {
		return recording(TestObjects.allocate(CSimulation.class), written, target);
	}

	private static ReplayRecording recording(final CSimulation game, final FileHandle written,
			final FileHandle target) throws IOException {
		return new ReplayRecording(game, header(), written, target,
				ChecksumSteps.whole(16, CSimulation::getGameTurnTick), null);
	}

	private static CReplayHeader header() {
		return new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 0x1234abcd, 4096,
				0x5eed, 1L, 1337, 0, 1.0f, CMapDifficulty.NORMAL, 16, Collections.emptyList(), null);
	}

	/** What a player's profile has of a map's caches is no other player's, and a LAN game leaves it as it is. */
	@Test
	void aNetworkGameNeitherReadsNorWritesTheCachesOfTheProfile(@TempDir final Path dir) throws IOException {
		final File rootBefore = StorageRoot.root();
		final com.badlogic.gdx.Files filesBefore = Gdx.files;
		StorageRoot.set(dir.toFile());
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> new FileHandle((String) args[0]));
		try {
			for (final boolean recorded : new boolean[] { false, true }) {
				CGameCache.gameStarts(false);
				CGameCache.dropUnsaved();
				new CGameCache("map.w3v").storeInteger("mission", "level", 7);
				assertTrue(new CGameCache("map.w3v").save());

				CGameCache.gameStarts(true);
				final ReplayRecording recording = !recorded ? null
						: new ReplayRecording(TestObjects.allocate(CSimulation.class), header().withNetworkGame(true),
								new FileHandle(dir.resolve("Temp.wsr").toFile()), new FileHandle(dir.resolve("Last.wsr").toFile()),
								ChecksumSteps.whole(16, CSimulation::getGameTurnTick), null);
				final CGameCache shared = new CGameCache("map.w3v");
				assertNull(shared.getInteger("mission", "level"));
				shared.storeInteger("mission", "level", 1);
				assertTrue(shared.save());
				if (recording != null) {
					recording.close();
				}
				CGameCache.dropUnsaved();

				// also in what a map's script reads before its game starts
				assertEquals(7, new CGameCache("map.w3v").getInteger("mission", "level"));
			}
		}
		finally {
			CGameCache.dropUnsaved();
			CSaveStorage.finishBackgroundWrites();
			StorageRoot.set(rootBefore);
			Gdx.files = filesBefore;
		}
	}

	@Test
	void aFinishedReplayMovesToItsPlace(@TempDir final Path dir) throws IOException {
		final FileHandle written = new FileHandle(dir.resolve("Replay/TempReplay.wsr").toFile());
		final FileHandle target = new FileHandle(dir.resolve("Replay/LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(written, target);
		recording.gameEnded();
		recording.close();
		assertTrue(target.exists());
		assertFalse(written.exists());
		assertTrue(recording.isSaved());
	}

	/** Two programs that share the folder: the second must not write into, or move away, the replay of the first. */
	@Test
	void anotherGameRecordedAtTheSameTimeHasAFileOfItsOwn(@TempDir final Path dir) throws IOException {
		final com.badlogic.gdx.Files filesBefore = Gdx.files;
		final java.io.File rootBefore = StorageRoot.root();
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(dir.toFile());
		try {
			final FileHandle folder = GameReplays.folder();
			final ReplayRecording first = temporaryRecording(folder.child("First.wsr"));
			final ReplayRecording second = temporaryRecording(folder.child("Second.wsr"));
			assertArrayEquals(new String[] { "TempReplay 2.wsr", "TempReplay.wsr" }, replays(folder));
			second.gameEnded();
			second.close();
			assertArrayEquals(new String[] { "Second.wsr", "TempReplay.wsr" }, replays(folder));
			first.gameEnded();
			first.close();
			assertTrue(first.isSaved());
			assertArrayEquals(new String[] { "First.wsr", "Second.wsr" }, replays(folder));
			// what a cut off game left is written over by the next one
			Files.write(folder.child("TempReplay.wsr").file().toPath(), new byte[] { 1 });
			final ReplayRecording next = temporaryRecording(folder.child("First.wsr"));
			assertArrayEquals(new String[] { "First.wsr", "Second.wsr", "TempReplay.wsr" }, replays(folder));
			next.gameEnded();
			next.close();
			assertTrue(folder.child("First.wsr").length() > 1);
		}
		finally {
			StorageRoot.set(rootBefore);
			Gdx.files = filesBefore;
		}
	}

	private static String[] replays(final FileHandle folder) {
		return java.util.Arrays.stream(folder.file().list()).filter(name -> name.endsWith(".wsr")).sorted()
				.toArray(String[]::new);
	}

	private static ReplayRecording temporaryRecording(final FileHandle target) throws IOException {
		return GameReplays.record(TestObjects.allocate(CSimulation.class), header(), null, target,
				SimulationChecksum.sliced(16));
	}

	private static CReplayHeader header(final String map, final java.time.LocalDateTime start) {
		return new CReplayHeader("test", "abc1234", false, map, 0x1234abcd, 4096, 0x5eed,
				start.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), 1337, 0, 1.0f,
				CMapDifficulty.NORMAL, 16, Collections.emptyList(), null);
	}

	private static byte[] endedGame(final Path folder, final CReplayHeader header, final boolean kept)
			throws IOException {
		final FileHandle target = new FileHandle(folder.resolve("LastReplay.wsr").toFile());
		final ReplayRecording recording = new ReplayRecording(TestObjects.allocate(CSimulation.class), header,
				new FileHandle(folder.resolve("TempReplay.wsr").toFile()), target,
				ChecksumSteps.whole(16, CSimulation::getGameTurnTick), null);
		recording.keepCopyIf(() -> kept);
		recording.gameEnded();
		recording.close();
		assertTrue(recording.isSaved());
		return Files.readAllBytes(target.file().toPath());
	}

	@Test
	void everyReplayIsKeptWhereThePlayerWantsIt(@TempDir final Path dir) throws IOException {
		final Path folder = dir.resolve("Replay");
		final FileHandle kept = new FileHandle(folder.resolve("Autosaved").toFile());
		final java.time.LocalDateTime start = java.time.LocalDateTime.of(2026, 3, 4, 5, 6, 7);
		final String map = "Maps\\(2)Echo: \"Isles\".w3x";
		endedGame(folder, header(map, start), false);
		endedGame(folder, header(map, start), false);
		assertArrayEquals(new String[] { "LastReplay.wsr" }, folder.toFile().list());

		final byte[] first = endedGame(folder, header(map, start), true);
		final byte[] second = endedGame(folder, header(map, start.plusHours(9)), true);
		endedGame(folder, header(map, start), true);
		endedGame(folder, header(map, start), true);
		assertArrayEquals(new String[] { "2026-03-04 05-06-07 (2)Echo Isles 2.wsr",
				"2026-03-04 05-06-07 (2)Echo Isles 3.wsr", "2026-03-04 05-06-07 (2)Echo Isles.wsr",
				"2026-03-04 14-06-07 (2)Echo Isles.wsr" }, replays(kept));
		assertArrayEquals(first, kept.child("2026-03-04 05-06-07 (2)Echo Isles.wsr").readBytes());
		assertArrayEquals(second, kept.child("2026-03-04 14-06-07 (2)Echo Isles.wsr").readBytes());
	}

	/** The name of a map's file may be as long as a disk takes, and the copy's has the time before it. */
	@Test
	void theReplayOfAMapWithALongNameIsKept(@TempDir final Path dir) throws IOException {
		final java.time.LocalDateTime start = java.time.LocalDateTime.of(2026, 3, 4, 5, 6, 7);
		final FileHandle replay = new FileHandle(Files.write(dir.resolve("LastReplay.wsr"), new byte[] { 1 }).toFile());
		Files.write(dir.resolve("LastReplay.marks"), new byte[] { 2 });
		for (final String letter : new String[] { "a", "\u0436", "\u6218", "\ud83d\ude00" }) {
			if (!java.nio.charset.Charset.forName(System.getProperty("sun.jnu.encoding")).newEncoder()
					.canEncode(letter)) {
				// a disk of plain letters only
				continue;
			}
			final int bytes = letter.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
			final String map = String.join("", Collections.nCopies(251 / bytes, letter));
			final java.util.Set<String> names = new java.util.HashSet<>();
			for (int i = 0; i < 12; i++) {
				final FileHandle copy = GameReplays.keepCopy(replay, header("Maps\\" + map + ".w3x", start));
				names.add(copy.name());
				assertArrayEquals(new byte[] { 1 }, copy.readBytes());
				assertArrayEquals(new byte[] { 2 }, GameMarks.of(copy).readBytes());
				assertTrue(copy.name().startsWith("2026-03-04 05-06-07 " + letter + letter), copy.name());
				assertEquals(-1, copy.name().indexOf('?'));
			}
			assertEquals(12, names.size());
		}
	}

	/** A copy can be stopped at any moment: what is there by then is no replay, and the next start clears it. */
	@Test
	void whileACopyIsMadeNoReplayIsInTheFolder(@TempDir final Path dir) throws IOException {
		final File folder = dir.resolve("Autosaved").toFile();
		final CReplayHeader header = header("Echo.w3x", java.time.LocalDateTime.of(2026, 3, 4, 5, 6, 7));
		final File other = Files.write(dir.resolve("Other.wsr"), new byte[] { 7 }).toFile();
		final java.util.List<String> there = new java.util.ArrayList<>();
		final java.util.List<String> othersName = new java.util.ArrayList<>();
		// the file is asked for when it is copied
		final FileHandle replay = new FileHandle(Files.write(dir.resolve("LastReplay.wsr"), new byte[] { 1, 2 }).toFile()) {
			@Override
			public File file() {
				if (there.isEmpty()) {
					Collections.addAll(there, folder.list());
					try {
						othersName.add(GameReplays.keepCopy(new FileHandle(other), header).name());
					}
					catch (final IOException e) {
						throw new java.io.UncheckedIOException(e);
					}
				}
				return super.file();
			}
		};
		assertEquals("2026-03-04 05-06-07 Echo.wsr", GameReplays.keepCopy(replay, header).name());
		assertEquals(1, there.size());
		assertTrue(AtomicFileWrite.isTemporary(there.get(0)), there.get(0));
		assertEquals(Collections.singletonList("2026-03-04 05-06-07 Echo 2.wsr"), othersName);
		assertArrayEquals(new byte[] { 1, 2 }, Files.readAllBytes(folder.toPath().resolve("2026-03-04 05-06-07 Echo.wsr")));
		assertEquals(2, folder.list().length);
	}

	@Test
	void gamesThatWantOneNameAtOnceEachKeepTheirReplay(@TempDir final Path dir) throws Exception {
		final CReplayHeader header = header("Echo.w3x", java.time.LocalDateTime.of(2026, 3, 4, 5, 6, 7));
		final java.util.concurrent.ExecutorService games = java.util.concurrent.Executors.newFixedThreadPool(8);
		try {
			final java.util.List<java.util.concurrent.Future<FileHandle>> kept = new java.util.ArrayList<>();
			for (int i = 0; i < 24; i++) {
				final Path replay = Files.write(dir.resolve("Replay" + i + ".wsr"), new byte[] { (byte) i });
				kept.add(games.submit(() -> GameReplays.keepCopy(new FileHandle(replay.toFile()), header)));
			}
			for (int i = 0; i < kept.size(); i++) {
				assertArrayEquals(new byte[] { (byte) i }, kept.get(i).get().readBytes());
			}
		}
		finally {
			games.shutdownNow();
		}
		assertEquals(24, dir.resolve("Autosaved").toFile().list().length);
	}

	@Test
	void aCopyThatCannotBeKeptLeavesTheLastReplay(@TempDir final Path dir) throws IOException {
		Files.write(dir.resolve("Autosaved"), new byte[] { 1 });
		assertTrue(endedGame(dir, header("Maps/Test.w3x", java.time.LocalDateTime.of(2026, 3, 4, 5, 6)), true).length > 1);
		assertArrayEquals(new byte[] { 1 }, Files.readAllBytes(dir.resolve("Autosaved")));
	}

	/** Save Replay under a name that is taken: a full disk must leave the replay that had it. */
	@Test
	void aSavedReplayReplacesTheOldOneWhole(@TempDir final Path dir) throws IOException {
		final com.badlogic.gdx.Files filesBefore = Gdx.files;
		final java.io.File rootBefore = StorageRoot.root();
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(dir.toFile());
		try {
			final FileHandle folder = GameReplays.folder();
			final ReplayRecording recording = recording(folder.child("TempReplay.wsr"), folder.child("LastReplay.wsr"));
			recording.gameEnded();
			final Path old = Files.write(folder.child("Mine" + GameReplays.EXTENSION).file().toPath(), new byte[] { 1 });
			final Path witness = Files.createLink(dir.resolve("witness"), old);
			assertTrue(recording.saveAs("Mine").exists());
			assertTrue(Files.size(old) > 1);
			assertArrayEquals(new byte[] { 1 }, Files.readAllBytes(witness));
		}
		finally {
			StorageRoot.set(rootBefore);
			Gdx.files = filesBefore;
		}
	}

	@Test
	void aReplayThatCannotBeMovedIsLostAndTheGameStillCloses(@TempDir final Path dir) throws IOException {
		final FileHandle written = new FileHandle(dir.resolve("Replay/TempReplay.wsr").toFile());
		// The place of replays is behind a file, so nothing can be written there.
		final Path blocked = Files.write(dir.resolve("blocked"), new byte[] { 1 });
		final FileHandle target = new FileHandle(blocked.resolve("LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(written, target);
		recording.gameEnded();
		assertDoesNotThrow(recording::close);
		assertFalse(recording.isSaved());
		assertNull(recording.keptFile());
		assertNull(recording.saveAs("copy"));
		assertFalse(written.exists());
	}

	/** A disk that takes so many bytes and no more. */
	private static final class FullDisk extends FileHandle {
		private final int room;

		private FullDisk(final Path file, final int room) {
			super(file.toFile());
			this.room = room;
		}

		@Override
		public OutputStream write(final boolean append) {
			return new FilterOutputStream(super.write(append)) {
				private int left = FullDisk.this.room;

				@Override
				public void write(final byte[] bytes, final int from, final int length) throws IOException {
					this.out.write(bytes, from, Math.min(length, this.left));
					this.left -= Math.min(length, this.left);
					if (this.left == 0) {
						throw new IOException("No space left on device");
					}
				}
			};
		}
	}

	private static ReplayRecording play(final CSimulation game, final ReplayRecording recording) {
		for (int step = 1; step <= 4000; step++) {
			game.getPlayerCommandLog().add(step - 1, step % 8, new byte[] { 1, (byte) (step * 31), (byte) (step * 7), 4 });
			TestObjects.set(game, "gameTurnTick", step);
			recording.localInt(step * 17);
			recording.afterStep();
		}
		recording.gameEnded();
		recording.close();
		return recording;
	}

	@Test
	void aRecordingCutByAFullDiskIsNotTheReplayBeforeIt(@TempDir final Path dir) throws IOException {
		final Path written = dir.resolve("TempReplay.wsr");
		final Path target = Files.write(dir.resolve("LastReplay.wsr"), new byte[] { 1 });
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final ReplayRecording whole = play(game,
				recording(game, new FileHandle(written.toFile()), new FileHandle(dir.resolve("Whole.wsr").toFile())));
		assertTrue(whole.isSaved());
		final int size = (int) Files.size(dir.resolve("Whole.wsr"));
		final CReplay all = GameReplays.load(new FileHandle(dir.resolve("Whole.wsr").toFile()));
		assertTrue(all.isComplete());
		assertEquals(4000, all.getCommands().size());

		for (final int room : new int[] { size / 3, (size * 4) / 5, size - 1 }) {
			final CSimulation other = TestObjects.allocate(CSimulation.class);
			final ReplayRecording cut = play(other,
					recording(other, new FullDisk(written, room), new FileHandle(target.toFile())));
			assertFalse(cut.isSaved(), "room for " + room);
			assertNull(cut.keptFile());
			assertNull(cut.saveAs("copy"));
			assertArrayEquals(new byte[] { 1 }, Files.readAllBytes(target));
			final CReplay left = GameReplays.load(new FileHandle(written.toFile()));
			assertTrue(left.getLastTick() > (3600 * (long) room) / size - 400, room + ": " + left.getLastTick());
			assertEquals(left.getLastTick(), left.getCommands().size());
		}
	}

	/** Each write to the disk takes a fifth of a second, and a file that is asked for waits for its turn. */
	@Test
	void aSlowDiskDoesNotHoldUpTheGameThatEnds(@TempDir final Path dir) throws Exception {
		final FileHandle written = new FileHandle(dir.resolve("TempReplay.wsr").toFile()) {
			@Override
			public OutputStream write(final boolean append) {
				return new FilterOutputStream(super.write(append)) {
					@Override
					public void write(final byte[] bytes, final int from, final int length) throws IOException {
						try {
							Thread.sleep(200);
						}
						catch (final InterruptedException e) {
							throw new IOException(e);
						}
						this.out.write(bytes, from, length);
					}
				};
			}
		};
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final FileHandle target = new FileHandle(dir.resolve("LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(game, written, target);
		for (int step = 1; step <= 100; step++) {
			TestObjects.set(game, "gameTurnTick", step);
			recording.afterStep();
		}
		recording.gameEnded();
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.setReplaySession(recording);
		final long before = System.nanoTime();
		viewer.setReplaySession(null);
		final long millis = (System.nanoTime() - before) / 1000000;
		System.out.println("the game waited " + millis + " ms for its replay");
		CSaveStorage.finishBackgroundWrites();
		assertTrue(recording.isSaved());
		assertFalse(written.exists());
		assertEquals(100, GameReplays.load(target).getLastTick());
		assertTrue(millis < 200, millis + " ms");
	}

	/** A write that takes as long as it likes. */
	@Test
	void aSlowDiskHoldsUpNoStep(@TempDir final Path dir) throws Exception {
		final CountDownLatch disk = new CountDownLatch(1);
		final AtomicInteger waiting = new AtomicInteger();
		final FileHandle written = new FileHandle(dir.resolve("TempReplay.wsr").toFile()) {
			@Override
			public OutputStream write(final boolean append) {
				return new FilterOutputStream(super.write(append)) {
					private boolean headerWritten;

					@Override
					public void write(final byte[] bytes, final int from, final int length) throws IOException {
						if (this.headerWritten) {
							waiting.incrementAndGet();
							try {
								disk.await();
							}
							catch (final InterruptedException e) {
								throw new IOException(e);
							}
						}
						this.headerWritten = true;
						this.out.write(bytes, from, length);
					}
				};
			}
		};
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final FileHandle target = new FileHandle(dir.resolve("LastReplay.wsr").toFile());
		final ReplayRecording recording = recording(game, written, target);
		final Thread played = new Thread(() -> play(game, recording));
		played.start();
		final long deadline = System.nanoTime() + 5_000_000_000L;
		while ((game.getGameTurnTick() < 4000) && (System.nanoTime() < deadline)) {
			Thread.sleep(5);
		}
		final int reached = game.getGameTurnTick();
		disk.countDown();
		played.join();
		assertEquals(4000, reached, "steps made while the first write waited");
		assertTrue(waiting.get() > 0);
		assertTrue(recording.isSaved());
		assertEquals(4000, GameReplays.load(target).getCommands().size());
	}
}

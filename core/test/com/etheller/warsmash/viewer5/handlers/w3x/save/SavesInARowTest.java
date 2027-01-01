package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** Saves and loads asked for faster than the files are written, by the player, the script and as checkpoints. */
class SavesInARowTest {
	@TempDir
	Path folder;
	private int saves;

	private FileHandle file(final String name) {
		return new FileHandle(this.folder.resolve(name).toFile());
	}

	private static SavingViewer viewer(final ContinuedGame game) {
		final SavingViewer viewer = SavedGameLoadTest.viewer(game);
		TestObjects.set(viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		return viewer;
	}

	private static float time(final ContinuedGame game) {
		return game.game.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME;
	}

	/** A write before the ones to come, which takes until the latch opens. */
	private void holdWriting(final CountDownLatch latch) {
		CSaveStorage.writeInBackground(file("slow.tmpsave"), out -> {
			try {
				latch.await(20, TimeUnit.SECONDS);
			}
			catch (final InterruptedException e) {
				throw new IOException(e);
			}
		});
	}

	private static void openSoon(final CountDownLatch latch) {
		final Thread opener = new Thread(() -> {
			try {
				Thread.sleep(300);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			latch.countDown();
		});
		opener.setDaemon(true);
		opener.start();
	}

	@Test
	void whatWasSavedInTheSameStepIsLoaded() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		game.playTo(100);
		final SavingViewer viewer = viewer(game);
		final FileHandle zone = file("zone.w3z");
		viewer.requestSaveGame(zone);
		viewer.makeRequests();
		SavingViewer.finishWriting();
		game.playTo(200);
		final CountDownLatch latch = new CountDownLatch(1);
		holdWriting(latch);
		final List<String> loads = new ArrayList<>();
		viewer.setLoadGameListener((file, byScript, showScoreScreen) -> {
			try {
				loads.add(file.name() + " " + byScript + " " + SavedGame.loadability(file) + " "
						+ SavedGame.readHeader(file).gameTime);
			}
			catch (final IOException e) {
				loads.add(e.toString());
			}
		});
		viewer.requestSaveGame(zone);
		viewer.requestLoadGame(zone, true, false);
		openSoon(latch);
		viewer.makeRequests();
		assertEquals(1, loads.size());
		assertEquals("zone.w3z true LOADABLE " + time(game), loads.get(0));
		game.close();
	}

	private File campaign(final String name) throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write(name.getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4 + 8 + 2 + 4 + 1 + 16 + 4 + 4]);
		info.write("\1\0\0\0\1\0\0\0One\0Start\0Bench.w3x\0".getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4]);
		final File file = this.folder.resolve(name).toFile();
		file.getParentFile().mkdirs();
		Files.write(file.toPath(),
				TestArchive.archive(Collections.singletonMap("war3campaign.w3f", info.toByteArray())));
		return file;
	}

	private SavedGame.Loadability savedIn(final File campaign, final SavingViewer running) throws IOException {
		final FileHandle save = file("saved" + this.saves++ + ".w3z");
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = "Maps/Bench.w3x";
		header.customCampaign = campaign == null ? null : campaign.getAbsolutePath();
		header.positions = new SavedScriptPositions.Table();
		for (int i = 0; i < 2; i++) {
			header.positions.scopes.add(new LinkedHashMap<>());
			header.positions.globalTypes.add(new LinkedHashMap<>());
		}
		SaveFile.write(save.file(), header);
		return SavedGame.loadability(save, running);
	}

	/** The scripts of the running game tell nothing of a map of the same name in another campaign. */
	@Test
	void aSaveOfAnotherCampaignsMapOfTheSameNameCanBeLoaded() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		final SavingViewer viewer = viewer(game);
		final File played = campaign("Tale.w3n");
		final File other = campaign("Saga.w3n");
		final File alike = campaign("more/Tale.w3n");
		War3Campaign.play(played);
		try {
			viewer.setCampaign(CampaignCatalog.CUSTOM_CAMPAIGN, false);
			assertEquals(SavedGame.Loadability.OTHER_SCRIPTS, savedIn(played, viewer));
			assertEquals(SavedGame.Loadability.OTHER_SCRIPTS,
					savedIn(this.folder.resolve("before/Tale.w3n").toFile(), viewer));
			assertEquals(SavedGame.Loadability.LOADABLE, savedIn(other, viewer));
			assertEquals(SavedGame.Loadability.LOADABLE, savedIn(alike, viewer));
			assertEquals(SavedGame.Loadability.LOADABLE, savedIn(null, viewer));
			viewer.setCampaign(-1, false);
			assertEquals(SavedGame.Loadability.LOADABLE, savedIn(played, viewer));
			assertEquals(SavedGame.Loadability.OTHER_SCRIPTS, savedIn(null, viewer));
		}
		finally {
			War3Campaign.stopPlaying();
		}
		game.close();
	}

	@Test
	void theLastOfManySavesOfOneNameStays() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		final SavingViewer viewer = viewer(game);
		float last = 0;
		for (int i = 1; i <= 12; i++) {
			game.playTo(100 + (i * 3));
			viewer.requestSaveGame(file("quick.w3z"));
			viewer.requestSaveGame(file("map" + (i % 3) + ".w3z"));
			viewer.requestSaveGame(file("quick.w3z"));
			viewer.makeRequests();
			last = time(game);
		}
		SavingViewer.finishWriting();
		final String[] names = this.folder.toFile().list();
		Arrays.sort(names);
		assertArrayEquals(new String[] { "map0.w3z", "map1.w3z", "map2.w3z", "quick.w3z" }, names);
		assertEquals(last, SavedGame.readHeader(file("quick.w3z")).gameTime);
		for (final String name : names) {
			assertEquals(SavedGame.Loadability.LOADABLE, SavedGame.wholeLoadability(file(name), null), name);
		}
		game.close();
	}

	@Test
	void theGameIsToldOnceTheFileIsWrittenAndWhyWhenItIsNot() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		game.playTo(50);
		final SavingViewer viewer = viewer(game);
		final List<String> told = new ArrayList<>();
		viewer.setSaveGameListener((file, written) -> told.add(file.name() + " " + written));
		final CountDownLatch latch = new CountDownLatch(1);
		holdWriting(latch);
		final FileHandle good = file("good.w3z");
		viewer.requestSaveGame(good);
		// A folder of that name stands where the file is to go.
		viewer.requestSaveGame(good.child("bad.w3z"));
		viewer.makeRequests();
		viewer.tellFinishedSaves();
		assertEquals(new ArrayList<>(), told, "nothing is on the disk yet");
		latch.countDown();
		SavingViewer.finishWriting();
		viewer.tellFinishedSaves();
		assertEquals(Arrays.asList("good.w3z DONE", "bad.w3z NOT_WRITABLE"), told);
		assertEquals(SavedGame.Loadability.LOADABLE, SavedGame.wholeLoadability(good, null));
		game.close();
	}

	@Test
	void twoCheckpointsOfOneStepKeepTheLimit() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		game.playTo(50);
		final SavingViewer viewer = viewer(game);
		final CheckpointSaves checkpoints = viewer.checkpoints();
		checkpoints.setMax(1);
		for (final String name : new String[] { "one.w3z", "two.w3z" }) {
			viewer.requestSaveGame(file(name));
			checkpoints.record(file(name));
		}
		viewer.makeRequests();
		SavingViewer.finishWriting();
		assertTrue(new File(this.folder.toFile(), "two.w3z").exists());
		assertFalse(Files.exists(this.folder.resolve("one.w3z")), "one checkpoint more than the map allows");
		game.close();
	}
}

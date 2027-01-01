package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.BufferUtils;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ReachableObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/**
 * One game, drawn and recorded, with a save over the one before every five minutes and a player who gives some
 * hundred commands a minute: what the program holds after the first, the fifth and the tenth part of it. The ten hours
 * that it is made for take minutes; {@code -Dlong.game.part=60} plays them.
 */
class LongRecordedGameTest {
	private static final float FRAME = 0.15f;
	private static final int FRAMES_A_MINUTE = 400;
	private static final int SAVE_EVERY = 5;
	private static final int PART_MINUTES = Integer.getInteger("long.game.part", 15);
	private static final int[] PARTS = { 1, 5, 10 };
	private static final String SCRIPT = "../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j";

	private static final class Look {
		private long heapKb;
		private long outsideKb;
		private int handles;
		private int threads;
		private List<String> files;
		private double frameMillis;
		private double saveMillis;
		private long saveKb;
		private Map<String, Integer> held;

		@Override
		public String toString() {
			return this.heapKb + " KB heap, " + this.outsideKb + " KB outside it, " + this.handles + " open files, "
					+ this.threads + " threads, " + this.files.size() + " files, " + String.format("%.3f", this.frameMillis)
					+ " ms a frame, " + String.format("%.1f", this.saveMillis) + " ms to hand a save over, " + this.saveKb
					+ " KB save";
		}
	}

	private static List<String> filesIn(final File folder) throws Exception {
		if (!folder.isDirectory()) {
			return new ArrayList<>();
		}
		try (Stream<Path> files = Files.walk(folder.toPath())) {
			final List<String> names = new ArrayList<>();
			files.filter(Files::isRegularFile).forEach(file -> names.add(file.toString()));
			return names;
		}
	}

	private static Look look(final DrawnGame game, final FileHandle save) throws Exception {
		CSaveStorage.finishBackgroundWrites();
		for (int i = 0; i < 5; i++) {
			System.gc();
			Thread.sleep(50);
		}
		final Look look = new Look();
		look.heapKb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024;
		look.outsideKb = BufferUtils.getAllocatedBytesUnsafe() / 1024;
		for (final BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
			look.outsideKb += pool.getMemoryUsed() / 1024;
		}
		look.handles = TenGamesTest.files().size();
		look.threads = TenGamesTest.threads().size();
		look.files = filesIn(save.parent().file());
		look.files.addAll(filesIn(GameReplays.folder().file()));
		look.saveKb = save.length() / 1024;
		final ReachableObjects reachable = new ReachableObjects(game.viewer, game.scope);
		look.held = new TreeMap<>(DrawnGame.driver.counts());
		look.held.putAll(reachable.instances);
		look.held.putAll(reachable.held);
		return look;
	}

	@Test
	void aGameSavedAndRecordedForHoursHoldsNoMoreThanAtFirst() throws Exception {
		final DrawnGame game = new DrawnGame(
				new String(Files.readAllBytes(Paths.get(SCRIPT)), StandardCharsets.UTF_8));
		final ReplayRecording recording = GameReplays.startRecording(game.viewer, GameReplays.header(
				game.viewer.dataSource, MadeUpData.MAP, game.viewer, game.viewer.getMapConfig(), 0));
		game.viewer.setGameTurnManager(new GameTurnManager() {
			@Override
			public int getLatestCompletedTurn() {
				return Integer.MAX_VALUE;
			}

			@Override
			public void turnCompleted(final int gameTurnTick) {
				recording.afterStep();
			}

			@Override
			public void framesSkipped(final float skippedCount) {
			}
		});
		final CPlayerCommandRecorder player = new CPlayerCommandRecorder(game.viewer.simulation, 0,
				new CPlayerUnitOrderExecutor(game.viewer.simulation, 0));
		final FileHandle save = CSaveStorage.savedGameToWrite("Long game");
		final Look[] looks = new Look[PARTS.length];
		int next = 0;
		for (int minute = 1; minute <= (PARTS[PARTS.length - 1] * PART_MINUTES); minute++) {
			final long start = System.nanoTime();
			for (int frame = 0; frame < FRAMES_A_MINUTE; frame++) {
				player.minimapSignal(100, 100);
				game.frames(1, FRAME);
			}
			final double frames = (System.nanoTime() - start) / 1e6 / FRAMES_A_MINUTE;
			double saving = 0;
			if ((minute % SAVE_EVERY) == 0) {
				final long saveStart = System.nanoTime();
				assertTrue(SavedGame.save(game.viewer, save));
				saving = (System.nanoTime() - saveStart) / 1e6;
			}
			if (minute == (PARTS[next] * PART_MINUTES)) {
				looks[next] = look(game, save);
				looks[next].frameMillis = frames;
				looks[next].saveMillis = saving;
				System.out.println("After " + minute + " minutes: " + looks[next]);
				next++;
			}
		}
		assertNotNull(recording.keptFile());
		game.viewer.gameEnded();
		recording.close();
		game.dispose();
		final TreeMap<String, String> growing = new TreeMap<>();
		for (final Map.Entry<String, Integer> entry : looks[2].held.entrySet()) {
			final int first = looks[0].held.getOrDefault(entry.getKey(), 0);
			final int second = looks[1].held.getOrDefault(entry.getKey(), 0);
			if ((first < second) && (second < entry.getValue()) && (entry.getValue() > ((first * 1.1f) + 12))) {
				growing.put(entry.getKey(), first + " " + second + " " + entry.getValue());
			}
		}
		System.out.println("Growing: " + growing);
		assertEquals(looks[0].files, looks[2].files);
		// fewer is right too: an idle thread of a test before this one may end meanwhile
		assertTrue(looks[2].handles <= looks[0].handles, looks[0].handles + " files open -> " + looks[2].handles);
		assertTrue(looks[2].threads <= looks[0].threads, looks[0].threads + " threads -> " + looks[2].threads);
		assertEquals(looks[0].outsideKb, looks[2].outsideKb, 64);
		assertTrue(looks[2].saveKb < (looks[0].saveKb * 1.25f), looks[0].saveKb + " KB of a save -> " + looks[2].saveKb);
		assertTrue(looks[2].held.get("CPlayerCommandLog.entries") < 5000,
				looks[2].held.get("CPlayerCommandLog.entries") + " commands held");
	}
}

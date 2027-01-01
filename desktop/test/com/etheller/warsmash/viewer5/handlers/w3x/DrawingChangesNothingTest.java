package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.OutsideQuestions;

/**
 * The same game is played by its steps alone, and drawn: with the camera on its way, sounds, effects and light, what the
 * interface asks between the steps, other settings, a recording and autosaves, on one thread and on two, and watched as
 * a replay. All are the same after every step.
 */
class DrawingChangesNothingTest {
	private static final int STEPS = 500;
	private static final int STEPS_TO_A_SAVE = 90;

	@TempDir
	Path folder;

	private enum Map {
		DRAWN, LONG, COMPUTERS, LUA
	}

	/** Goes on for ever and keeps the checksum of every step. */
	private static class Steps implements GameTurnManager {
		private final War3MapViewer viewer;
		private final GameTurnManager turns;
		private final int[] checksums = new int[STEPS + 1];
		private volatile int last;

		private Steps(final War3MapViewer viewer, final GameTurnManager turns) {
			this.viewer = viewer;
			this.turns = turns;
		}

		@Override
		public int getLatestCompletedTurn() {
			return this.last >= STEPS ? -1 : this.turns.getLatestCompletedTurn();
		}

		@Override
		public void turnCompleted(final int gameTurnTick) {
			this.turns.turnCompleted(gameTurnTick);
			this.checksums[gameTurnTick] = SimulationChecksum.compute(this.viewer.simulation);
			this.last = gameTurnTick;
		}

		@Override
		public void framesSkipped(final float skippedCount) {
			this.turns.framesSkipped(skippedCount);
		}
	}

	@AfterEach
	void asItWas() {
		SimThreadMode.set(SimThreadMode.SERIAL);
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", null);
		GameOptions.get().apply();
	}

	private static MadeUpData data(final Map map) throws IOException {
		switch (map) {
		case COMPUTERS:
			return KindsOfGamesTest.twoComputers();
		case LUA:
			return KindsOfGamesTest.lua("local u = CreateUnit(Player(rounds % 2), FourCC('x001'), 1800.0, 3000.0, 0.0)",
					"if rounds % 3 == 0 then KillUnit(u) end");
		default:
			return new MadeUpData(OldSaveWorld.MISC, new String(Files.readAllBytes(Paths.get(map == Map.LONG
					? "../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j"
					: "test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j")), StandardCharsets.UTF_8));
		}
	}

	private static DrawnGame game(final Map map) throws Exception {
		return new DrawnGame(data(map), null, map == Map.COMPUTERS, game -> {
		});
	}

	private static int[] stepsAlone(final Map map) throws Exception {
		final DrawnGame game = game(map);
		final int[] checksums = new int[STEPS + 1];
		for (int step = 1; step <= STEPS; step++) {
			game.viewer.simulation.update();
			checksums[step] = SimulationChecksum.compute(game.viewer.simulation);
		}
		game.dispose();
		return checksums;
	}

	private void drawn(final Map map, final String how, final int[] alone, final boolean watched) throws Exception {
		final FileHandle save = new FileHandle(this.folder.resolve("auto.w3z").toFile());
		final DrawnGame game = game(map);
		final War3MapViewer viewer = game.viewer;
		final Steps steps;
		if (watched) {
			final FileHandle replay = GameReplays.lastReplay();
			steps = new Steps(viewer, new ReplayPlayback(GameReplays.load(replay), replay, viewer, 0));
		}
		else {
			final ReplayRecording recording = GameReplays.startRecording(viewer, GameReplays.header(viewer.dataSource,
					MadeUpData.MAP, viewer, viewer.getMapConfig(), 0));
			steps = new Steps(viewer, new GameTurnManager() {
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
		}
		viewer.setGameTurnManager(steps);
		final Random random = new Random(7);
		final OutsideQuestions interfaceOfAPlayer = new OutsideQuestions(0, War3ID.fromString("x0b1"), 7);
		int saved = 0;
		int frames = 0;
		for (; (steps.last < STEPS) && (frames < 20_000); frames++) {
			game.lookAt(1000 + random.nextInt(3000), 1000 + random.nextInt(3000), 300 + random.nextInt(3000));
			game.frames(1, 0.005f + (random.nextFloat() * 0.14f));
			viewer.whileSimulationHeld(() -> interfaceOfAPlayer.askAll(viewer.simulation));
			if ((frames % 40) == 20) {
				OddTimesTest.change(viewer, frames / 40);
			}
			if (steps.last >= ((saved + 1) * STEPS_TO_A_SAVE)) {
				final boolean[] written = new boolean[1];
				viewer.whileSimulationHeldCaughtUp(() -> written[0] = SavedGame.save(viewer, save));
				assertTrue(written[0]);
				saved++;
			}
		}
		CSaveStorage.finishBackgroundWrites();
		final String name = map + " " + how;
		assertTrue(steps.last >= STEPS, name + " stands still after " + steps.last);
		assertTrue(saved >= 4, name + " has " + saved + " saves");
		for (int step = 1; step <= STEPS; step++) {
			assertEquals(alone[step], steps.checksums[step], name + " is another game after step " + step);
		}
		viewer.gameEnded();
		game.dispose();
	}

	@ParameterizedTest
	@EnumSource(Map.class)
	void everyStepIsTheSame(final Map map) throws Exception {
		final int[] alone = stepsAlone(map);
		for (final SimThreadMode mode : new SimThreadMode[] { SimThreadMode.OFF, SimThreadMode.SERIAL, SimThreadMode.ON }) {
			SimThreadMode.set(mode);
			drawn(map, "drawn " + mode, alone, false);
			drawn(map, "watched " + mode, alone, true);
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.lan.LanRejoin;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PlayedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Battles skipped ahead in, with the checksums a replay makes of them: how fast, and that they end as if drawn. */
class SkipSpeedTest {
	private static final int STEPS = 300;

	/** Work after each step; a replay's playback does its own there. */
	private interface AfterStep {
		void done();
	}

	private static GameTurnManager turns(final AfterStep after) {
		return new GameTurnManager() {
			@Override
			public int getLatestCompletedTurn() {
				return Integer.MAX_VALUE;
			}

			@Override
			public void turnCompleted(final int gameTurnTick) {
				after.done();
			}

			@Override
			public void framesSkipped(final float skippedCount) {
			}
		};
	}

	private static int checksum(final int units, final SimThreadMode mode, final boolean skip) throws Exception {
		final StepBenchWorld bench = new StepBenchWorld(units);
		final ChecksumSteps sums = SimulationChecksum.sliced(60);
		final SimulationRenderController maker = (SimulationRenderController) TestObjects
				.get(TestObjects.get(bench.game, "simulationRenderController"), "world");
		final int start = bench.game.getGameTurnTick();
		final SkippingGame game = new SkippingGame(mode, bench.game, PlayedGame.viewerOf(bench.game), maker, turns(() -> {
			sums.afterStep(bench.game);
			bench.order();
		}));
		game.silent = true;
		try {
			final long before = System.nanoTime();
			if (skip) {
				game.skipTo(start + STEPS, LanRejoin.FRAME_NANOS);
			}
			else {
				for (int i = 0; i < STEPS; i++) {
					game.drawnStep();
				}
			}
			final double seconds = (System.nanoTime() - before) / 1e9;
			System.out.println(units + " units, " + mode + (skip ? ", skipped: " : ", each step shown: ")
					+ Math.round(STEPS / seconds) + " steps a second");
			game.hold();
			try {
				assertEquals(start + STEPS, bench.game.getGameTurnTick());
				return SimulationChecksum.compute(bench.game);
			}
			finally {
				game.release();
			}
		}
		finally {
			game.close();
		}
	}

	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void aBattleSkippedAheadInEndsAsOneThatWasShown(final SimThreadMode mode) throws Exception {
		for (final int units : new int[] { 300, 1000 }) {
			assertEquals(checksum(units, mode, false), checksum(units, mode, true), units + " units");
		}
	}

	/** The interface and the screen's refresh come after every frame of a skip: many short ones would cost a fifth. */
	@Test
	void aReplaySkipsAheadInLongFrames() throws Exception {
		final SkippingGame game = new SkippingGame(SimThreadMode.OFF);
		try {
			final long[] now = new long[1];
			game.viewer.gameTurnManager = turns(() -> now[0] += 5_000_000L);
			final int start = game.game.getGameTurnTick();
			MapViewerUpdate.fastForwardTo(game.viewer, start + 1000, null);
			for (int frame = 0; frame < 5; frame++) {
				final int before = game.game.getGameTurnTick();
				MapViewerUpdate.fastForwardSteps(game.viewer, () -> now[0]);
				final int steps = game.game.getGameTurnTick() - before;
				// eight would fit in 40 ms
				assertTrue(steps > 8, steps + " steps of 5 ms in a frame");
			}
		}
		finally {
			game.close();
		}
	}
}

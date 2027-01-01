package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** A map and data as large as the largest of the game load as a small one does: in steps, and to the same game. */
class LargeGameTest {
	private static final class Left extends RuntimeException {
		private static final long serialVersionUID = 1L;
	}

	/** Loads the game, plays a little of it and gives its state. */
	private static String play(final MadeUpData data) throws Exception {
		final DrawnGame game = new DrawnGame(data, null, false, made -> {
		});
		final int start = SimulationChecksum.compute(game.viewer.simulation);
		game.frames(40, 0.05f);
		final String state = start + " " + SimulationChecksum.compute(game.viewer.simulation);
		game.dispose();
		return state;
	}

	@Test
	void theLoadingComesInStepsAndTheBarNeverGoesBack() throws Exception {
		final MadeUpData data = LargeGame.full().make();
		final float[] before = new float[1];
		data.watcher = loader -> {
			final float now = loader.getCompletionRatio();
			assertTrue((now >= before[0]) && (now <= 1), before[0] + " then " + now);
			before[0] = now;
		};
		final String first = play(data);
		final String own = Thread.currentThread().getName();
		for (final String file : new String[] { MadeUpData.MAP + "\\war3map.w3e",
				MadeUpData.MAP + "\\war3map.wpm", MadeUpData.MAP + "\\war3map.doo", "Units\\UnitData.slk" }) {
			final String reader = data.readerOf(file);
			assertNotNull(reader, file);
			assertNotEquals(own, reader, file + " is read by the thread that draws");
		}
		before[0] = 0;
		assertEquals(first, play(data));
	}

	/** Back while the game loads, at each part of the loading: no thread goes on, and the next game is the same. */
	@Test
	void aLoadingLeftHalfWayLeavesNothing() throws Exception {
		final MadeUpData data = LargeGame.full().make();
		final String expected = play(data);
		final Map<String, Integer> graphics = DrawnGame.driver.counts();
		for (final int task : new int[] { 1, 3, 9, 14, 20, 30, 60, 100, 160 }) {
			final int[] tasks = new int[1];
			final DrawnGame[] game = new DrawnGame[1];
			data.watcher = loader -> {
				if (++tasks[0] == task) {
					throw new Left();
				}
			};
			try {
				new DrawnGame(data, null, false, made -> game[0] = made);
				// how many looks a loading takes depends on how long its threads need
				assertTrue((tasks[0] < task) && (task > 30), "not left at " + task + " of " + tasks[0]);
			}
			catch (final Left e) {
				assertEquals(task, tasks[0]);
			}
			game[0].dispose();
			for (int i = 0; (i < 500) && isLoading(); i++) {
				Thread.sleep(10);
			}
			assertTrue(!isLoading(), "a thread loads on after task " + task);
			assertEquals(graphics, DrawnGame.driver.counts(), "after task " + task);
		}
		data.watcher = loader -> {
		};
		assertEquals(expected, play(data));
	}

	private static boolean isLoading() {
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().equals("map-loading") || thread.getName().equals("object-data")) {
				return true;
			}
		}
		return false;
	}
}

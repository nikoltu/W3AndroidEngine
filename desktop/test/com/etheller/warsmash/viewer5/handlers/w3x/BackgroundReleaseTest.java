package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.HashedGameObject;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** A game whose app goes away from the screen again and again gives memory back and plays on as if it had stayed. */
class BackgroundReleaseTest {
	private static final float FRAME = 0.15f;

	private static DrawnGame game() throws Exception {
		return new DrawnGame(new String(Files.readAllBytes(
				Paths.get("../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j")),
				StandardCharsets.UTF_8));
	}

	/** The bytes of the arrays path searches work in. */
	private static long searchBytes(final DrawnGame game) {
		final Object graph = game.viewer.simulation.getPathfindingGraph();
		long bytes = 0;
		for (final String kind : new String[] { "cells", "corners" }) {
			final Object grid = TestObjects.get(graph, kind);
			if (grid != null) {
				for (final double[] page : (double[][]) TestObjects.get(grid, "scores")) {
					bytes += page == null ? 0 : page.length * 8L;
				}
				for (final int[] page : (int[][]) TestObjects.get(grid, "state")) {
					bytes += page == null ? 0 : page.length * 4L;
				}
			}
		}
		return bytes;
	}

	/** A heap that is full of what the program only keeps to be faster is not one a game has to be saved for. */
	@Test
	void whatIsOnlyKeptGoesBeforeTheGameIsSavedForTheMemory() throws Exception {
		final DrawnGame game = game();
		game.frames(60, FRAME);
		final byte[] name = { 1 };
		KeptBetweenGames.keep("own", name, "kept");
		HashedGameObject.releaseSharedValues();
		final boolean[] leak = new boolean[1];
		final LowMemory memory = new LowMemory(game.viewer, new LowMemory.Heap() {
			@Override
			public long used() {
				return leak[0] || (KeptBetweenGames.find("own", name, String.class) != null) ? 95 : 50;
			}

			@Override
			public long max() {
				return 100;
			}

			@Override
			public void collect() {
			}
		});
		long now = 0;
		for (int i = 0; i < 20; i++) {
			now += 1_500_000_000L;
			assertNotEquals(LowMemory.Level.NEARLY_OUT, memory.look(now), "look " + i);
			Thread.sleep(20);
		}
		assertNull(KeptBetweenGames.find("own", name, String.class));
		assertEquals(0, searchBytes(game));
		// one that stays full is said once
		leak[0] = true;
		int said = 0;
		for (int i = 0; i < 150; i++) {
			now += 1_500_000_000L;
			said += memory.look(now) == LowMemory.Level.NEARLY_OUT ? 1 : 0;
			Thread.sleep(10);
		}
		assertEquals(1, said);
		game.dispose();
	}

	@Test
	void theGamePlaysOnTheSame() throws Exception {
		final int[] stayed = new int[10];
		DrawnGame game = game();
		for (int i = 0; i < stayed.length; i++) {
			game.frames(37, FRAME);
			stayed[i] = SimulationChecksum.compute(game.viewer.simulation);
		}
		game.dispose();
		game = game();
		int released = 0;
		for (int i = 0; i < stayed.length; i++) {
			game.frames(37, FRAME);
			assertEquals(stayed[i], SimulationChecksum.compute(game.viewer.simulation), "after " + i + " times away");
			final long before = searchBytes(game);
			game.viewer.releaseInBackground(0);
			if (searchBytes(game) < before) {
				released++;
			}
		}
		game.dispose();
		assertTrue(released > 3, released + " times");
	}
}

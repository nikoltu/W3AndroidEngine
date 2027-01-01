package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** A saved game of a map with a lot in it is loaded in steps, between which the loading screen draws. */
class SavedGameStepsTest {
	@Test
	void aSavedGameIsLoadedInStepsAndCanBeLeftBetweenAny(@TempDir final Path folder) throws Exception {
		final MadeUpData data = new LargeGame(300, 50, 1000, 97).make();
		final FileHandle file = new FileHandle(folder.resolve("game.w3z").toFile());
		final DrawnGame played = game(data, null);
		played.frames(40, 0.05f);
		assertTrue(SavedGame.save(played.viewer, file));
		CSaveStorage.finishBackgroundWrites();
		final int state = SimulationChecksum.compute(played.viewer.simulation);
		played.dispose();

		final List<Float> bar = new ArrayList<>();
		data.savedGameWatcher = (loading, nanos) -> bar.add(loading.getRatio());
		final DrawnGame loaded = game(data, file);
		assertEquals(state, SimulationChecksum.compute(loaded.viewer.simulation));
		assertEquals(0, bar.get(0));
		assertEquals(1, bar.get(bar.size() - 1));
		for (int i = 1; i < bar.size(); i++) {
			assertTrue(bar.get(i) >= bar.get(i - 1), "the bar goes back: " + bar);
		}
		unitsAreMadeSomeAtATime(loaded);
		loaded.dispose();

		for (final float part : new float[] { 0, 0.05f, 0.7f, 0.9f }) {
			leftAt(part, data, file);
		}
		data.savedGameWatcher = (loading, nanos) -> {
		};
		final DrawnGame after = game(data, file);
		assertEquals(state, SimulationChecksum.compute(after.viewer.simulation));
		after.frames(3, 0.05f);
		after.dispose();
	}

	private static DrawnGame game(final MadeUpData data, final FileHandle saved) throws Exception {
		return new DrawnGame(data, saved, false, made -> {
		});
	}

	/** Each may be of a type whose model is not read yet. */
	private static void unitsAreMadeSomeAtATime(final DrawnGame game) {
		final int units = game.viewer.simulation.getUnitsIncludingNew().size();
		assertTrue(units > 10, "units: " + units);
		final SavedGamePeers peers = new SavedGamePeers(game.viewer, Collections.emptyList());
		for (int i = 0; i < units; i++) {
			assertEquals((float) i / (units + game.viewer.simulation.getItems().size()), peers.getRatio(), 1e-6f);
			assertFalse(peers.next(0));
		}
	}

	private static void leftAt(final float part, final MadeUpData data, final FileHandle file) {
		final List<DrawnGame> begun = new ArrayList<>();
		data.savedGameWatcher = (loading, nanos) -> {
			if (loading.getRatio() >= part) {
				throw new CancellationException();
			}
		};
		assertThrows(CancellationException.class, () -> new DrawnGame(data, file, false, begun::add));
		begun.get(0).dispose();
	}
}

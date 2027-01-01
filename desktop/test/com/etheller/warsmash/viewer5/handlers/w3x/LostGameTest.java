package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.util.GraphicsContext;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** A whole game whose graphics context goes, as Android may take it while the app is away, at any moment. */
class LostGameTest {
	private static final float FRAME = 0.15f;
	private static final String SCRIPT = "test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j";

	@TempDir
	Path folder;
	private GL30 driver;
	private RecordedContext context;
	private RecordedContext lost;
	/** What the events played before the save asked of the lost context, which answers nothing any more. */
	private int askedForTheSave;

	private static final class Cut extends RuntimeException {
		private static final long serialVersionUID = 1L;
	}

	@BeforeEach
	void context() throws Exception {
		DrawnGame.installBackend();
		this.driver = Gdx.gl30;
		this.context = new RecordedContext(this.driver);
		this.context.use();
		GraphicsContext.contextCreated();
	}

	@AfterEach
	void driver() {
		GraphicsContext.contextCreated();
		Gdx.gl = this.driver;
		Gdx.gl20 = this.driver;
		Gdx.gl30 = this.driver;
	}

	private static String script() throws Exception {
		return new String(Files.readAllBytes(Paths.get(SCRIPT)), StandardCharsets.UTF_8);
	}

	/** The app comes back to a new context: the game before it is saved, let go of and gone on with. */
	private DrawnGame lose(final DrawnGame game, final FileHandle save) throws Exception {
		this.lost = this.context;
		this.context = this.lost.lose();
		GraphicsContext.withLost(game.viewer.gl,
				() -> game.viewer.whileSimulationHeldCaughtUp(() -> assertTrue(SavedGame.save(game.viewer, save))));
		CSaveStorage.finishBackgroundWrites();
		GraphicsContext.disposeLost(game::dispose);
		assertEquals(Collections.emptyMap(), this.context.alive(), "made while the lost game is let go of");
		this.askedForTheSave = this.lost.faults.size();
		return new DrawnGame(script(), save);
	}

	@Test
	void theGameGoesOnInANewContextAtAnyMoment() throws Exception {
		DrawnGame game = new DrawnGame(script());
		final FileHandle save = new FileHandle(this.folder.resolve("lost.w3z").toFile());
		for (int time = 0; time < 12; time++) {
			game.frames(23 + (time * 7), FRAME);
			final int before = SimulationChecksum.compute(game.viewer.simulation);
			assertEquals(Collections.emptyList(), this.context.faults, "before loss " + time);
			game = lose(game, save);
			assertEquals(before, SimulationChecksum.compute(game.viewer.simulation), "loss " + time);
			game.frames(5, FRAME);
			assertEquals(Collections.emptyList(), this.context.faults, "after loss " + time);
			assertEquals(Collections.emptyList(),
					this.lost.faults.subList(this.askedForTheSave, this.lost.faults.size()), "after loss " + time);
		}
		game.dispose();
	}

	@Test
	void theGameDrawnAfterwardsHasTheSameObjects() throws Exception {
		final FileHandle save = new FileHandle(this.folder.resolve("same.w3z").toFile());
		DrawnGame game = new DrawnGame(script());
		game.frames(200, FRAME);
		SavedGame.save(game.viewer, save);
		CSaveStorage.finishBackgroundWrites();
		game.dispose();
		final Map<String, Integer> between = this.context.alive();
		game = new DrawnGame(script(), save);
		game.frames(40, FRAME);
		final Map<String, Integer> kept = this.context.alive();
		game.dispose();
		between.forEach((kind, count) -> kept.merge(kind, -count, (a, b) -> a + b == 0 ? null : a + b));

		game = new DrawnGame(script());
		game.frames(200, FRAME);
		game = lose(game, save);
		game.frames(40, FRAME);
		assertEquals(kept, this.context.alive());
		game.dispose();
	}

	@Test
	void theMapIsLoadedAgainWhereverItWas() throws Exception {
		final int[] steps = new int[1];
		final MadeUpData counted = new MadeUpData(OldSaveWorld.MISC, script());
		counted.watcher = loader -> steps[0]++;
		new DrawnGame(counted, null, false, game -> {
		}).dispose();
		assertTrue(steps[0] > 10, steps[0] + " steps");
		for (int cut = 0; cut < 12; cut++) {
			final int at = 1 + ((cut * (steps[0] - 1)) / 11);
			final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, script());
			final int[] step = new int[1];
			data.watcher = loader -> {
				if (++step[0] == at) {
					throw new Cut();
				}
			};
			final DrawnGame[] loading = new DrawnGame[1];
			try {
				new DrawnGame(data, null, false, game -> loading[0] = game);
			}
			catch (final Cut e) {
				// the app is away here
			}
			this.context = this.context.lose();
			GraphicsContext.disposeLost(loading[0]::dispose);
			assertEquals(Collections.emptyMap(), this.context.alive(), "step " + at);
			final DrawnGame game = new DrawnGame(script());
			game.frames(10, FRAME);
			assertEquals(Collections.emptyList(), this.context.faults, "step " + at);
			game.dispose();
		}
	}
}

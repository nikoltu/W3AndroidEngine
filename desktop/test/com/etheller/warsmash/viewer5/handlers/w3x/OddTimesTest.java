package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * The app leaves the screen, its frames take no time or half a minute and its settings change at any moment of a game:
 * the game is the one it would have been.
 */
class OddTimesTest {
	private static final float STEP = 0.05f;
	private static final int STEPS = 400;
	private static final int EVERY = 25;

	@TempDir
	Path folder;

	private interface Between {
		void step(DrawnGame game, int tick) throws Exception;
	}

	@BeforeEach
	void nothingLeftOfOtherTests() throws Exception {
		DrawnGame.disposeLeft();
	}

	@AfterEach
	void optionsAsTheyWere() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", null);
		GameOptions.get().apply();
	}

	private static String script() throws Exception {
		return new String(Files.readAllBytes(
				Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j")), StandardCharsets.UTF_8);
	}

	private static int tick(final DrawnGame game) {
		return game.viewer.simulation.getGameTurnTick();
	}

	/** The checksums every so many steps up to the last, with something between the steps. */
	private static List<Integer> play(final DrawnGame game, final Between between) throws Exception {
		final List<Integer> sums = new ArrayList<>();
		final int from = tick(game);
		int due = ((from / EVERY) + 1) * EVERY;
		for (int frame = 0; (tick(game) < STEPS) && (frame < 5000); frame++) {
			between.step(game, tick(game));
			if (tick(game) >= due) {
				// what came between made steps of its own
				due = ((tick(game) / EVERY) + 1) * EVERY;
			}
			game.frames(1, STEP);
			if (tick(game) == due) {
				sums.add(SimulationChecksum.compute(game.viewer.simulation));
				due += EVERY;
			}
		}
		assertTrue(tick(game) >= STEPS, tick(game) + " steps");
		return sums;
	}

	private static List<Integer> usual() throws Exception {
		final DrawnGame game = new DrawnGame(script());
		final List<Integer> sums = play(game, (one, tick) -> {
		});
		game.dispose();
		assertEquals(Map.of(), DrawnGame.driver.counts());
		return sums;
	}

	/** What the map's screen does when the app leaves and comes back. */
	private static void leave(final War3MapViewer viewer) {
		viewer.setGamePaused(War3MapViewer.PauseSource.BACKGROUND, true);
		viewer.parkSimulation(100);
		viewer.evictAllTextures();
		viewer.releaseInBackground(0);
	}

	private static void comeBack(final War3MapViewer viewer) {
		viewer.restoreTexturesUsedWithin(600, 1_000_000_000L);
		viewer.unparkSimulation();
		viewer.endRestoringTextures();
		viewer.setGamePaused(War3MapViewer.PauseSource.BACKGROUND, false);
	}

	@Test
	void theAppGoesAwayInTheFirstSecondAndTwiceInARow() throws Exception {
		final List<Integer> usual = usual();
		final DrawnGame game = new DrawnGame(script());
		assertEquals(usual, play(game, (one, tick) -> {
			if ((tick < 20) || ((tick % 40) == 0)) {
				leave(one.viewer);
				leave(one.viewer);
				comeBack(one.viewer);
				leave(one.viewer);
				one.frames(2, 30);
				assertEquals(tick, tick(one));
				comeBack(one.viewer);
			}
		}));
		game.dispose();
		assertEquals(Map.of(), DrawnGame.driver.counts());
	}

	/** A frame of no time and a paused night move nothing; one of half a minute is a slow one, not half a minute. */
	@Test
	void framesOfNoTimeAndOfHalfAMinute() throws Exception {
		final List<Integer> usual = usual();
		final DrawnGame game = new DrawnGame(script());
		final Random random = new Random(5);
		final int[] longest = new int[1];
		final List<Integer> sums = play(game, (one, tick) -> {
			switch (random.nextInt(8)) {
			case 0:
				one.frames(3, 0);
				assertEquals(tick, tick(one));
				break;
			case 1:
				one.viewer.setGamePaused(War3MapViewer.PauseSource.PLAYER, true);
				one.frames(1, 30_000);
				one.frames(1, 0);
				assertEquals(tick, tick(one));
				one.viewer.setGamePaused(War3MapViewer.PauseSource.PLAYER, false);
				break;
			case 2:
				// not over a step whose sum is wanted
				if (((tick % EVERY) < 10) && (tick < (STEPS - EVERY))) {
					one.frames(1, 30);
					longest[0] = Math.max(longest[0], tick(one) - tick);
				}
				break;
			default:
				break;
			}
		});
		assertEquals(usual, sums);
		assertTrue((longest[0] > 0) && (longest[0] <= 10), longest[0] + " steps in a frame");
		game.dispose();
		assertEquals(Map.of(), DrawnGame.driver.counts());
	}

	/** Every setting of the game's menu in turn, there and back. */
	static void change(final War3MapViewer viewer, final int round) throws ReflectiveOperationException {
		choose(round);
		viewer.setRenderScale((round % 2) == 0 ? 1f : 0.5f);
		viewer.graphicsOptionsChanged();
	}

	private static void choose(final int round) throws ReflectiveOperationException {
		final GameOptions options = GameOptions.get();
		for (final Method method : GameOptions.class.getMethods()) {
			if (!method.getName().startsWith("set") || (method.getParameterCount() != 1)
					|| method.getName().equals("setDebugPaths")) {
				continue;
			}
			final Class<?> type = method.getParameterTypes()[0];
			if (type == boolean.class) {
				method.invoke(options, ((round + method.getName().length()) % 2) == 0);
			}
			else if (type == int.class) {
				method.invoke(options, round % 3);
			}
		}
		options.apply();
	}

	@Test
	void theSettingsChangeWhileAGameRunsAndOverASavedOne() throws Exception {
		final List<Integer> usual = usual();
		final FileHandle save = new FileHandle(this.folder.resolve("options.w3z").toFile());
		final int[] round = new int[1];
		final DrawnGame game = new DrawnGame(script());
		assertEquals(usual, play(game, (one, tick) -> {
			if ((tick % 30) == 7) {
				change(one.viewer, round[0]++);
			}
			if (tick == 200) {
				assertTrue(SavedGame.save(one.viewer, save));
				CSaveStorage.finishBackgroundWrites();
			}
		}));
		assertTrue(round[0] > 10);
		game.dispose();
		assertEquals(Map.of(), DrawnGame.driver.counts());

		for (int i = 0; i < 2; i++) {
			// in the launcher, between the game and its save
			choose(i);
			final DrawnGame loaded = new DrawnGame(script(), save);
			assertEquals(200, tick(loaded));
			assertEquals(usual.subList(usual.size() - ((STEPS - 200) / EVERY), usual.size()),
					play(loaded, (one, tick) -> {
						if ((tick % 30) == 7) {
							change(one.viewer, round[0]++);
						}
					}));
			loaded.dispose();
			assertEquals(Map.of(), DrawnGame.driver.counts());
		}
	}
}

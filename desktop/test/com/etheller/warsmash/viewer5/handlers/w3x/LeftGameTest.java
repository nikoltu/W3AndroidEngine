package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.IdleFrames;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** A game whose player leaves the program without ending it. */
class LeftGameTest {
	private static final float FRAME = 0.15f;
	private static final String SCRIPT = "test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j";

	private DrawnGame game;

	private static String script() throws Exception {
		return new String(Files.readAllBytes(Paths.get(SCRIPT)), StandardCharsets.UTF_8);
	}

	@BeforeEach
	void start() throws Exception {
		this.game = new DrawnGame(script());
		this.game.frames(60, FRAME);
		CSaveStorage.finishBackgroundWrites();
		CSaveStorage.leftGame().delete();
	}

	@AfterEach
	void end() {
		this.game.dispose();
		CSaveStorage.finishBackgroundWrites();
		CSaveStorage.leftGame().delete();
	}

	private static byte[] left() {
		CSaveStorage.finishBackgroundWrites();
		final FileHandle file = CSaveStorage.leftGame();
		return file.exists() ? file.readBytes() : new byte[0];
	}

	private void decide(final CPlayerGameResult result) {
		this.game.viewer.simulation.getPlayer(this.game.viewer.getLocalPlayerIndex()).setRemovedResult(result);
	}

	/** The program with this game on its screen. */
	private WarsmashGdxMultiScreenGame program(final boolean launcher) {
		final WarsmashGdxMenuScreen menu = TestObjects.allocate(Menu.class);
		TestObjects.set(menu, "launcherMode", launcher);
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", this.game.viewer);
		TestObjects.set(screen, "menuScreen", menu);
		TestObjects.set(screen, "idleFrames", new IdleFrames());
		TestObjects.set(screen, "meleeUI", Proxy.newProxyInstance(LeftGameTest.class.getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
					throw new ScreenTakenApart();
				}));
		final WarsmashGdxMultiScreenGame program = new WarsmashGdxMultiScreenGame();
		TestObjects.set(program, "screen", screen);
		return program;
	}

	private static void close(final Runnable how) {
		try {
			how.run();
		}
		catch (final ScreenTakenApart e) {
			// what follows lets go of the pictures
		}
	}

	private static final class Menu extends WarsmashGdxMenuScreen {
		private Menu() {
			super(null, null);
		}
	}

	private static final class ScreenTakenApart extends RuntimeException {
		private static final long serialVersionUID = 1L;
	}

	@Test
	void theSameGameGoesOn() throws Exception {
		final int seed = this.game.viewer.getGameSeed();
		final int before = SimulationChecksum.compute(this.game.viewer.simulation);
		close(program(true)::dispose);
		assertTrue(left().length > 0);
		assertFalse(CSaveStorage.savedGameNames().contains(CSaveStorage.LEFT_GAME), "it is none of the player's saves");

		this.game.dispose();
		this.game = new DrawnGame(script(), CSaveStorage.savedGame(CSaveStorage.LEFT_GAME));
		assertEquals(before, SimulationChecksum.compute(this.game.viewer.simulation));
		assertEquals(seed, this.game.viewer.getGameSeed(), "its result is that of the same game");
		assertFalse(this.game.viewer.simulation.isSaveLoaded(), "the profile hears of no load");
		this.game.frames(20, FRAME);
		close(program(true)::dispose);
		assertTrue(left().length > 0);
		assertEquals(this.game.viewer.simulation.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME,
				SavedGame.readHeader(CSaveStorage.leftGame()).gameTime, 0.01f, "replaced by the next one");
	}

	@Test
	void theEndOfTheGameRemovesItsSaveAndNoOther() {
		new LeftGame(this.game.viewer).save();
		assertTrue(left().length > 0);
		final int seed = this.game.viewer.getGameSeed();
		this.game.viewer.setGameSeedForSavedGame(seed + 1);
		LeftGame.remove(this.game.viewer);
		assertTrue(left().length > 0, "another game has ended");
		this.game.viewer.setGameSeedForSavedGame(seed);
		LeftGame.remove(this.game.viewer);
		assertEquals(0, left().length);
	}

	@Test
	void aGameThatIsWonIsNotWonTwice() {
		new LeftGame(this.game.viewer).save();
		assertTrue(left().length > 0);
		decide(CPlayerGameResult.VICTORY);
		close(program(true)::dispose);
		assertEquals(0, left().length);
	}

	@Test
	void whatCannotBeSavedLeavesTheOneFromBefore() {
		new LeftGame(this.game.viewer).save();
		final byte[] before = left();
		this.game.frames(20, FRAME);
		close(program(false)::dispose);
		assertArrayEquals(before, left(), "a start without a launcher, which would offer it");
		close(program(true)::disposeLostScreens);
		assertArrayEquals(before, left(), "the graphics are lost, the game goes on by itself");
		TestObjects.set(this.game.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
		close(program(true)::dispose);
		assertArrayEquals(before, left(), "a replay");
		TestObjects.set(this.game.viewer, "replaySession", null);
	}

	@Test
	void leavingTwiceInTheSameStepWritesOnce() {
		final LeftGame leftGame = new LeftGame(this.game.viewer);
		leftGame.save();
		assertTrue(left().length > 0);
		CSaveStorage.leftGame().file().setLastModified(1_000_000L);
		leftGame.save();
		left();
		assertEquals(1_000_000L, CSaveStorage.leftGame().lastModified());
		this.game.frames(5, FRAME);
		leftGame.save();
		left();
		assertTrue(CSaveStorage.leftGame().lastModified() > 1_000_000L);
	}
}

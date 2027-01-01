package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/** The pauses the players of a LAN game give, as every machine counts them from the same commands. */
class LanPauseTest {
	@TempDir
	Path saves;

	private War3MapViewer viewer;

	private interface Game {
		void play(GameWindows windows, CPlayerCommandHost commands) throws Exception;
	}

	private void game(final Game game) throws Exception {
		try (GameWindows windows = new GameWindows(new HudStage(1920, 1080, 100, HudStage.Data.values()[0], false, 3,
				WindowFrames.all(0.4f)), 3, this.saves)) {
			this.viewer = windows.hud.stage.viewer;
			TestObjects.set(this.viewer, "gameTurnManager", TestObjects.allocate(LockstepTurnManager.class));
			windows.menu();
			TestObjects.set(windows.hud.stage.ui, "pausesUsed", new HashMap<Integer, Integer>());
			final Constructor<?> host = Class.forName(MeleeUI.class.getName() + "$CommandHost")
					.getDeclaredConstructor(MeleeUI.class);
			host.setAccessible(true);
			game.play(windows, (CPlayerCommandHost) host.newInstance(windows.hud.stage.ui));
		}
	}

	private boolean paused() {
		return this.viewer.isGamePaused(War3MapViewer.PauseSource.PLAYER);
	}

	private int pauses(final CPlayerCommandHost commands, final int player, final int tries) {
		int taken = 0;
		for (int i = 0; i < tries; i++) {
			commands.setGamePaused(player, true);
			taken += paused() ? 1 : 0;
			commands.setGamePaused(player, false);
			assertFalse(paused());
		}
		return taken;
	}

	@Test
	void eachPlayerHasItsOwnPausesAndOneGivenInAPauseCostsNone() throws Exception {
		game((windows, commands) -> {
			commands.setGamePaused(0, true);
			commands.setGamePaused(1, true);
			assertTrue(paused());
			commands.setGamePaused(2, false);
			assertFalse(paused(), "anyone ends a pause, also of one who has left");
			assertEquals(LanPlay.PAUSES_PER_PLAYER - 1, pauses(commands, 0, 6));
			assertEquals(LanPlay.PAUSES_PER_PLAYER, pauses(commands, 1, 6));
		});
	}

	@Test
	void aDefeatedPlayerWhoWatchesOnHasNoMorePausesThanBefore() throws Exception {
		game((windows, commands) -> {
			assertEquals(1, pauses(commands, 1, 1));
			this.viewer.simulation.getPlayer(1).setSlotState(CPlayerSlotState.LEFT);
			assertEquals(LanPlay.PAUSES_PER_PLAYER - 1, pauses(commands, 1, 6));
			assertEquals(6, pauses(commands, 3, 6), "a referee, at the seat nobody plays");
		});
	}

	/** Of the signals given while a player was away only the picture of one still running is of use. */
	@Test
	void theSignalsOfThePastAreNotHeardByWhoComesBack() throws Exception {
		game((windows, commands) -> {
			final List<String> heard = new ArrayList<>();
			final java.lang.reflect.Field field = UnitSound.class.getDeclaredField("SILENT");
			field.setAccessible(true);
			final UnitSound silent = (UnitSound) field.get(null);
			TestObjects.set(this.viewer, "uiSounds", new KeyedSounds(null, null) {
				@Override
				public UnitSound getSound(final String key) {
					heard.add(key);
					return silent;
				}
			});
			final int local = this.viewer.getLocalPlayerIndex();
			this.viewer.simulation.getPlayer(1).setAlliance(local, CAllianceType.PASSIVE, true);
			TestObjects.set(windows.hud.stage.ui, "uiScene",
					TestObjects.allocate(com.etheller.warsmash.viewer5.SimpleScene.class));
			TestObjects.set(this.viewer, "fastForwardTarget", 100);
			for (int i = 0; i < 20; i++) {
				commands.minimapSignal(1, i, i);
			}
			assertEquals(0, heard.size());
		});
	}

	@Test
	void theMenuSaysWhatItsPauseButtonDoesAlsoWhenAnotherPausedTheGame() throws Exception {
		game((windows, commands) -> {
			final StringFrame text = (StringFrame) TestObjects.get(windows.hud.stage.ui.menus, "pauseButtonText");
			commands.setGamePaused(1, true);
			final String resume = text.getText();
			commands.setGamePaused(0, false);
			final String pause = text.getText();
			assertFalse(pause.equals(resume), pause);
			pauses(commands, 0, 6);
			commands.setGamePaused(0, true);
			assertEquals(pause, text.getText(), "a refused pause");
		});
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.HashMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Whoever was defeated in a network game and stays to watch has the pauses it had, and no referee's. */
class PauseAfterDefeatTest {
	@TempDir
	Path saves;

	@Test
	void aDefeatedPlayerHasNoMorePausesThanBefore() throws IOException {
		assertEquals(LanPlay.PAUSES_PER_PLAYER, pauses(CPlayerSlotState.PLAYING));
		assertEquals(LanPlay.PAUSES_PER_PLAYER, pauses(CPlayerSlotState.LEFT));
		assertEquals(LanPlay.PAUSES_PER_PLAYER + 3, pauses(CPlayerSlotState.EMPTY), "a referee's seat");
	}

	/** How many of the pauses asked for, three more than a player has, stop the game. */
	private int pauses(final CPlayerSlotState slotState) throws IOException {
		try (GameWindows windows = new GameWindows(
				new HudStage(1920, 1080, 100, HudStage.Data.values()[0], false, 3, WindowFrames.all(0.4f)), 2,
				this.saves)) {
			final War3MapViewer viewer = windows.hud.stage.viewer;
			TestObjects.set(viewer, "gameTurnManager", TestObjects.allocate(LockstepTurnManager.class));
			viewer.simulation.getPlayer(1).setSlotState(slotState);
			final CPlayerCommandHost host = commandHost(windows.hud.stage.ui);
			TestObjects.set(windows.hud.stage.ui, "messageLog",
					new MeleeMessageLog(windows.hud.stage.root, windows.hud.stage.viewport));
			TestObjects.set(windows.hud.stage.ui, "pausesUsed", new HashMap<>());
			int paused = 0;
			for (int i = 0; i < (LanPlay.PAUSES_PER_PLAYER + 3); i++) {
				host.setGamePaused(1, true);
				if (viewer.isGamePaused(War3MapViewer.PauseSource.PLAYER)) {
					paused++;
					host.setGamePaused(1, false);
				}
			}
			return paused;
		}
	}

	/** The windows' interface is made without its fields' values. */
	private static CPlayerCommandHost commandHost(final MeleeUI ui) {
		for (final Class<?> type : MeleeUI.class.getNestMembers()) {
			if (CPlayerCommandHost.class.isAssignableFrom(type)
					&& (type.getDeclaredConstructors()[0].getParameterCount() == 1)) {
				try {
					final Constructor<?> constructor = type.getDeclaredConstructors()[0];
					constructor.setAccessible(true);
					return (CPlayerCommandHost) constructor.newInstance(ui);
				}
				catch (final ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		throw new IllegalStateException("no host");
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.ProfileGame;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;

class MeleeUILeaveTest {
	@Test
	void aPlayerWhoLeavesALanGameIsNotKeptWaitingForTheTurnThatNeverComes() {
		assertTrue(MeleeUI.opensAfterLeave(true, false, 1));
		assertFalse(MeleeUI.opensAfterLeave(false, false, 1));
		assertTrue(MeleeUI.opensAfterLeave(false, true, 1));
		assertTrue(MeleeUI.opensAfterLeave(false, false, 300));
	}

	@Test
	void theScoreScreenOfAPlayerWhoLeftANetworkGameShowsADefeat() {
		assertEquals(CPlayerGameResult.DEFEAT, MeleeScoreScreen.ownResult(null, true));
		assertEquals(CPlayerGameResult.VICTORY, MeleeScoreScreen.ownResult(CPlayerGameResult.VICTORY, true));
		assertNull(MeleeScoreScreen.ownResult(null, false));
	}

	@Test
	void theHistoryNamesALanGameThatWasLeftAsItsScoreScreenDid() {
		final ProfileGame game = new ProfileGame();
		game.source = ProfileGame.SOURCE_LAN;
		game.result = "quit";
		assertEquals(MeleeScoreScreen.ownResult(null, true).name().toLowerCase(Locale.ROOT), game.shownResult());
		game.observer = true;
		assertEquals("quit", game.shownResult());
		game.observer = false;
		game.result = "victory";
		assertEquals("victory", game.shownResult());
		game.source = ProfileGame.SOURCE_CUSTOM;
		game.result = "quit";
		assertEquals("quit", game.shownResult());
	}

	@Test
	void aLanGameBrokenOffIsNeitherWonNorLostInTheHistory() {
		final ProfileGame game = new ProfileGame();
		game.source = ProfileGame.SOURCE_LAN;
		game.result = GameResult.BROKEN_OFF;
		assertEquals(GameResult.BROKEN_OFF, game.shownResult());
		assertArrayEquals(new int[3], ProfileLogic.count(Arrays.asList(game), null, ProfileLogic.LAN));
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** The look at a far place that a neutral laboratory sells. */
class NeutralRevealTest {
	private static final int SECOND = 20;
	private static final int PASSIVE = 15;
	private static final int GOLD = 50;
	private static final int LUMBER = 10;
	private static final int LASTS = 5;

	private static final class Scene extends ContinuedGame.Story {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nsight=600\nnsight=600\n";
			return "[x001" + unit + "[x002" + unit + "abilList=Apiv\n[x0l1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\n"
					+ "pathTex=own4\nHP=1500\nabilList=Aneu,Andt\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=4\nDataC1=1\nDataD1=1\n[Apiv]\ncode=Apiv\nlevels=1\nDur1=1\nHeroDur1=1\nBuffID1=Bpiv\n"
					+ "[Andt]\ncode=Andt\nlevels=1\nDataA1=" + GOLD + "\nDataB1=" + LUMBER + "\nDataC1=3\nArea1=500\nDur1=" + LASTS
					+ "\nHeroDur1=" + LASTS + "\nRng1=99999\ntargs1=_\n";
		}
	}

	private static ContinuedGame world() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(1);
		game.place("x0l1", PASSIVE, 800, 800);
		game.place("x001", 0, 1050, 800);
		game.place("x001", 1, 800, 3300);
		game.place("x001", 2, 3000, 3000);
		game.place("x002", 2, 3000, 2800);
		for (int player = 0; player < 2; player++) {
			game.game.getPlayer(player).setGold(120);
			game.game.getPlayer(player).setLumber(100);
		}
		game.playTo(4 * SECOND);
		assertTrue(game.unit("x002", 2, 0).getInvisLevels() != 0, "no unit is hidden");
		return game;
	}

	private static void look(final ContinuedGame game, final int player) {
		final CUnit laboratory = game.unit("x0l1", PASSIVE, 0);
		new CPlayerUnitOrderExecutor(game.game, player).issuePointOrder(laboratory.getHandleId(),
				ContinuedGame.ability(laboratory, "Andt"), OrderIds.neutraldetectaoe, 3000, 3000, false);
	}

	private static void sees(final boolean expected, final ContinuedGame game, final int player) {
		assertEquals(expected, game.unit("x001", 2, 0).isVisible(game.game, player), "the unit, player " + player);
		assertEquals(expected, game.unit("x002", 2, 0).isVisible(game.game, player), "the invisible one, player " + player);
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void theBuyerAloneSeesWhoIsThereForItsTime(final boolean saved) throws IOException {
		ContinuedGame game = world();
		sees(false, game, 0);
		look(game, 0);
		game.playTo((4 * SECOND) + 10);
		if (saved) {
			game = game.savedAndLoaded();
		}
		game.playTo((4 * SECOND) + 20);
		sees(true, game, 0);
		sees(false, game, 1);
		assertEquals(120 - GOLD, game.game.getPlayer(0).getGold());
		assertEquals(100 - LUMBER, game.game.getPlayer(0).getLumber());
		game.playTo(((4 + LASTS) * SECOND) - 10);
		sees(true, game, 0);
		game.playTo(((4 + LASTS) * SECOND) + 20);
		sees(false, game, 0);
		game.close();
	}

	@Test
	void whoHasNobodyThereOrNoMoneyPaysAndSeesNothing() throws IOException {
		final ContinuedGame game = world();
		look(game, 1);
		game.playTo((4 * SECOND) + 20);
		sees(false, game, 1);
		assertEquals(120, game.game.getPlayer(1).getGold());
		assertEquals(100, game.game.getPlayer(1).getLumber());
		game.game.getPlayer(0).setGold(GOLD - 1);
		look(game, 0);
		game.game.getPlayer(0).setGold(GOLD);
		game.game.getPlayer(0).setLumber(LUMBER - 1);
		look(game, 0);
		game.playTo((4 * SECOND) + 40);
		sees(false, game, 0);
		assertEquals(GOLD, game.game.getPlayer(0).getGold());
		assertEquals(LUMBER - 1, game.game.getPlayer(0).getLumber());
		game.close();
	}

	@Test
	void afterTheBuyerIsGoneTheLookGoesOn() throws IOException {
		final ContinuedGame game = world();
		look(game, 0);
		game.playTo((4 * SECOND) + 5);
		game.unit("x001", 0, 0).kill(game.game);
		final CUnit laboratory = game.unit("x0l1", PASSIVE, 0);
		laboratory.kill(game.game);
		game.playTo((4 * SECOND) + 40);
		sees(true, game, 0);
		assertTrue(laboratory.isDead());
		assertFalse(game.unit("x002", 2, 0).isVisible(game.game, 1));
		game.close();
	}
}

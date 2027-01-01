package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Three players at one gold mine, one camp and one laboratory: the mine runs dry, the camp is sold out again and again,
 * the laboratory falls and one of them leaves with a worker in the mine.
 */
class NeutralTownTest {
	private static final int SECOND = 20;
	private static final int PASSIVE = 15;
	private static final int PLAYERS = 3;
	private static final int GOLD = 730;
	private static final int REVEAL = 50;
	private static final int LOOKS = 5 * SECOND;
	private static final int LEAVES = 14 * SECOND;
	private static final int LABORATORY_FALLS = 40 * SECOND;
	private static final int END = 90 * SECOND;
	private static final float FAR = 3700;

	private static final class Town extends ContinuedGameTest.Scripted {
		Town() {
			super("function main takes nothing returns nothing", "call HearAllUnits()", "endfunction");
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nItemSaleAggroRange=0\nUnitSaleAggroRange=0\n";
		}

		@Override
		String units() {
			final String unit = "]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nsight=400\nnsight=400\n";
			final String building = "]\nisbldg=1\ndefType=fort\ncollision=72\nsight=300\nnsight=300\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\nabilList=";
			return "[x001" + unit + "[x002" + unit + "type=peon\nabilList=Ahar\n[x0c1" + unit
					+ "stockMax=2\nstockRegen=8\nstockStart=4\nstockInitial=1\ngoldcost=10\n[x0h1" + building + "Artn\n[x0g1"
					+ building + "Agld\n[x0l1" + building + "Aneu,Andt\n[x0m1" + building + "Aneu,Asud\nSellunits=x0c1\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=4\nDataC1=1\nDataD1=1\n[Agld]\ncode=Agld\nlevels=1\nDataA1="
					+ GOLD + "\nDataB1=0.6\nDataC1=1\n[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=5\nRng1=116\nDur1=0.5"
					+ "\ntargs1=ground,tree,structure\n[Artn]\ncode=Artn\nlevels=1\nDataA1=1\nDataB1=1\n[Andt]\ncode=Andt\nlevels=1"
					+ "\nDataA1=" + REVEAL + "\nDataC1=3\nArea1=500\nRng1=99999\nDur1=6\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0g1", PASSIVE, 1500, 1500);
				game.place("x0l1", PASSIVE, 2500, 2500);
				game.place("x0m1", PASSIVE, 2500, 1900);
				game.game.getPlayer(1).setAlliance(2, CAllianceType.PASSIVE, true);
				game.game.getPlayer(2).setAlliance(1, CAllianceType.PASSIVE, true);
				for (int player = 0; player < PLAYERS; player++) {
					game.game.getPlayer(player).setGold(500);
					game.game.getPlayer(player)
							.setUnitFoodMade(game.place("x0h1", player, 900 + (player * 600), 900), 50);
					game.place("x002", player, 1000 + (player * 500), 1200);
					game.place("x002", player, 1050 + (player * 500), 1200);
					game.place("x001", player, 2300 + (player * 100), 2200);
				}
			}
			if (step == 10) {
				for (int player = 0; player < PLAYERS; player++) {
					for (int i = 0; i < 2; i++) {
						game.order(game.unit("x002", player, i), "Ahar", OrderIds.harvest,
								game.unit("x0g1", PASSIVE, 0).getHandleId(), false);
					}
				}
			}
			if ((step > (3 * SECOND)) && ((step % 30) == 0)) {
				final CUnit camp = game.unit("x0m1", PASSIVE, 0);
				final int buyer = (step / 30) % PLAYERS;
				if ((buyer != 2) || (step < LEAVES)) {
					game.command(buyer, orders -> orders.issueImmediateOrder(camp.getHandleId(),
							ContinuedGame.ability(camp, "CAbilitySellUnits"), War3ID.fromString("x0c1").getValue(), false));
				}
			}
			if ((step == LOOKS) || (step == (LABORATORY_FALLS - 40))) {
				look(game, 1);
			}
			if (step == LEAVES) {
				game.command(2, CPlayerUnitOrderListener::leaveGame);
			}
			if (step == LABORATORY_FALLS) {
				game.unit("x0l1", PASSIVE, 0).kill(game.game);
				look(game, 0);
			}
		}
	}

	private static void look(final ContinuedGame game, final int player) {
		final CUnit laboratory = game.unit("x0l1", PASSIVE, 0);
		final int look = ContinuedGame.ability(laboratory, "Andt");
		game.command(player, orders -> orders.issuePointOrder(laboratory.getHandleId(), look, OrderIds.neutraldetectaoe,
				FAR, FAR, false));
	}

	private static boolean sees(final ContinuedGame game, final int player) {
		return game.game.getPlayer(player).getFogOfWar().isVisible(game.game, game.game.getPathingGrid(), FAR, FAR);
	}

	@Test
	void theLaboratoryShowsAPlaceToThePatronWhoPaysForIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Town());
		game.playTo(LOOKS);
		final int gold = game.game.getPlayer(1).getGold();
		final int neutralGold = game.game.getPlayer(PASSIVE).getGold();
		assertFalse(sees(game, 1));
		game.playTo(LOOKS + 6);
		assertTrue(sees(game, 1));
		assertFalse(sees(game, 0));
		assertEquals(neutralGold, game.game.getPlayer(PASSIVE).getGold());
		assertTrue(game.game.getPlayer(1).getGold() <= (gold - REVEAL + 20));
		game.playTo(LOOKS + (7 * SECOND));
		assertFalse(sees(game, 1));
		game.close();
	}

	@Test
	void theLaboratoryShowsNothingWithoutAPatronOrGold() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Town());
		game.playTo(LOOKS + (8 * SECOND));
		game.game.getPlayer(0).setGold(REVEAL - 1);
		look(game, 0);
		game.playTo(LOOKS + (8 * SECOND) + 4);
		assertFalse(sees(game, 0));
		game.game.getPlayer(0).setGold(500);
		game.game.removeUnit(game.unit("x001", 0, 0));
		for (final CUnit unit : game.game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && unit.getTypeId().toString().equals("x0c1")) {
				game.game.removeUnit(unit);
			}
		}
		game.playTo(LOOKS + (8 * SECOND) + 10);
		look(game, 0);
		game.playTo(LOOKS + (8 * SECOND) + 14);
		assertFalse(sees(game, 0));
		game.close();
	}

	@Test
	void theMineGivesAllItsGoldAndLetsEverybodyOut() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Town());
		game.playTo(END);
		for (final CUnit unit : game.game.getUnits()) {
			assertFalse(unit.getTypeId().toString().equals("x0g1") && !unit.isDead());
		}
		int spentAndLeft = 0;
		for (int player = 0; player < PLAYERS; player++) {
			spentAndLeft += game.game.getPlayer(player).getGold() + (10 * hired(game, player));
			for (int i = 0; i < 2; i++) {
				final CUnit worker = game.unit("x002", player, i);
				assertFalse(worker.isHidden() || worker.isInvulnerable(), "a worker of player " + player);
			}
		}
		assertEquals((500 * PLAYERS) + GOLD, spentAndLeft + REVEAL + REVEAL);
		game.close();
	}

	@Test
	void theCampSellsWhatItsStockHoldsAndNothingAfterItsBuyerLeft() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Town());
		game.playTo(LEAVES);
		final int before = hired(game, 2);
		game.playTo(END);
		assertEquals(before, hired(game, 2));
		final int all = hired(game, 0) + hired(game, 1) + before;
		assertTrue((all >= 10) && (all <= 11), all + " hired");
		game.close();
	}

	private static int hired(final ContinuedGame game, final int player) {
		int count = 0;
		for (final CUnit unit : game.game.getUnits()) {
			count += (unit.getPlayerIndex() == player) && unit.getTypeId().toString().equals("x0c1") ? 1 : 0;
		}
		return count;
	}

	@Test
	void theSameFromASaveAtAnyTime() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Town(), END, LOOKS + 3, LEAVES - 1, LEAVES + 1, 20 * SECOND,
				LABORATORY_FALLS - 39, LABORATORY_FALLS + 1));
	}

	@Test
	void theSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Town(), LABORATORY_FALLS + 40);
	}
}

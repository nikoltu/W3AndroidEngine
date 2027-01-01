package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The first hero is free wherever it comes from, the next ones are paid; one of each kind and three in all, those in
 * training and the dead ones counted, at the altar and at the tavern.
 */
class FirstHeroesTest {
	private static final int PASSIVE = OldSaveWorld.PLAYERS - 1;
	private static final int END = 150;
	private static final int GOLD = 5000;
	private static final int COST = 425;

	private static final class Heroes extends ContinuedGame.Story {
		private final int players;

		private Heroes(final int players) {
			this.players = players;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\n";
			final StringBuilder units = new StringBuilder();
			for (int i = 1; i <= 4; i++) {
				units.append("[Xs0").append(i).append("]").append(unit).append("STR=22\nAGI=13\nINT=17\nPrimary=STR\n")
						.append("Propernames=First\nnameCount=1\nbldtm=1\nfused=5\ngoldcost=").append(COST)
						.append("\nlumbercost=100\nstockMax=20\nstockInitial=20\nstockStart=0\nstockRegen=1\n");
			}
			final String building = unit + "isbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\n"
					+ "HP=1500\ntype=mechanical\n";
			return units + "[xsb1]" + unit + "[xsa1]" + building + "Trains=Xs01,Xs02\nfmade=60\n[xst1]" + building
					+ "abilList=Aneu\nSellunits=Xs01,Xs03,Xs04\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=900\nDataB1=4\nDataC1=1\nDataD1=1\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nNeutralBuildingPollPeriod=0.1\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("xst1", PASSIVE, 2000, 3800);
			}
			for (int i = 0; i < this.players; i++) {
				final CPlayer player = game.game.getPlayer(i);
				switch (step) {
				case 1:
					player.setController((i % 2) == 0 ? CMapControl.USER : CMapControl.COMPUTER);
					player.setSlotState(CPlayerSlotState.PLAYING);
					player.setGold(GOLD);
					player.setLumber(GOLD);
					player.setHeroTokens(1);
					for (int kind = 1; kind <= 4; kind++) {
						player.setTechtreeMaxAllowed(War3ID.fromString("Xs0" + kind), 1);
					}
					player.setTechtreeMaxAllowed(War3ID.fromString("HERO"), 3);
					game.game.countFood(game.place("xsa1", i, 300 + ((i % 4) * 800), 300 + ((i / 4) * 900)));
					game.place("xsb1", i, 1700 + (i * 40), 3600);
					break;
				case 5:
					train(game, i, "Xs01");
					break;
				case 6:
					check(player, 0, 0, "the first is free");
					train(game, i, "Xs01");
					break;
				case 7:
					check(player, 0, 0, "one of a kind");
					order(game, i, OrderIds.cancel);
					break;
				case 8:
					check(player, 1, 0, "the token comes back");
					train(game, i, "Xs01");
					break;
				case 9:
					check(player, 0, 0, "free again");
					break;
				case 40:
					assertEquals(1, player.getHeroCount(game.game, true));
					hire(game, i, "Xs01");
					break;
				case 41:
					check(player, 0, 0, "the altar's hero is the tavern's as well");
					train(game, i, "Xs02");
					break;
				case 42:
					check(player, 0, 1, "the second is paid");
					hire(game, i, "Xs03");
					break;
				case 43:
					check(player, 0, 2, "the third comes from the tavern, one in training");
					hire(game, i, "Xs04");
					break;
				case 44:
					check(player, 0, 2, "three in all");
					break;
				case 80:
					game.unit("Xs01", i, 0).kill(game.game);
					break;
				case 82:
					hire(game, i, "Xs04");
					train(game, i, "Xs01");
					break;
				case 83:
					check(player, 0, 2, "a dead one keeps its place");
					break;
				default:
					break;
				}
			}
		}

		private static void check(final CPlayer player, final int tokens, final int paid, final String when) {
			assertEquals(tokens, player.getHeroTokens(), when);
			assertEquals(GOLD - (paid * COST), player.getGold(), when);
			assertEquals(GOLD - (paid * 100), player.getLumber(), when);
		}

		private static void order(final ContinuedGame game, final int player, final int orderId) {
			final CUnit altar = game.unit("xsa1", player, 0);
			game.command(player, orders -> orders.issueImmediateOrder(altar.getHandleId(),
					altar.getFirstAbilityOfType(CAbilityQueue.class).getHandleId(), orderId, false));
		}

		private static void train(final ContinuedGame game, final int player, final String type) {
			order(game, player, War3ID.fromString(type).getValue());
		}

		private static void hire(final ContinuedGame game, final int player, final String type) {
			final CUnit tavern = game.unit("xst1", PASSIVE, 0);
			game.command(player, orders -> orders.issueImmediateOrder(tavern.getHandleId(),
					tavern.getFirstAbilityOfType(CAbilitySellUnits.class).getHandleId(),
					War3ID.fromString(type).getValue(), false));
		}
	}

	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12 })
	void theFirstIsFreeAndThereAreThreeOfThreeKinds(final int players) throws Exception {
		for (final int saved : new int[] { 0, 6, 20, 42, 81 }) {
			ContinuedGame game = new ContinuedGame(new Heroes(players));
			if (saved > 0) {
				game.playTo(saved);
				game = game.savedAndLoaded();
			}
			game.playTo(END);
			for (int i = 0; i < players; i++) {
				final CPlayer player = game.game.getPlayer(i);
				assertEquals(3, player.getHeroCount(game.game, true), "saved at " + saved);
				assertEquals(3, player.getHeroesUsed(), "saved at " + saved);
			}
		}
	}
}

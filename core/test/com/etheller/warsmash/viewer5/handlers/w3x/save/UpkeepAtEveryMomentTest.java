package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * What a player and its ally have of 100 gold and 100 lumber brought home while units and farms come and go, and whether
 * there is food for one more unit, in the game that ran on and in one saved at that moment.
 */
class UpkeepAtEveryMomentTest {
	/** What happens; the food used, made, the income of player 0, whether it may train, the income of its ally. */
	private static final String[][] MOMENTS = { { "50 food is no upkeep", "50/90 100 100 true, 100 100" },
			{ "a unit is taken over", "60/90 70 90 true, 100 100" }, { "a hero dies", "50/90 100 100 true, 100 100" },
			{ "it is back", "60/90 70 90 true, 100 100" }, { "a farm is lost", "60/60 70 90 false, 100 100" },
			{ "two units more", "80/60 70 90 false, 100 100" }, { "one more", "90/60 40 80 false, 100 100" },
			{ "the ally shares all it can", "90/60 40 80 false, 100 100" }, { "it gets one of them", "80/60 70 90 false, 100 100" },
			{ "one is removed", "70/60 70 90 false, 100 100" }, { "a farm is given back", "70/90 70 90 true, 100 100" },
			{ "one is trained", "80/90 70 90 true, 100 100" }, { "another begins", "90/90 40 80 false, 100 100" },
			{ "the farm goes meanwhile", "90/60 40 80 false, 100 100" }, { "the barracks die", "80/60 70 90 false, 100 100" } };

	private static final class Told extends ContinuedGame.Story {
		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\nfused=10\ngoldcost=0\nbldtm=";
			return "[x001]\n" + unit + "0.2\n[x002]\n" + unit + "100\n[Xh01]\n" + unit
					+ "9\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\n[x0b1]\n" + OldSaveWorld.FIGHTER
					+ "\nisbldg=1\nweapsOn=0\nfused=0\nTrains=x001,x002\n[x0f1]\n" + OldSaveWorld.FIGHTER
					+ "\nisbldg=1\nweapsOn=0\nfused=0\nfmade=30\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nHeroReviveLifeFactor=1\nUpkeepUsage=50,80\nUpkeepGoldTax=0,0.3,0.6\nUpkeepLumberTax=0,0.1,0.2\n";
		}

		private static CUnit put(final ContinuedGame game, final String type, final int player) {
			final int count = game.game.getUnits().size();
			final CUnit unit = game.place(type, player, 300 + ((count % 8) * 300), 300 + ((count / 8) * 400));
			game.game.getPlayer(player).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			game.game.getPlayer(player).setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			return unit;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			switch (step) {
			case 1:
				put(game, "x0b1", 0);
				for (int i = 0; i < 4; i++) {
					put(game, "x001", 0);
				}
				for (int i = 0; i < 3; i++) {
					put(game, "x0f1", 0);
				}
				put(game, "Xh01", 0);
				put(game, "x001", 1);
				break;
			case 10:
				game.unit("x001", 1, 0).changeOwner(game.game, 0, true);
				break;
			case 20:
				game.unit("Xh01", 0, 0).kill(game.game);
				break;
			case 30:
				game.unit("Xh01", 0, 0).reviveHeroAtPoint(game.game, 1500, 1500, false);
				break;
			case 40:
				game.unit("x0f1", 0, 0).changeOwner(game.game, 1, true);
				break;
			case 50:
				put(game, "x001", 0);
				put(game, "x001", 0);
				break;
			case 60:
				put(game, "x001", 0);
				break;
			case 70:
				for (int player = 0; player < 2; player++) {
					for (final CAllianceType type : CAllianceType.VALUES) {
						game.game.getPlayer(player).setAlliance(1 - player, type, true);
					}
				}
				break;
			case 80:
				game.unit("x001", 0, 0).changeOwner(game.game, 1, true);
				break;
			case 90:
				game.game.removeUnit(game.unit("x001", 0, 0));
				break;
			case 100:
				game.unit("x0f1", 1, 0).changeOwner(game.game, 0, true);
				break;
			case 110:
			case 120:
				game.unit("x0b1", 0, 0).order(game.game, War3ID.fromString(step == 110 ? "x001" : "x002").getValue(), null);
				break;
			case 130:
				game.unit("x0f1", 0, 0).kill(game.game);
				break;
			case 140:
				game.unit("x0b1", 0, 0).kill(game.game);
				break;
			default:
				break;
			}
		}
	}

	private static String income(final ContinuedGame game, final int number) {
		final CPlayer player = game.game.getPlayer(number);
		player.setGold(0);
		player.setLumber(0);
		player.addHarvestedGold(game.game, 100);
		player.addHarvestedLumber(game.game, 100);
		return player.getGold() + " " + player.getLumber();
	}

	private static String found(final ContinuedGame game) {
		final CPlayer player = game.game.getPlayer(0);
		return player.getFoodUsed() + "/" + player.getFoodCap() + " " + income(game, 0) + " "
				+ player.isFoodAvailableForTraining(10, true) + ", " + income(game, 1);
	}

	@Test
	void theIncomeIsThatOfTheFoodUsed() throws IOException {
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		final ContinuedGame game = new ContinuedGame(new Told());
		for (int i = 0; i < MOMENTS.length; i++) {
			expected.append(MOMENTS[i][0]).append(": ").append(MOMENTS[i][1]).append("\nloaded: ").append(MOMENTS[i][1]).append('\n');
			game.playTo(Math.max(1, i * 10));
			final ContinuedGame loaded = game.savedAndLoaded();
			game.playTo((i * 10) + 6);
			loaded.playTo((i * 10) + 6);
			found.append(MOMENTS[i][0]).append(": ").append(found(game)).append("\nloaded: ").append(found(loaded)).append('\n');
			loaded.close();
		}
		game.close();
		assertEquals(expected.toString(), found.toString());
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What a hero of every level costs and how long it takes, at two altars at once and in a tavern. */
class PriceOfARevivalTest {
	private static final int DEAD = 10;
	private static final int ORDERED = 200;
	private static final int CANCELLED = 210;
	private static final int AGAIN = 220;

	/** By level: gold and lumber for two heroes, the steps until they are back, and what is paid with a third one at the tavern. */
	private static final String[][] PRICES = { { "340/20", "41", "680/100" }, { "424/60", "100", "806/150" }, { "510/100", "140", "935/200" },
			{ "594/140", "160", "1061/250" }, { "680/180", "160", "1190/300" }, { "764/220", "160", "1316/350" },
			{ "800/240", "160", "1395/380" }, { "800/240", "160", "1437/390" }, { "800/240", "160", "1480/400" },
			{ "800/240", "160", "1500/410" } };

	private static final class Scene extends ContinuedGame.Story {
		private final int level;
		private final int laterLevel;

		private Scene(final int level, final int laterLevel) {
			this.level = level;
			this.laterLevel = laterLevel;
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nregenHP=0\n";
			final String hero = unit + "type=\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\ngoldcost=425\nlumbercost=100\nfused=5\nbldtm=4\n";
			final String building = unit + "isbldg=1\nfused=0\n";
			return "[Xh01]\n" + hero + "[Xh02]\n" + hero + "[Xh03]\n" + hero + "[x0a1]\n" + building + "Revive=1\n[x0s1]\n" + building
					+ "abilList=Aneu,Aawa\n[x0f1]\n" + building + "fmade=60\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=2000\nDataB1=4\nRng1=2000\n[Aawa]\ncode=Aawa\nlevels=1\n";
		}

		@Override
		String script() {
			return "native IssueNeutralTargetOrderById takes player p, unit u, integer id, widget t returns boolean\nnative CreateUnit takes player p, integer id, real x, real y, real f returns unit\n"
					+ "native IssueNeutralImmediateOrderById takes player p, unit u, integer id returns boolean\n"
					+ "function Ordered takes nothing returns nothing\ncall Say(I2S(GetIssuedOrderId()))\nendfunction\n"
					+ "function main takes nothing returns nothing\nlocal trigger t = CreateTrigger()\n"
					+ "call TriggerRegisterPlayerUnitEvent(t, Player(15), ConvertPlayerUnitEvent("
					+ JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER.getEventId()
					+ "), null)\ncall TriggerAddAction(t, function Ordered)\nendfunction\n";
		}

		/** As the game has them, but with a price in lumber. */
		@Override
		String misc() {
			return String.join("\n", "ReviveBaseFactor=0.4", "ReviveLevelFactor=0.1", "ReviveBaseLumberFactor=0.1", "ReviveLumberLevelFactor=0.2",
					"ReviveMaxFactor=1.2", "ReviveTimeFactor=0.65", "ReviveMaxTimeFactor=2", "HeroMaxReviveCostGold=400",
					"HeroMaxReviveCostLumber=700", "HeroMaxReviveTime=110", "ReviveRefundRate=1", "HeroReviveLifeFactor=1",
					"AwakenBaseFactor=0.8", "AwakenLevelFactor=0.1", "AwakenBaseLumberFactor=0.8", "AwakenLumberLevelFactor=0.1", "AwakenMaxFactor=2",
					"HeroMaxAwakenCostGold=700", "HeroMaxAwakenCostLumber=1500", "HeroAwakenLifeFactor=0.5", "DecayTime=3", "BoneDecayTime=3", "DissipateTime=3", "FoodCeiling=100");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 3; i++) {
					make(game, "Xh0" + (i + 1), 0, 1000 + (300 * i), 1000);
				}
				make(game, "x0a1", 0, 500, 2000);
				make(game, "x0a1", 0, 1200, 2000);
				make(game, "x0s1", 15, 1900, 2000);
				make(game, "x0f1", 0, 2600, 2000);
				game.game.getPlayer(0).setGold(5000);
				game.game.getPlayer(0).setLumber(5000);
			}
			else if (step == DEAD) {
				for (int i = 0; i < 3; i++) {
					hero(game, i).getHeroData().setHeroLevel(game.game, hero(game, i), this.level, false);
					hero(game, i).kill(game.game);
				}
			}
			else if ((step == ORDERED) || (step == AGAIN)) {
				for (int i = 0; i < 2; i++) {
					game.unit("x0a1", 0, i).order(game.game, OrderIds.revive, hero(game, i));
				}
			}
			else if (step == CANCELLED) {
				for (int i = 0; i < 2; i++) {
					if (this.laterLevel > 0) {
						hero(game, i).getHeroData().setHeroLevel(game.game, hero(game, i), this.laterLevel, false);
					}
					game.unit("x0a1", 0, i).order(game.game, OrderIds.cancel, null);
				}
			}
		}

		/** As a script makes it: it eats, and an altar knows a hero. */
		private static void make(final ContinuedGame game, final String type, final int player, final float x, final float y) {
			game.call("CreateUnit", game.game.getPlayer(player), War3ID.fromString(type).getValue(), x, y, 0f);
		}

		private static CUnit hero(final ContinuedGame game, final int index) {
			return game.unit("Xh0" + (index + 1), 0, 0);
		}
	}

	private static String paid(final ContinuedGame game) {
		final CPlayer player = game.game.getPlayer(0);
		return (5000 - player.getGold()) + "/" + (5000 - player.getLumber()) + " food " + player.getFoodUsed();
	}

	@Test
	void theLevelMakesThePriceAndTheTime() throws IOException {
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		for (int level = 1; level <= PRICES.length; level++) {
			final String[] price = PRICES[level - 1];
			expected.append(level + ": both " + price[0] + " food 10, back 0/0 food 0, again " + price[0] + " food 10, steps " + price[1] + " "
					+ price[0] + " food 10, tavern " + price[2] + " food 15\n");
			final ContinuedGame game = new ContinuedGame(new Scene(level, 0));
			game.playTo(ORDERED + 1);
			found.append(level).append(": both ").append(paid(game));
			game.playTo(CANCELLED + 1);
			found.append(", back ").append(paid(game));
			game.playTo(AGAIN + 1);
			found.append(", again ").append(paid(game));
			int step = AGAIN + 1;
			while (Scene.hero(game, 0).isDead() && (step < 1000)) {
				game.playTo(++step);
			}
			found.append(", steps ").append(step - AGAIN).append(Scene.hero(game, 1).isDead() ? " one" : "").append(' ').append(paid(game));
			final CUnit third = Scene.hero(game, 2);
			final CUnit tavern = game.unit("x0s1", 15, 0);
			game.call("IssueNeutralTargetOrderById", game.game.getPlayer(0), tavern, OrderIds.awaken, third);
			found.append(", tavern ").append(paid(game)).append(third.isDead() ? " dead" : "").append('\n');
			game.close();
		}
		assertEquals(expected.toString(), found.toString());
	}

	@Test
	void aTavernAwakensTheHeroWhoseHandleIdAScriptOrders() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene(1, 0));
		game.playTo(ORDERED + 1);
		final CUnit third = Scene.hero(game, 2);
		final int number = ((IntegerJassValue) game.call("GetHandleId", third)).getValue();
		assertTrue(third.isDead());
		game.said.clear();
		game.call("IssueNeutralImmediateOrderById", game.game.getPlayer(0), game.unit("x0s1", 15, 0), number);
		game.playTo(ORDERED + 2);
		assertFalse(third.isDead());
		assertEquals("[" + (ORDERED + 1) + ": " + number + "]", game.said.toString());
		game.close();
	}

	@Test
	void aHeroThatGainedLevelsIsPaidBackAtThePriceOfItsNewLevel() throws IOException {
		final Scene scene = new Scene(1, 6);
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(ORDERED + 1);
		assertEquals("340/20 food 10", paid(game));
		final ContinuedGame loaded = game.savedAndLoaded();
		for (final ContinuedGame one : new ContinuedGame[] { game, loaded }) {
			one.playTo(CANCELLED + 1);
			assertEquals(6, Scene.hero(one, 0).getHeroData().getHeroLevel());
			assertEquals("-424/-200 food 0", paid(one));
			one.playTo(AGAIN + 1);
			assertEquals("340/20 food 10", paid(one));
			one.close();
		}
	}

	@Test
	void aSaveChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Scene(3, 0), 420, DEAD + 1, 150, ORDERED + 1, CANCELLED + 1, AGAIN + 1, 300));
	}
}

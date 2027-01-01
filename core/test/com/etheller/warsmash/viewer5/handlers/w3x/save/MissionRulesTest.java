package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * What the script of a mission does to its rules: units forbidden, limited and allowed again while they are trained, a
 * scene for which everybody is paused with the orders they have, an ally who turns, units given away, neutral players who
 * fight, a hero revived, the clock stopped at night and a timer that is lost with its window.
 */
class MissionRulesTest {
	private static final int SECOND = 20;
	private static final int END = 40 * SECOND;

	private static final class Mission extends ContinuedGameTest.Scripted {
		private final boolean window;

		/** @param window whether the timer has one, which needs an interface to stand on */
		Mission(final boolean window) {
			super("type alliancetype extends handle", "type timerdialog extends agent", "type gamestate extends handle",
					"type fgamestate extends gamestate",
					"native ConvertAllianceType takes integer i returns alliancetype",
					"native SetPlayerAlliance takes player p, player q, alliancetype a, boolean b returns nothing",
					"native SetPlayerTechMaxAllowed takes player p, integer id, integer most returns nothing",
					"native GetPlayerTechMaxAllowed takes player p, integer id returns integer",
					"native GetPlayerTechCount takes player p, integer id, boolean only returns integer",
					"native SetPlayerAbilityAvailable takes player p, integer id, boolean b returns nothing",
					"native SetPlayerHandicap takes player p, real r returns nothing",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
					"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native SetUnitInvulnerable takes unit u, boolean b returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native GetUnitCurrentOrder takes unit u returns integer",
					"native ConvertFGameState takes integer i returns fgamestate",
					"native SetFloatGameState takes fgamestate s, real r returns nothing",
					"native SuspendTimeOfDay takes boolean b returns nothing",
					"native CreateTimerDialog takes timer t returns timerdialog",
					"native TimerDialogDisplay takes timerdialog d, boolean b returns nothing",
					"native IsTimerDialogDisplayed takes timerdialog d returns boolean",
					"native DestroyTimerDialog takes timerdialog d returns nothing", "globals", "integer count = 0",
					"unit walker", "unit hero", "unit friend", "timer wait", "timerdialog window", "group all", "endglobals",
					"function Turn takes integer a, integer b, boolean ally returns nothing",
					"call SetPlayerAlliance(Player(a), Player(b), ConvertAllianceType(0), ally)",
					"call SetPlayerAlliance(Player(b), Player(a), ConvertAllianceType(0), ally)", "endfunction",
					"function Halt takes nothing returns nothing", "call PauseUnit(GetEnumUnit(), true)",
					"call SetUnitInvulnerable(GetEnumUnit(), true)", "endfunction",
					"function GoOn takes nothing returns nothing", "call PauseUnit(GetEnumUnit(), false)",
					"call SetUnitInvulnerable(GetEnumUnit(), false)", "endfunction",
					"function Lost takes nothing returns nothing", "call Say(\"time is up\")",
					window ? "call DestroyTimerDialog(window)" : "", "endfunction", "function Tick takes nothing returns nothing",
					"set count = count + 1",
					"call Say(\"tech \" + I2S(GetPlayerTechCount(Player(0), 'x001', true)) + \" of \" + I2S(GetPlayerTechMaxAllowed(Player(0), 'x001')) + \" walks \" + I2S(GetUnitCurrentOrder(walker)))",
					"if count == 2 then", "call SetPlayerTechMaxAllowed(Player(0), 'x001', 0)", "elseif count == 4 then",
					"call SetPlayerTechMaxAllowed(Player(0), 'x001', 4)", "elseif count == 6 then",
					"call GroupEnumUnitsInRect(all, Rect(0, 0, 4096, 4096), null)", "call ForGroup(all, function Halt)",
					"elseif count == 7 then", "call KillUnit(hero)", "elseif count == 11 then",
					"call ForGroup(all, function GoOn)", "elseif count == 13 then", "call Turn(0, 1, false)",
					"elseif count == 18 then", "call Turn(0, 1, true)", "call SetUnitOwner(friend, Player(0), true)",
					"elseif count == 20 then", "call SetPlayerAlliance(Player(12), Player(13), ConvertAllianceType(0), false)",
					"call SetPlayerAlliance(Player(13), Player(12), ConvertAllianceType(0), false)",
					"elseif count == 22 then", "call ReviveHero(hero, 1500, 1500, false)", "elseif count == 24 then",
					"call SetFloatGameState(ConvertFGameState(2), 0)", "call SuspendTimeOfDay(true)",
					"call SetPlayerHandicap(Player(0), 0.5)", "elseif count == 26 then",
					"call SetPlayerTechMaxAllowed(Player(0), 'x001', -1)", "endif", "endfunction",
					"function main takes nothing returns nothing", "call HearAllUnits()", "call SetFloatGameState(ConvertFGameState(2), 12)", "set all = CreateGroup()",
					"call Turn(0, 1, true)", "set hero = CreateUnit(Player(0), 'Xh01', 1500, 700, 0)",
					"set friend = CreateUnit(Player(1), 'x002', 3000, 3000, 0)",
					"set walker = CreateUnit(Player(0), 'x002', 500, 3500, 0)", "set wait = CreateTimer()",
					"call TimerStart(wait, 30, false, function Lost)", window ? "set window = CreateTimerDialog(wait)" : "",
					window ? "call TimerDialogDisplay(window, true)" : "", "call TimerStart(CreateTimer(), 1, true, function Tick)",
					"endfunction");
			this.window = window;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\n";
			return "[x001]" + unit + "acquire=0\nbldtm=2\ngoldcost=10\nfused=1\n[x002]" + unit + "acquire=600\n[Xh01]" + unit
					+ "acquire=0\nHP=400\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nmanaN=100\n"
					+ "[x0b1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\nHP=1500\nTrains=x001\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nHeroReviveLifeFactor=1\n";
		}

		@Override
		boolean hasScreen() {
			return this.window;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(1000);
				final CUnit barracks = game.place("x0b1", 0, 800, 800);
				game.game.getPlayer(0).setUnitFoodMade(barracks, 50);
				game.place("x002", 12, 2600, 1000);
				game.place("x002", 13, 2900, 1000);
				game.place("x002", 1, 1700, 2600);
				game.place("x002", 0, 1900, 2600);
			}
			if (step == 5) {
				game.order(game.unit("x002", 0, 0), "CAbilityMove", OrderIds.move, 3700, 3500, false);
			}
			if ((step > 1) && ((step % 15) == 0) && (step < (32 * SECOND))) {
				game.order(game.unit("x0b1", 0, 0), "CAbilityQueue", War3ID.fromString("x001").getValue(), false);
			}
		}
	}

	private static int life(final ContinuedGame game, final int player, final int number) {
		int left = number;
		for (final CUnit unit : game.game.getUnits()) {
			if ((unit.getPlayerIndex() == player) && unit.getTypeId().toString().equals("x002") && (left-- == 0)) {
				return Math.round(unit.getLife());
			}
		}
		return 0;
	}

	private static int count(final ContinuedGame game, final String type, final int player) {
		int count = 0;
		for (final CUnit unit : game.game.getUnits()) {
			count += !unit.isDead() && (unit.getPlayerIndex() == player) && unit.getTypeId().toString().equals(type) ? 1 : 0;
		}
		return count;
	}

	@Test
	void theRulesOfTheMission() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Mission(true));
		final int[] trained = new int[END + 1];
		final int[][] life = new int[END + 1][];
		final float[] walkedTo = new float[END + 1];
		final int[] heroes = new int[END + 1];
		game.playTo(1);
		for (int step = 2; step <= END; step++) {
			game.playTo(step);
			trained[step] = count(game, "x001", 0);
			life[step] = new int[] { life(game, 0, 1), life(game, 1, 0), life(game, 12, 0), life(game, 13, 0) };
			walkedTo[step] = game.unit("x002", 0, 0).getX();
			heroes[step] = count(game, "Xh01", 0);
			assertEquals(step >= ((24 * SECOND)), game.game.isNight(), "step " + step);
		}
		// One was being trained as the type was forbidden, and no other is begun; then up to four, then any number.
		assertEquals(1, trained[4 * SECOND]);
		assertEquals(4, trained[18 * SECOND]);
		assertEquals(4, trained[26 * SECOND]);
		assertTrue(trained[END] > 6);
		// All stand still while they are paused, and go on with what they were told before.
		assertEquals(walkedTo[(6 * SECOND) + 1], walkedTo[11 * SECOND]);
		assertTrue(walkedTo[16 * SECOND] > (walkedTo[11 * SECOND] + 1000));
		assertTrue(life[(6 * SECOND) + 1][2] <= life[11 * SECOND][2]);
		assertTrue(life[14 * SECOND][2] < life[11 * SECOND][2]);
		// The allies fight only while they are none.
		assertEquals(600, life[13 * SECOND][0]);
		assertEquals(600, life[13 * SECOND][1]);
		assertTrue(life[18 * SECOND][0] < 600);
		assertTrue(life[23 * SECOND][0] >= life[(18 * SECOND) + 10][0]);
		assertEquals(3, count(game, "x002", 0));
		assertEquals(1, count(game, "x002", 1));
		assertEquals(0, heroes[21 * SECOND]);
		assertEquals(1, heroes[(22 * SECOND) + 1]);
		assertEquals(1, game.said.stream().filter(said -> said.contains("time is up")).count());
		game.close();
	}

	@Test
	void theSameFromEverySave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Mission(true), 10, END - 20, 37, END));
	}

	@Test
	void theSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Mission(false), END);
	}
}

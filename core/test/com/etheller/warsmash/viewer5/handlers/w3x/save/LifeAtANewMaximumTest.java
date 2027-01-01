package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * The life and mana a unit has after its maximum was raised and lowered again, for everything that can change it: what a
 * hurt unit has, that a full one stays full and that a dead one stays dead and comes back with its usual maximum.
 */
class LifeAtANewMaximumTest {
	/** The way, then life and mana of a unit that had 250 of 500 and 50 of 200: with the change and without it again. */
	private static final String[][] WAYS = { { "upgrade of life", "300/600 50/200", "250/500 50/200" },
			{ "upgrade of life by share", "300/600 50/200", "250/500 50/200" },
			{ "upgrade of mana", "250/500 75/300", "250/500 50/200" }, { "upgrade of mana by share", "250/500 60/240", "250/500 50/200" },
			{ "life ability of an item", "300/600 50/200", "250/500 50/200" },
			{ "mana ability of an item", "250/500 75/300", "250/500 50/200" }, { "buff of life", "350/600 50/200", "350/500 50/200" },
			{ "buff of life by share", "350/600 50/200", "350/500 50/200" }, { "buff of mana", "250/500 150/300", "250/500 150/200" },
			{ "handicap", "125/250 50/200", "250/500 50/200" }, { "script life", "250/600 50/200", "250/500 50/200" },
			{ "script mana", "250/500 50/300", "250/500 50/200" }, { "another type", "500/1000 100/400", "250/500 50/200" } };
	private static final int STATES = 3;
	private static final int ON = 20;
	private static final int OFF = 40;
	private static final int RAISED = 60;
	private static final int END = 70;

	private static final class Told extends ContinuedGame.Story {
		private final int[][] handles = new int[WAYS.length][STATES];

		private static String type(final String id, final String... more) {
			return "[" + id + "]\n" + OldSaveWorld.FIGHTER.replace("HP=600", "HP=500").replace("regenHP=0.25", "regenHP=0")
					+ "\nacquire=0\nweapsOn=0\nmanaN=200\nmana0=200\nregenMana=0\n" + String.join("\n", more) + "\n";
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(type("u099", "HP=1000", "manaN=400", "mana0=400"));
			for (int i = 0; i < WAYS.length; i++) {
				text.append(type(String.format("u0%02d", i), i < 4 ? "upgrades=Rx0" + i : ""));
			}
			return text.toString();
		}

		@Override
		String upgrades() {
			final String[] effects = { "rhpx\nbase1=100", "rhpo\nbase1=0.2", "rmnx\nbase1=100", "rman\nbase1=0.2" };
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < effects.length; i++) {
				text.append("[Rx0" + i + "]\nclass=melee\nmaxlevel=1\nrace=human\neffect1=" + effects[i] + "\nmod1=0\n");
			}
			return text.toString();
		}

		@Override
		String abilities() {
			return "[AIml]\ncode=AIml\nlevels=1\nDataA1=100\n[AImm]\ncode=AImm\nlevels=1\nDataA1=100\n";
		}

		@Override
		String script() {
			return String.join("\n", "native UnitAddAbility takes unit u, integer id returns boolean",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native BlzSetUnitMaxHP takes unit u, integer n returns nothing",
					"native BlzSetUnitMaxMana takes unit u, integer n returns nothing", "function main takes nothing returns nothing",
					"endfunction", "");
		}

		CUnit unit(final ContinuedGame game, final int way, final int state) {
			return game.game.getUnit(this.handles[way][state]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			for (int way = 0; way < WAYS.length; way++) {
				if (((step == ON) || (step == OFF)) && (way < 4)) {
					game.game.getPlayer(0).setTechResearchedByScript(game.game, War3ID.fromString("Rx0" + way), step == ON ? 1 : 0);
				}
				for (int state = 0; state < STATES; state++) {
					if (step == 1) {
						this.handles[way][state] = game.place(String.format("u0%02d", way), 0, 300 + (way * 250), 500 + (state * 400)).getHandleId();
					}
					final CUnit unit = unit(game, way, state);
					if ((step == 2) && (state == 0)) {
						unit.setLife(game.game, 250);
						unit.setMana(50);
					}
					if ((step == 2) && (state == 2)) {
						unit.kill(game.game);
					}
					if (((step == ON) || (step == OFF)) && (way >= 4)) {
						change(game, unit, WAYS[way][0], step == ON);
					}
					if ((step == RAISED) && (state == 2)) {
						unit.resurrect(game.game);
					}
				}
			}
		}

		private static void change(final ContinuedGame game, final CUnit unit, final String way, final boolean on) {
			switch (way) {
			case "life ability of an item":
			case "mana ability of an item":
				game.call(on ? "UnitAddAbility" : "UnitRemoveAbility", unit, War3ID.fromString(way.startsWith("life") ? "AIml" : "AImm").getValue());
				break;
			case "handicap":
				unit.setHandicap(on ? 0.5f : 1);
				break;
			case "script life":
				game.call("BlzSetUnitMaxHP", unit, on ? 600 : 500);
				break;
			case "script mana":
				game.call("BlzSetUnitMaxMana", unit, on ? 300 : 200);
				break;
			case "another type":
				unit.setTypeId(game.game, War3ID.fromString(on ? "u099" : "u012"), true);
				break;
			default:
				final NonStackingStatBuff buff = new NonStackingStatBuff(way.endsWith("mana") ? NonStackingStatBuffType.MAXMP
						: way.endsWith("share") ? NonStackingStatBuffType.MAXHPPCT : NonStackingStatBuffType.MAXHP, "test",
						way.endsWith("share") ? 0.2f : 100);
				if (on) {
					unit.addNonStackingStatBuff(game.game, buff);
				}
				else {
					unit.removeNonStackingStatBuffOrAlike(game.game, buff);
				}
				break;
			}
		}
	}

	private static String look(final CUnit unit) {
		return Math.round(unit.getLife()) + "/" + unit.getMaximumLife() + " " + Math.round(unit.getMana()) + "/" + unit.getMaximumMana();
	}

	@Test
	void theLifeAndManaFollowAsTheWayOfTheChangeSays() throws IOException {
		final Told told = new Told();
		final ContinuedGame game = new ContinuedGame(told);
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		for (int look = 1; look <= 2; look++) {
			game.playTo((look * 20) + 5);
			for (int way = 0; way < WAYS.length; way++) {
				final String name = WAYS[way][0] + " " + look + ": ";
				final String[] maxima = WAYS[way][look].split("[/ ]");
				expected.append(name).append(WAYS[way][look]).append(", full ")
						.append((WAYS[way][0].startsWith("script") && (look == 1) ? "500/" + maxima[1] + " 200/" : maxima[1] + "/" + maxima[1] + " " + maxima[3] + "/") + maxima[3]).append(", dead true\n");
				found.append(name).append(look(told.unit(game, way, 0))).append(", full ").append(look(told.unit(game, way, 1)))
						.append(", dead ").append(told.unit(game, way, 2).isDead()).append('\n');
			}
		}
		game.playTo(END);
		for (int way = 0; way < WAYS.length; way++) {
			expected.append(WAYS[way][0]).append(" raised: false 500\n");
			found.append(WAYS[way][0]).append(" raised: ").append(told.unit(game, way, 2).isDead()).append(' ')
					.append(told.unit(game, way, 2).getMaximumLife()).append('\n');
		}
		game.close();
		assertEquals(expected.toString(), found.toString());
		assertEquals("", ContinuedGame.differencesSavedAt(told, END, ON - 1, ON + 1, OFF - 1, OFF + 1, RAISED + 1));
	}
}

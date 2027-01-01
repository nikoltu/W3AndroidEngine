package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * A script stops the clock, speeds it up, sets it forwards, backwards and twice in a step, and makes an eclipse in an
 * eclipse; a moon well, a unit that heals at night, one that hides, a sleeping creep and the sight of all follow.
 */
class ClockOfAWholeGameTest {
	private static final int SECOND = 20;
	private static final int END = 40 * SECOND;

	private static final class Days extends ContinuedGameTest.Scripted {
		Days() {
			super("type gamestate extends handle", "type fgamestate extends gamestate",
					"native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native GetFloatGameState takes fgamestate w returns real",
					"native ConvertFGameState takes integer i returns fgamestate",
					"native TriggerRegisterGameStateEvent takes trigger t, gamestate s, limitop o, real r returns event",
					"native SetTimeOfDayScale takes real r returns nothing",
					"native SuspendTimeOfDay takes boolean b returns nothing",
					"native SetFalseTimeOfDay takes integer h, integer m, real d returns nothing", "globals",
					"integer count = 0", "endglobals", "function Set takes real hour returns nothing",
					"call SetFloatGameState(ConvertFGameState(2), hour)", "endfunction",
					"function Hour takes nothing returns nothing",
					"call Say(\"hour \" + R2S(GetFloatGameState(ConvertFGameState(2))))", "endfunction",
					"function Hear takes integer op, real hour returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterGameStateEvent(t, ConvertFGameState(2), ConvertLimitOp(op), hour)",
					"call TriggerAddAction(t, function Hour)", "endfunction", "function Tick takes nothing returns nothing",
					"set count = count + 1", "if count == 4 then", "call Set(17.9)", "elseif count == 9 then",
					"call SuspendTimeOfDay(true)", "elseif count == 12 then", "call Set(5.9)", "call SuspendTimeOfDay(false)",
					"elseif count == 15 then", "call SetTimeOfDayScale(20)", "elseif count == 20 then", "call Set(1)",
					"call Set(12)", "call SetTimeOfDayScale(1)", "elseif count == 23 then", "call SetFalseTimeOfDay(0, 0, 5)",
					"elseif count == 25 then", "call SetFalseTimeOfDay(0, 0, 6)", "elseif count == 33 then",
					"call SetTimeOfDayScale(0)", "elseif count == 35 then", "call Set(-2)", "elseif count == 37 then",
					"call SetTimeOfDayScale(1)", "endif", "endfunction", "function main takes nothing returns nothing",
					"call HearAllUnits()", "call Set(12)", "call Hear(0, 6)", "call Hear(4, 18)", "call Hear(0, 18)",
					"call Hear(2, 0.5)", "call TimerStart(CreateTimer(), 1, true, function Tick)", "endfunction");
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n";
			return "[x001]" + unit + "abilList=Ashm\n[x002]" + unit + "HP=5000\nregenHP=2\nregenType=night\n[x003]" + unit
					+ "manaN=5000\nmana0=100\nregenMana=2\nabilList=Ambt\nisbldg=1\npathTex=own4\n[x004]" + unit
					+ "canSleep=1\n[x005]" + unit + "abilList=Ault\nregenHP=2\nregenType=day\nHP=5000\n";
		}

		@Override
		String abilities() {
			return "[Ashm]\ncode=Ashm\nlevels=1\nDataA1=1.5\nDataB1=2\nDataC1=1\nDataD1=0\n[Ambt]\ncode=Ambt\nlevels=1\nDataA1=2"
					+ "\nDataB1=2\nDataC1=10\nDataD1=50\nDataE1=1\nArea1=300\ntargs1=ground,friend\n[Ault]\ncode=Ault\nlevels=1\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 1; i <= 5; i++) {
					final CUnit unit = game.place("x00" + i, i == 4 ? 12 : i == 5 ? 1 : 0, 600 * i, i == 4 ? 3500 : 1000);
					if (unit.getMaximumLife() == 5000) {
						unit.setLife(game.game, 1000);
					}
				}
			}
		}
	}

	@Test
	void everythingFollowsTheClock() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Days());
		game.playTo(2);
		final CUnit hider = game.unit("x001", 0, 0);
		final CUnit byNight = game.unit("x002", 0, 0);
		final CUnit well = game.unit("x003", 0, 0);
		final CUnit creep = game.unit("x004", 12, 0);
		final CUnit byDay = game.unit("x005", 1, 0);
		final StringBuilder nights = new StringBuilder();
		boolean before = game.game.isNight();
		int since = 0;
		for (int step = 3; step <= END; step++) {
			final float life = byNight.getLife();
			final float mana = well.getMana();
			final float dayLife = byDay.getLife();
			game.playTo(step);
			final boolean night = game.game.isNight();
			if (night != before) {
				before = night;
				since = step;
				nights.append(night ? " night " : " day ").append(Math.round((step * 10f) / SECOND) / 10f);
			}
			if ((step - since) > 1) {
				final String when = "step " + step + (night ? " at night" : " by day");
				assertEquals(night, byNight.getLife() > life, when);
				assertEquals(night, well.getMana() > mana, when);
				assertEquals(!night, byDay.getLife() > dayLife, when);
				assertEquals(night, creep.isNaturallyAsleep(), when);
			}
			if ((step - since) > (4 * SECOND)) {
				assertEquals(night, hider.getInvisLevels() > 0, "hidden in step " + step);
				assertEquals(night ? 800 : 1400, hider.getCurrentSightRadius(game.game), "step " + step);
			}
			assertTrue((step - since) <= 1 || byDay.getCurrentSightRadius(game.game) == 1400, "Ultravision in step " + step);
		}
		assertEquals(" night 6.1 day 14.0 night 23.1 day 31.0 night 35.0", nights.toString());
		assertEquals(List.of("121: hour 18.000", "240: hour 5.900", "240: hour 5.900", "400: hour 1.000",
				"461: hour 0.000", "700: hour 22.000"),
				game.said.stream().filter(said -> said.contains("hour")).collect(Collectors.toList()));
		game.close();
	}

	@Test
	void theSameFromASaveAtAnyTime() throws IOException {
		assertEquals("", ContinuedGame.differences(new Days(), 10, END - 20, 19, END));
	}

	@Test
	void theSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Days(), END);
	}
}

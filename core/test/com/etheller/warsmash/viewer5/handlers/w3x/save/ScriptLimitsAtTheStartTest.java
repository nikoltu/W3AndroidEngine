package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/** What is left of a map whose script runs without end while it starts, and thousands of threads and triggers at once. */
class ScriptLimitsAtTheStartTest {
	private static final int STEPS = 20;
	private static final String NATIVES = String.join("\n", "type event extends agent",
			"type triggeraction extends handle", "native ExecuteFunc takes string f returns nothing",
			"native TriggerSleepAction takes real r returns nothing", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean p returns event",
			"native GetTriggeringTrigger takes nothing returns trigger", "");

	/** What the script says until the last step, with the game saved and loaded after the given one. */
	private static List<String> said(final int save, final boolean lua, final String... script) throws IOException {
		final SameScriptBothWays.Told story = new SameScriptBothWays.Told(NATIVES + String.join("\n", script) + "\n") {
			@Override
			boolean inLua() {
				return lua;
			}
		};
		ContinuedGame game = new ContinuedGame(story);
		game.playTo(save);
		final List<String> said = new ArrayList<>(game.said);
		final ContinuedGame loaded = ContinuedGame.load(story, game.save());
		game.close();
		game = loaded;
		game.playTo(STEPS);
		said.addAll(game.said);
		game.close();
		return said;
	}

	private static List<String> endless(final String... main) throws IOException {
		final List<String> script = new ArrayList<>(Arrays.asList("globals", "integer rounds = 0", "integer ticks = 0",
				"endglobals", "function Tick takes nothing returns nothing", "set ticks = ticks + 1",
				"if ticks == 5 and rounds > 1000 then", "call Say(\"ticks\")", "endif", "endfunction",
				"function Endless takes nothing returns nothing",
				"call TimerStart(CreateTimer(), 0.1, true, function Tick)", "loop", "set rounds = rounds + 1", "endloop",
				"endfunction", "function main takes nothing returns nothing"));
		script.addAll(Arrays.asList(main));
		script.add("endfunction");
		final List<String> texts = new ArrayList<>();
		for (final String line : said(6, false, script.toArray(new String[0]))) {
			texts.add(line.substring(line.indexOf(' ') + 1));
		}
		return texts;
	}

	@NoSurvivedErrors.Expected("the start of the script runs without end and is stopped")
	@Test
	void whatAnEndlessStartBeganGoesOn() throws IOException {
		assertEquals(Arrays.asList("ticks"), endless("call Endless()", "call Say(\"never\")"));
		assertEquals(Arrays.asList("goes on", "ticks"), endless("call ExecuteFunc(\"Endless\")", "call Say(\"goes on\")"));
	}

	@Test
	void tenThousandWaitingThreadsAndTriggersGoOnInOrderAfterALoad() throws IOException {
		final String[] script = { "globals", "integer threads = 0", "integer triggers = 0", "integer woken = 0",
				"integer woke = 0", "integer ran = 0", "endglobals", "function Wait takes nothing returns nothing",
				"local integer me = threads", "set threads = threads + 1",
				"call TriggerSleepAction(0.1 + (me - me / 7 * 7) * 0.1)", "set woken = woken + 1",
				"set woke = woke * 31 + me", "endfunction", "function Act takes nothing returns nothing",
				"set triggers = triggers + 1", "set ran = ran * 31 + GetHandleId(GetTriggeringTrigger())", "endfunction",
				"function Many takes nothing returns nothing", "local integer i = 0", "local trigger t", "loop",
				"exitwhen i == 500", "call ExecuteFunc(\"Wait\")", "set t = CreateTrigger()",
				"call TriggerRegisterTimerEvent(t, 0.35, false)", "call TriggerAddAction(t, function Act)",
				"set i = i + 1", "endloop", "endfunction", "function Tell takes nothing returns nothing",
				"call Say(I2S(woken) + \" \" + I2S(triggers) + \" \" + I2S(woke) + \" \" + I2S(ran))", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i == 20",
				"call ExecuteFunc(\"Many\")", "set i = i + 1", "endloop",
				"call TimerStart(CreateTimer(), 0.95, false, function Tell)", "endfunction" };
		final List<String> late = said(STEPS - 1, false, script);
		assertEquals(1, late.size());
		assertEquals("10000 10000", String.join(" ", Arrays.copyOfRange(late.get(0).split(" "), 1, 3)));
		assertEquals(late, said(6, false, script));
		assertEquals(late, said(6, true, script));
	}
}

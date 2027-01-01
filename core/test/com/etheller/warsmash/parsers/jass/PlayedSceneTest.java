package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Two scenes of a map, one right after the other, played to the end and skipped at every kind of moment, by a JASS and
 * a Lua script, with the interface told at once and at the end of the step: what the scenes were to do is done once,
 * and the interface is the player's again.
 */
class PlayedSceneTest {
	private static final String NATIVES = String.join("\n", "type playerevent extends eventid", "type playercolor extends handle", "type playerstate extends handle",
			"native Owner takes nothing returns player",
			"native EndCinematicEvent takes nothing returns playerevent",
			"native Blue takes nothing returns playercolor",
			"native CreateTrigger takes nothing returns trigger",
			"native TriggerAddAction takes trigger t, code c returns triggeraction",
			"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
			"native TriggerExecute takes trigger t returns nothing",
			"native TriggerSleepAction takes real timeout returns nothing",
			"native SetPlayerState takes player p, playerstate s, integer value returns nothing",
			"native GetPlayerState takes player p, playerstate s returns integer",
			"native Gold takes nothing returns playerstate",
			"native ShowInterface takes boolean flag, real fade returns nothing",
			"native EnableUserControl takes boolean b returns nothing",
			"native ForceCinematicSubtitles takes boolean flag returns nothing",
			"native SetCinematicScene takes integer id, playercolor c, string who, string text, real time, real voice returns nothing",
			"native EndCinematicScene takes nothing returns nothing", "");

	private static final String JASS = NATIVES + String.join("\n", "globals", "boolean skipped = false",
			"boolean running = false", "trigger second = null", "trigger skip = null", "endglobals",
			"function Say takes string who, string text, real time returns nothing", "if skipped then", "return", "endif",
			"call SetCinematicScene('hfoo', Blue(), who, text, time + 1.0, time)",
			"loop", "exitwhen skipped or time <= 0", "call TriggerSleepAction(0.5)", "set time = time - 0.5", "endloop",
			"endfunction",
			"function Mode takes boolean on returns nothing", "call ShowInterface(not on, 0.5)",
			"call EnableUserControl(not on)", "call ForceCinematicSubtitles(on)", "set running = on", "if not on then",
			"call EndCinematicScene()", "endif", "endfunction",
			"function Pay takes integer gold returns nothing",
			"call SetPlayerState(Owner(), Gold(), GetPlayerState(Owner(), Gold()) + gold)",
			"endfunction",
			"function First takes nothing returns nothing", "set skipped = false", "call Mode(true)",
			"call Say(\"Thrall\", \"One.\", 3)", "call Say(null, null, 2)", "call Pay(10)", "call Mode(false)",
			"call TriggerExecute(second)", "endfunction",
			"function Second takes nothing returns nothing", "set skipped = false", "call Mode(true)",
			"call Say(\"Jaina\", \"Two.\", 2)", "call Pay(200)", "call Mode(false)", "endfunction",
			"function Skip takes nothing returns nothing", "if running then", "set skipped = true", "endif", "endfunction",
			"function main takes nothing returns nothing", "local trigger first = CreateTrigger()",
			"set second = CreateTrigger()", "set skip = CreateTrigger()", "call TriggerAddAction(first, function First)",
			"call TriggerAddAction(second, function Second)", "call TriggerAddAction(skip, function Skip)",
			"call TriggerRegisterPlayerEvent(skip, Owner(), EndCinematicEvent())", "call TriggerExecute(first)",
			"endfunction", "");

	private static final String LUA = String.join("\n", "skipped, running = false, false",
			"local gold = Gold()",
			"local function Say(who, text, time) if skipped then return end",
			"SetCinematicScene(1751543663, Blue(), who, text, time + 1.0, time)",
			"while not skipped and time > 0 do TriggerSleepAction(0.5) time = time - 0.5 end end",
			"local function Mode(on) ShowInterface(not on, 0.5) EnableUserControl(not on) ForceCinematicSubtitles(on)",
			"running = on if not on then EndCinematicScene() end end",
			"local function Pay(sum) SetPlayerState(Owner(), gold, GetPlayerState(Owner(), gold) + sum) end",
			"local first, second, skip = CreateTrigger(), CreateTrigger(), CreateTrigger()",
			"TriggerAddAction(first, function() skipped = false Mode(true) Say('Thrall', 'One.', 3) Say('', '', 2)",
			"Pay(10) Mode(false) TriggerExecute(second) end)",
			"TriggerAddAction(second, function() skipped = false Mode(true) Say('Jaina', 'Two.', 2) Pay(200) Mode(false) end)",
			"TriggerAddAction(skip, function() if running then skipped = true end end)",
			"TriggerRegisterPlayerEvent(skip, Owner(), EndCinematicEvent())", "TriggerExecute(first)");

	private static void constant(final NativeTestWorld world, final String name, final String type, final Object value) {
		world.program.getJassNativeManager().createNative(name,
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType(type), value));
	}

	private static List<String> play(final boolean lua, final boolean thread, final int... escapes) throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		final List<String> told = new ArrayList<>();
		final Deque<Runnable> frame = new ArrayDeque<>();
		world.renderSide = thread ? frame::add : Runnable::run;
		final int start = world.game.getGameTurnTick();
		world.interfaceCalls = (name, args) -> told.add((world.game.getGameTurnTick() - start) + " " + name
				+ (name.equals("setCinematicScene") ? " " + args[2] + ": " + args[3] : args == null ? "" : " " + args[0]));
		constant(world, "EndCinematicEvent", "playerevent", JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC);
		constant(world, "Owner", "player", world.game.getPlayer(0));
		constant(world, "Gold", "playerstate", CPlayerState.RESOURCE_GOLD);
		constant(world, "Blue", "playercolor", CPlayerColor.getColorByIndex(1));
		new SmashJassParser(new StringReader(lua ? NATIVES : JASS)).scanAndParse("scene.j", world.program);
		world.program.initialize();
		final int gold = world.game.getPlayer(0).getGold();
		final GlobalScope globals = world.program.getGlobalScope();
		LuaEnvironment environment = null;
		if (lua) {
			environment = new LuaEnvironment(globals, new LuaEnvironment.Host() {
				@Override
				public LuaRandomSource random() {
					return () -> 4;
				}

				@Override
				public void print(final String text) {
				}

				@Override
				public double gameSeconds() {
					return 0;
				}

				@Override
				public long startTimeSeconds() {
					return 0;
				}
			});
			environment.queue(environment.loadChunk(LUA.getBytes(StandardCharsets.UTF_8), "scene.lua"), true);
		}
		else {
			final JassThread main = globals.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY);
			main.setSleepEndsThread(true);
			globals.queueThread(main);
		}
		final CPlayerUnitOrderExecutor player = new CPlayerUnitOrderExecutor(world.game, 0);
		for (int step = 0; step < 400; step++) {
			for (final int escape : escapes) {
				if (escape == step) {
					player.issueGuiPlayerEvent(JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId());
				}
			}
			world.game.update();
			while (!frame.isEmpty()) {
				frame.poll().run();
			}
		}
		if (environment != null) {
			environment.close();
		}
		assertEquals(210, world.game.getPlayer(0).getGold() - gold, "what the scenes do is done, and once: " + told);
		return told;
	}

	private static List<String> withoutSteps(final List<String> told) {
		final List<String> what = new ArrayList<>();
		for (final String line : told) {
			what.add(line.substring(line.indexOf(' ') + 1));
		}
		return what;
	}

	private static int lastStep(final List<String> told) {
		final String last = told.get(told.size() - 1);
		return Integer.parseInt(last.substring(0, last.indexOf(' ')));
	}

	@Test
	void aSkipShortensTheSceneThatRuns() throws Exception {
		for (final boolean lua : new boolean[] { false, true }) {
			final int whole = lastStep(play(lua, true));
			final int firstSkipped = lastStep(play(lua, true, 30));
			assertTrue(firstSkipped < (whole - 60), firstSkipped + " of " + whole);
			assertTrue(lastStep(play(lua, true, 30, 60)) < firstSkipped);
		}
	}

	@Test
	void aSkipAtAnyStepLeavesNothingOfTheScenesBehind() throws Exception {
		for (int step = 0; step < 400; step++) {
			for (final boolean lua : new boolean[] { false, true }) {
				final List<String> what = withoutSteps(play(lua, true, step));
				final String at = (lua ? "Lua, step " : "step ") + step + " " + what;
				assertEquals(2, Collections.frequency(what, "showInterface false"), at);
				assertEquals(2, Collections.frequency(what, "showInterface true"), at);
				assertEquals(Arrays.asList("showInterface true", "enableUserControl true", "forceCinematicSubtitles false",
						"endCinematicScene"), what.subList(what.size() - 4, what.size()), at);
			}
		}
	}

	@Test
	void theScenesEndTheSameHoweverTheyArePlayedAndSkipped() throws Exception {
		final int[][] escapes = { {}, { 0 }, { 1, 2 }, { 30 }, { 30, 30, 31 }, { 75 }, { 110 }, { 120, 150 }, { 390 } };
		for (final int[] moments : escapes) {
			final String at = Arrays.toString(moments);
			final List<String> direct = play(false, false, moments);
			assertEquals(withoutSteps(direct), withoutSteps(play(false, true, moments)), at);
			assertEquals(withoutSteps(direct), withoutSteps(play(true, false, moments)), at);
			assertEquals(withoutSteps(direct), withoutSteps(play(true, true, moments)), at);
			final List<String> what = withoutSteps(direct);
			assertEquals(2, Collections.frequency(what, "showInterface false"), at + what);
			assertEquals(2, Collections.frequency(what, "showInterface true"), at + what);
			assertEquals(Arrays.asList("showInterface true", "enableUserControl true",
					"forceCinematicSubtitles false", "endCinematicScene"), what.subList(what.size() - 4, what.size()), at);
			assertTrue(what.contains("setCinematicScene Jaina: Two."), at + what);
		}
		assertTrue(withoutSteps(play(false, false)).contains("setCinematicScene : "), "a line of nobody");
	}
}

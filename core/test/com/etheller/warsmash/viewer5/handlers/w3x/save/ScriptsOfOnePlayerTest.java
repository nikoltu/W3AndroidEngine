package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;

/** Two machines play one map whose script does something for the first player only: both stay in the same game. */
class ScriptsOfOnePlayerTest {
	private static final int STEPS = 40;
	private static final String NATIVES = String.join("\n", "native GetLocalPlayer takes nothing returns player",
			"type ability extends agent", "type location extends agent", "type trackable extends agent",
			"native Location takes real x, real y returns location",
			"native CreateTrackable takes string path, real x, real y, real facing returns trackable",
			"native TriggerRegisterTrackableHitEvent takes trigger t, trackable x returns event",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
			"native DestroyTimer takes timer t returns nothing",
			"native BlzGetItemAbilityByIndex takes item i, integer index returns ability",
			"native TerrainDeformCrater takes real x, real y, real r, real d, integer t, boolean b returns handle", "globals",
			"unit chosen = null", "item thing = null", "location place = null", "timer clock = null", "integer round = 0", "endglobals",
			"function Nothing takes nothing returns nothing", "endfunction",
			"function Hit takes nothing returns nothing", "call Say(\"hit\")", "endfunction",
			"function Mark takes trackable mark returns nothing", "local trigger t = CreateTrigger()",
			"call TriggerRegisterTrackableHitEvent(t, mark)", "call TriggerAddAction(t, function Hit)", "endfunction", "");

	/** A round of the script comes every seven steps; each of the two games after the steps, the first player's first. */
	private static List<ContinuedGame> played(final String... round) throws IOException {
		final List<ContinuedGame> games = new ArrayList<>();
		for (int player = 0; player < 2; player++) {
			final ContinuedGame game = new ContinuedGame(new RandomWorld(RandomWorld.Kind.HEROES, List.of(),
					NATIVES + "\nfunction Round takes nothing returns nothing\nlocal unit u = Pick(2)\n"
							+ "set round = round + 1\n" + String.join("\n", round) + "\nset u = null\nendfunction",
					"call TimerStart(CreateTimer(), 0.35, true, function Round)", 0));
			TestObjects.set(game.viewer(), "localPlayerIndex", player);
			games.add(game);
		}
		for (int step = 1; step <= STEPS; step++) {
			games.get(0).playTo(step);
			games.get(1).playTo(step);
			assertEquals(games.get(1).checksum(), games.get(0).checksum(), "the game in step " + step);
		}
		return games;
	}

	private static String forTheFirst(final String... lines) {
		return "if GetLocalPlayer() == Player(0) then\n" + String.join("\n", lines) + "\nendif";
	}

	private static void close(final List<ContinuedGame> games) {
		games.forEach(ContinuedGame::close);
	}

	@Test
	void aRemovedUnitKeptInAVariableThereDoesNotRenumberTheUnitsToCome() throws IOException {
		final List<ContinuedGame> games = played("if round == 1 then", forTheFirst("set chosen = u"), "call RemoveUnit(u)",
				"elseif round == 3 then", "set u = CreateUnit(Player(0), 'x001', 500, 500, 0)", "endif");
		final CUnit one = games.get(0).unit("x001", 0, last(games.get(0)));
		final CUnit other = games.get(1).unit("x001", 0, last(games.get(1)));
		assertEquals(500, one.getX());
		assertEquals(other.getHandleId(), one.getHandleId());
		assertNotEquals(other.getScriptHandleId(), one.getScriptHandleId(), "the numbers for scripts, as in 1.29");
		close(games);
	}

	private static int last(final ContinuedGame game) {
		int count = 0;
		for (final CUnit unit : game.game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && unit.getTypeId().toString().equals("x001")) {
				count++;
			}
		}
		return count - 1;
	}

	@Test
	void aTimerThereChangesNothing() throws IOException {
		close(played("if round == 2 then",
				forTheFirst("set clock = CreateTimer()", "call TimerStart(clock, 0.1, true, function Nothing)",
						"call TriggerRegisterTimerEvent(CreateTrigger(), 0.2, true)"),
				"elseif round == 4 then", forTheFirst("call DestroyTimer(clock)"), "endif"));
	}

	@Test
	void aCraterThereChangesNothing() throws IOException {
		close(played("if round == 2 then", forTheFirst("call TerrainDeformCrater(600, 600, 300, 50, 500, false)"), "endif"));
	}

	@Test
	void anAbilityOfAnItemAskedForThereDoesNotRenumberWhatComes() throws IOException {
		final List<ContinuedGame> games = played("if round == 2 then", "set thing = CreateItem('xi01', 900, 900)",
				forTheFirst("if BlzGetItemAbilityByIndex(thing, 0) != null then", "call Say(\"has one\")", "endif"),
				"elseif round == 3 then", "call CreateUnit(Player(0), 'x001', 500, 500, 0)", "endif");
		assertTrue(games.get(0).said.stream().anyMatch(line -> line.endsWith("has one")));
		close(games);
	}

	@Test
	void aPressedTrackableIsTheSameOneThoughAHandleWasMadeThereBefore() throws IOException {
		final List<ContinuedGame> games = played("if round == 2 then", forTheFirst("set place = Location(1, 1)"),
				"call Mark(CreateTrackable(\"a.mdx\", 500, 500, 0))", "call CreateTrackable(\"b.mdx\", 700, 500, 0)", "endif");
		final List<CTrackable> there = games.get(0).game.getTrackables();
		final List<CTrackable> here = games.get(1).game.getTrackables();
		assertNotEquals(there.get(0).getHandleId(), here.get(0).getHandleId());
		for (final ContinuedGame game : games) {
			game.game.getDefaultPlayerUnitOrderExecutor(0).trackableEvent(there.get(0).getCommandNumber(), true);
			game.playTo(STEPS + 2);
			assertEquals(1, game.said.stream().filter(line -> line.endsWith(": hit")).count());
		}
		close(games);
	}
}

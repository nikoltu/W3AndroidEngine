package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ScriptBenchWorld;
import com.etheller.warsmash.testing.ExecutedCode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

/**
 * What the steps of a game spend their time in is compiled when the Android app is installed. A method that is new or
 * was split off starts without a line in android/baseline-prof.txt, and the first battles of a player crawl.
 */
class StepsCompiledAheadTest {
	/** Of all a scene executes; a method not compiled takes some fifteen times as long. */
	private static final double MUCH = 0.004;
	/** The libraries of the tests. */
	private static final String[] NOT_IN_THE_APP = { "org/junit/", "org/opentest4j/" };

	@Test
	void whatTheStepsUseMuchIsInTheProfile() throws Exception {
		final List<ExecutedCode.Section> sections = ExecutedCode.run(Scenes.class,
				List.of("-Dwarsmash.lua.native=" + System.getProperty("warsmash.lua.native")));
		assertEquals(4, sections.size());
		assertEquals("", String.join("\n", ExecutedCode.notCompiledAhead(sections, MUCH, NOT_IN_THE_APP)));
	}

	/** Played in the Java that counts. */
	static final class Scenes {
		public static void main(final String[] args) throws Exception {
			play("a battle", new StepBenchWorld(300), 160);
			play("a map with triggers", ScriptBenchWorld.fight(200), 160);
			play("a map with a script in Lua", ScriptBenchWorld.luaFight(200), 160);
			final AIPlayersWorld computers = AIPlayersWorld.planned(AIPlayersWorld.Ground.OPEN, 0,
					new AIPlayersWorld.Plan(4));
			ExecutedCode.forget();
			for (int i = 0; i < 2000; i++) {
				computers.game.update();
			}
			ExecutedCode.section("computer players");
			System.exit(0);
		}

		private static void play(final String name, final StepBenchWorld world, final int steps) {
			ExecutedCode.forget();
			for (int i = 0; i < steps; i++) {
				world.order();
				world.game.update();
			}
			ExecutedCode.section(name);
		}
	}
}

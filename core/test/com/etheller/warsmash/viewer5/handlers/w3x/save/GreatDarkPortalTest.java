package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A Dark Portal of a few units brings them at once; one of very many brings them a few in a step. */
class GreatDarkPortalTest {
	private static final int MOST_IN_A_STEP = 12;

	private static ScriptedGame game(final int count) throws IOException {
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data()
				.units("[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "castpt=0", "abilList=ANdp", "[x003]",
						ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0")
				.abilities("[ANdp]", "code=ANdp", "levels=1", "DataA1=x003", "DataB1=" + count, "DataC1=" + count, "Dur1=1",
						"Rng1=900", "Cool1=1"));
		game.playTo(1);
		return game;
	}

	private static int units(final ScriptedGame game) {
		return game.simulation.getUnitsIncludingNew().size();
	}

	@Test
	void aFewComeInOneStep() throws IOException {
		final ScriptedGame game = game(MOST_IN_A_STEP);
		try {
			final CUnit caster = game.unit("x002", 0, 1000, 1000);
			assertTrue(caster.order(game.simulation, OrderIds.darkportal, new AbilityPointTarget(1100, 1100)));
			for (int i = 0; (i < 60) && (units(game) == 1); i++) {
				game.step(1);
			}
			assertEquals(1 + MOST_IN_A_STEP, units(game));
			game.step(60);
			assertEquals(1 + MOST_IN_A_STEP, units(game));
		}
		finally {
			game.close();
		}
	}

	@Test
	void veryManyComeAFewInAStepFromTwoPortalsOfOneCaster() throws IOException {
		final ScriptedGame game = game(99999);
		try {
			final CUnit caster = game.unit("x002", 0, 1000, 1000);
			assertTrue(caster.order(game.simulation, OrderIds.darkportal, new AbilityPointTarget(1100, 1100)));
			int before = units(game);
			for (int i = 0; i < 160; i++) {
				if (i == 25) {
					assertTrue(caster.order(game.simulation, OrderIds.darkportal, new AbilityPointTarget(1600, 1100)));
				}
				game.step(1);
				final int now = units(game);
				assertTrue((now - before) <= (2 * MOST_IN_A_STEP), (now - before) + " units in a step");
				before = now;
			}
			// A portal brings 500 at the most.
			assertEquals(1 + 500 + 500, before);
		}
		finally {
			game.close();
		}
	}
}

package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;

/** A computer player's group goes aboard a zeppelin in the real simulation. */
class ZeppelinBoardingTest {
	private static final int RING = 16;

	@Test
	void aPassengerThatFindsNoWayThroughTheOthersIsFetched() throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.even(AIPlayersWorld.Ground.ISLANDS, 0, AIDifficulty.NORMAL);
		final CSimulation game = world.game;
		final AIController ai = world.ai.get(0).getController();
		steps(game, 40);
		final float[] shore = world.shore(0, false);
		final float[] landing = world.shore(0, true);
		final CUnit zeppelin = unit(game, "nzep", shore[0] + 600, shore[1] - 600);
		final CUnit passenger = unit(game, "aSho", shore[0], shore[1]);
		for (int i = 0; i < RING; i++) {
			final double angle = (2 * Math.PI * i) / RING;
			unit(game, "aFoo", shore[0] + (float) (150 * StrictMath.cos(angle)),
					shore[1] + (float) (150 * StrictMath.sin(angle))).setPaused(true, game);
		}
		steps(game, 4);
		ai.attackCaptain.addMember(passenger);
		ai.loadZepWave((int) landing[0], (int) landing[1]);
		assertEquals(1, ai.zepWaves.size());
		for (int i = 0; (i < 60) && !zeppelin.getCargoData().contains(passenger); i++) {
			steps(game, 20);
		}
		assertTrue(zeppelin.getCargoData().contains(passenger));
	}

	private static CUnit unit(final CSimulation game, final String type, final float x, final float y) {
		return game.createUnit(War3ID.fromString(type), 0, x, y, 0);
	}

	private static void steps(final CSimulation game, final int count) {
		for (int i = 0; i < count; i++) {
			game.update();
		}
	}
}

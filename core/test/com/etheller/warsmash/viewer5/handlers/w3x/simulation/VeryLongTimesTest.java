package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** Times as long as a map maker writes for "never". */
class VeryLongTimesTest {
	private static final float[] LONG = { 100000000, 999999999, 2147483647, 1e30f };
	private static final War3ID SPELL = War3ID.fromString("AHtb");

	@Test
	void aCooldownIsNotOverAtOnce() throws IOException {
		final StepBenchWorld world = new StepBenchWorld();
		final CSimulation game = world.game;
		final CUnit hero = world.unit(StepBenchWorld.HERO, 0, 1000, 1000);
		game.update();
		for (final float seconds : LONG) {
			hero.beginCooldown(game, SPELL, seconds);
			game.update();
			assertTrue(hero.getCooldownRemainingTicks(game, SPELL) > 1000000, seconds + " s");
			assertTrue(hero.getCooldownLengthDisplayTicks(game, SPELL) > 1000000, seconds + " s");
		}
	}

	@Test
	void aTimerDoesNotEndAtOnce() throws IOException {
		final CSimulation game = new StepBenchWorld().game;
		game.update();
		final int[] fired = new int[1];
		for (final float seconds : LONG) {
			final CTimer timer = new CTimer() {
				@Override
				public void onFire(final CSimulation simulation) {
					fired[0]++;
				}
			};
			timer.setTimeoutTime(seconds);
			timer.start(game);
		}
		for (int i = 0; i < 20; i++) {
			game.update();
		}
		assertEquals(0, fired[0]);
	}
}

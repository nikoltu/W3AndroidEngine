package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A group whose units all patrol to the same point, where only one of them can stand. All units are made up. */
class PatrolOfAGroupTest {
	private static final int SECOND = 20;
	private static final int ORDERED = 2;
	private static final int END = 75 * SECOND;
	private static final int COUNT = 10;
	private static final float NORTH = 3000;

	private static final class Patrol extends ContinuedGame.Story {
		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER;
			return "[c001]\n" + man + "\n[c002]\n" + man.replace("collision=16", "collision=32").replace("spd=270", "spd=170")
					+ "\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < COUNT; i++) {
					game.place(typeOf(i), 0, 2440 + ((i % 3) * 140), 1700 + ((i / 3) * 190));
				}
			}
			else if (step == ORDERED) {
				for (int i = 0; i < COUNT; i++) {
					game.order(unit(game, i), "CAbilityMove", OrderIds.patrol, 2600, NORTH, false);
				}
			}
		}
	}

	private static String typeOf(final int number) {
		return (number % 5) == 4 ? "c002" : "c001";
	}

	private static CUnit unit(final ContinuedGame game, final int number) {
		return game.unit(typeOf(number), 0, (number % 5) == 4 ? number / 5 : number - (number / 5));
	}

	@Test
	void noneStandsForLongAtTheEndAndAllKeepComingBack() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Patrol());
		game.playTo(ORDERED);
		final int[] stands = new int[COUNT];
		final int[] turns = new int[COUNT];
		final boolean[] north = new boolean[COUNT];
		int longest = 0;
		for (int step = ORDERED + 1; step <= END; step++) {
			final float[] x = new float[COUNT];
			final float[] y = new float[COUNT];
			for (int i = 0; i < COUNT; i++) {
				x[i] = unit(game, i).getX();
				y[i] = unit(game, i).getY();
			}
			game.playTo(step);
			for (int i = 0; i < COUNT; i++) {
				final CUnit unit = unit(game, i);
				stands[i] = (unit.getX() != x[i]) || (unit.getY() != y[i]) ? 0 : stands[i] + 1;
				longest = Math.max(longest, stands[i]);
				if (north[i] ? unit.getY() < (NORTH - 500) : unit.getY() > (NORTH - 200)) {
					north[i] = !north[i];
					turns[i]++;
				}
			}
		}
		game.close();
		assertTrue(longest <= (10 * SECOND), "one stood for " + longest + " steps");
		for (int i = 0; i < COUNT; i++) {
			assertTrue(turns[i] >= 6, "unit " + i + " turned " + turns[i] + " times");
		}
	}

	@Test
	void itGoesOnTheSameFromItsSaves() throws IOException {
		assertEquals("", ContinuedGame.differences(new Patrol(), 4 * SECOND, 14 * SECOND, 2 * SECOND, 20 * SECOND));
	}

	@Test
	void itGoesOnTheSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Patrol(), 20 * SECOND);
	}
}

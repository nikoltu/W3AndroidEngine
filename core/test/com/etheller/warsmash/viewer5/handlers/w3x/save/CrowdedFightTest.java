package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Fifty against fifty on an attack-move, in open ground and at a narrow pass. All units are made up. */
class CrowdedFightTest {
	private static final int SECOND = 20;
	private static final int EACH = 50;
	private static final float MIDDLE = 2048;
	private static final int ORDERED = 4;
	private static final float REACH = 90;

	private static final class Crowds extends ContinuedGame.Story {
		/** Half the cells the pass is wide; 0 without one. */
		private final int pass;

		Crowds(final int pass) {
			this.pass = pass;
		}

		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER.replace("regenHP=0.25", "regenHP=0");
			final String shot = "\nweapTp1=missile\nMissilespeed=900\nMissileHoming=1";
			return "[c001]\n" + man + "\n[c002]\n" + man + "\nrangeN1=500" + shot + "\n[c003]\n" + man
					+ "\ncollision=32\nHP=1200\nspd=320\n[c004]\n" + man + "\ncollision=48\nrangeN1=900\nminRange=250\nHP=400"
					+ shot + "\n";
		}

		@Override
		OldSaveWorld.Ground ground() {
			if (this.pass == 0) {
				return super.ground();
			}
			final int middle = OldSaveWorld.CELLS / 2;
			return (x, y) -> (short) ((Math.abs(x - middle) < 4) && (Math.abs(y - middle) > this.pass) ? 0x0a : 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < (EACH * 2); i++) {
					final int number = i / 2;
					game.place("c00" + "1112223114".charAt(number % 10), i & 1,
							MIDDLE + (((i & 1) == 0 ? -1 : 1) * (350 + ((number / 10) * 100))),
							(MIDDLE - 450) + ((number % 10) * 100));
				}
			}
			else if (step == ORDERED) {
				for (final CUnit unit : game.game.getUnits()) {
					game.order(unit, "CAbilityAttack", OrderIds.attack,
							MIDDLE + (unit.getPlayerIndex() == 0 ? 900 : -900), MIDDLE, false);
				}
			}
		}
	}

	/** The longest any man with a sword stood within reach of an enemy without a swing, in steps. */
	private static int longestIdleBesideAnEnemy(final int pass, final int end) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Crowds(pass));
		game.playTo(ORDERED);
		final List<CUnit> all = new ArrayList<>(game.game.getUnits());
		assertEquals(EACH * 2, all.size());
		final int[] idle = new int[all.size()];
		final int[] cooldown = new int[all.size()];
		int longest = 0;
		for (int step = ORDERED + 1; step <= end; step++) {
			game.playTo(step);
			for (int i = 0; i < idle.length; i++) {
				final CUnit unit = all.get(i);
				final boolean strikes = unit.getCooldownEndTime() != cooldown[i];
				cooldown[i] = unit.getCooldownEndTime();
				if (unit.isDead() || strikes || (unit.getLastWalkTick() >= (game.game.getGameTurnTick() - 1))
						|| (unit.getCurrentAttacks().get(0).getRange() > REACH) || !hasEnemyInReach(all, unit)) {
					idle[i] = 0;
				}
				else {
					longest = Math.max(longest, ++idle[i]);
				}
			}
		}
		return longest;
	}

	private static boolean hasEnemyInReach(final List<CUnit> all, final CUnit unit) {
		for (final CUnit other : all) {
			if ((other.getPlayerIndex() != unit.getPlayerIndex()) && !other.isDead() && unit.canReach(other, REACH)) {
				return true;
			}
		}
		return false;
	}

	@Test
	void nobodyStandsIdleBesideAnEnemyInOpenGround() throws IOException {
		assertStrikesWithin(longestIdleBesideAnEnemy(0, 40 * SECOND));
	}

	@Test
	void nobodyStandsIdleBesideAnEnemyAtANarrowPass() throws IOException {
		assertStrikesWithin(longestIdleBesideAnEnemy(3, 40 * SECOND));
	}

	/** The cooldown is 1.4 s, and a man held up looks round every half second. */
	private static void assertStrikesWithin(final int idle) {
		assertEquals(0, Math.max(0, idle - ((5 * SECOND) / 2)), "stood " + idle + " steps");
	}

	@Test
	void theFightGoesOnTheSameFromItsSaves() throws IOException {
		assertEquals("", ContinuedGame.differences(new Crowds(3), 3 * SECOND, 15 * SECOND, 3 * SECOND, 20 * SECOND));
	}

	@Test
	void theFightIsTheSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Crowds(3), 12 * SECOND);
	}
}

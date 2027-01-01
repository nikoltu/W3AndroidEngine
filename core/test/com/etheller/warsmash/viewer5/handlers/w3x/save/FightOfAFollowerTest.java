package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit told to follow a friend takes on an enemy on the way. All units are made up. */
class FightOfAFollowerTest {
	private static final int SECOND = 20;
	private static final int ORDERED = 2;
	private static final int REACHED = 3 * SECOND;
	private static final int WALKS_ON = REACHED + SECOND;
	private static final int END = 15 * SECOND;

	private static final class Escort extends ContinuedGame.Story {
		/** Whether the friend walks on after the fight. */
		private final boolean friendWalks;
		/** Whether the enemy dies while the unit is still on its way to it. */
		private final boolean diesEarly;

		Escort(final boolean friendWalks, final boolean diesEarly) {
			this.friendWalks = friendWalks;
			this.diesEarly = diesEarly;
		}

		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER.replace("acquire=600", "acquire=500");
			final String unarmed = man.replace("weapsOn=1", "weapsOn=0");
			return "[c001]\n" + man + "\n[c002]\n" + unarmed + "\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("c002", 0, 1400, 2100);
				game.place("c001", 0, 1400, 1700);
				game.place("c002", 1, 1850, 2000);
			}
			else if (step == ORDERED) {
				game.order(game.unit("c001", 0, 0), "CAbilityMove", OrderIds.smart, game.unit("c002", 0, 0).getHandleId(),
						false);
			}
			else if (step == (this.diesEarly ? 30 : REACHED)) {
				game.unit("c002", 1, 0).kill(game.game);
			}
			else if ((step == WALKS_ON) && this.friendWalks) {
				game.order(game.unit("c002", 0, 0), "CAbilityMove", OrderIds.move, 800, 3000, false);
			}
		}
	}

	@Test
	void itLeavesTheWayToAnEnemyThatDies() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Escort(false, true));
		game.playTo(29);
		final CUnit unit = game.unit("c001", 0, 0);
		final float x = unit.getX();
		game.playTo(REACHED);
		assertEquals(x, unit.getX(), 40, "it walked on to the dead enemy");
	}

	@Test
	void itGoesOnTheSameFromItsSaves() throws IOException {
		assertEquals("", ContinuedGame.differences(new Escort(true, false), SECOND, 8 * SECOND, 10, 12 * SECOND));
	}

	@Test
	void itGoesOnTheSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Escort(true, false), 12 * SECOND);
	}
}

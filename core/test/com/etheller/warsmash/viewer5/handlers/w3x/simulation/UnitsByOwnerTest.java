package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The computer players walk through these lists in place of all units: each must be what a pass over all would find. */
class UnitsByOwnerTest extends SimulationTestWorld {
	private void assertListsAreRight(final String when) {
		for (int player = -1; player <= (PLAYERS + 1); player++) {
			final List<CUnit> expected = new ArrayList<>();
			for (final CUnit unit : this.game.getUnits()) {
				if (unit.getPlayerIndex() == player) {
					expected.add(unit);
				}
			}
			assertEquals(expected, this.game.getUnitsOf(player), when + ", player " + player);
		}
	}

	@Test
	void theListsFollowUnitsThatComeGoAndChangeTheirOwner() {
		final CUnit first = create(GNOLL, 0, -600, 0);
		final CUnit second = create(GNOLL, 1, 0, 600);
		final CUnit third = create(GNOLL, 0, 600, 0);
		this.game.update();
		assertListsAreRight("at the start");
		assertSame(this.game.getUnitsOf(0), this.game.getUnitsOf(0), "made again with nothing changed");

		create(GNOLL, 1, 0, -600);
		assertListsAreRight("with a new one not in the game yet");
		this.game.update();
		assertListsAreRight("after one came");
		assertEquals(2, this.game.getUnitsOf(1).size());

		final List<CUnit> walkedThrough = this.game.getUnitsOf(0);
		second.setPlayerIndex(this.game, 0, true);
		assertListsAreRight("after one changed its owner");
		assertEquals(List.of(first, second, third), this.game.getUnitsOf(0));
		assertEquals(List.of(first, third), walkedThrough, "a list handed out changed");

		this.game.removeUnit(first);
		this.game.update();
		assertListsAreRight("after one was removed");

		third.kill(this.game);
		assertListsAreRight("after one died");
		for (int step = 0; (step < 6000) && this.game.getUnits().contains(third); step++) {
			this.game.update();
		}
		assertEquals(false, this.game.getUnits().contains(third), "its corpse never went");
		assertListsAreRight("after a corpse was gone");
	}
}

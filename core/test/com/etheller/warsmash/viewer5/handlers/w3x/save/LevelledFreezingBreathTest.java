package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Freezing Breath gets a level while the one it froze before is still frozen by the level before. */
class LevelledFreezingBreathTest {

	private static final int LEVELLED = 60;
	/** The buff of the level before is over by then: it lasts five seconds, a hundred steps. */
	private static final int SETTLED = 300;
	private static final int END = 500;
	private static final int THAWED = 650;

	private static final class Breath extends ContinuedGame.Story {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return fighter("x0a1", "Afrz") + fighter("x0b1", "");
		}

		private static String fighter(final String id, final String abilities) {
			return "[" + id + "]\n" + ScriptedGame.FIGHTER
					+ "\nacquire=0\ntype=_\nHP=100000\nregenHP=0\ndice1=1\nsides1=1\ndmgplus1=19\ncool1=1\ndef=0\nabilList="
					+ abilities + "\n";
		}

		@Override
		String abilities() {
			final StringBuilder row = new StringBuilder("[Afrz]\ncode=Afrz\nlevels=2\n");
			for (int level = 1; level <= 2; level++) {
				row.append("targs" + level + "=ground,organic,enemies\nDur" + level + "=5\nHeroDur" + level
						+ "=5\nBuffID" + level + "=Bfrz\n");
			}
			return row.toString();
		}

		@Override
		String script() {
			return "native SetUnitAbilityLevel takes unit u, integer a, integer l returns integer\n"
					+ "native UnitRemoveAbility takes unit u, integer a returns boolean\n";
		}
	}

	@Test
	void theFrozenOneStaysFrozenWhenTheBuffOfTheLevelBeforeEnds() throws IOException {
		fight(false);
	}

	@Test
	void itIsTheSameInALoadedGame() throws IOException {
		fight(true);
	}

	private static void fight(final boolean saved) throws IOException {
		ContinuedGame game = new ContinuedGame(new Breath());
		try {
			game.playTo(1);
			final int breath = War3ID.fromString("Afrz").getValue();
			CUnit breather = game.place("x0a1", 0, 1000, 1000);
			CUnit frozen = game.place("x0b1", 1, 1100, 1000);
			game.playTo(3);
			breather.order(game.game, OrderIds.attack, frozen);
			frozen.order(game.game, OrderIds.attack, breather);
			game.playTo(LEVELLED);
			game.call("SetUnitAbilityLevel", breather, breath, 2);
			game.playTo(LEVELLED + 40);
			if (saved) {
				final ContinuedGame loaded = game.savedAndLoaded();
				game.close();
				game = loaded;
				breather = game.game.getUnit(breather.getHandleId());
				frozen = game.game.getUnit(frozen.getHandleId());
			}
			game.playTo(SETTLED);
			final float breatherLife = breather.getLife();
			final float frozenLife = frozen.getLife();
			game.playTo(END);
			assertTrue(frozen.getLife() < frozenLife, "it is attacked all the time");
			assertEquals(breatherLife, breather.getLife(), "a frozen unit does not strike back");

			game.call("UnitRemoveAbility", breather, breath);
			game.playTo(THAWED);
			final float thawedLife = breather.getLife();
			game.playTo(THAWED + 100);
			assertTrue(breather.getLife() < thawedLife, "it fights on when the last of the buffs is over");
		}
		finally {
			game.close();
		}
	}
}

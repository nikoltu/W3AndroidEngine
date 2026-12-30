package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** Measured on 1.29 with the Ensnare Trap of Jungle Trolls: a building that becomes another type blocks that type's ground. */
class GroundOfNewTypeTest {
	private static final class Traps extends ContinuedGame.Story {
		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\nHP=500\ncollision=16\ntargType=structure\ntype=mechanical"
					+ "\nrace=human\ndeath=2\npreventPlace=unbuildable\n";
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n[x0b1]" + building + "pathTex=own4\n[x0b2]" + building
					+ "pathTex=ring8\n";
		}
	}

	private static boolean open(final ContinuedGame game, final float x, final float y) {
		return game.game.getPathingGrid().isPathable(x, y, MovementType.FOOT);
	}

	@Test
	void theNetOfATrapKeepsAUnitIn() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Traps());
		final CUnit trap = game.place("x0b1", 0, 1024, 1024);
		game.playTo(5);
		final float x = trap.getX();
		final float y = trap.getY();
		assertEquals("false true", open(game, x + 16, y + 16) + " " + open(game, x + 112, y + 16), "the first ground");
		trap.setTypeId(game.game, War3ID.fromString("x0b2"), true);
		assertEquals("true false", open(game, x + 16, y + 16) + " " + open(game, x + 112, y + 16), "the ring");
		assertEquals(x + " " + y, trap.getX() + " " + trap.getY());
		final CUnit caught = game.place("x001", 1, x, y);
		assertEquals(x, caught.getX(), 40);
		final int move = caught.getFirstAbilityOfType(CAbilityMove.class).getHandleId();
		final CPlayerUnitOrderExecutor player = new CPlayerUnitOrderExecutor(game.game, 1);
		player.issuePointOrder(caught.getHandleId(), move, OrderIds.move, 2500, y, false);
		game.playTo(100);
		assertTrue(Math.abs(caught.getX() - x) < 96, "inside the net at " + (caught.getX() - x));
		trap.kill(game.game);
		player.issuePointOrder(caught.getHandleId(), move, OrderIds.move, 2500, y, false);
		game.playTo(160);
		assertTrue((caught.getX() - x) > 200, "free once the net is gone, at " + (caught.getX() - x));
		game.close();
	}
}

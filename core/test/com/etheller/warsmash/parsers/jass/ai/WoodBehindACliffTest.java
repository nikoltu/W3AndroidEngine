package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;

/** A town whose nearest trees stand within a ring of cliffs; a way leads to the woods a little farther off. */
class WoodBehindACliffTest {
	private static final int SECOND = 20;
	private static final String CUT = "function main takes nothing returns nothing\nloop\ncall ClearHarvestAI()\n"
			+ "call HarvestWood(0, 5)\ncall Sleep(2)\nendloop\nendfunction\n";

	private static AIPlayersWorld play(final char race, final int seconds) throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.withScript(Ground.OPEN, race, CUT);
		final float[] hall = world.game.getPlayer(0).getStartLocation();
		final float x = hall[0] + 400;
		final float y = hall[1] + 450;
		world.wall(x, y);
		final PathingGrid grid = world.game.getPathingGrid();
		for (float across = -352; across <= 352; across += 32) {
			for (float along = -352; along <= 352; along += 32) {
				if (Math.max(Math.abs(across), Math.abs(along)) > 200) {
					grid.setCellPathing(grid.getCellX(x + across), grid.getCellY(y + along),
							(short) (PathingGrid.PathingFlags.UNWALKABLE | PathingGrid.PathingFlags.UNBUILDABLE));
				}
			}
		}
		for (int step = 0; step < (seconds * SECOND); step++) {
			world.game.update();
		}
		return world;
	}

	/** Each brings ten home in half a minute; sent to trees nobody can stand at they wait before the cliff. */
	@Test
	void workersCutTheWoodTheyCanWalkTo() throws Exception {
		final AIPlayersWorld world = play('a', 120);
		final int cut = world.game.getPlayer(0).getLumber() - 300;
		assertTrue(cut >= 150, "only " + cut + " lumber");
	}

	/** On this map one tree is left on the near shore; the Wisp that finds it taken sees only those across the lake. */
	@Test
	void wispsAreNotSentToATakenTree() throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.even(Ground.LAKE, 2, AIDifficulty.NORMAL);
		assertEquals('d', AIPlayersWorld.race(2, 1));
		for (int step = 0; step < (300 * SECOND); step++) {
			world.game.update();
		}
		final int cut = world.game.getPlayer(1).getScore(CPlayerScore.LUMBER_TOTAL);
		assertTrue(cut >= 400, "only " + cut + " lumber");
	}
}

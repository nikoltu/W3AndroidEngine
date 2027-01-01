package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;

/** More workers at the wood than the computer keeps trees in mind; one tree takes one Wisp. */
class WispsOnWoodTest {
	private static final int SECOND = 20;
	private static final int SECONDS = 100;

	private static final class Result {
		private int idle;
		private int lumber;
		private int atWork;
	}

	private static Result play(final char race, final int workers, final int trees) throws Exception {
		final String cut = "function main takes nothing returns nothing\nloop\ncall ClearHarvestAI()\n"
				+ "call HarvestWood(0, " + workers + ")\ncall Sleep(2)\nendloop\nendfunction\n";
		final AIPlayersWorld world = AIPlayersWorld.withScript(Ground.OPEN, race, cut);
		final float[] hall = world.game.getPlayer(0).getStartLocation();
		for (final CDestructable tree : new ArrayList<>(world.game.getDestructables())) {
			tree.setLife(world.game, 0);
		}
		// Apart from each other, so that every one of them can be walked to: 32 in the near wood, the rest beyond the hall.
		for (int i = 0; i < trees; i++) {
			final int row = i / 8;
			world.tree(hall[0] - 896 + ((i % 8) * 256), hall[1] + (row < 4 ? -640 - (row * 192) : 1900 + ((row - 4) * 192)));
		}
		for (int i = 5; i < workers; i++) {
			world.game.createUnit(War3ID.fromString(race + "Wor"), 0, hall[0] - 300 + ((i % 10) * 60),
					hall[1] - 350 - ((i / 10) * 60), 0);
		}
		for (int step = 0; step < (SECONDS * SECOND); step++) {
			world.game.update();
		}
		final Result result = new Result();
		for (final CUnit unit : world.game.getUnits()) {
			if (!unit.isDead() && (unit.getPlayerIndex() == 0) && AIUnits.isWorkerType(unit)) {
				if (AIUnits.isIdle(unit)) {
					result.idle++;
				}
				else {
					result.atWork++;
				}
			}
		}
		result.lumber = world.game.getPlayer(0).getScore(CPlayerScore.LUMBER_TOTAL);
		if (Boolean.getBoolean("ai.wood.print")) {
			System.out.println("WOOD " + race + " " + workers + " workers, " + trees + " trees: "
					+ result.idle + " idle, " + result.lumber + " lumber");
		}
		return result;
	}

	@Test
	void everyWispFindsATreeOfItsOwnAsLongAsThereIsOne() throws Exception {
		for (final int wisps : new int[] { 40, 50 }) {
			assertEquals(0, play('d', wisps, 60).idle, wisps + " Wisps");
		}
	}

	@Test
	void onlyTheWispsWithoutATreeStandIdle() throws Exception {
		assertEquals(4, play('d', 40, 36).idle);
		assertEquals(30, play('d', 40, 10).idle);
	}

	/** Several may cut at one tree. */
	@Test
	void workersThatShareATreeAllHaveWork() throws Exception {
		final List<Integer> idle = new ArrayList<>();
		for (final int trees : new int[] { 60, 10 }) {
			final Result result = play('a', 40, trees);
			idle.add(result.idle);
			assertTrue(result.lumber > 200, result.lumber + " lumber");
			assertEquals(40, result.idle + result.atWork);
		}
		assertEquals(List.of(0, 0), idle);
	}
}

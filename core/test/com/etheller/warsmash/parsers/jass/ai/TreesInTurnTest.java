package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;

/** The computer players look for the trees round their towns one after another, and only when there is something new. */
class TreesInTurnTest {
	private static final int TWENTY_SECONDS = 400;
	private static final int TOWN = 0;
	/** Nobody is sent to the trees but by the test. */
	private static final String IDLE = "function main takes nothing returns nothing\nendfunction\n";

	private static AIController ai(final AIPlayersWorld world, final int player) {
		return world.game.getPlayer(player).getAiScript().getController();
	}

	@Test
	void noTwoPlayersLookInTheSameStep() throws Exception {
		final int players = 8;
		final AIPlayersWorld world = AIPlayersWorld.even(Ground.OPEN, players, AIDifficulty.NORMAL);
		final List<String> together = new ArrayList<>();
		final List<Map<Integer, Integer>> before = new ArrayList<>();
		for (int player = 0; player < players; player++) {
			before.add(new HashMap<>());
		}
		int looks = 0;
		for (int step = 0; step < 3000; step++) {
			world.game.update();
			int now = 0;
			for (int player = 0; player < players; player++) {
				if (world.game.getPlayer(player).getAiScript() == null) {
					// Beaten.
					continue;
				}
				for (final Map.Entry<Integer, Integer> look : ai(world, player).townTreesTick.entrySet()) {
					now += look.getValue().equals(before.get(player).put(look.getKey(), look.getValue())) ? 0 : 1;
				}
			}
			looks += now;
			if (now > 1) {
				together.add(now + " in step " + step);
			}
		}
		assertEquals(List.of(), together);
		assertTrue(looks > (2 * players), looks + " looks");
	}

	/** Every look finds what a player that forgot all earlier searches finds, as one that was loaded from a save does. */
	@Test
	void theTreesAreThoseOfASearchMadeAnew() throws Exception {
		final int players = 4;
		final AIPlayersWorld world = AIPlayersWorld.even(Ground.OPEN, players, AIDifficulty.NORMAL);
		int kept = 0;
		for (int step = 0; step < 6000; step++) {
			final List<List<CDestructable>> before = new ArrayList<>();
			for (int player = 0; player < players; player++) {
				before.add(ai(world, player).townTrees.get(TOWN));
			}
			world.game.update();
			for (int player = 0; player < players; player++) {
				final AIController ai = ai(world, player);
				final Integer tick = ai.townTreesTick.get(TOWN);
				if ((tick == null) || (tick != ai.ticks) || ((ai.ticks % 20) == 5)) {
					continue;
				}
				final List<CDestructable> found = ai.townTrees.get(TOWN);
				if (found == before.get(player)) {
					kept++;
				}
				ai.towns.get(TOWN).treesInRange = null;
				assertEquals(AIHarvest.lookUpTrees(ai, ai.towns.get(TOWN)), found, "player " + player + ", step " + step);
			}
		}
		assertTrue(kept > 0, "always searched anew");
	}

	@Test
	void theWaysAreOnlySearchedAgainWhenTheGroundNearTheTownChanged() throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.withScript(Ground.OPEN, 'a', IDLE);
		for (int step = 0; step < 30; step++) {
			world.game.update();
		}
		final AIController ai = ai(world, 0);
		final AITown town = ai.towns.get(TOWN);
		final List<CDestructable> first = AIHarvest.lookUpTrees(ai, town);
		assertTrue(first.size() > 3, first.size() + " trees");
		assertSame(first, AIHarvest.lookUpTrees(ai, town));
		final PathingGrid grid = world.game.getPathingGrid();
		final short blocked = (short) PathingGrid.PathingFlags.UNWALKABLE;
		grid.setCellPathing(grid.getCellX(-town.getX()), grid.getCellY(-town.getY()), blocked);
		assertSame(first, AIHarvest.lookUpTrees(ai, town), "changed at the other end of the map");
		grid.setCellPathing(grid.getCellX(town.getX() + 300), grid.getCellY(town.getY() + 300), blocked);
		final List<CDestructable> second = AIHarvest.lookUpTrees(ai, town);
		assertNotSame(first, second);
		assertEquals(first, second);
		second.get(1).setLife(world.game, 0);
		assertNotSame(second, AIHarvest.lookUpTrees(ai, town));
		for (int step = 0; step < TWENTY_SECONDS; step++) {
			world.game.update();
		}
		assertTrue((ai.ticks - ai.townTreesTick.get(TOWN)) <= TWENTY_SECONDS);
	}
}

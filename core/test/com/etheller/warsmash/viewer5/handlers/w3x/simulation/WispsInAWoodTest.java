package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Forty Wisps sent to one tree at the edge of a wood: they take their trees no faster than in 1.29. */
class WispsInAWoodTest {
	private static final War3ID HARVEST = War3ID.fromString("Awha");
	private static final float X = 6000;
	private static final float Y = 6000;
	private static final int WISPS = 40;
	private static final int SECOND = 20;

	@Test
	void wispsDoNotCrowdIntoAWoodSoonerThanMeasured() throws Exception {
		final StepBenchWorld world = new StepBenchWorld();
		CDestructable tree = null;
		for (int row = 0; row < 24; row++) {
			for (int column = 0; column < 30; column++) {
				final CDestructable next = world.tree(X - 515 - (column * 64), (Y - 768) + (row * 64));
				tree = (row == 0) && (column == 0) ? next : tree;
			}
		}
		final List<CUnit> wisps = new ArrayList<>();
		for (int i = 0; i < WISPS; i++) {
			wisps.add(world.unit(StepBenchWorld.RUNNER, 0, (X - 200) + ((i % 10) * 60), Y + 400 + ((i / 10) * 60)));
		}
		world.game.update();
		for (int i = 0; i < WISPS; i++) {
			wisps.get(i).add(world.game, new CAbilityWispHarvest(90_000 + i, HARVEST, HARVEST, 5, 100, 20_000, 8));
		}
		world.game.update();
		for (final CUnit wisp : wisps) {
			wisp.order(world.game,
					new COrderTargetWidget(0, wisp.getFirstAbilityOfType(CAbilityWispHarvest.class).getHandleId(),
							OrderIds.harvest, tree.getHandleId(), false),
					false);
		}
		for (int step = 0; step < (30 * SECOND); step++) {
			world.game.update();
		}
		int atWork = 0;
		for (final CUnit wisp : wisps) {
			atWork += wisp.getCurrentBehavior() instanceof CBehaviorWispHarvest ? 1 : 0;
		}
		assertTrue((atWork >= 10) && (atWork <= 18), atWork + " at work after half a minute");
	}
}

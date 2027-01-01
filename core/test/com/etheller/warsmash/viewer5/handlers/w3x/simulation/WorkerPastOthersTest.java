package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a worker does that cannot get to the tree it was sent to. */
class WorkerPastOthersTest {
	private static final float X = 6000;
	private static final float Y = 6000;
	private static final int STEPS = 60 * 20;

	private StepBenchWorld world;
	private CDestructable tree;
	private CDestructable other;
	private CUnit worker;

	private void begin() throws Exception {
		this.world = new StepBenchWorld();
		this.world.unit(StepBenchWorld.HALL, 0, X + 1500, Y);
		this.tree = this.world.tree(X, Y);
		this.other = this.world.tree(X, Y + 700);
		this.worker = this.world.unit(StepBenchWorld.WORKER, 0, X + 700, Y);
	}

	/** Units that stand close together on the border of a square, holding their position. */
	private void ring(final float x, final float y, final int half, final float apart) {
		for (int column = -half; column <= half; column++) {
			for (int row = -half; row <= half; row++) {
				if (Math.max(Math.abs(column), Math.abs(row)) == half) {
					final CUnit unit = this.world.unit(StepBenchWorld.SOLDIER, 0, x + (column * apart), y + (row * apart));
					unit.order(this.world.game, OrderIds.holdposition, null);
				}
			}
		}
	}

	/** Runs until the worker has wood or time is up; the steps in which it had an order. */
	private int harvest() {
		this.world.game.update();
		final CAbilityHarvest harvest = this.worker.getFirstAbilityOfType(CAbilityHarvest.class);
		this.worker.order(this.world.game, new COrderTargetWidget(0, harvest.getHandleId(), OrderIds.harvest,
				this.tree.getHandleId(), false), false);
		int busy = 0;
		for (int step = 0; (step < STEPS) && (harvest.getCarriedResourceAmount() == 0); step++) {
			this.world.game.update();
			busy += this.worker.getCurrentBehavior() == this.worker.getStopBehavior() ? 0 : 1;
		}
		return busy;
	}

	private boolean hasWood() {
		return this.worker.getFirstAbilityOfType(CAbilityHarvest.class).getCarriedResourceAmount() > 0;
	}

	@Test
	void aWorkerKeptFromItsTreeByOthersCutsTheNextOne() throws Exception {
		begin();
		ring(X, Y, 3, 40);
		harvest();
		assertTrue(hasWood());
		assertTrue(Math.hypot(this.worker.getX() - this.other.getX(), this.worker.getY() - this.other.getY()) < 200,
				"at " + this.worker.getX() + "," + this.worker.getY());
	}

	@Test
	void aWorkerShutOffFromItsTreeByTheGroundStops() throws Exception {
		begin();
		final PathingGrid grid = this.world.game.getPathingGrid();
		for (int cell = -10; cell <= 10; cell++) {
			for (int side = -10; side <= 10; side += 20) {
				grid.setCellPathing(grid.getCellX(X) + side, grid.getCellY(Y) + cell, PathingFlags.UNWALKABLE);
				grid.setCellPathing(grid.getCellX(X) + cell, grid.getCellY(Y) + side, PathingFlags.UNWALKABLE);
			}
		}
		// others stand about there too
		this.world.unit(StepBenchWorld.SOLDIER, 0, X + 400, Y + 50);
		final int busy = harvest();
		assertTrue(!hasWood() && (busy < (30 * 20)), busy + " steps");
		assertSame(this.worker.getStopBehavior(), this.worker.getCurrentBehavior());
	}

	@Test
	void aWorkerShutInByOthersStaysThere() throws Exception {
		begin();
		ring(this.worker.getX(), this.worker.getY(), 1, 40);
		final int busy = harvest();
		assertTrue(!hasWood() && (busy < (30 * 20)), busy + " steps");
		assertSame(this.worker.getStopBehavior(), this.worker.getCurrentBehavior());
	}
}

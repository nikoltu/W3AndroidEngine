package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Many workers sent to one tree of a wood near their hall. */
class WoodWorkersTest {
	private static final float X = 6000;
	private static final float Y = 6000;
	private static final int SECOND = 20;

	private StepBenchWorld world;
	private CUnit[] workers;

	private void send(final int count, final int treeRow) throws Exception {
		this.world = new StepBenchWorld();
		this.world.unit(StepBenchWorld.HALL, 0, X, Y);
		CDestructable tree = null;
		for (int row = 0; row < 24; row++) {
			for (int column = 0; column < 30; column++) {
				final CDestructable next = this.world.tree(X - 515 - (column * 64), (Y - 768) + (row * 64));
				tree = (row == treeRow) && (column == 0) ? next : tree;
			}
		}
		final CUnitType type = this.world.game.getUnitData().getUnitType(StepBenchWorld.WORKER);
		TestObjects.set(type, "speed", 190);
		TestObjects.set(type, "collisionSize", 16f);
		this.workers = new CUnit[count];
		for (int i = 0; i < count; i++) {
			this.workers[i] = this.world.unit(StepBenchWorld.WORKER, 0, (X - 200) + ((i % 10) * 60),
					Y + 400 + ((i / 10) * 60));
		}
		this.world.game.update();
		for (final CUnit worker : this.workers) {
			worker.order(this.world.game, new COrderTargetWidget(0,
					worker.getFirstAbilityOfType(CAbilityHarvest.class).getHandleId(), OrderIds.harvest, tree.getHandleId(),
					false), false);
		}
	}

	private void assertAllAtWork() {
		for (final CUnit worker : this.workers) {
			assertTrue(worker.getCurrentBehavior() != worker.getStopBehavior(),
					"idle at " + worker.getX() + "," + worker.getY());
		}
	}

	@Test
	void manyWorkersAtOneTreeDoNotHoldEachOtherUp() throws Exception {
		send(40, 12);
		final int[] carried = new int[this.workers.length];
		int wood = 0;
		for (int step = 0; step < (300 * SECOND); step++) {
			this.world.game.update();
			for (int i = 0; i < this.workers.length; i++) {
				final int now = this.workers[i].getFirstAbilityOfType(CAbilityHarvest.class).getCarriedResourceAmount();
				wood += Math.max(0, carried[i] - now);
				carried[i] = now;
			}
			if (step == (60 * SECOND)) {
				assertTrue(wood >= 420, wood + " wood in the first minute");
			}
		}
		assertTrue(wood >= 4600, wood + " wood in five minutes");
	}

	@Test
	void aWorkerJammedBetweenOthersAtWorkGoesOn() throws Exception {
		send(50, 12);
		for (int step = 0; step < (100 * SECOND); step++) {
			this.world.game.update();
		}
		assertAllAtWork();
	}

	@Test
	void aWorkerGoesOnWhenTheNextTreeStandsBehindItsOwn() throws Exception {
		send(45, 3);
		for (int step = 0; step < (100 * SECOND); step++) {
			this.world.game.update();
		}
		assertAllAtWork();
	}
}

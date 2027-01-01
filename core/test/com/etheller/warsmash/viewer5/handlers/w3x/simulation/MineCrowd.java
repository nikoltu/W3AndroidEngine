package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** Workers of three players, whose halls stand on three sides of the same gold mine. */
final class MineCrowd {
	private static final int PLAYERS = 3;
	private static final float MIDDLE = 6000;
	private static final float[][] HALLS = { { 900, 0 }, { -900, 0 }, { 0, 900 } };

	private final StepBenchWorld world;
	private final CUnit[] workers;
	private final int[] trips;
	private final int[] changed;

	MineCrowd(final int count) throws IOException {
		this.world = new StepBenchWorld();
		for (int player = 0; player < PLAYERS; player++) {
			this.world.unit(StepBenchWorld.HALL, player, MIDDLE + HALLS[player][0], MIDDLE + HALLS[player][1]);
		}
		final CUnit mine = this.world.unit(StepBenchWorld.MINE, 15, MIDDLE, MIDDLE);
		this.workers = new CUnit[count];
		this.trips = new int[count];
		this.changed = new int[count];
		for (int i = 0; i < count; i++) {
			final float[] hall = HALLS[i % PLAYERS];
			final int place = i / PLAYERS;
			this.workers[i] = this.world.unit(StepBenchWorld.WORKER, i % PLAYERS,
					MIDDLE + (hall[0] / 2) + (((place % 6) - 3) * 48),
					MIDDLE + (hall[1] / 2) + (((place / 6) - 3) * 48));
		}
		this.world.game.update();
		for (final CUnit worker : this.workers) {
			worker.order(this.world.game,
					new COrderTargetWidget(worker.getPlayerIndex(),
							worker.getFirstAbilityOfType(CAbilityHarvest.class).getHandleId(), OrderIds.harvest,
							mine.getHandleId(), false),
					false);
		}
	}

	/** Returns the row of the table: gold brought home, waits, time and searches. */
	String run(final int steps) {
		final boolean[] hadGold = new boolean[this.workers.length];
		long worst = 0;
		int stepsOver10 = 0;
		int longest = 0;
		for (int step = 0; step < steps; step++) {
			final long start = System.nanoTime();
			this.world.game.update();
			final long took = System.nanoTime() - start;
			worst = Math.max(worst, took);
			stepsOver10 += took > 10_000_000L ? 1 : 0;
			for (int i = 0; i < this.workers.length; i++) {
				final boolean gold = this.workers[i].getFirstAbilityOfType(CAbilityHarvest.class)
						.getCarriedResourceAmount() > 0;
				if (gold != hadGold[i]) {
					this.trips[i] += gold ? 0 : 1;
					hadGold[i] = gold;
					this.changed[i] = step;
				}
				longest = Math.max(longest, step - this.changed[i]);
			}
		}
		int all = 0;
		for (final int trip : this.trips) {
			all += trip;
		}
		return String.format("mine %3d | trips %4d, without one %3d, longest wait %3d s | >10ms %3d, worst %5.1f"
				+ " | searches %5d", this.workers.length, all, withoutTrip(), longest / 20, stepsOver10, worst / 1e6,
				searches());
	}

	int withoutTrip() {
		int none = 0;
		for (final int trip : this.trips) {
			none += trip == 0 ? 1 : 0;
		}
		return none;
	}

	private int searches() {
		int searches = 0;
		for (final CPathfindingProcessor processor : this.world.game.getPathfindingProcessors()) {
			searches += processor == null ? 0 : processor.getPathfindJobId();
		}
		return searches;
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;

/** Very many units sent across a large map full of woods in one instant, and what each step costs then. */
public final class OrderPeak {
	private static final int CELLS = 480;
	private static final float CELL = 32f;
	private static final int BASE = 56;
	private static final short TREE = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);

	public final WalkingWorld world;
	private final List<CUnit> units = new ArrayList<>();
	private final int players;
	private final boolean apart;
	private int step;
	private long longest;
	private int longestStep;
	private long all;
	private long ordering;
	private int stepsOver10;
	private long hash = 1;

	/** @param apart each unit has a point of its own all over the map, not a place in one of a few groups */
	public OrderPeak(final int count, final int players, final boolean apart) throws IOException {
		this.players = players;
		this.apart = apart;
		this.world = new WalkingWorld(CELLS, woods());
		for (int i = 0; i < count; i++) {
			final int player = i % players;
			final int own = i / players;
			final float[] base = corner(player);
			this.units.add(this.world.unit(player, base[0] + ((own % 20) * 72f), base[1] + ((own / 20) * 72f), 0f, 270,
					(own % 4) == 3 ? 31f : 16f, 0.6f, 1.05f));
		}
		// as the game does while it loads
		for (int i = 0; i < Math.min(count, 4 * players); i++) {
			this.world.simulation.prewarmPathing(this.units.get(i).getUnitType());
		}
	}

	/** The lower left of the units of a player, in one of the four corners. */
	private static float[] corner(final int player) {
		final float far = (CELLS - BASE) * CELL;
		return new float[] { (player % 2) == 0 ? 160f : far, ((player / 2) % 2) == 0 ? 160f : far };
	}

	private static short[] woods() {
		final Random random = new Random(11);
		final short[] cells = new short[CELLS * CELLS];
		for (int wood = 0; wood < 900; wood++) {
			int x = random.nextInt(CELLS);
			int y = random.nextInt(CELLS);
			for (int tree = 0; tree < 40; tree++) {
				// a tree closes two by two cells
				x = Math.max(0, Math.min(CELLS - 2, x + ((random.nextInt(3) - 1) * 2)));
				y = Math.max(0, Math.min(CELLS - 2, y + ((random.nextInt(3) - 1) * 2)));
				if (((x < BASE) || (x >= (CELLS - BASE))) && ((y < BASE) || (y >= (CELLS - BASE)))) {
					continue;
				}
				cells[(y * CELLS) + x] = TREE;
				cells[(y * CELLS) + x + 1] = TREE;
				cells[((y + 1) * CELLS) + x] = TREE;
				cells[((y + 1) * CELLS) + x + 1] = TREE;
			}
		}
		return cells;
	}

	public void orderAll() {
		final long start = System.nanoTime();
		final Random random = new Random(5);
		for (int player = 0; player < this.players; player++) {
			final float[] goal = corner(this.players > 1 ? 3 - (player % 4) : 3);
			for (int from = player; from < this.units.size(); from += 12 * this.players) {
				final List<CUnit> group = new ArrayList<>();
				for (int i = from; (i < this.units.size()) && (group.size() < 12); i += this.players) {
					group.add(this.units.get(i));
				}
				if (this.apart) {
					for (final CUnit unit : group) {
						this.world.order(unit, new AbilityPointTarget(random.nextInt(CELLS) * CELL,
								random.nextInt(CELLS) * CELL));
					}
					continue;
				}
				final int number = from / (12 * this.players);
				final float[] slots = CGroupMove.slots(this.world.simulation, group, goal[0] + ((number % 5) * 220f),
						goal[1] + ((number / 5) * 220f));
				for (int i = 0; i < group.size(); i++) {
					this.world.order(group.get(i), new AbilityPointTarget(slots[i * 2], slots[(i * 2) + 1]));
				}
				CGroupMove.linkMoving(group, false);
			}
		}
		this.ordering = System.nanoTime() - start;
	}

	public void run(final int steps) {
		for (int i = 0; i < steps; i++) {
			final long start = System.nanoTime();
			this.world.step();
			final long took = System.nanoTime() - start;
			this.all += took;
			this.stepsOver10 += took > 10_000_000L ? 1 : 0;
			if (took > this.longest) {
				this.longest = took;
				this.longestStep = this.step;
			}
			this.step++;
			for (final CUnit unit : this.units) {
				this.hash = (this.hash * 31) + Float.floatToIntBits(unit.getX());
				this.hash = (this.hash * 31) + Float.floatToIntBits(unit.getY());
			}
		}
	}

	/** How many still stand and wait for their first way. */
	public int waiting() {
		int waiting = 0;
		for (final CUnit unit : this.units) {
			waiting += this.world.isWalking(unit) && unit.getMoveBehavior().isFirstSearch()
					&& unit.getMoveBehavior().isPathfindingActive() ? 1 : 0;
		}
		return waiting;
	}

	public long digest() {
		return this.hash;
	}

	public String row() {
		return String.format(Locale.ROOT, "%3d units, %2d players, %s | orders %5.1f ms | longest step %5.1f ms (%3d) | over"
				+ " 10 ms %3d | %4d steps %7.1f ms | without a way yet %3d | %016x", this.units.size(), this.players,
				this.apart ? "all over " : "in groups", this.ordering / 1e6, this.longest / 1e6, this.longestStep,
				this.stepsOver10, this.step, this.all / 1e6, waiting(), this.hash);
	}

	public static void main(final String[] args) throws IOException {
		for (int round = 0; round < 6; round++) {
			for (final int count : new int[] { 200, 500 }) {
				for (final int players : new int[] { 1, 4 }) {
					for (final boolean apart : new boolean[] { false, true }) {
						final OrderPeak peak = new OrderPeak(count, players, apart);
						peak.orderAll();
						peak.run(1200);
						if ((round > 3) || Arrays.asList(args).contains("all")) {
							System.out.println(peak.row());
						}
					}
				}
			}
		}
	}
}

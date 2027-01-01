package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.Arrays;
import java.util.PriorityQueue;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** One unit sent behind buildings that stand wall to wall, with the way it takes and the shortest there is. */
public final class WalledWays {
	public static final String[] CASES = { "wall8", "wall16", "wall32", "wall16edge", "u", "spiral", "twowalls" };
	private static final int CELLS = 320;
	private static final float CELL = 32f;
	private static final int FARM = 4;
	private static final int MIDDLE = CELLS / 2;
	private static final int STEPS = 6000;

	public final WalkingWorld world;
	private final ArgbImage farm;
	private final String name;
	private final CUnit unit;
	private final float startX;
	private final float startY;
	private final float goalX;
	private final float goalY;
	private double walked;
	private long nanos;
	private long worst;
	private int steps;

	/** @param before how far before the wall the unit stands and @param behind how far behind it it is sent, in cells */
	public WalledWays(final String name, final int before, final int behind, final float collision) throws IOException {
		this(name, before, behind, 0, 0, collision);
	}

	/** The same with start and goal so many cells further along the wall. */
	public WalledWays(final String name, final int before, final int behind, final int startAlong, final int goalAlong,
			final float collision) throws IOException {
		this.name = name;
		this.world = new WalkingWorld(CELLS, ground(name));
		final int[] pixels = new int[FARM * FARM];
		Arrays.fill(pixels, 0xFFFF00FF);
		this.farm = new ArgbImage(FARM, FARM, pixels);
		int fromX = MIDDLE - before;
		int toX = MIDDLE + FARM + behind;
		switch (name) {
		case "wall8":
			column(0, 8);
			break;
		case "wall16":
		case "wall16edge":
			column(0, 16);
			break;
		case "wall32":
			column(0, 32);
			break;
		case "twowalls":
			// the second stands so that the way round the first leads to its middle
			column(0, 16);
			for (int i = 0; i < 16; i++) {
				farm(4, i);
			}
			toX += 4 * FARM;
			break;
		case "u":
			// open to the back: the unit stands in it
			column(0, 12);
			for (int i = 1; i <= 8; i++) {
				farm(-i, -6);
				farm(-i, 5);
			}
			break;
		case "spiral":
			// round the unit, out of it by one turn and a half
			row(-3, 3, -3);
			column(3, -3, 3);
			row(-3, 3, 3);
			column(-3, 0, 3);
			row(-6, -3, 0);
			column(-6, -6, 0);
			row(-6, 6, -6);
			column(6, -6, 6);
			fromX = (MIDDLE + 10) - before;
			toX = MIDDLE + (7 * FARM) + behind;
			break;
		default:
			throw new IllegalArgumentException(name);
		}
		this.startX = fromX * CELL;
		this.startY = (MIDDLE + 2 + startAlong) * CELL;
		this.goalX = toX * CELL;
		this.goalY = (MIDDLE + 2 + goalAlong) * CELL;
		this.unit = this.world.unit(this.startX, this.startY, 0f, 270, collision, 0.6f, 1.05f);
	}

	/** The row that ends at an edge has woods from its one end on. */
	private static short[] ground(final String name) {
		final short[] cells = new short[CELLS * CELLS];
		if (name.endsWith("edge")) {
			Arrays.fill(cells, 0, (MIDDLE - (8 * FARM)) * CELLS,
					(short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE));
		}
		return cells;
	}

	private void column(final int x, final int count) {
		column(x, -count / 2, (count / 2) - 1);
	}

	private void column(final int x, final int from, final int to) {
		for (int y = from; y <= to; y++) {
			farm(x, y);
		}
	}

	private void row(final int from, final int to, final int y) {
		for (int x = from; x <= to; x++) {
			farm(x, y);
		}
	}

	private void farm(final int x, final int y) {
		this.world.simulation.getPathingGrid().blitRemovablePathingOverlayTexture(
				(MIDDLE + (x * FARM) + (FARM / 2)) * CELL, (MIDDLE + (y * FARM) + (FARM / 2)) * CELL, 0, this.farm);
	}

	public void run() {
		this.world.order(this.unit, new AbilityPointTarget(this.goalX, this.goalY));
		float x = this.unit.getX();
		float y = this.unit.getY();
		int left = 1;
		while ((left > 0) && (this.steps < STEPS)) {
			final long start = System.nanoTime();
			left = this.world.step();
			final long took = System.nanoTime() - start;
			this.nanos += took;
			this.worst = Math.max(this.worst, took);
			this.walked += Math.hypot(this.unit.getX() - x, this.unit.getY() - y);
			x = this.unit.getX();
			y = this.unit.getY();
			this.steps++;
		}
	}

	public boolean isThere() {
		return Math.hypot(this.unit.getX() - this.goalX, this.unit.getY() - this.goalY) <= 16;
	}

	public double walked() {
		return this.walked;
	}

	/** The length of the shortest way in steps between the corners of cells, straight and slanting. */
	public double shortest() {
		final PathingGrid grid = this.world.simulation.getPathingGrid();
		final double[] length = new double[CELLS * CELLS];
		Arrays.fill(length, Double.MAX_VALUE);
		final int start = (Math.round(this.startY / CELL) * CELLS) + Math.round(this.startX / CELL);
		final int goal = (Math.round(this.goalY / CELL) * CELLS) + Math.round(this.goalX / CELL);
		final PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
		length[start] = 0;
		open.add(new double[] { 0, start });
		while (!open.isEmpty()) {
			final double[] next = open.poll();
			final int at = (int) next[1];
			if (at == goal) {
				return next[0];
			}
			if (next[0] > length[at]) {
				continue;
			}
			for (int i = 0; i < 9; i++) {
				final int dx = (i % 3) - 1;
				final int dy = (i / 3) - 1;
				final int x = (at % CELLS) + dx;
				final int y = (at / CELLS) + dy;
				if ((x < 1) || (y < 1) || (x >= (CELLS - 1)) || (y >= (CELLS - 1)) || !isFree(grid, x, y)
						|| !isFree(grid, x - dx, y) || !isFree(grid, x, y - dy)) {
					continue;
				}
				final double to = next[0] + (Math.hypot(dx, dy) * CELL);
				if (to < length[(y * CELLS) + x]) {
					length[(y * CELLS) + x] = to;
					open.add(new double[] { to, (y * CELLS) + x });
				}
			}
		}
		return Double.MAX_VALUE;
	}

	private boolean isFree(final PathingGrid grid, final int x, final int y) {
		return grid.isPathable(x * CELL, y * CELL, MovementType.FOOT, this.unit.getUnitType().getCollisionSize());
	}

	public String row() {
		int searches = 0;
		for (final CPathfindingProcessor processor : this.world.simulation.getPathfindingProcessors()) {
			searches += processor == null ? 0 : processor.getPathfindJobId();
		}
		return String.format("%-10s goal %5.0f away | %-9s | walked %6.0f, shortest %6.0f | searches %2d, longest step"
				+ " %5.1f ms, all %6.1f ms",
				this.name, Math.hypot(this.goalX - this.startX, this.goalY - this.startY),
				isThere() ? "found" : "not found", this.walked, shortest(), searches,
				this.worst / 1e6, this.nanos / 1e6);
	}

	public static void main(final String[] args) throws IOException {
		// how far before and behind the wall start and goal are, and how far along it
		final int[][] places = { { 6, 4, 0, 0 }, { 14, 6, 0, 0 }, { 40, 20, 0, 0 }, { 17, 7, 12, 12 }, { 3, 3, 7, 6 },
				{ 4, 23, -3, -3 } };
		for (int round = 0; round < 12; round++) {
			for (final String name : CASES) {
				for (final int[] at : places) {
					final WalledWays ways = new WalledWays(name, at[0], at[1], at[2], at[3], 16f);
					if (ways.shortest() == Double.MAX_VALUE) {
						continue;
					}
					ways.run();
					if (round == 11) {
						System.out.println(ways.row());
					}
				}
			}
		}
	}
}

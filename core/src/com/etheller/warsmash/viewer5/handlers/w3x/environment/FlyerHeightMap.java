package com.etheller.warsmash.viewer5.handlers.w3x.environment;

/**
 * The surface flying units keep their flying height above, built once when the map loads (MiscData [FlyerMap]): the
 * highest of ground, water surface and destructable fly-over heights on the pathing cells, each cell raised to the
 * highest within MaximizeRadius cells, then averaged down SmoothLevels times. Fliers so cross ravines and tree lines
 * on a smooth path instead of following every dip of the ground.
 */
public final class FlyerHeightMap {
	/** The highest surface of each pathing cell, as it was when the map was made. */
	interface Cells {
		/** Fills the first width x height values, row by row, with the cells from the column and row on. */
		void read(int column, int row, int width, int height, float[] out);
	}

	private final float[] heights;
	/** The cell the heights begin with, and how many of them a row has: not all, in a part of a map. */
	private final int firstColumn;
	private final int firstRow;
	private final int stride;
	private final int width;
	private final int height;
	private final float cellSize;
	private final float originX;
	private final float originY;
	/** The map before its last halving, or null for the finest and for one that has {@link #parts}. */
	private final FlyerHeightMap finer;
	/** What parts of the finer maps are made from, or null. */
	private Parts parts;

	private FlyerHeightMap(final float[] heights, final int width, final int height, final float cellSize,
			final float originX, final float originY, final FlyerHeightMap finer) {
		this(heights, 0, 0, width, width, height, cellSize, originX, originY, finer);
	}

	private FlyerHeightMap(final float[] heights, final int firstColumn, final int firstRow, final int stride,
			final int width, final int height, final float cellSize, final float originX, final float originY,
			final FlyerHeightMap finer) {
		this.finer = finer;
		this.heights = heights;
		this.firstColumn = firstColumn;
		this.firstRow = firstRow;
		this.stride = stride;
		this.width = width;
		this.height = height;
		this.cellSize = cellSize;
		this.originX = originX;
		this.originY = originY;
	}

	/**
	 * @param cells      the highest surface of each pathing cell, row by row from the map's lower left corner; the array is
	 *                   used for the work
	 * @param cellSize   world size of one of those cells
	 * @param originX    world X of the lower left corner of the first cell
	 * @param originY    world Y of the lower left corner of the first cell
	 * @param radius     cells around each cell whose highest surface it takes
	 * @param smoothings times the grid is halved by averaging 2x2 cells
	 */
	public static FlyerHeightMap build(final float[] cells, int width, int height, float cellSize,
			final float originX, final float originY, final int radius, final int smoothings) {
		maximize(cells, width, height, Math.max(0, radius));
		float[] grid = cells;
		FlyerHeightMap map = new FlyerHeightMap(grid, width, height, cellSize, originX, originY, null);
		for (int level = 0; (level < smoothings) && (width >= 2) && (height >= 2); level++) {
			final int halfWidth = width / 2;
			final int halfHeight = height / 2;
			final float[] half = new float[halfWidth * halfHeight];
			for (int j = 0; j < halfHeight; j++) {
				final int row0 = (2 * j) * width;
				final int row1 = row0 + width;
				for (int i = 0; i < halfWidth; i++) {
					half[(j * halfWidth) + i] = (grid[row0 + (2 * i)] + grid[row0 + (2 * i) + 1] + grid[row1 + (2 * i)]
							+ grid[row1 + (2 * i) + 1]) * 0.25f;
				}
			}
			grid = half;
			width = halfWidth;
			height = halfHeight;
			cellSize *= 2;
			map = new FlyerHeightMap(grid, width, height, cellSize, originX, originY, map);
		}
		return map;
	}

	/**
	 * As the other, but the finer maps, many times as large as the last one, are not kept: only a destructable a script
	 * makes for fliers asks for them, and the part it asks for is made then.
	 */
	static FlyerHeightMap build(final Cells cells, final int width, final int height, final float cellSize,
			final float originX, final float originY, final int radius, final int smoothings) {
		final float[] all = new float[width * height];
		cells.read(0, 0, width, height, all);
		final FlyerHeightMap last = build(all, width, height, cellSize, originX, originY, radius, smoothings);
		int made = 0;
		for (FlyerHeightMap map = last.finer; map != null; map = map.finer) {
			made++;
		}
		final FlyerHeightMap map = new FlyerHeightMap(last.heights, last.width, last.height, last.cellSize, originX,
				originY, null);
		map.parts = new Parts(cells, width, height, cellSize, Math.max(0, radius), made);
		return map;
	}

	private static final class Parts {
		private final Cells cells;
		private final int width;
		private final int height;
		private final float cellSize;
		private final int radius;
		private final int smoothings;

		private Parts(final Cells cells, final int width, final int height, final float cellSize, final int radius,
				final int smoothings) {
			this.cells = cells;
			this.width = width;
			this.height = height;
			this.cellSize = cellSize;
			this.radius = radius;
			this.smoothings = smoothings;
		}

		/** The part of the map halved that many times that the height at the place is read from. */
		private FlyerHeightMap make(final float x, final float y, final float originX, final float originY,
				final int level) {
			final int levelWidth = this.width >> level;
			final int levelHeight = this.height >> level;
			final float levelCellSize = this.cellSize * (1 << level);
			// whole cells of the level, and round them all that a cell takes the highest of
			final int margin = (((this.radius + (1 << level)) - 1) >> level) << level;
			final int fromX = Math.max(0, (cellBefore(x, originX, levelCellSize, levelWidth) << level) - margin);
			final int fromY = Math.max(0, (cellBefore(y, originY, levelCellSize, levelHeight) << level) - margin);
			final int toX = Math.min(this.width, fromX + (2 * margin) + (2 << level));
			final int toY = Math.min(this.height, fromY + (2 * margin) + (2 << level));
			final float[] part = new float[(toX - fromX) * (toY - fromY)];
			this.cells.read(fromX, fromY, toX - fromX, toY - fromY, part);
			final FlyerHeightMap halved = build(part, toX - fromX, toY - fromY, this.cellSize, originX, originY,
					this.radius, level);
			return new FlyerHeightMap(halved.heights, fromX >> level, fromY >> level, halved.width, levelWidth,
					levelHeight, levelCellSize, originX, originY, null);
		}
	}

	/** The height on the map halved that many times, or on this one when it was not halved as often. */
	public float getHeight(final float x, final float y, final int smoothings) {
		if (this.parts == null) {
			return getLevel(smoothings).getHeight(x, y);
		}
		if (smoothings >= this.parts.smoothings) {
			return getHeight(x, y);
		}
		return this.parts.make(x, y, this.originX, this.originY, smoothings).getHeight(x, y);
	}

	/** The map halved that many times, or this one when it was not halved as often; for one that keeps them all. */
	public FlyerHeightMap getLevel(final int smoothings) {
		int above = -smoothings;
		for (FlyerHeightMap map = this.finer; map != null; map = map.finer) {
			above++;
		}
		FlyerHeightMap level = this;
		for (; above > 0; above--) {
			level = level.finer;
		}
		return level;
	}

	/**
	 * Raises each cell to the highest of its square neighbourhood. That is separable: first along rows, then along
	 * columns. The cells are taken in groups as long as a neighbourhood, which so is the end of one group and the
	 * start of the next: the higher of two running maxima, however wide it is. The work is done in the array of the
	 * cells, as a second one is as big as anything a map holds: a group's maxima are taken before its first row is
	 * overwritten.
	 */
	private static void maximize(final float[] cells, final int width, final int height, final int radius) {
		final int span = (2 * radius) + 1;
		final float[] fromStart = new float[width];
		final float[] toEnd = new float[width];
		for (int j = 0; j < height; j++) {
			final int row = j * width;
			for (int start = 0; start < width; start += span) {
				final int last = Math.min(start + span, width) - 1;
				float highest = cells[row + start];
				fromStart[start] = highest;
				for (int i = start + 1; i <= last; i++) {
					highest = Math.max(highest, cells[row + i]);
					fromStart[i] = highest;
				}
				highest = cells[row + last];
				toEnd[last] = highest;
				for (int i = last - 1; i >= start; i--) {
					highest = Math.max(highest, cells[row + i]);
					toEnd[i] = highest;
				}
			}
			final int whole = width - (2 * radius);
			if (whole > 0) {
				higher(toEnd, 0, fromStart, 2 * radius, cells, row + radius, whole);
			}
			for (int i = 0; i < width; i++) {
				if ((i == radius) && (whole > 0)) {
					i += whole;
					if (i == width) {
						break;
					}
				}
				// a neighbourhood cut short by an edge begins or ends with its group and is one of the two alone
				final int from = Math.max(0, i - radius);
				final int to = Math.min(width - 1, i + radius);
				if ((from / span) != (to / span)) {
					cells[row + i] = Math.max(toEnd[from], fromStart[to]);
				}
				else {
					cells[row + i] = (from % span) == 0 ? fromStart[to] : toEnd[from];
				}
			}
		}
		float[] groupToEnd = new float[Math.min(span, height) * width];
		float[] lastGroupToEnd = height > span ? new float[groupToEnd.length] : groupToEnd;
		int reached = -1;
		for (int j = 0; j < height; j++) {
			final int from = Math.max(0, j - radius);
			final int to = Math.min(height - 1, j + radius);
			while (reached < to) {
				reached++;
				if ((reached % span) == 0) {
					System.arraycopy(cells, reached * width, fromStart, 0, width);
				}
				else {
					higher(fromStart, 0, cells, reached * width, fromStart, 0, width);
				}
			}
			if ((j % span) == 0) {
				final float[] free = lastGroupToEnd;
				lastGroupToEnd = groupToEnd;
				groupToEnd = free;
				final int last = Math.min(span, height - j) - 1;
				System.arraycopy(cells, (j + last) * width, groupToEnd, last * width, width);
				for (int k = last - 1; k >= 0; k--) {
					higher(groupToEnd, (k + 1) * width, cells, (j + k) * width, groupToEnd, k * width, width);
				}
			}
			final float[] ofFrom = (from / span) == (j / span) ? groupToEnd : lastGroupToEnd;
			final int fromInGroup = from % span;
			if ((to / span) != (from / span)) {
				higher(ofFrom, fromInGroup * width, fromStart, 0, cells, j * width, width);
			}
			else if (fromInGroup == 0) {
				System.arraycopy(fromStart, 0, cells, j * width, width);
			}
			else {
				System.arraycopy(ofFrom, fromInGroup * width, cells, j * width, width);
			}
		}
	}

	private static void higher(final float[] a, final int aStart, final float[] b, final int bStart, final float[] out,
			final int outStart, final int length) {
		for (int i = 0; i < length; i++) {
			out[outStart + i] = Math.max(a[aStart + i], b[bStart + i]);
		}
	}

	/** Bilinear between the cell centres; outside the outer centres the edge value holds. */
	public float getHeight(final float x, final float y) {
		final float u = clamp(((x - this.originX) / this.cellSize) - 0.5f, this.width - 1);
		final float v = clamp(((y - this.originY) / this.cellSize) - 0.5f, this.height - 1);
		final int i = cellBefore(x, this.originX, this.cellSize, this.width);
		final int j = cellBefore(y, this.originY, this.cellSize, this.height);
		final int i1 = Math.min(i + 1, this.width - 1);
		final int j1 = Math.min(j + 1, this.height - 1);
		final float fu = u - i;
		final float fv = v - j;
		final int row = ((j - this.firstRow) * this.stride) - this.firstColumn;
		final int row1 = ((j1 - this.firstRow) * this.stride) - this.firstColumn;
		final float bottom = this.heights[row + i] + ((this.heights[row + i1] - this.heights[row + i]) * fu);
		final float top = this.heights[row1 + i] + ((this.heights[row1 + i1] - this.heights[row1 + i]) * fu);
		return bottom + ((top - bottom) * fv);
	}

	/** The column or row of the cell whose centre is the last before the place, but for the last one of the map. */
	private static int cellBefore(final float place, final float origin, final float cellSize, final int cells) {
		final float cell = clamp(((place - origin) / cellSize) - 0.5f, cells - 1);
		return Math.min((int) cell, Math.max(0, cells - 2));
	}

	private static float clamp(final float value, final int max) {
		return Math.max(0, Math.min(max, value));
	}

	public int getColumns() {
		return this.width;
	}

	public int getRows() {
		return this.height;
	}

	public float getCellSize() {
		return this.cellSize;
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;

/**
 * Where the tufts of grass stand on the ground. The same map always gives the same tufts. They are worked out a chunk
 * of cells at a time, when the chunk is first asked for, and again after something under it changed.
 */
public final class GrassField {
	/** The cells along each side of a chunk. */
	public static final int CHUNK_CELLS = 16;
	/** The values of a tuft in the array of its chunk, in this order. */
	public static final int X = 0;
	public static final int Y = 1;
	public static final int Z = 2;
	/** 0.8 to 1.2 of the usual size. */
	public static final int SIZE = 3;
	/** In radians, less than a full turn. */
	public static final int TURN = 4;
	/** From 0 up to, but not including, 1. */
	public static final int VARIANT = 5;
	public static final int TUFT_VALUES = 6;

	private static final int CELL_SIDE = 4;
	private static final int CELL_TUFTS = CELL_SIDE * CELL_SIDE;
	private static final float STEP = Terrain.CELL_SIZE / CELL_SIDE;
	private static final int GRASS = ('g' << 16) | ('r' << 8) | 's';
	private static final int GRASSY_DIRT = ('g' << 16) | ('r' << 8) | 'd';
	private static final float FULL_TURN = (float) (Math.PI * 2);

	/** Which corners are blighted, as they are drawn: what the viewer has not seen yet must not show in the grass. */
	public interface Blight {
		boolean isBlighted(int column, int row);
	}

	/** Whether a building or a tree stands at a place, as far as the grass may tell. */
	public interface Footprints {
		boolean isBuiltOn(float x, float y);
	}

	private final RenderCorners corners;
	private final int columns;
	private final int rows;
	private final List<Integer> tileIds;
	private final Blight blight;
	private final PathingGrid pathing;
	private final Footprints footprints;
	private final float[] centerOffset;
	private final Rectangle playable;
	private final int chunkColumns;
	private final int chunkRows;
	private final float[][] chunks;
	private float[] building;

	/**
	 * @param tileIds the ground tile of each texture number the corners have; it may grow while the game runs, and a
	 *                number past its end grows nothing
	 */
	public GrassField(final RenderCorners corners, final int columns, final int rows, final List<Integer> tileIds,
			final Blight blight, final PathingGrid pathing, final float[] centerOffset, final Rectangle playable) {
		this(corners, columns, rows, tileIds, blight, pathing, centerOffset, playable,
				(x, y) -> PathingFlags.isPathingFlag(pathing.getPathing(x, y), PathingFlags.UNBUILDABLE));
	}

	/** @param footprints what stands on the ground, for a viewer who does not know of all that does */
	GrassField(final RenderCorners corners, final int columns, final int rows, final List<Integer> tileIds,
			final Blight blight, final PathingGrid pathing, final float[] centerOffset, final Rectangle playable,
			final Footprints footprints) {
		this.corners = corners;
		this.columns = columns;
		this.rows = rows;
		this.tileIds = tileIds;
		this.blight = blight;
		this.pathing = pathing;
		this.footprints = footprints;
		this.centerOffset = centerOffset;
		this.playable = playable;
		this.chunkColumns = ((columns - 1) + (CHUNK_CELLS - 1)) / CHUNK_CELLS;
		this.chunkRows = ((rows - 1) + (CHUNK_CELLS - 1)) / CHUNK_CELLS;
		this.chunks = new float[this.chunkColumns * this.chunkRows][];
	}

	/** How much grass a ground tile grows, from 0 for none to 1. */
	static float tileDensity(final int tileId) {
		// The first letter is the tileset, the others the kind of ground.
		final int kind = tileId & 0xFFFFFF;
		return kind == GRASS ? 1f : kind == GRASSY_DIRT ? 0.5f : 0f;
	}

	public int getChunkColumns() {
		return this.chunkColumns;
	}

	public int getChunkRows() {
		return this.chunkRows;
	}

	/** The tufts of a chunk, {@link #TUFT_VALUES} values each; the array is the field's own and never changes. */
	public float[] getChunk(final int chunkColumn, final int chunkRow) {
		final int index = (chunkRow * this.chunkColumns) + chunkColumn;
		float[] chunk = this.chunks[index];
		if (chunk == null) {
			chunk = build(chunkColumn, chunkRow);
			this.chunks[index] = chunk;
		}
		return chunk;
	}

	/** The ground, its height or its blight changed at these corners, the last ones included. */
	public void cornersChanged(final int minColumn, final int minRow, final int maxColumn, final int maxRow) {
		// A corner belongs to the cells on both sides of it.
		dropCells(minColumn - 1, minRow - 1, maxColumn, maxRow);
	}

	/** A building was placed on, or went from, this part of the world. */
	public void footprintChanged(final float minX, final float minY, final float maxX, final float maxY) {
		dropCells(cell(minX, 0), cell(minY, 1), cell(maxX, 0), cell(maxY, 1));
	}

	private int cell(final float place, final int axis) {
		return (int) Math.floor((place - this.centerOffset[axis]) / Terrain.CELL_SIZE);
	}

	private void dropCells(final int minColumn, final int minRow, final int maxColumn, final int maxRow) {
		final int lastColumn = Math.min(maxColumn, this.columns - 2);
		final int lastRow = Math.min(maxRow, this.rows - 2);
		if ((lastColumn < 0) || (lastRow < 0)) {
			return;
		}
		for (int row = Math.max(0, minRow) / CHUNK_CELLS; row <= (lastRow / CHUNK_CELLS); row++) {
			for (int column = Math.max(0, minColumn) / CHUNK_CELLS; column <= (lastColumn / CHUNK_CELLS); column++) {
				this.chunks[(row * this.chunkColumns) + column] = null;
			}
		}
	}

	private float[] build(final int chunkColumn, final int chunkRow) {
		if (this.building == null) {
			this.building = new float[CHUNK_CELLS * CHUNK_CELLS * CELL_TUFTS * TUFT_VALUES];
		}
		final int firstColumn = chunkColumn * CHUNK_CELLS;
		final int firstRow = chunkRow * CHUNK_CELLS;
		final int endColumn = Math.min(firstColumn + CHUNK_CELLS, this.columns - 1);
		final int endRow = Math.min(firstRow + CHUNK_CELLS, this.rows - 1);
		int length = 0;
		for (int row = firstRow; row < endRow; row++) {
			for (int column = firstColumn; column < endColumn; column++) {
				final float density = cellDensity(column, row);
				if (density > 0) {
					length = growCell(column, row, density, length);
				}
			}
		}
		return Arrays.copyOf(this.building, length);
	}

	private float cellDensity(final int column, final int row) {
		if (this.corners.isCliff(column, row) || this.corners.isRomp(column, row) || this.corners.isHideCliff(column, row)
				|| this.corners.isBoundary(column, row)) {
			return 0;
		}
		float grass = 0;
		for (int y = row; y <= (row + 1); y++) {
			for (int x = column; x <= (column + 1); x++) {
				if (this.corners.isRamp(x, y) || this.corners.hasWater(x, y) || this.blight.isBlighted(x, y)) {
					return 0;
				}
				final int texture = this.corners.getGroundTexture(x, y);
				if (texture < this.tileIds.size()) {
					grass += tileDensity(this.tileIds.get(texture));
				}
			}
		}
		return grass / 4;
	}

	private int growCell(final int column, final int row, final float density, final int start) {
		final float cellX = this.centerOffset[0] + (column * Terrain.CELL_SIZE);
		final float cellY = this.centerOffset[1] + (row * Terrain.CELL_SIZE);
		int at = start;
		for (int index = 0; index < CELL_TUFTS; index++) {
			final long hash = hash(column, row, index);
			if (part(hash, 0, 14) >= density) {
				continue;
			}
			final float inCellX = ((index % CELL_SIDE) + part(hash, 14, 10)) * STEP;
			final float inCellY = ((index / CELL_SIDE) + part(hash, 24, 10)) * STEP;
			final float x = cellX + inCellX;
			final float y = cellY + inCellY;
			if (!this.playable.contains(x, y) || isUnderBuilding(x, y)) {
				continue;
			}
			this.building[at + X] = x;
			this.building[at + Y] = y;
			this.building[at + Z] = groundHeight(column, row, inCellX / Terrain.CELL_SIZE, inCellY / Terrain.CELL_SIZE);
			this.building[at + SIZE] = 0.8f + (0.4f * part(hash, 34, 10));
			this.building[at + TURN] = FULL_TURN * part(hash, 44, 10);
			this.building[at + VARIANT] = part(hash, 54, 10);
			at += TUFT_VALUES;
		}
		return at;
	}

	/** Ground the map itself lets nobody build on still has its grass. */
	private boolean isUnderBuilding(final float x, final float y) {
		return this.footprints.isBuiltOn(x, y)
				&& !PathingFlags.isPathingFlag(this.pathing.getTerrainPathing(x, y), PathingFlags.UNBUILDABLE);
	}

	/** On the two triangles the cell is drawn with, as {@link Terrain#getGroundHeight}. */
	private float groundHeight(final int column, final int row, final float x, final float y) {
		final float bottomRight = this.corners.computeFinalGroundHeight(column + 1, row);
		final float topLeft = this.corners.computeFinalGroundHeight(column, row + 1);
		final float height;
		if ((x + y) < 1) {
			final float bottomLeft = this.corners.computeFinalGroundHeight(column, row);
			height = bottomLeft + ((bottomRight - bottomLeft) * x) + ((topLeft - bottomLeft) * y);
		}
		else {
			final float topRight = this.corners.computeFinalGroundHeight(column + 1, row + 1);
			height = topRight + ((bottomRight - topRight) * (1 - y)) + ((topLeft - topRight) * (1 - x));
		}
		return height * Terrain.CELL_SIZE;
	}

	private static long hash(final int column, final int row, final int index) {
		// The last steps of SplitMix64, which spread each bit of the place over all bits.
		long hash = ((((long) row << 20) | column) << 4) | index;
		hash = (hash + 1) * 0x9E3779B97F4A7C15L;
		hash = (hash ^ (hash >>> 30)) * 0xBF58476D1CE4E5B9L;
		hash = (hash ^ (hash >>> 27)) * 0x94D049BB133111EBL;
		return hash ^ (hash >>> 31);
	}

	/** Some bits of the hash as a number from 0 up to, but not including, 1. */
	private static float part(final long hash, final int firstBit, final int bits) {
		return ((hash >>> firstBit) & ((1L << bits) - 1)) / (float) (1L << bits);
	}
}

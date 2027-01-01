package com.etheller.warsmash.parsers.w3x.w3e;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * war3map.w3e - the environment file.
 */
public class War3MapW3e {
	private static final War3ID MAGIC_NUMBER = War3ID.fromString("W3E!");
	private static final float TILE_SIZE = 128;
	private static final int NEWEST_VERSION = 12;
	private int version;
	private char tileset = 'A';
	private int hasCustomTileset;
	private final List<War3ID> groundTiles = new ArrayList<>();
	private final List<War3ID> cliffTiles = new ArrayList<>();
	private final int[] mapSize = new int[2];
	private final float[] centerOffset = new float[2];
	private Corner[][] corners;

	public War3MapW3e(final InputStream stream) throws IOException {
		if (stream != null) {
			load(new MapFileInput("war3map.w3e", stream));
		}
	}

	private void load(final MapFileInput stream) throws IOException {
		final War3ID firstId = stream.readId();
		if (!MAGIC_NUMBER.equals(firstId)) {
			throw new IOException("war3map.w3e is not a terrain file (it starts with " + firstId + ")");
		}

		this.version = stream.readVersion(NEWEST_VERSION);
		this.tileset = (char) stream.readUInt8();
		this.hasCustomTileset = stream.readInt();

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			this.groundTiles.add(stream.readId());
		}

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			this.cliffTiles.add(stream.readId());
		}

		stream.readInts(this.mapSize);
		stream.readFloats(this.centerOffset);

		final int columns = this.mapSize[0];
		final int rows = this.mapSize[1];
		if ((columns < 1) || (rows < 1)) {
			throw stream.damaged("a terrain of " + columns + "x" + rows + " corners");
		}
		for (final float offset : this.centerOffset) {
			// NaN, or so far out that the corners of a tile are one place
			if (!((offset + TILE_SIZE) > offset)) {
				throw stream.damaged("a terrain that starts at " + this.centerOffset[0] + ", " + this.centerOffset[1]);
			}
		}
		// before the arrays are made: a damaged size cannot ask for more than the file holds
		stream.at("the terrain of " + columns + "x" + rows + " corners", -1);
		final long corners = (long) columns * rows;
		stream.need(corners);
		stream.need(corners * (this.version >= 12 ? 8 : 7));
		this.corners = new Corner[rows][columns];
		for (final Corner[] row : this.corners) {
			for (int column = 0; column < columns; column++) {
				final Corner corner = new Corner();

				corner.load(stream, this.version);

				row[column] = corner;
			}
		}
		reportUnlistedTiles();
	}

	/** A terrain one corner wide or high holds no tile to stand on: its only column or row is then there twice. */
	public void widenToATile() {
		final int columns = Math.max(2, this.mapSize[0]);
		final int rows = Math.max(2, this.mapSize[1]);
		if ((columns == this.mapSize[0]) && (rows == this.mapSize[1])) {
			return;
		}
		final Corner[][] widened = new Corner[rows][columns];
		for (int row = 0; row < rows; row++) {
			for (int column = 0; column < columns; column++) {
				widened[row][column] = new Corner(
						this.corners[Math.min(row, this.mapSize[1] - 1)][Math.min(column, this.mapSize[0] - 1)]);
			}
		}
		this.corners = widened;
		this.mapSize[0] = columns;
		this.mapSize[1] = rows;
	}

	private void reportUnlistedTiles() {
		int unlisted = 0;
		for (final Corner[] row : this.corners) {
			for (final Corner corner : row) {
				if (corner.getGroundTexture() >= this.groundTiles.size()) {
					unlisted++;
				}
			}
		}
		if (unlisted > 0) {
			DataErrors.report(DataErrors.BAD_ENTRY, "war3map.w3e", "war3map.w3e: the ground of " + unlisted
					+ " corners is not in the map's list of " + this.groundTiles.size() + " tiles");
		}
	}

	public void save(final LittleEndianDataOutputStream stream) throws IOException {
		ParseUtils.writeWar3ID(stream, MAGIC_NUMBER);
		stream.writeInt(this.version);
		stream.write(this.tileset);
		stream.writeInt(this.hasCustomTileset);
		ParseUtils.writeUInt32(stream, this.groundTiles.size());

		for (final War3ID groundTile : this.groundTiles) {
			ParseUtils.writeWar3ID(stream, groundTile);
		}

		ParseUtils.writeUInt32(stream, this.cliffTiles.size());

		for (final War3ID cliffTile : this.cliffTiles) {
			ParseUtils.writeWar3ID(stream, cliffTile);
		}

		ParseUtils.writeInt32Array(stream, this.mapSize);
		ParseUtils.writeFloatArray(stream, this.centerOffset);

		for (final Corner[] row : this.corners) {
			for (final Corner corner : row) {
				corner.save(stream, this.version);
			}
		}
	}

	public int getByteLength() {
		return 37 + (this.groundTiles.size() * 4) + (this.cliffTiles.size() * 4)
				+ (this.mapSize[0] * this.mapSize[1] * 7);
	}

	public int getVersion() {
		return this.version;
	}

	public char getTileset() {
		return this.tileset;
	}

	public int getHasCustomTileset() {
		return this.hasCustomTileset;
	}

	public List<War3ID> getGroundTiles() {
		return this.groundTiles;
	}

	public List<War3ID> getCliffTiles() {
		return this.cliffTiles;
	}

	public int[] getMapSize() {
		return this.mapSize;
	}

	public float[] getCenterOffset() {
		return this.centerOffset;
	}

	public Corner[][] getCorners() {
		return this.corners;
	}

	public void setVersion(final int version) {
		this.version = version;
	}

	public void setTileset(final char tileset) {
		this.tileset = tileset;
	}

	public void setHasCustomTileset(final int hasCustomTileset) {
		this.hasCustomTileset = hasCustomTileset;
	}

	public void setCorners(final Corner[][] corners) {
		this.corners = corners;
	}
}

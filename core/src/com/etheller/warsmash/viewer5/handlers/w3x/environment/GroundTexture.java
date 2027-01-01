package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.io.IOException;

import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;
import com.etheller.warsmash.util.SafeParse;

public class GroundTexture {
	/** The first picture of a map sets the size of all: one of a few pixels must not leave the others that coarse. */
	private static final int LEAST_TILE_SIZE = 16;
	/** Where the image lies in the ground arrays, -1 when they are full. */
	public final int slot;
	private String tileId;
	private int tileSize;
	private boolean buildable;
	public boolean extended;

	/** @param maxSize the largest width and height of the tile image, 0 for no limit */
	public GroundTexture(final String path, final Element terrainTileInfo, final DataSource dataSource, final GL30 gl,
			final int maxSize, final GroundBanks banks, final TerrainPictures pictures) throws IOException {
		this.slot = banks.allocateSlot();
		if (terrainTileInfo != null) {
			this.tileId = terrainTileInfo.getId();
			final String buildableFieldValue = terrainTileInfo.getField("buildable");
			this.buildable = buildableFieldValue.isEmpty() ? false : SafeParse.parseInt(buildableFieldValue) == 1;
		}
		else {
			this.buildable = true;
		}
		// 2.0 and later data ship the tiles as .dds only, some only in the HD or DE package or as a "_diffuse" material.
		if (ImageUtils.findPicture(dataSource, path) != null) {
			final RgbaImage image = pictures.getOrFlat(path, "ground texture: " + this.tileId, true, maxSize);
			if (this.slot >= 0) {
				loadImage(gl, image, banks);
			}
		}
	}

	/** A tile of one colour, for what the game's data has no picture of. */
	GroundTexture(final RgbaImage image, final GL30 gl, final GroundBanks banks) {
		this.slot = banks.allocateSlot();
		if (this.slot >= 0) {
			loadImage(gl, image, banks);
		}
	}

	public boolean isBuildable() {
		return this.buildable;
	}

	private void loadImage(final GL30 gl, final RgbaImage picture, final GroundBanks banks) {
		this.tileSize = Math.max(LEAST_TILE_SIZE, picture.getHeight() / 4);
		this.extended = (picture.getWidth() > picture.getHeight());
		final int width = this.tileSize * (this.extended ? 8 : 4);
		final int height = this.tileSize * 4;
		final RgbaImage image = (width == picture.getWidth()) && (height == picture.getHeight()) ? picture
				: new RgbaImage(width, height, CliffPictures.stretched(picture.getPixels(), picture.getWidth(),
						picture.getHeight(), width, height), picture.isNeedsSRGBFix());
		banks.upload(gl, this.slot, image, this.tileSize, this.extended);
	}
}

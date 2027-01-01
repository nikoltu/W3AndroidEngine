package com.etheller.warsmash.viewer5.handlers.blp;

import java.nio.ByteBuffer;

/**
 * Which parts of a texture are transparent in all of its levels that something large is drawn with, so that a particle
 * need not be filled in there.
 */
public final class EmptyParts {
	/** Parts along a side. */
	private static final int PARTS = 64;
	/** Smaller levels, of which one pixel is more than two parts, are not looked at. */
	private static final int LEAST_LEVEL = PARTS / 2;
	/** Two levels are mixed, the smaller of which has half the pixels; as much again is to spare. */
	private static final float SPARE = 4;
	private static final int ALL = 0xFFFF;

	/** Whether a part has a pixel that is not transparent, the rows one after another. */
	private final boolean[] seen = new boolean[PARTS * PARTS];
	private final int width;
	private final int height;

	/** One more than what was found, by the powers of two of the columns and rows; 0 for what nobody asked yet. */
	private final float[] corners = new float[49];

	private EmptyParts(final int width, final int height) {
		this.width = width;
		this.height = height;
	}

	/** Null when the texture has a corner that is not empty, as most have. */
	static EmptyParts of(final MipLevels levels) {
		final EmptyParts parts = new EmptyParts(levels.getWidth(0), levels.getHeight(0));
		for (int level = 0; level < levels.count(); level++) {
			final int width = levels.getWidth(level);
			final int height = levels.getHeight(level);
			if (Math.min(width, height) < LEAST_LEVEL) {
				break;
			}
			final ByteBuffer pixels = levels.view(level);
			final int last = width * (height - 1);
			if ((pixels.get(3) | pixels.get(((width - 1) * 4) + 3) | pixels.get((last * 4) + 3)
					| pixels.get((((last + width) - 1) * 4) + 3)) != 0) {
				return null;
			}
			for (int y = 0; y < height; y += 4) {
				for (int x = 0; x < width; x += 4) {
					int transparent = 0;
					for (int i = 0; i < 16; i++) {
						final int px = x + (i & 3);
						final int py = y + (i >> 2);
						if ((px < width) && (py < height) && (pixels.get((((py * width) + px) * 4) + 3) == 0)) {
							transparent |= 1 << i;
						}
					}
					parts.markBlock(transparent, x, y, width, height);
				}
			}
		}
		return parts;
	}

	/** Null also for a format without transparent pixels. */
	static EmptyParts of(final CompressedMips levels) {
		final int format = levels.getFormat();
		if ((format != CompressedMips.FORMAT_RGBA8_ETC2_EAC) && (format != CompressedMips.FORMAT_RGBA_S3TC_DXT1)
				&& (format != CompressedMips.FORMAT_RGBA_S3TC_DXT3)
				&& (format != CompressedMips.FORMAT_RGBA_S3TC_DXT5)) {
			return null;
		}
		final EmptyParts parts = new EmptyParts(levels.getWidth(0), levels.getHeight(0));
		final int blockBytes = CompressedMips.blockBytes(format);
		for (int level = 0; level < levels.count(); level++) {
			final int width = levels.getWidth(level);
			final int height = levels.getHeight(level);
			if (Math.min(width, height) < LEAST_LEVEL) {
				break;
			}
			final ByteBuffer view = levels.getView(level);
			final ByteBuffer blocks = view != null ? view : ByteBuffer.wrap(levels.getBlocks(level));
			final int across = (width + 3) / 4;
			final int down = (height + 3) / 4;
			final int last = across * (down - 1);
			if ((findTransparent(format, blocks, 0) == 0)
					|| (findTransparent(format, blocks, (across - 1) * blockBytes) == 0)
					|| (findTransparent(format, blocks, last * blockBytes) == 0)
					|| (findTransparent(format, blocks, ((last + across) - 1) * blockBytes) == 0)) {
				return null;
			}
			for (int block = 0; block < (across * down); block++) {
				parts.markBlock(findTransparent(format, blocks, block * blockBytes), (block % across) * 4,
						(block / across) * 4, width, height);
			}
		}
		return parts;
	}

	/** One bit for each of the 16 pixels of a block, the rows one after another. */
	private static int findTransparent(final int format, final ByteBuffer blocks, final int at) {
		int transparent = 0;
		switch (format) {
		case CompressedMips.FORMAT_RGBA8_ETC2_EAC:
			return Etc2Encoder.findTransparent(blocks, at);
		case CompressedMips.FORMAT_RGBA_S3TC_DXT1:
			final int first = (blocks.get(at) & 0xFF) | ((blocks.get(at + 1) & 0xFF) << 8);
			final int second = (blocks.get(at + 2) & 0xFF) | ((blocks.get(at + 3) & 0xFF) << 8);
			for (int i = 0; (i < 16) && (first <= second); i++) {
				if (((blocks.get(at + 4 + (i >> 2)) >> (2 * (i & 3))) & 3) == 3) {
					transparent |= 1 << i;
				}
			}
			return transparent;
		case CompressedMips.FORMAT_RGBA_S3TC_DXT3:
			for (int i = 0; i < 16; i++) {
				if (((blocks.get(at + (i >> 1)) >> (4 * (i & 1))) & 0xF) == 0) {
					transparent |= 1 << i;
				}
			}
			return transparent;
		default:
			final int from = blocks.get(at) & 0xFF;
			final int to = blocks.get(at + 1) & 0xFF;
			long indices = 0;
			for (int i = 0; i < 6; i++) {
				indices |= (blocks.get(at + 2 + i) & 0xFFL) << (8 * i);
			}
			for (int i = 0; i < 16; i++) {
				final int index = (int) (indices >>> (3 * i)) & 7;
				if ((from <= to) && (index >= 6) ? index == 6
						: ((index == 1) || (from == 0)) && ((index == 0) || (to == 0))) {
					transparent |= 1 << i;
				}
			}
			return transparent;
		}
	}

	private void markBlock(final int transparent, final int x, final int y, final int levelWidth,
			final int levelHeight) {
		if (transparent == 0) {
			mark(x, y, Math.min(4, levelWidth - x), Math.min(4, levelHeight - y), levelWidth, levelHeight);
			return;
		}
		for (int i = 0; (i < 16) && (transparent != ALL); i++) {
			final int px = x + (i & 3);
			final int py = y + (i >> 2);
			if (((transparent & (1 << i)) == 0) && (px < levelWidth) && (py < levelHeight)) {
				mark(px, py, 1, 1, levelWidth, levelHeight);
			}
		}
	}

	private void mark(final int x, final int y, final int across, final int down, final int levelWidth,
			final int levelHeight) {
		final int right = (((x + across) * PARTS) - 1) / levelWidth;
		final int bottom = (((y + down) * PARTS) - 1) / levelHeight;
		for (int row = (y * PARTS) / levelHeight; row <= bottom; row++) {
			for (int column = (x * PARTS) / levelWidth; column <= right; column++) {
				this.seen[(row * PARTS) + column] = true;
			}
		}
	}

	/**
	 * How much of each side can be cut off at every corner of every picture, up to a half, without anything being lost.
	 *
	 * @param columns of the pictures in the texture
	 */
	public float getCorner(final long columns, final long rows) {
		if ((columns < 1) || (rows < 1) || ((PARTS % columns) != 0) || ((PARTS % rows) != 0)) {
			return 0;
		}
		final int of = (Long.numberOfTrailingZeros(columns) * 7) + Long.numberOfTrailingZeros(rows);
		if (this.corners[of] == 0) {
			this.corners[of] = 1 + findCorner((int) (PARTS / columns), (int) (PARTS / rows));
		}
		return this.corners[of] - 1;
	}

	/** The pixels a picture has to be wide and high on the screen so that only the levels looked at are drawn. */
	public float getLeastPixels(final long columns, final long rows) {
		return (Math.max(this.width / (float) columns, this.height / (float) rows) * SPARE * LEAST_LEVEL)
				/ Math.min(this.width, this.height);
	}

	private float findCorner(final int across, final int down) {
		float least = 0.5f;
		for (int y = 0; y < PARTS; y++) {
			for (int x = 0; x < PARTS; x++) {
				final int fromSide = Math.min(x % across, across - 1 - (x % across));
				final int fromEnd = Math.min(y % down, down - 1 - (y % down));
				final float cut = (fromSide / (float) across) + (fromEnd / (float) down);
				if ((cut < least) && isSeenAround(x, y)) {
					least = cut;
				}
			}
		}
		return least;
	}

	/** Those beside it count too, as a pixel is drawn with some of its neighbours. */
	private boolean isSeenAround(final int x, final int y) {
		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				if (this.seen[(((y + dy) & (PARTS - 1)) * PARTS) + ((x + dx) & (PARTS - 1))]) {
					return true;
				}
			}
		}
		return false;
	}
}

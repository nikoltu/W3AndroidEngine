package com.etheller.warsmash.viewer5.handlers.blp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.OffHeapBlock;

/** What is said to be empty of a texture has no pixel that is seen, in no level and not between two pixels either. */
class EmptyPartsTest {
	/** Round smoke in each cell, in all levels. */
	private static MipLevels smoke(final int size, final int cells, final double radius) {
		final Random random = new Random(size + cells);
		final MipLevels levels = new MipLevels();
		for (int side = size; side >= 1; side /= 2) {
			final byte[] rgba = new byte[side * side * 4];
			random.nextBytes(rgba);
			for (int i = 0; i < (side * side); i++) {
				final double x = ((((i % side) + 0.5) * cells) / side) % 1;
				final double y = ((((i / side) + 0.5) * cells) / side) % 1;
				final double left = 1 - (Math.hypot(x - 0.5, y - 0.5) / radius);
				rgba[(i * 4) + 3] = (byte) (left <= 0 ? 0 : 1 + (int) (left * 200));
			}
			levels.add(side, side, rgba);
		}
		return levels;
	}

	/** The alpha at a place, mixed from the four pixels around it. */
	private static float alpha(final MipLevels levels, final int level, final double u, final double v) {
		final int side = levels.getWidth(level);
		final double x = (u * side) - 0.5;
		final double y = (v * side) - 0.5;
		final int left = (int) Math.floor(x);
		final int top = (int) Math.floor(y);
		float sum = 0;
		for (int i = 0; i < 4; i++) {
			final double share = Math.abs(1 - (i & 1) - (x - left)) * Math.abs(1 - (i >> 1) - (y - top));
			final int px = Math.floorMod(left + (i & 1), side);
			final int py = Math.floorMod(top + (i >> 1), side);
			sum += share * (levels.getArray(level)[(((py * side) + px) * 4) + 3] & 0xFF);
		}
		return sum;
	}

	private static void assertNothingLost(final MipLevels levels, final int cells, final float corner) {
		final int steps = 24 * cells;
		for (int level = 0; levels.getWidth(level) >= 32; level++) {
			for (int cell = 0; cell < (cells * cells); cell++) {
				for (int i = 0; i <= steps; i++) {
					for (int j = 0; j <= steps; j++) {
						final double x = i / (double) steps;
						final double y = j / (double) steps;
						if ((Math.min(x, 1 - x) + Math.min(y, 1 - y)) < corner) {
							assertEquals(0, alpha(levels, level, ((cell % cells) + x) / cells, ((cell / cells) + y) / cells));
						}
					}
				}
			}
		}
	}

	@Test
	void theCornersOfRoundSmokeAreEmpty() {
		for (final int cells : new int[] { 1, 2, 4 }) {
			final MipLevels levels = smoke(256, cells, 0.45);
			levels.findEmptyParts();
			final float corner = levels.getEmptyParts().getCorner(cells, cells);
			assertTrue(corner > (cells == 1 ? 0.25f : cells == 2 ? 0.2f : 0.1f), cells + " cells: " + corner);
			assertNothingLost(levels, cells, corner);
		}
		final MipLevels one = smoke(256, 1, 0.45);
		one.findEmptyParts();
		assertEquals(0, one.getEmptyParts().getCorner(3, 1));
		assertEquals(128, one.getEmptyParts().getLeastPixels(1, 1));
		assertEquals(32, one.getEmptyParts().getLeastPixels(4, 4));
	}

	/** One pixel in the corner of a smaller level is enough. */
	@Test
	void aCornerThatIsSeenInOneLevelIsNotEmpty() {
		final MipLevels levels = smoke(128, 1, 0.45);
		levels.getArray(1)[(((3 * 64) + 5) * 4) + 3] = 1;
		levels.findEmptyParts();
		final float corner = levels.getEmptyParts().getCorner(1, 1);
		assertTrue(corner < 0.12f, "" + corner);
		assertNothingLost(levels, 1, corner);
		levels.getArray(0)[3] = 1;
		levels.findEmptyParts();
		assertNull(levels.getEmptyParts());
	}

	@Test
	void blocksHaveTheCornersOfTheirPixels() throws IOException {
		final Random random = new Random(5);
		for (final String code : new String[] { "DXT1", "DXT3", "DXT5" }) {
			final byte[] file = blocks(code, random);
			final CompressedMips blocks = DdsDecoder.blocks(OffHeapBlock.copyOf(file), 0);
			blocks.findEmptyParts();
			final MipLevels decoded = DdsDecoder.decode(ByteBuffer.wrap(file), 0, true).getLevels();
			decoded.findEmptyParts();
			assertNotNull(blocks.getEmptyParts(), code);
			for (int cells = 1; cells <= 4; cells *= 2) {
				assertEquals(decoded.getEmptyParts().getCorner(cells, cells), blocks.getEmptyParts().getCorner(cells, cells),
						code);
			}
			assertTrue(blocks.getEmptyParts().getCorner(1, 1) > 0.15f, code);
			blocks.free();
		}
		final MipLevels levels = smoke(256, 1, 0.45);
		levels.findEmptyParts();
		final CompressedMips etc = new CompressedMips(CompressedMips.FORMAT_RGBA8_ETC2_EAC);
		for (int level = 0; level < levels.count(); level++) {
			final int side = levels.getWidth(level);
			etc.add(side, side, Etc2Encoder.encodeRgba(levels.getArray(level), side, side));
		}
		etc.findEmptyParts();
		final float corner = etc.getEmptyParts().getCorner(1, 1);
		assertTrue((corner > 0.2f) && (corner <= levels.getEmptyParts().getCorner(1, 1)), "" + corner);
		final CompressedMips opaque = new CompressedMips(CompressedMips.FORMAT_RGB8_ETC2);
		opaque.add(256, 256, new byte[256 * 256 / 2]);
		opaque.findEmptyParts();
		assertNull(opaque.getEmptyParts());
	}

	/** A file of blocks that are random near the middle and transparent elsewhere, with random single pixels between. */
	private static byte[] blocks(final String code, final Random random) {
		final int blockBytes = "DXT1".equals(code) ? 8 : 16;
		final int side = 128;
		final ByteBuffer file = ByteBuffer.allocate(128 + ((((side * side) + ((side * side) / 4)) / 16) * blockBytes))
				.order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0, 0x20534444).putInt(4, 124).putInt(8, 0x20000).putInt(12, side).putInt(16, side).putInt(28, 2);
		file.putInt(76, 32).putInt(80, 4);
		for (int i = 0; i < 4; i++) {
			file.put(84 + i, (byte) code.charAt(i));
		}
		file.position(128);
		for (int level = side; level >= (side / 2); level /= 2) {
			final int across = level / 4;
			for (int i = 0; i < (across * across); i++) {
				final double away = Math.hypot((((i % across) + 0.5) / across) - 0.5, (((i / across) + 0.5) / across) - 0.5);
				final byte[] block = new byte[blockBytes];
				if (away < 0.42) {
					random.nextBytes(block);
				}
				else if ("DXT1".equals(code)) {
					// both colors alike: the fourth is transparent
					block[4] = block[5] = block[6] = block[7] = -1;
					block[4 + random.nextInt(4)] = away < 0.46 ? (byte) random.nextInt(256) : -1;
				}
				else if ("DXT5".equals(code)) {
					// the first is 0; in the second kind the seventh is as well
					block[1] = (byte) 200;
					block[2] = 6;
				}
				file.put(block);
			}
		}
		return file.array();
	}

	@Test
	void theAlphaOfARandomBlockIsReadAsItIsDrawn() {
		final int[][] modifiers = { { -3, -6, -9, -15, 2, 5, 8, 14 } };
		final ByteBuffer block = ByteBuffer.allocate(16);
		// base 6, once the first table: -6 and less are nothing
		block.putLong(0, (6L << 56) | (1L << 52) | 0b000_001_010_011_100_101_110_111_000_001_010_011_100_101_110_111L);
		int expected = 0;
		for (int p = 0; p < 16; p++) {
			if ((6 + modifiers[0][p & 7]) <= 0) {
				expected |= 1 << (((p % 4) * 4) + (p / 4));
			}
		}
		assertEquals(expected, Etc2Encoder.findTransparent(block, 0));
	}
}

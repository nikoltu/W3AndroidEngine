package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;

/** The tufts of grass: on grassy ground only, the same ones every time. */
class GrassFieldTest {
	private static final int CELLS = 40;
	private static final int GRASS = 0;
	private static final int STONE = 1;
	private static final int GRASSY_DIRT = 2;

	private final float[] centerOffset = { -2560f, -2560f };
	private final RenderCorners corners = new RenderCorners(corners());
	private final List<Integer> tileIds = new ArrayList<>(Arrays.asList(War3ID.fromString("Lgrs").getValue(),
			War3ID.fromString("Lrok").getValue(), War3ID.fromString("Lgrd").getValue()));
	private final short[] terrainPathing = new short[CELLS * 4 * CELLS * 4];
	private final PathingGrid pathing = new PathingGrid(
			new War3MapWpm(CELLS * 4, CELLS * 4, this.terrainPathing), this.centerOffset);
	private final Rectangle playable = new Rectangle(-2560f, -2560f, CELLS * 128f, CELLS * 128f);
	private final GrassField field = field();

	private static Corner[][] corners() {
		final Corner[][] corners = new Corner[CELLS + 1][CELLS + 1];
		for (final Corner[] row : corners) {
			for (int i = 0; i < row.length; i++) {
				row[i] = new Corner();
			}
		}
		return corners;
	}

	private GrassField field() {
		return new GrassField(this.corners, CELLS + 1, CELLS + 1, this.tileIds, this.corners::isBlighted, this.pathing,
				this.centerOffset, this.playable);
	}

	private void ground(final int texture) {
		for (int y = 0; y <= CELLS; y++) {
			for (int x = 0; x <= CELLS; x++) {
				this.corners.setGroundTexture(x, y, texture);
			}
		}
	}

	private int tufts(final GrassField field) {
		int count = 0;
		for (int row = 0; row < field.getChunkRows(); row++) {
			for (int column = 0; column < field.getChunkColumns(); column++) {
				count += field.getChunk(column, row).length / GrassField.TUFT_VALUES;
			}
		}
		return count;
	}

	/** The tufts in a cell of the first chunk. */
	private int inCell(final GrassField field, final int column, final int row) {
		final float x = this.centerOffset[0] + (column * 128f);
		final float y = this.centerOffset[1] + (row * 128f);
		return inArea(field, x, y, x + 128f, y + 128f);
	}

	private static int inArea(final GrassField field, final float minX, final float minY, final float maxX,
			final float maxY) {
		final float[] chunk = field.getChunk(0, 0);
		int count = 0;
		for (int i = 0; i < chunk.length; i += GrassField.TUFT_VALUES) {
			if ((chunk[i] >= minX) && (chunk[i] < maxX) && (chunk[i + 1] >= minY) && (chunk[i + 1] < maxY)) {
				count++;
			}
		}
		return count;
	}

	@Test
	void noGrassGrowsWhereATerrainDoodadStandsInPlaceOfTheGround() {
		this.corners.setHideCliff(5, 7, true);
		assertEquals(0, inCell(this.field, 5, 7));
		assertEquals(16, inCell(this.field, 6, 7));
	}

	@Test
	void aCellOfGrassHasSixteenTufts() {
		assertEquals(3, this.field.getChunkColumns());
		assertEquals(3, this.field.getChunkRows());
		assertEquals(16, inCell(this.field, 5, 7));
		assertEquals(CELLS * CELLS * 16, tufts(this.field));
		boolean moved = false;
		final float[] chunk = this.field.getChunk(0, 0);
		for (int i = 0; i < chunk.length; i += GrassField.TUFT_VALUES) {
			final float size = chunk[i + GrassField.SIZE];
			final float turn = chunk[i + GrassField.TURN];
			final float variant = chunk[i + GrassField.VARIANT];
			assertTrue((size >= 0.8f) && (size <= 1.2f), "size " + size);
			assertTrue((turn >= 0) && (turn < (Math.PI * 2)), "turn " + turn);
			assertTrue((variant >= 0) && (variant < 1), "variant " + variant);
			moved |= ((chunk[i] - this.centerOffset[0]) % 32f) != (chunk[0] - this.centerOffset[0]);
		}
		assertTrue(moved, "the tufts do not stand in rows");
	}

	@Test
	void growingMakesNothingButTheTufts() {
		this.field.getChunk(0, 0);
		final long tufts = this.field.getChunk(0, 0).length * (long) Float.BYTES;
		final long made = AllocatedBytes.perRun(() -> {
			this.field.cornersChanged(1, 1, 2, 2);
			this.field.getChunk(0, 0);
		});
		assertTrue(made < (tufts + 1000), made + " bytes for " + tufts + " of tufts");
	}

	@Test
	void halfTheCornersGrowHalfTheTuftsAndTheSameEveryTime() {
		for (int y = 0; y <= CELLS; y++) {
			for (int x = 0; x <= CELLS; x += 2) {
				this.corners.setGroundTexture(x, y, STONE);
			}
		}
		assertEquals(8f, tufts(this.field) / (float) (CELLS * CELLS), 0.3f);
		final int inCell = inCell(this.field, 5, 7);
		assertTrue((inCell > 2) && (inCell < 14), inCell + " tufts");
		assertArrayEquals(this.field.getChunk(1, 1), field().getChunk(1, 1));
	}

	@Test
	void grassyDirtGrowsHalfOfWhatGrassDoes() {
		ground(GRASSY_DIRT);
		assertEquals(8f, tufts(this.field) / (float) (CELLS * CELLS), 0.3f);
	}

	@Test
	void stoneAndTexturesWithoutATileGrowNothing() {
		ground(STONE);
		assertEquals(0, tufts(this.field));
		ground(this.tileIds.size());
		assertEquals(0, tufts(field()));
		assertEquals(1f, GrassField.tileDensity(War3ID.fromString("Zgrs").getValue()));
		assertEquals(0f, GrassField.tileDensity(War3ID.fromString("Ldrt").getValue()));
	}

	@Test
	void waterCliffsAndRampsHaveNone() {
		final Corner[][] map = corners();
		// the water flag, which only a map file sets
		TestObjects.set(map[3][3], "flags", (byte) 8);
		map[3][8].setRamp(1);
		final RenderCorners wet = new RenderCorners(map);
		wet.setCliff(12, 3, true);
		wet.setRomp(12, 8, true);
		final GrassField field = new GrassField(wet, CELLS + 1, CELLS + 1, this.tileIds, wet::isBlighted, this.pathing,
				this.centerOffset, this.playable);
		assertEquals(0, inCell(field, 3, 3));
		assertEquals(0, inCell(field, 2, 2));
		assertEquals(16, inCell(field, 4, 3));
		assertEquals(0, inCell(field, 8, 3));
		assertEquals(0, inCell(field, 12, 3));
		assertEquals(16, inCell(field, 11, 3));
		assertEquals(0, inCell(field, 12, 8));
	}

	@Test
	void blightTakesTheGrassOfTheChunksItTouches() {
		final float[] before = this.field.getChunk(0, 0);
		final float[] beside = this.field.getChunk(1, 0);
		final float[] far = this.field.getChunk(2, 2);
		this.corners.setBlighted(16, 5, true);
		assertSame(before, this.field.getChunk(0, 0));
		this.field.cornersChanged(16, 5, 16, 5);
		assertNotSame(before, this.field.getChunk(0, 0));
		assertNotSame(beside, this.field.getChunk(1, 0));
		assertSame(far, this.field.getChunk(2, 2));
		assertEquals(0, inCell(this.field, 15, 5));
		assertEquals(16, inCell(this.field, 14, 5));
		this.corners.setBlighted(16, 5, false);
		this.field.cornersChanged(16, 5, 16, 5);
		assertArrayEquals(before, this.field.getChunk(0, 0));
	}

	@Test
	void aBuildingTakesTheGrassUnderItsFootprint() {
		final float[] before = this.field.getChunk(0, 0);
		final int[] blue = new int[16];
		Arrays.fill(blue, 0xFF0000FF);
		final float x = this.centerOffset[0] + (5 * 128f);
		final float y = this.centerOffset[1] + (5 * 128f);
		final PathingGrid.RemovablePathingMapInstance footprint = this.pathing.blitRemovablePathingOverlayTexture(x, y, 0,
				new ArgbImage(4, 4, blue));
		this.field.footprintChanged(x - 64f, y - 64f, x + 64f, y + 64f);
		assertEquals(0, inArea(this.field, x - 64f, y - 64f, x + 64f, y + 64f));
		assertEquals(before.length - (16 * GrassField.TUFT_VALUES), this.field.getChunk(0, 0).length);
		footprint.remove();
		this.field.footprintChanged(x - 64f, y - 64f, x + 64f, y + 64f);
		assertArrayEquals(before, this.field.getChunk(0, 0));
	}

	@Test
	void groundTheMapLetsNobodyBuildOnKeepsItsGrass() {
		Arrays.fill(this.terrainPathing, PathingFlags.UNBUILDABLE);
		assertEquals(CELLS * CELLS * 16, tufts(this.field));
	}

	@Test
	void outsideThePlayableAreaThereIsNone() {
		this.playable.set(this.centerOffset[0] + 256f, this.centerOffset[1] + 256f, 1024f, 1024f);
		assertEquals(0, inCell(this.field, 1, 5));
		assertEquals(16, inCell(this.field, 2, 2));
		assertEquals(16, inCell(this.field, 9, 9));
		assertEquals(8 * 8 * 16, tufts(this.field));
	}

	@Test
	void theTuftsStandOnTheGround() {
		// The ground rises 64 for each cell to the right.
		for (int row = 0; row <= CELLS; row++) {
			for (int column = 0; column <= CELLS; column++) {
				this.corners.setGroundHeight(column, row, column * 0.5f);
			}
		}
		final float[] chunk = this.field.getChunk(1, 1);
		final float left = this.corners.computeFinalGroundHeight(0, 0) * 128f;
		for (int i = 0; i < chunk.length; i += GrassField.TUFT_VALUES) {
			assertEquals(left + ((chunk[i] - this.centerOffset[0]) * 0.5f), chunk[i + GrassField.Z], 0.05f);
		}
	}
}

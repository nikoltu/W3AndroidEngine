package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;

/** The triangles of a band through made-up points. */
class RibbonBandTest {
	private static final Vector3 ABOVE = new Vector3(0, 0, 1000);
	private static final int CORNER = RibbonBand.CORNER_FLOATS;

	private final RibbonBand band = band(100);

	private static RibbonBand band(final int limit) {
		return new RibbonBand(limit, null, RibbonBand.Blend.ADDITIVE, false, false);
	}

	private void add(final float x, final float y, final float width) {
		this.band.add(x, y, 0, width, 1, 1, 1, 1, this.band.size());
	}

	private static float[] corners(final RibbonBand band, final Vector3 viewer) {
		assertTrue(band.lay(viewer));
		final float[] into = new float[band.corners * CORNER];
		band.stage(into, 0);
		for (final float value : into) {
			assertFalse(Float.isNaN(value) || Float.isInfinite(value));
		}
		return into;
	}

	private static float[] place(final float[] corners, final int corner) {
		return new float[] { corners[corner * CORNER], corners[(corner * CORNER) + 1], corners[(corner * CORNER) + 2] };
	}

	private static float distance(final float[] a, final float[] b) {
		return (float) Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
	}

	/** Twice the area of a triangle seen from above. */
	private static double area(final float[] corners, final int first) {
		final float[] a = place(corners, first);
		final float[] b = place(corners, first + 1);
		final float[] c = place(corners, first + 2);
		return Math.abs(((b[0] - a[0]) * (c[1] - a[1])) - ((b[1] - a[1]) * (c[0] - a[0])));
	}

	@Test
	void aStraightBandHasTheWidthAndTheColourOfItsPoints() {
		this.band.add(0, 0, 0, 10, 1, 0.5f, 0.25f, 0.125f, 3);
		this.band.add(100, 0, 0, 20, 2, 0, 0, 1, 4);
		final float[] corners = corners(this.band, new Vector3(50, 0, 1000));
		assertEquals(6, this.band.corners);
		assertEquals(10, distance(place(corners, 0), place(corners, 1)), 1e-4f);
		assertEquals(20, distance(place(corners, 2), place(corners, 5)), 1e-4f);
		assertEquals(5, Math.abs(corners[1]), 1e-4f);
		assertArrayEquals(new float[] { 3, 0, 1, 0.5f, 0.25f, 0.125f }, java.util.Arrays.copyOfRange(corners, 3, 9));
		assertArrayEquals(new float[] { 4, 1, 2, 0, 0, 1 },
				java.util.Arrays.copyOfRange(corners, (5 * CORNER) + 3, 6 * CORNER));
		// both triangles cover the band once
		assertEquals(100 * 15 * 2, area(corners, 0) + area(corners, 3), 0.1);
	}

	@Test
	void eachPartShowsThePictureOfItsOlderPoint() {
		final RibbonBand pictures = band(10);
		pictures.setPictures(2, 4);
		pictures.addFacing(0, 0, 0, 10, 1, 1, 1, 1, 3.25f, 0, 0, 0, 5);
		pictures.addFacing(100, 0, 0, 10, 1, 1, 1, 1, 3.75f, 0, 0, 0, 99);
		pictures.addFacing(200, 0, 0, 10, 1, 1, 1, 1, 4.25f, 0, 0, 0, 0);
		final float[] corners = corners(pictures, ABOVE);
		assertEquals(12, pictures.corners);
		// the sixth lies to the right in the third row
		assertEquals((1 + 0.25f) / 2, corners[3], 1e-5f);
		assertEquals(2 / 4f, Math.min(corners[4], corners[CORNER + 4]), 1e-5f);
		assertEquals(3 / 4f, Math.max(corners[4], corners[CORNER + 4]), 1e-5f);
		assertEquals((1 + 0.75f) / 2, corners[(2 * CORNER) + 3], 1e-5f);
		// a number that there is not is the last one, and the picture ends where the next would begin
		assertEquals((1 + 0.75f) / 2, corners[(6 * CORNER) + 3], 1e-5f);
		assertEquals(1, corners[(8 * CORNER) + 3], 1e-5f);
		assertEquals(3 / 4f, Math.min(corners[(6 * CORNER) + 4], corners[(7 * CORNER) + 4]), 1e-5f);
	}

	@Test
	void theLengthOfTheBandCanRunAlongTheHeightOfTheTexture() {
		final RibbonBand turned = new RibbonBand(4, null, RibbonBand.Blend.BLEND, true, false);
		turned.add(0, 0, 0, 10, 1, 1, 1, 1, 3);
		turned.add(100, 0, 0, 10, 1, 1, 1, 1, 4);
		final float[] corners = corners(turned, ABOVE);
		assertEquals(0, corners[3]);
		assertEquals(3, corners[4]);
	}

	@Test
	void theBandIsFlatToTheViewerOrToWhatItFaces() {
		add(0, 0, 10);
		add(100, 0, 10);
		assertEquals(0, corners(this.band, ABOVE)[2], 1e-4f);
		assertEquals(5, Math.abs(corners(this.band, new Vector3(0, -1000, 0))[2]), 1e-4f);
		this.band.clear();
		for (int i = 0; i < 2; i++) {
			this.band.addFacing(i * 100, 0, 0, 10, 1, 1, 1, 1, i, 0, 7, 0);
		}
		assertEquals(5, Math.abs(corners(this.band, ABOVE)[2]), 1e-4f);
	}

	@Test
	void theEdgesMeetInABend() {
		add(0, 0, 10);
		add(100, 0, 10);
		add(100 + 70.7f, 70.7f, 10);
		final float[] corners = corners(this.band, ABOVE);
		assertEquals(12, this.band.corners);
		assertArrayEquals(place(corners, 2), place(corners, 6), 1e-3f);
		assertArrayEquals(place(corners, 5), place(corners, 7), 1e-3f);
		// the parts keep their width
		assertEquals(5, Math.abs(corners[(5 * CORNER) + 1]), 0.1f);
		assertEquals(5, Math.abs(corners[(2 * CORNER) + 1]), 0.1f);
	}

	/** Every bend up to a full turn back: the band keeps its width, reaches no further than it, and leaves no gap. */
	@Test
	void theBandDoesNotBreakInSharpBends() {
		for (int degrees = 0; degrees <= 360; degrees++) {
			this.band.clear();
			final double angle = Math.toRadians(degrees);
			add(-100, 0, 10);
			add(0, 0, 10);
			add((float) (Math.cos(angle) * 100), (float) (Math.sin(angle) * 100), 10);
			final float[] corners = corners(this.band, new Vector3(0, 0, 1e6f));
			for (final int corner : new int[] { 2, 5, 6, 7 }) {
				final float away = distance(place(corners, corner), new float[3]);
				assertTrue((away > 4.99f) && (away < 7.2f), degrees + ": " + away);
			}
			assertEquals(10, distance(place(corners, 0), place(corners, 1)), 1e-3f);
			assertEquals(10, distance(place(corners, 8), place(corners, 11)), 1e-3f);
			if (this.band.corners == 15) {
				// the middle and the two corners at the outside, which is where the parts leave a gap
				assertArrayEquals(new float[3], place(corners, 12), 1e-6f);
				final float[] a = place(corners, 13);
				final float[] b = place(corners, 14);
				final float outX = (float) (1 - Math.cos(angle));
				final float outY = (float) -Math.sin(angle);
				assertTrue((((a[0] + b[0]) * outX) + ((a[1] + b[1]) * outY)) >= -0.01f, degrees + " degrees");
				assertEquals(0, Math.min(distance(a, place(corners, 2)), distance(a, place(corners, 5))), 1e-6f);
				assertEquals(0, Math.min(distance(b, place(corners, 6)), distance(b, place(corners, 7))), 1e-6f);
			}
			else {
				assertArrayEquals(place(corners, 2), place(corners, 6), 1e-3f);
				assertArrayEquals(place(corners, 5), place(corners, 7), 1e-3f);
			}
		}
	}

	@Test
	void pointsInOnePlaceAreOneAndTooFewDrawNothing() {
		assertFalse(this.band.lay(ABOVE));
		add(0, 0, 10);
		assertFalse(this.band.lay(ABOVE));
		add(0, 0, 10);
		add(Float.NaN, 0, 10);
		assertFalse(this.band.lay(ABOVE));
		add(50, 0, 10);
		corners(this.band, ABOVE);
		assertEquals(6, this.band.corners);
	}

	@Test
	void aPartSeenFromItsEndGoesOnWithTheSideOfItsNeighbour() {
		this.band.add(0, 0, 0, 10, 1, 1, 1, 1, 0);
		this.band.add(0, 0, 50, 10, 1, 1, 1, 1, 1);
		assertFalse(this.band.lay(ABOVE), "nothing but its end is seen");
		this.band.add(100, 0, 50, 10, 1, 1, 1, 1, 2);
		this.band.add(0, 0, 50, 10, 1, 1, 1, 1, 3);
		this.band.add(0, 0, 90, 10, 1, 1, 1, 1, 4);
		final float[] corners = corners(this.band, ABOVE);
		assertEquals(5, Math.abs(corners[1]), 1e-3f);
		assertEquals(5, Math.abs(corners[((this.band.corners - 1) * CORNER) + 1]), 1e-3f);
	}

	@Test
	void theOldestPointsGiveWayAtTheLimit() {
		for (final int limit : new int[] { 3, 16, 40 }) {
			final RibbonBand few = band(limit);
			for (int i = 0; i < 100; i++) {
				few.add(i * 10, 0, 0, 10, 1, 1, 1, 1, i);
			}
			assertEquals(limit, few.size());
			final float[] corners = corners(few, ABOVE);
			assertEquals((limit - 1) * 6, few.corners);
			assertEquals((100 - limit) * 10, corners[0], 1e-3f);
			assertEquals(990, corners[(few.corners - 1) * CORNER], 1e-3f);
			few.clear();
			assertEquals(0, few.size());
		}
	}

	@Test
	void nothingIsMadeAnewFromFrameToFrame() {
		final float[] into = new float[100 * 9 * CORNER];
		final Runnable frame = () -> {
			this.band.clear();
			for (int i = 0; i < 100; i++) {
				add(i * 5, (i % 7) * 20, 8);
			}
			assertTrue(this.band.lay(ABOVE));
			this.band.stage(into, 0);
		};
		assertEquals(0, AllocatedBytes.perRun(frame));
	}
}

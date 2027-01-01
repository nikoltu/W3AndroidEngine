package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The viewer looks north, with east to the right and the sky above. */
class HeadShapeTest {
	private static final float HALF_PI = (float) (Math.PI / 2);
	private float sizeUp = 2;
	private final HeadShape.Pose pose = new HeadShape.Pose();

	/** Half the width, then half the height, of a head of size 2 that the viewer sees 10 before him. */
	private float[] head(final HeadShape shape, final float age) {
		this.pose.right.set(1, 0, 0);
		this.pose.up.set(0, 0, 1);
		this.pose.view.set(0, 10, 0);
		final float[] out = new float[6];
		shape.write(this.pose, age, 2, this.sizeUp, out, 0);
		return out;
	}

	private static HeadShape of(final HeadShape.Kind kind, final float[] axis0, final float[] axis1,
			final float... angle) {
		return HeadShape.of(kind, new float[][] { axis0 }, axis1 == null ? null : new float[][] { axis1 },
				angle.length == 0 ? null : new HeadTurn(0, 0, 0, 0, angle));
	}

	private void assertHead(final HeadShape shape, final float... expected) {
		assertArrayEquals(expected, head(shape, 0), 1e-5f);
	}

	@Test
	void aTurnedHeadFacesTheScreen() {
		assertHead(HeadShape.turned(new HeadTurn(0, 0, 0, 0, HALF_PI)), 0, 0, 2, -2, 0, 0);
	}

	@Test
	void aHeadCanBeHigherThanWide() {
		this.sizeUp = 3;
		assertHead(HeadShape.turned(null), 2, 0, 0, 0, 0, 3);
	}

	@Test
	void eachHeadStartsAndTurnsAsItDrew() {
		final HeadTurn turn = new HeadTurn(1, 3, -2, 2, 0, 5);
		assertEquals(1, turn.at(0, 0, 0));
		assertEquals(3, turn.at(0, 1, 0));
		assertEquals(1.5f + 0.5f + 2.5f, turn.at(0.5f, 0.25f, 0.75f));
	}

	@Test
	void twoHalfAxesAreTheHeadWhateverItsSize() {
		assertHead(of(HeadShape.Kind.HALF_AXES, new float[] { 1, 2, 3 }, new float[] { 4, 5, 6 }), 1, 2, 3, 4, 5, 6);
	}

	@Test
	void anAxisIsTheWholeHeight() {
		assertHead(of(HeadShape.Kind.AXIAL, new float[] { 0, 3, 8 }, null), 2, 0, 0, 0, 1.5f, 4);
	}

	@Test
	void anAxisTowardsTheViewerLeavesTheWidthOfTheScreen() {
		assertHead(of(HeadShape.Kind.AXIAL, new float[] { 0, -8, 0 }, null), 2, 0, 0, 0, -4, 0);
	}

	@Test
	void aSpheroidIsMirroredAndReachesBeyondItsAxis() {
		assertHead(of(HeadShape.Kind.SPHEROID, new float[] { 0, 0, 8 }, null), -2, 0, 0, 0, 0, 6);
	}

	@Test
	void aSpheroidWithoutAnAxisIsNotSeen() {
		assertHead(of(HeadShape.Kind.SPHEROID, new float[3], null), 0, 0, 0, 0, 0, 0);
	}

	@Test
	void aCapsuleHasItsPointsAcrossItsWidth() {
		assertHead(of(HeadShape.Kind.CAPSULE, new float[] { 0, 0, 8 }, null), -2, 0, 0, 0, 0, 2);
		assertHead(of(HeadShape.Kind.CAPSULE, new float[3], null), 2, 0, 0, 0, 0, -2);
	}

	@Test
	void aPlaneLiesAcrossItsSecondAxis() {
		final float[] east = { 5, 0, 0 };
		final float[] sky = { 0, 0, 3 };
		assertHead(of(HeadShape.Kind.PLANE, east, sky), 0, -2, 0, 6, 0, 0);
		assertHead(of(HeadShape.Kind.PLANE, east, new float[] { 0, 0, 1 }, HALF_PI), -2, 0, 0, 0, -2, 0);
	}

	@Test
	void aPlaneWithoutAUsableFirstAxisLiesAcrossItsSecondOne() {
		final float[] none = new float[3];
		assertHead(of(HeadShape.Kind.PLANE, none, new float[] { 0, 0, 3 }), 0, 2, 0, -6, 0, 0);
		assertHead(of(HeadShape.Kind.PLANE, none, new float[] { 0, 1, 0 }), 2, 0, 0, 0, 0, -2);
		assertHead(of(HeadShape.Kind.PLANE, new float[] { 0, 5, 0 }, new float[] { 0, 1, 0 }), 2, 0, 0, 0, 0, -2);
		assertHead(of(HeadShape.Kind.PLANE, new float[] { 5, 0, 0 }, none), 0, 0, 0, 0, 0, 0);
	}

	/** The direction that stands in for the first axis is one of the file's space, as the axes are. */
	@Test
	void aPlaneWithoutAFirstAxisTurnsWithTheEffect() {
		final HeadShape shape = of(HeadShape.Kind.PLANE, new float[3], new float[] { 0, 1, 0 });
		this.pose.spaceRotation.setFromAxisRad(0, 0, 1, HALF_PI);
		assertHead(shape, 0, 2, 0, 0, 0, -2);
	}

	@Test
	void anAxisChangesWithTheAge() {
		final HeadShape shape = HeadShape.of(HeadShape.Kind.AXIAL,
				new float[][] { { 0, 0, 0 }, { 0, 0, 8 }, { 0, 0, 0 } }, null, null);
		assertArrayEquals(new float[] { 2, 0, 0, 0, 0, 2 }, head(shape, 0.25f), 1e-5f);
		assertArrayEquals(new float[] { 2, 0, 0, 0, 0, 0 }, head(shape, 1), 1e-5f);
	}

	@Test
	void anAxisTurnsWithTheEffect() {
		this.pose.spaceRotation.setFromAxisRad(0, 1, 0, HALF_PI);
		assertHead(of(HeadShape.Kind.AXIAL, new float[] { 0, 0, 8 }, null), 0, 0, -2, 4, 0, 0);
	}

	@Test
	void aHeadAlongItsWayHasTheLengthOfTheFile() {
		this.pose.velocity.set(0, 0, 100);
		assertHead(HeadShape.alongWay(HeadShape.Kind.AXIAL, new float[] { -6 }), -2, 0, 0, 0, 0, -3);
	}
}

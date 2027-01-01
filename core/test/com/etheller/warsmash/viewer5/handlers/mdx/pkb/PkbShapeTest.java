package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;

import org.junit.jupiter.api.Test;

/** Random points of the shapes in effect files. */
class PkbShapeTest {
	private static final int DRAWS = 1000;
	private static final double SLACK = 1e-5;

	private final PkbMachine machine = new PkbMachine();
	private final PkbFunctions functions = new PkbFunctions();

	private static PkbShape shape(final byte[]... fields) {
		return new PkbShape(PkbFile.read(new PkbFileTest.Builder().object(PkbShape.CLASS_NAME, fields).build())
				.byId(1));
	}

	private static byte[] volume() {
		return field(9, 3);
	}

	private static byte[] position(final float x, final float y, final float z) {
		return field(13, x, y, z);
	}

	private static byte[] type(final int type) {
		return field(15, type);
	}

	private static byte[] radius(final float radius) {
		return field(17, radius);
	}

	private static byte[] innerRadius(final float radius) {
		return field(18, radius);
	}

	private static byte[] height(final float height) {
		return field(20, height);
	}

	/** The points that one run draws. */
	private float[][] draw(final int count, final PkbShape shape) {
		this.functions.putShape("it", shape);
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("it", "sampler");
		final int target = PkbProgramWriter.register(PkbValue.FLOAT3, 0);
		for (int i = 0; i < count; i++) {
			writer.call("samplePosition", slot, target).store(target, "point");
		}
		if (!this.machine.run(writer.decode(), this.functions, 1, 0, 0, new HashMap<>())) {
			return null;
		}
		final float[][] points = new float[count][3];
		for (int i = 0; i < count; i++) {
			for (int lane = 0; lane < 3; lane++) {
				points[i][lane] = this.machine.getStoredValue(i).getFloat(lane);
			}
		}
		return points;
	}

	private static double length(final float[] point) {
		return Math.sqrt((point[0] * point[0]) + (point[1] * point[1]) + (point[2] * point[2]));
	}

	private static double aside(final float[] point) {
		return Math.hypot(point[0], point[1]);
	}

	private static void assertWithin(final double min, final double max, final double value) {
		assertTrue((value >= (min - SLACK)) && (value <= (max + SLACK)), value + " is not in " + min + ".." + max);
	}

	/** That the draws reach near both ends of a span, so that a shape shrunk to a part of it does not pass. */
	private static void assertSpans(final double min, final double max, final float[][] points, final int lane) {
		double lowest = Double.MAX_VALUE;
		double highest = -Double.MAX_VALUE;
		for (final float[] point : points) {
			assertWithin(min, max, point[lane]);
			lowest = Math.min(lowest, point[lane]);
			highest = Math.max(highest, point[lane]);
		}
		final double near = (max - min) * 0.1;
		assertTrue((lowest < (min + near)) && (highest > (max - near)), lowest + ".." + highest);
	}

	@Test
	void pointsOfASphere() {
		final float[][] inside = draw(DRAWS, shape(volume(), type(1), radius(2), innerRadius(1)));
		for (final float[] point : inside) {
			assertWithin(1, 2, length(point));
		}
		for (int lane = 0; lane < 3; lane++) {
			assertSpans(-2, 2, inside, lane);
		}
		for (final float[] point : draw(DRAWS, shape(type(1), radius(2)))) {
			assertEquals(2, length(point), SLACK);
		}
		int innerCount = 0;
		for (final float[] point : draw(DRAWS, shape(type(1), radius(2), innerRadius(1)))) {
			final boolean inner = length(point) < 1.5;
			assertEquals(inner ? 1 : 2, length(point), SLACK);
			innerCount += inner ? 1 : 0;
		}
		assertWithin(150, 250, innerCount);
	}

	@Test
	void pointsOfABox() {
		final float[][] points = draw(DRAWS, shape(type(0), field(16, 2f, 4f, 6f)));
		assertSpans(-1, 1, points, 0);
		assertSpans(-3, 3, points, 1);
		assertSpans(-2, 2, points, 2);
		assertSpans(-0.25, 0.25, draw(DRAWS, shape()), 1);
	}

	@Test
	void pointsOfAnEllipsoid() {
		final float[][] points = draw(DRAWS, shape(type(2), field(21, true), field(22, 1f, 2f, 3f)));
		assertSpans(-1, 1, points, 0);
		assertSpans(-3, 3, points, 1);
		assertSpans(0, 2, points, 2);
	}

	@Test
	void pointsOfACylinder() {
		final float[][] inside = draw(DRAWS, shape(volume(), type(3), radius(1), height(4)));
		assertSpans(-2, 2, inside, 2);
		for (final float[] point : inside) {
			assertWithin(0, 1, aside(point));
		}
		final float[][] surface = draw(DRAWS, shape(type(3), radius(3), innerRadius(1), height(4)));
		assertSpans(-2, 2, surface, 2);
		int innerCount = 0;
		for (final float[] point : surface) {
			final boolean inner = aside(point) < 2;
			assertEquals(inner ? 1 : 3, aside(point), SLACK);
			innerCount += inner ? 1 : 0;
		}
		assertWithin(200, 300, innerCount);
	}

	@Test
	void pointsOfACapsule() {
		for (final boolean inside : new boolean[] { false, true }) {
			final float[][] points = draw(DRAWS, shape(field(9, inside ? 3 : 2), type(4), radius(1), height(4)));
			assertSpans(-3, 3, points, 2);
			for (final float[] point : points) {
				final double beyond = Math.max(0, Math.abs(point[2]) - 2);
				assertWithin(inside ? 0 : 1, 1, Math.hypot(aside(point), beyond));
			}
		}
	}

	@Test
	void pointsOfACone() {
		final float[][] points = draw(DRAWS, shape(volume(), type(5), radius(1), height(2)));
		assertSpans(0, 2, points, 2);
		for (final float[] point : points) {
			assertWithin(0, 1 - (point[2] / 2), aside(point));
		}
		for (final float[] point : draw(DRAWS, shape(type(5), radius(1), height(2)))) {
			assertEquals(1 - (point[2] / 2), aside(point), SLACK);
		}
	}

	@Test
	void aShapeIsMovedAndTurned() {
		assertArrayEquals(new float[] { 1, -3, 2 }, draw(1, shape(type(1), radius(0), position(1, 2, 3)))[0]);
		assertArrayEquals(new float[3],
				draw(1, shape(type(1), radius(0), position(1, 2, 3), field(10, false)))[0]);
		final float[] plain = draw(1, shape(type(1)))[0];
		assertArrayEquals(plain, draw(1, shape(type(1), field(11, false), field(14, 90f, 0f, 0f)))[0]);
		final float x = plain[0];
		final float y = plain[1];
		final float z = plain[2];
		assertArrayEquals(new float[] { x, -z, y }, draw(1, shape(type(1), field(14, 90f, 0f, 0f)))[0], 1e-5f);
		assertArrayEquals(new float[] { -y, x, z }, draw(1, shape(type(1), field(14, 0f, 90f, 0f)))[0], 1e-5f);
		assertArrayEquals(new float[] { -z, y, x }, draw(1, shape(type(1), field(14, 0f, 0f, 90f)))[0], 1e-5f);
		assertArrayEquals(plain, draw(1, shape(type(1), field(14, 0.001f, 0.001f, 0.001f)))[0], 1e-4f);
	}

	@Test
	void everyRunDrawsTheSamePoints() {
		final PkbShape shape = shape(volume(), type(4), radius(1), height(1));
		assertArrayEquals(draw(20, shape), draw(20, shape));
	}

	/** Where the coordinates of the point nearest to a place are, and the direction out of the surface there. */
	private float[][] project(final PkbShape shape, final float... place) {
		this.functions.putShape("it", shape);
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("it", "sampler");
		final int coordinates = PkbProgramWriter.register(PkbValue.INT3, 0);
		final int point = PkbProgramWriter.register(PkbValue.FLOAT3, 1);
		final int normal = PkbProgramWriter.register(PkbValue.FLOAT3, 2);
		writer.call("projectPCoords", slot, coordinates, writer.floats(place));
		writer.call("samplePosition", slot, point, coordinates).store(point, "point");
		writer.call("sampleNormal", slot, normal, coordinates).store(normal, "normal");
		this.machine.setGoesOn();
		final HashMap<String, PkbValue> state = new HashMap<>();
		this.machine.run(writer.decode(), this.functions, 1, 0, 0, state);
		final float[][] found = new float[2][];
		for (int i = 0; i < 2; i++) {
			final PkbValue value = state.get(i == 0 ? "point" : "normal");
			found[i] = (value == null) || value.isUnknown() ? null
					: new float[] { value.getFloat(0), value.getFloat(1), value.getFloat(2) };
		}
		return found;
	}

	private static void assertNear(final float[] expected, final float[] actual) {
		assertArrayEquals(expected, actual, 1e-4f);
	}

	@Test
	void coordinatesAreThoseOfTheNearestPlaceOnTheShape() {
		final float[][] sphere = project(shape(type(1), radius(2), position(1, 0, 0)), 1, 0, 5);
		assertNear(new float[] { 1, 0, 2 }, sphere[0]);
		assertNear(new float[] { 0, 0, 1 }, sphere[1]);
		final float[][] cylinder = project(shape(type(3), radius(2), height(4)), 0, 1, 9);
		assertNear(new float[] { 0, 2, 2 }, cylinder[0]);
		assertNear(new float[] { 0, 1, 0 }, cylinder[1]);
		final float[][] capsule = project(shape(type(4), radius(1), height(4)), 0, 0, 9);
		assertNear(new float[] { 0, 0, 3 }, capsule[0]);
		final float[][] cone = project(shape(type(5), radius(3), height(3)), 3, 0, 3);
		assertNear(new float[] { 1.5f, 0, 1.5f }, cone[0]);
		assertNear(new float[] { 0.70711f, 0, 0.70711f }, cone[1]);
	}

	@Test
	void aPlaceInsideABodyStaysWhereItIs() {
		assertNear(new float[] { 0.5f, 0, 0 }, project(shape(volume(), type(1), radius(2)), 0.5f, 0, 0)[0]);
		assertNear(new float[] { 2, 0, 0 }, project(shape(volume(), type(1), radius(2)), 5, 0, 0)[0]);
		assertNear(new float[] { 1, 0, 1 }, project(shape(volume(), type(5), radius(3), height(3)), 1, 0, 1)[0]);
	}

	/** No random point of a shape is nearer to a place than the one found, and one comes near it. */
	@Test
	void noPointOfTheShapeIsNearer() {
		final byte[] turned = field(14, 20f, 50f, 70f);
		for (final PkbShape shape : new PkbShape[] { shape(type(1), radius(2), turned, position(1, 2, 3)),
				shape(volume(), type(1), radius(2), innerRadius(1), turned, position(1, 2, 3)),
				shape(type(3), radius(2), height(3), turned, position(1, 2, 3)),
				shape(type(4), radius(1), height(3), turned, position(1, 2, 3)),
				shape(type(2), radius(2), turned, position(1, 2, 3)), stretched(1, 2, 0.5f, false),
				stretched(-1, 1, 2, true), shape(volume(), type(2), radius(1), innerRadius(0.5f), field(22, 1f, 0.5f, 2f)),
				shape(volume(), type(2), radius(1), field(21, true), field(22, 1f, 0.5f, 2f)),
				shape(type(2), radius(1), innerRadius(0.5f), field(22, 1f, 1.5f, 2f)),
				shape(type(5), radius(2), height(3), turned, position(1, 2, 3)),
				shape(volume(), type(5), radius(2), height(3), turned, position(1, 2, 3)) }) {
			for (final float[] place : new float[][] { { 4, 3, 1 }, { -3, 2, 5 }, { 1, 2, 3.2f }, { 0, -4, 0 } }) {
				final double found = distance(project(shape, place)[0], place);
				double nearest = Double.POSITIVE_INFINITY;
				for (final float[] point : draw(DRAWS, shape)) {
					nearest = Math.min(nearest, distance(point, place));
				}
				assertTrue(found <= (nearest + 1e-4), found + " and " + nearest);
				assertEquals(nearest, found, 0.2);
			}
		}
	}

	private static PkbShape stretched(final float x, final float y, final float z, final boolean half) {
		return shape(type(2), radius(1), field(21, half), field(22, x, z, y), field(14, 20f, 50f, 70f), position(1, 2, 3));
	}

	/** The way out of the surface does not go through the middle there. */
	@Test
	void aStretchedShapeHasItsOwnWayOut() {
		final float[][] found = project(shape(type(2), radius(1), field(22, 3f, 1f, 1f)), 9, 9, 0);
		final float[] place = found[0];
		final float length = (float) Math.hypot(place[0] / 9, place[1]);
		assertNear(new float[] { (place[0] / 9) / length, place[1] / length, 0 }, found[1]);
		assertEquals((9 - place[0]) / (9 - place[1]), found[1][0] / found[1][1], 1e-3f);
	}

	private static double distance(final float[] a, final float[] b) {
		return Math.sqrt(((a[0] - b[0]) * (a[0] - b[0])) + ((a[1] - b[1]) * (a[1] - b[1]))
				+ ((a[2] - b[2]) * (a[2] - b[2])));
	}

	@Test
	void aMeshOrAMissingSamplerEndsTheRun() {
		assertEquals(null, draw(1, shape(type(6))));
		final PkbProgramWriter writer = new PkbProgramWriter();
		writer.call("samplePosition", writer.external("other", "sampler"), PkbProgramWriter.VOID);
		assertFalse(this.machine.run(writer.decode(), this.functions, 1, 0, 0, new HashMap<>()));
	}
}

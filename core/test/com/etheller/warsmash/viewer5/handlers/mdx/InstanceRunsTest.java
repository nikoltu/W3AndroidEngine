package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Bounds;

/** Which models are drawn together, and that none is drawn before one it touches that came before it. */
class InstanceRunsTest {
	private static final float SIZE = 50;
	private static final InstanceRuns.Look ALIKE = (first, second) -> true;

	private static MdxModel model(final float size) {
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		final Bounds bounds = new Bounds();
		bounds.fromExtents(new float[] { 0, 0, 0 }, new float[] { size, 0, 0 }, 0);
		TestObjects.set(model, "bounds", bounds);
		return model;
	}

	private static MdxComplexInstance at(final MdxModel model, final float x, final float y) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(instance, "model", model);
		TestObjects.set(instance, "worldMatrix", new Matrix4().setToTranslation(x, y, 0));
		TestObjects.set(instance, "worldScale", new Vector3(1, 1, 1));
		instance.depth = y;
		return instance;
	}

	private static int[] runsOf(final List<MdxComplexInstance> instances, final boolean severalParts) {
		final InstanceRuns runs = new InstanceRuns(true);
		final TouchingModels touching = new TouchingModels();
		runs.begin();
		touching.begin();
		final int[] run = new int[instances.size()];
		for (int i = 0; i < run.length; i++) {
			final MdxComplexInstance instance = instances.get(i);
			touching.look(instance);
			final int last = runs.lastRunOf((MdxModel) instance.model);
			run[i] = runs.add(instance, 0, 0, ALIKE, last < 0 ? 0 : touching.firstRun(((MdxModel) instance.model).firstRun, last, severalParts));
			touching.put(run[i]);
		}
		runs.end();
		for (int i = 0; i < runs.size(); i++) {
			assertEquals(i, run[instances.indexOf(runs.head(i))], "the runs are drawn as they began");
		}
		return run;
	}

	@Test
	void modelsApartAreOneRunOfEachKind() {
		final MdxModel tree = model(SIZE);
		final MdxModel rock = model(SIZE);
		final List<MdxComplexInstance> instances = new ArrayList<>();
		for (int i = 0; i < 40; i++) {
			instances.add(at(i % 2 == 0 ? tree : rock, 0, 10000 - (i * 100)));
		}
		final int[] run = runsOf(instances, true);
		for (int i = 0; i < run.length; i++) {
			assertEquals(i % 2, run[i]);
		}
	}

	@Test
	void whatTouchesStaysInItsOrder() {
		final Random random = new Random(7);
		for (int round = 0; round < 200; round++) {
			final boolean severalParts = (round % 2) == 0;
			final MdxModel[] models = { model(SIZE), model(SIZE), model(3 * SIZE), model(round % 10 == 0 ? 0 : SIZE) };
			final List<MdxComplexInstance> instances = new ArrayList<>();
			// in every fourth round far more stand at one depth than are compared
			final int width = (round % 4) == 0 ? 9000 : 900;
			for (int i = 0; i < 300; i++) {
				instances.add(at(models[random.nextInt(models.length)], random.nextInt(width), random.nextInt(810000 / width)));
			}
			Collections.sort(instances, (a, b) -> Float.compare(b.depth, a.depth));
			final int[] run = runsOf(instances, severalParts);
			for (int i = 0; i < run.length; i++) {
				for (int k = i + 1; k < run.length; k++) {
					if (touch(instances.get(i), instances.get(k))) {
						final boolean together = !severalParts && (instances.get(i).model == instances.get(k).model);
						assertTrue(together ? run[i] <= run[k] : run[i] < run[k], round + ": " + i + " and " + k);
					}
				}
			}
		}
	}

	private static boolean touch(final MdxComplexInstance first, final MdxComplexInstance second) {
		final float a = first.model.bounds.around;
		final float b = second.model.bounds.around;
		if ((a == 0) || (b == 0)) {
			return true;
		}
		final float x = (first.worldMatrix.val[Matrix4.M03] + a) - (second.worldMatrix.val[Matrix4.M03] + b);
		final float y = first.worldMatrix.val[Matrix4.M13] - second.worldMatrix.val[Matrix4.M13];
		return ((x * x) + (y * y)) <= ((a + b) * (a + b));
	}

	private static MdxModel unit(final float width, final float depth, final float height) {
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		final Bounds bounds = new Bounds();
		bounds.fromExtents(new float[] { -width / 2, -depth / 2, 0 }, new float[] { width / 2, depth / 2, height }, 0);
		TestObjects.set(model, "bounds", bounds);
		return model;
	}

	private static MdxComplexInstance turned(final MdxModel model, final float x, final float y, final float z,
			final float degrees, final float scale) {
		final MdxComplexInstance instance = at(model, x, y);
		instance.worldMatrix.setToTranslation(x, y, z).rotate(0, 0, 1, degrees).scale(scale, scale, scale);
		instance.worldScale.set(scale, scale, scale);
		return instance;
	}

	/** An army stands closer than the spheres around its units are wide, hundreds of them as far away as each other. */
	@Test
	void unitsSideBySideAreOneRunOfEachKind() {
		final MdxModel[] kinds = { unit(70, 60, 90), unit(60, 60, 110), unit(75, 50, 80) };
		final List<MdxComplexInstance> instances = new ArrayList<>();
		for (int row = 0; row < 8; row++) {
			for (int i = 0; i < 100; i++) {
				instances.add(turned(kinds[(i + row) % 3], i * 80, 1000 - (row * 65), 0, 0, 1));
			}
		}
		final int[] run = runsOf(instances, true);
		for (int i = 0; i < run.length; i++) {
			assertTrue(run[i] < 3, "run " + run[i] + " of unit " + i);
		}
	}

	private static Area ground(final MdxComplexInstance instance) {
		final BoundingBox box = instance.model.bounds.getBoundingBox();
		final Path2D path = new Path2D.Double();
		for (int i = 0; i < 4; i++) {
			final Vector3 corner = new Vector3((i == 0) || (i == 3) ? box.min.x : box.max.x, i < 2 ? box.min.y : box.max.y,
					0).mul(instance.worldMatrix);
			if (i == 0) {
				path.moveTo(corner.x, corner.y);
			}
			else {
				path.lineTo(corner.x, corner.y);
			}
		}
		path.closePath();
		return new Area(path);
	}

	/** The boxes as they stand and are turned, small ones and large ones, some above others. */
	@Test
	void unitsWhoseBoxesMeetStayInTheirOrder() {
		final Random random = new Random(11);
		int pairs = 0;
		int apart = 0;
		for (int round = 0; round < 20; round++) {
			final MdxModel[] models = { unit(70, 60, 90), unit(120, 30, 60), unit(500, 400, 300), unit(1200, 300, 200) };
			final List<MdxComplexInstance> instances = new ArrayList<>();
			for (int i = 0; i < 150; i++) {
				final int kind = random.nextInt(10);
				instances.add(turned(models[kind < 5 ? 0 : kind < 8 ? 1 : kind < 9 ? 2 : 3], random.nextInt(3000) - 1500,
						random.nextInt(3000) - 1500, random.nextInt(4) == 0 ? 250 : 0, random.nextInt(360),
						1 + (random.nextInt(3) * 0.25f)));
			}
			Collections.sort(instances, (a, b) -> Float.compare(b.depth, a.depth));
			final Area[] grounds = new Area[instances.size()];
			for (int i = 0; i < grounds.length; i++) {
				grounds[i] = ground(instances.get(i));
			}
			final int[] run = runsOf(instances, true);
			for (int i = 0; i < run.length; i++) {
				for (int k = i + 1; k < run.length; k++) {
					final MdxComplexInstance first = instances.get(i);
					final MdxComplexInstance second = instances.get(k);
					final float bottom = Math.max(first.worldMatrix.val[Matrix4.M23], second.worldMatrix.val[Matrix4.M23]);
					final float top = Math.min(top(first), top(second));
					final Area common = new Area(grounds[i]);
					common.intersect(grounds[k]);
					if (!common.isEmpty() && (bottom <= top)) {
						assertTrue(run[i] < run[k], round + ": " + i + " and " + k);
						pairs++;
					}
					else if (run[i] >= run[k]) {
						apart++;
					}
				}
			}
		}
		assertTrue(pairs > 1000, pairs + " pairs");
		assertTrue(apart > 1000, apart + " put together or before");
	}

	private static float top(final MdxComplexInstance instance) {
		return instance.worldMatrix.val[Matrix4.M23]
				+ (instance.model.bounds.getBoundingBox().max.z * instance.worldScale.z);
	}

	/** Shadows look the same in any order: all of a model follow each other, so that its buffers are bound once. */
	@Test
	void whereTheOrderDoesNotShowTheRunsOfAModelFollowEachOther() {
		final MdxModel tree = model(SIZE);
		final MdxModel rock = model(SIZE);
		final InstanceRuns runs = new InstanceRuns(false);
		runs.begin();
		for (int i = 0; i < 12; i++) {
			runs.add(at((i % 2) == 0 ? tree : rock, 0, 0), 0, i % 3, ALIKE, 0);
		}
		runs.end();
		assertEquals(6, runs.size());
		for (int i = 0; i < 6; i++) {
			assertEquals(i < 3 ? tree : rock, runs.head(i).model);
			assertEquals(2, runs.instances(i));
		}
	}

	/** It can never join the runs before the first of its kind, so nothing in them is asked whether it touches. */
	@Test
	void theRunsBeforeTheFirstOfItsKindAreLeftOut() {
		final MdxModel tree = model(SIZE);
		final TouchingModels touching = new TouchingModels();
		touching.begin();
		for (int i = 0; i < 4; i++) {
			touching.look(at(tree, i * 100, 0));
			touching.put(i);
		}
		touching.look(at(tree, 5000, 0));
		assertEquals(3, touching.firstRun(3, 9, false));
		assertEquals(0, touching.firstRun(0, 9, false));
		touching.put(4);
		touching.look(at(tree, 5000, 0));
		assertEquals(5, touching.firstRun(3, 9, true), "it touches the one before it");
	}
}

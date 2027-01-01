package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** Whatever stands in the picture is drawn, however the camera and the models are turned, tilted and sized. */
class SeenByCameraTest {
	private static final int STEPS = 8;
	private static final Vector3 UP = new Vector3(0, 0, 1);

	private Runnable restoreDriver;
	private War3MapViewer viewer;
	private WorldScene scene;

	private static final class Viewer extends War3MapViewer {
		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public TextureMapper baseTextureMapper(final ModelInstance instance) {
			return null;
		}
	}

	private static final class Thing extends ModelInstance {
		private Thing(final Model<?> model) {
			super(model);
		}

		@Override
		public void updateAnimations(final float dt) {
		}

		@Override
		public void clearEmittedObjects() {
		}

		@Override
		protected void updateLights(final Scene scene) {
		}

		@Override
		public void renderOpaque(final Matrix4 mvp) {
		}

		@Override
		public void renderTranslucent() {
		}

		@Override
		public void load() {
		}

		@Override
		public void setReplaceableTexture(final int id, final String file) {
		}

		@Override
		public void setReplaceableTextureHD(final int id, final String file) {
		}

		@Override
		protected void removeLights(final Scene scene) {
		}

		@Override
		protected RenderBatch getBatch(final TextureMapper textureMapper) {
			return null;
		}

		@Override
		public boolean isBatched() {
			return false;
		}
	}

	@BeforeEach
	void anEmptyWorld() {
		this.restoreDriver = new NoDrawing().install();
		this.viewer = TestObjects.allocate(Viewer.class);
		TestObjects.set(this.viewer, "canvas", new CanvasProvider() {
			@Override
			public float getWidth() {
				return 800;
			}

			@Override
			public float getHeight() {
				return 600;
			}
		});
		this.scene = new WorldScene(this.viewer, (SceneLightManager) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SceneLightManager.class }, (proxy, method, args) -> null));
		this.scene.setGridBounds(-8192, -8192, 16384, 16384);
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private Thing thing(final float[] min, final float[] max, final float radius) {
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "viewer", this.viewer);
		TestObjects.set(model, "bounds", new Bounds());
		model.ok = true;
		model.bounds.fromExtents(min, max, radius);
		return new Thing(model);
	}

	private void look(final Vector3 from, final Vector3 to, final Vector3 up, final int width, final int height) {
		final Camera camera = this.scene.camera;
		camera.viewport(new Rectangle(0, 0, width, height));
		camera.perspective((float) Math.toRadians(50), camera.getAspect(), 16, 12000);
		camera.moveToAndFace(from, to, up);
		camera.update();
	}

	private boolean isDrawn(final Thing thing) {
		return thing.cullFrame == this.viewer.frame;
	}

	private void frame() {
		this.viewer.frame++;
		this.scene.currentInstance = 0;
		this.scene.instances.clear();
		this.scene.innerUpdate(0.02f, this.viewer.frame);
	}

	/** Whether any of many points of the model's box is in the picture. */
	private boolean isInPicture(final Thing thing) {
		final Bounds bounds = thing.model.bounds;
		final Matrix4 world = new Matrix4().set(thing.localLocation, thing.localRotation, thing.localScale);
		final Vector3 point = new Vector3();
		for (int i = 0; i <= STEPS; i++) {
			for (int j = 0; j <= STEPS; j++) {
				for (int k = 0; k <= STEPS; k++) {
					point.set(bounds.x + (bounds.halfX * ((2f * i / STEPS) - 1)),
							bounds.y + (bounds.halfY * ((2f * j / STEPS) - 1)),
							bounds.z + (bounds.halfZ * ((2f * k / STEPS) - 1))).mul(world);
					boolean inside = true;
					for (final com.etheller.warsmash.util.Vector4 plane : this.scene.camera.planes) {
						inside &= ((plane.x * point.x) + (plane.y * point.y) + (plane.z * point.z) + plane.w) > 0;
					}
					if (inside) {
						return true;
					}
				}
			}
		}
		return false;
	}

	@Test
	void nothingInThePictureIsLeftOut() {
		final Random random = new Random(5);
		final List<Thing> things = new ArrayList<>();
		for (int i = 0; i < 3000; i++) {
			final float[] min = new float[3];
			final float[] max = new float[3];
			for (int k = 0; k < 3; k++) {
				final float middle = (random.nextFloat() - (k == 2 ? 0 : 0.5f)) * 200;
				final float half = 20 + (random.nextFloat() * 150);
				min[k] = middle - half;
				max[k] = middle + half;
			}
			final Thing thing = thing(min, max, 0);
			// as scripts make effects: put there first, then sized and turned
			thing.setLocation((random.nextFloat() - 0.5f) * 16000, (random.nextFloat() - 0.5f) * 16000,
					random.nextFloat() * (i % 50 == 0 ? 9000 : 500));
			thing.setScene(this.scene);
			thing.setUniformScale(i % 10 == 0 ? 2 + (random.nextFloat() * 10) : 0.5f + random.nextFloat());
			thing.setLocalRotation(new Quaternion(i % 4 == 0 ? new Vector3(random.nextFloat(), random.nextFloat(),
					random.nextFloat()).nor() : UP, random.nextFloat() * 360));
			things.add(thing);
		}
		int left = 0;
		int needless = 0;
		int seen = 0;
		for (int view = 0; view < 60; view++) {
			final Vector3 to = new Vector3((random.nextFloat() - 0.5f) * 10000, (random.nextFloat() - 0.5f) * 10000, 100);
			final float out = 1500 + (random.nextFloat() * 6000);
			final double turned = random.nextFloat() * Math.PI * 2;
			final double tilted = (random.nextFloat() * 1.6) - 0.1;
			final Vector3 from = new Vector3((float) (Math.cos(turned) * Math.cos(tilted)),
					(float) (Math.sin(turned) * Math.cos(tilted)), (float) Math.sin(tilted)).scl(out).add(to);
			look(from, to, new Vector3(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, 1).nor(),
					view % 3 == 0 ? 3840 : 1600, view % 3 == 0 ? 1080 : 1200);
			frame();
			for (final Thing thing : things) {
				final boolean inPicture = isInPicture(thing);
				seen += inPicture ? 1 : 0;
				left += inPicture && !isDrawn(thing) ? 1 : 0;
				needless += !inPicture && isDrawn(thing) ? 1 : 0;
			}
		}
		assertTrue(seen > 10000, "models in the pictures: " + seen);
		assertEquals(0, left, "models left out of " + seen);
		assertTrue(needless < (seen / 4), needless + " drawn beside the picture, for " + seen + " in it");
	}

	/** A cell of the scene ends at 0: the carrier stands in one that the camera does not see. */
	@Test
	void aLargeEffectIsSeenThoughWhatItHangsOnStandsBesideThePicture() {
		look(new Vector3(1000, 1000, 2000), new Vector3(1000, 1001, 0), UP, 800, 800);
		final Thing unit = thing(new float[] { -50, -50, 0 }, new float[] { 50, 50, 100 }, 0);
		unit.setLocation(-100, 1000, 0);
		unit.setScene(this.scene);
		final Thing aura = thing(new float[] { -300, -300, 0 }, new float[] { 300, 300, 50 }, 0);
		aura.setParent(unit);
		aura.setScene(this.scene);
		frame();
		assertEquals(false, this.scene.instances.contains(unit));
		assertEquals(true, this.scene.instances.contains(aura));
		unit.setLocation(-900, 1000, 0);
		frame();
		assertEquals(0, this.scene.instances.size());
		aura.setUniformScale(4);
		frame();
		assertEquals(Collections.singletonList(aura), this.scene.instances);
		aura.setParent(null);
		assertEquals(0, unit.childrenReach);
	}

	/** A moving model is told of when it is put somewhere and when its place in the world is worked out. */
	@Test
	void aModelThatIsWhereItWasIsNotPutIntoTheGridAgain() {
		final Thing thing = thing(new float[] { -50, -50, 0 }, new float[] { 50, 50, 100 }, 0);
		thing.setScene(this.scene);
		thing.setLocation(300, 300, 0);
		final GridCell[] cells = this.scene.grid.cells;
		for (final GridCell cell : cells) {
			cell.highest = -5000;
		}
		this.scene.instanceMoved(thing, 300, 300);
		for (final GridCell cell : cells) {
			assertEquals(-5000, cell.highest);
		}
		thing.setLocation(300, 300, 900);
		float highest = -5000;
		for (final GridCell cell : cells) {
			highest = Math.max(highest, cell.highest);
		}
		assertTrue(highest >= 900, "up to " + highest);
	}
}

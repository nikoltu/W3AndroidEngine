package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.Light;
import com.etheller.warsmash.viewer5.handlers.mdx.LightInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The point lights that cast shadows: which do, how far, and where on the faces of its cube a light sees things. */
class PointShadowManagerTest {
	private Runnable restoreDriver;
	private int units = 32;
	private int clears;
	private int cubesBound;

	@BeforeEach
	void aDriver() {
		this.restoreDriver = new NoDrawing() {
			@Override
			public void glGetIntegerv(final int name, final java.nio.IntBuffer into) {
				into.put(0, name == GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS ? 32
						: PointShadowManagerTest.this.units);
			}

			@Override
			public void glClear(final int mask) {
				PointShadowManagerTest.this.clears++;
			}

			@Override
			public void glBindTexture(final int target, final int texture) {
				if (target == GL20.GL_TEXTURE_CUBE_MAP) {
					PointShadowManagerTest.this.cubesBound++;
				}
			}
		}.install();
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private static LightInstance light(final float x, final Light.Type type, final boolean casting,
			final boolean visible) {
		final Light light = TestObjects.allocate(Light.class);
		TestObjects.set(light, "type", type);
		TestObjects.set(light, "shadowCasting", casting);
		TestObjects.set(light, "shadowCastingRange", new float[2]);
		TestObjects.set(light, "attenuation", new float[] { 80, 800 });
		TestObjects.set(light, "shadowIntensity", 0.4f);
		TestObjects.set(light, "color", new float[3]);
		TestObjects.set(light, "ambientColor", new float[3]);
		final float[] matrices = new float[64];
		final MdxNode node = new MdxNode(matrices, 0, new float[7], 0);
		TestObjects.set(node, "placed", true);
		final int world = (int) TestObjects.get(node, "WORLD_MATRIX");
		matrices[world + Matrix4.M03] = x;
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.nodes = new MdxNode[] { node };
		instance.sequence = -1;
		TestObjects.set(instance, "worldLocation", new Vector3());
		final LightInstance made = new LightInstance(instance, light);
		TestObjects.set(made, "visible", visible);
		return made;
	}

	static LightInstance lamp(final float x) {
		return light(x, Light.Type.OMNIDIRECTIONAL, true, true);
	}

	private static int chosen(final PointShadowManager manager, final int script, final List<LightInstance> lights) {
		manager.choose(lights, 0, 0, 0, manager.lightCount(script));
		int count = 0;
		for (final LightInstance light : lights) {
			count += light.getShadowSlot() > 0 ? 1 : 0;
		}
		return count;
	}

	@Test
	void theNearestLightsCastAsManyAsThePlayerOrTheScriptWants() {
		final List<LightInstance> lights = Arrays.asList(lamp(500), lamp(-100), lamp(300), lamp(900), lamp(-700));
		assertEquals(0, chosen(new PointShadowManager(0), 0, lights));
		assertEquals(2, chosen(new PointShadowManager(2), 0, lights));
		assertEquals(0, lights.get(0).getShadowSlot());
		assertEquals(1, lights.get(1).getShadowSlot());
		assertEquals(2, lights.get(2).getShadowSlot());
		assertEquals(3, chosen(new PointShadowManager(1), 3, lights));
		assertEquals(4, chosen(new PointShadowManager(1), 9, lights));
		assertEquals(0, lights.get(3).getShadowSlot());
	}

	@Test
	void aLightLosesItsPlaceToANearerOne() {
		final PointShadowManager manager = new PointShadowManager(1);
		final LightInstance far = lamp(300);
		manager.choose(Collections.singletonList(far), 0, 0, 0, 1);
		assertEquals(1, far.getShadowSlot());
		final LightInstance near = lamp(200);
		manager.choose(Arrays.asList(far, near), 0, 0, 0, 1);
		assertEquals(0, far.getShadowSlot());
		assertEquals(1, near.getShadowSlot());
		assertTrue(manager.isActive());
		manager.clear();
		assertEquals(0, near.getShadowSlot());
		assertFalse(manager.isActive());
	}

	@Test
	void otherLightsNeverCast() {
		final List<LightInstance> lights = Arrays.asList(light(0, Light.Type.OMNIDIRECTIONAL, false, true),
				light(0, Light.Type.OMNIDIRECTIONAL, true, false), light(0, Light.Type.DIRECTIONAL, true, true),
				light(0, Light.Type.AMBIENT, true, true));
		assertEquals(0, chosen(new PointShadowManager(4), 0, lights));
	}

	@Test
	void noMoreLightsCastThanTheGroundHasTexturesFor() {
		this.units = 16;
		assertEquals(3, new PointShadowManager(4).lightCount(0));
		this.units = 8;
		assertEquals(0, new PointShadowManager(4).lightCount(0));
	}

	@Test
	void theCubeReachesAsFarAsTheFileSaysOrElseAsTheLight() {
		final LightInstance light = lamp(0);
		assertEquals(8, light.getShadowNear());
		assertEquals(800, light.getShadowFar());
		final Light file = (Light) TestObjects.get(light, "light");
		TestObjects.set(file, "shadowCastingRange", new float[] { 20, 600 });
		assertEquals(20, light.getShadowNear());
		assertEquals(600, light.getShadowFar());
		TestObjects.set(file, "shadowCastingRange", new float[] { 0, 600 });
		assertEquals(8, light.getShadowNear());
		assertEquals(800, light.getShadowFar());
		TestObjects.set(file, "shadowCastingRange", new float[] { 600, 20 });
		assertEquals(8, light.getShadowNear());
	}

	@Test
	void theShadersReadTheSlotWithTheLight() {
		final LightInstance light = lamp(0);
		final FloatBuffer row = FloatBuffer.allocate(32);
		light.bind(16, row);
		assertEquals(0, row.get(23));
		light.setShadowSlot(3);
		light.bind(16, row);
		assertEquals(3, row.get(23));
	}

	/** The face of a direction and the place on it, by the table of the OpenGL specification. */
	private static float[] cubeLookup(final float x, final float y, final float z) {
		final float ax = Math.abs(x);
		final float ay = Math.abs(y);
		final float az = Math.abs(z);
		if ((ax >= ay) && (ax >= az)) {
			return x > 0 ? new float[] { 0, -z / ax, -y / ax, ax } : new float[] { 1, z / ax, -y / ax, ax };
		}
		if (ay >= az) {
			return y > 0 ? new float[] { 2, x / ay, z / ay, ay } : new float[] { 3, x / ay, -z / ay, ay };
		}
		return z > 0 ? new float[] { 4, x / az, -y / az, az } : new float[] { 5, -x / az, -y / az, az };
	}

	@Test
	void whatIsDrawnIntoAFaceIsWhereADirectionReadsIt() {
		final float near = 8;
		final float far = 800;
		final Matrix4 clip = new Matrix4();
		final float[][] directions = { { 200, 30, -50 }, { -200, 30, -50 }, { 40, 300, 20 }, { 40, -300, 20 },
				{ -60, 70, 100 }, { -60, 70, -100 } };
		for (final float[] d : directions) {
			final float[] read = cubeLookup(d[0], d[1], d[2]);
			for (int face = 0; face < 6; face++) {
				PointShadowManager.setFace(clip, face, 1000, -2000, 150, near, far);
				final boolean seen = PointShadowManager.reachesFace(clip, 1000 + d[0], d[1] - 2000, 150 + d[2], far, 0);
				assertEquals(face == (int) read[0], seen);
				if (seen) {
					final Vector3 at = new Vector3(1000 + d[0], d[1] - 2000, 150 + d[2]).prj(clip);
					assertEquals(read[1], at.x, 0.001f);
					assertEquals(read[2], at.y, 0.001f);
					assertEquals((far / (far - near)) * (1 - (near / read[3])), (at.z * 0.5f) + 0.5f, 0.0001f);
				}
			}
		}
	}

	@Test
	void aModelIsDrawnIntoEveryFaceItReaches() {
		final Matrix4 clip = new Matrix4();
		int faces = 0;
		for (int face = 0; face < 6; face++) {
			PointShadowManager.setFace(clip, face, 0, 0, 0, 8, 800);
			faces += PointShadowManager.reachesFace(clip, 100, 90, 0, 800, 30) ? 1 : 0;
			assertFalse(PointShadowManager.reachesFace(clip, 0, 0, 900, 800, 50));
			assertTrue(PointShadowManager.reachesFace(clip, 0, 0, 5000, 800, Float.POSITIVE_INFINITY));
		}
		assertEquals(2, faces);
	}

	@Test
	void theCameraLooksAtTheGroundInTheMiddleOfTheView() {
		final Terrain ground = TestObjects.allocate(Plateau.class);
		final Camera camera = new Camera();
		camera.moveToAndFace(new Vector3(500, -1000, 1650), new Vector3(500, 0, 200), new Vector3(0, 0, 1));
		camera.update();
		final Vector3 out = new Vector3();
		W3xSceneWorldLightManager.lookedAt(out, camera, ground);
		assertEquals(500, out.x, 0.5f);
		assertEquals(0, out.y, 0.5f);
		assertEquals(200, out.z, 0.5f);
	}

	/** Level ground above 0. */
	private static final class Plateau extends Terrain {
		private Plateau() throws Exception {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public float getGroundHeight(final float x, final float y) {
			return 200;
		}
	}

	@Test
	void aFrameDrawsSixFacesForEachLightAndAllocatesNothing() {
		final WebGL webGL = TestObjects.allocate(WebGL.class);
		webGL.gl = Gdx.gl;
		TestObjects.set(webGL, "shaderPrograms", new HashMap<>());
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "opaqueGroups", new ArrayList<>());
		TestObjects.set(model, "translucentGroups", new ArrayList<>());
		final Bounds bounds = new Bounds();
		bounds.fromExtents(new float[] { -60, -60, 0 }, new float[] { 60, 60, 200 }, 0);
		TestObjects.set(model, "bounds", bounds);
		final List<MdxComplexInstance> casters = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
			TestObjects.set(instance, "model", model);
			TestObjects.set(instance, "worldLocation", new Vector3((i % 10) * 100, (i / 10) * 100, 0));
			TestObjects.set(instance, "worldScale", new Vector3(1, 1, 1));
			casters.add(instance);
		}
		final PointShadowManager manager = new PointShadowManager(2);
		final List<LightInstance> lights = Arrays.asList(lamp(100), lamp(300), lamp(500));
		final Runnable frame = () -> {
			final int count = manager.lightCount(0);
			assertTrue(manager.choose(lights, 0, 0, 0, count));
			manager.render(webGL, count, casters, casters);
		};
		frame.run();
		assertEquals(12, this.clears);
		this.clears = 0;
		this.cubesBound = 0;
		final int stamp = manager.getStamp();
		frame.run();
		// models without bones draw nothing, and what is empty stays so
		assertEquals(0, this.clears);
		assertEquals(2, this.cubesBound);
		assertEquals(stamp + 1, manager.getStamp());
		assertEquals(0, AllocatedBytes.perRun(frame));
	}

	@Test
	void thePropertyWinsOverTheOptionOfThePlayer() {
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		final Object before = TestObjects.get(options, "current");
		final String property = System.getProperty("warsmash.pointShadows");
		TestObjects.set(options, "values", new HashMap<>());
		TestObjects.set(options, "current", options);
		try {
			System.clearProperty("warsmash.pointShadows");
			options.setPointShadows(true);
			assertEquals(2, PointShadowManager.defaultOption());
			options.setPointShadows(false);
			assertEquals(0, PointShadowManager.defaultOption());
			assertEquals(3, new PointShadowManager(PointShadowManager.defaultOption()).lightCount(3), "a map's script");
			System.setProperty("warsmash.pointShadows", "1");
			assertEquals(1, PointShadowManager.defaultOption());
			options.setPointShadows(true);
			assertEquals(1, PointShadowManager.defaultOption());
		}
		finally {
			if (property == null) {
				System.clearProperty("warsmash.pointShadows");
			}
			else {
				System.setProperty("warsmash.pointShadows", property);
			}
			TestObjects.set(options, "current", before);
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.Vector4;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.PointShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xSceneWorldLightManager;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** Classic water takes the light and the fog colour of units; the graphics packages keep the ground's. */
class WaterLightTest {
	private static final int UNIT_LIGHTS = 71;
	private static final int TERRAIN_LIGHTS = 72;
	private static final int WAVES = 73;

	private GL30 before;
	private Object optionsBefore;
	private final Map<Integer, Integer> boundTextures = new HashMap<>();
	private int activeUnit;
	private float night;
	/** Kept from picture to picture, as the terrain of a game keeps it. */
	private final WaterDetail waterDetail = new WaterDetail();

	/** A program that only keeps what it is given. */
	private static final class Uniforms extends ShaderProgram {
		private Map<String, float[]> values;

		private Uniforms() {
			super("", "");
		}

		@Override
		public void setUniformf(final String name, final float value) {
			this.values.put(name, new float[] { value });
		}

		@Override
		public void setUniformf(final String name, final float x, final float y) {
			this.values.put(name, new float[] { x, y });
		}

		@Override
		public void setUniformf(final String name, final float x, final float y, final float z, final float w) {
			this.values.put(name, new float[] { x, y, z, w });
		}

		@Override
		public void setUniformf(final String name, final float x, final float y, final float z) {
			this.values.put(name, new float[] { x, y, z });
		}

		@Override
		public void setUniformi(final String name, final int value) {
			this.values.put(name, new float[] { value });
		}

		@Override
		public void setUniform4fv(final String name, final float[] all, final int offset, final int length) {
			// The depth colours and the map's bounds are not set here.
			if (all != null) {
				this.values.put(name, Arrays.copyOfRange(all, offset, offset + length));
			}
		}

		@Override
		public void setUniformMatrix4fv(final String name, final float[] all, final int offset, final int length) {
		}

		@Override
		public int getAttributeLocation(final String name) {
			return 0;
		}

		@Override
		public boolean isCompiled() {
			return false;
		}
	}

	@BeforeEach
	void recordTextures() throws ReflectiveOperationException {
		this.optionsBefore = currentOptions().get(null);
		final Constructor<GameOptions> options = GameOptions.class.getDeclaredConstructor();
		options.setAccessible(true);
		currentOptions().set(null, options.newInstance());
		this.before = Gdx.gl30;
		Gdx.gl30 = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if ("glActiveTexture".equals(method.getName())) {
						this.activeUnit = (Integer) args[0] - GL20.GL_TEXTURE0;
					}
					else if ("glBindTexture".equals(method.getName())) {
						this.boundTextures.put(this.activeUnit, (Integer) args[1]);
					}
					return method.getReturnType() == int.class ? (Object) WAVES : null;
				});
	}

	@AfterEach
	void restore() throws ReflectiveOperationException {
		Gdx.gl30 = this.before;
		currentOptions().set(null, this.optionsBefore);
	}

	private static Field currentOptions() throws ReflectiveOperationException {
		final Field current = GameOptions.class.getDeclaredField("current");
		current.setAccessible(true);
		return current;
	}

	private DataTexture lights(final int texture, final int height) {
		final DataTexture lights = TestObjects.allocate(DataTexture.class);
		lights.gl = Gdx.gl30;
		lights.texture = texture;
		lights.height = height;
		return lights;
	}

	private Map<String, float[]> renderWater(final GraphicsSet graphics, final boolean maskShows, final DataTable misc) {
		final W3xSceneWorldLightManager lightManager = TestObjects.allocate(W3xSceneWorldLightManager.class);
		TestObjects.set(lightManager, "unitLightsTexture", lights(UNIT_LIGHTS, 5));
		TestObjects.set(lightManager, "unitLightCount", 3);
		TestObjects.set(lightManager, "terrainLightsTexture", lights(TERRAIN_LIGHTS, 9));
		TestObjects.set(lightManager, "terrainLightCount", 7);
		TestObjects.set(lightManager, "pointShadows", TestObjects.allocate(PointShadowManager.class));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "lightManager", lightManager);
		scene.fogSettings = new FogSettings();
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", graphics);
		final War3MapW3i map = TestObjects.allocate(War3MapW3i.class);
		TestObjects.set(map, "flags", maskShows ? War3MapW3iFlags.MASKED_AREAS_ARE_PARTIALLY_VISIBLE : 0);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.worldScene = scene;
		TestObjects.set(lightManager, "viewer", viewer);
		viewer.miscData = misc;
		TestObjects.set(viewer, "gameDataSource", data);
		TestObjects.set(viewer, "lastLoadedMapInformation", map);
		final Camera camera = TestObjects.allocate(Camera.class);
		TestObjects.set(camera, "viewProjectionMatrix", new Matrix4());
		final Vector4[] planes = new Vector4[6];
		Arrays.setAll(planes, i -> new Vector4());
		TestObjects.set(camera, "planes", planes);
		TestObjects.set(camera, "location", new Vector3(1, 2, 3));
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		final Uniforms water = TestObjects.allocate(Uniforms.class);
		water.values = new HashMap<>();
		terrain.waterShader = water;
		TestObjects.set(terrain, "webGL", TestObjects.allocate(WebGL.class));
		TestObjects.set(terrain, "viewer", viewer);
		TestObjects.set(terrain, "camera", camera);
		TestObjects.set(terrain, "centerOffset", new float[2]);
		TestObjects.set(terrain, "shownTiles", new int[4]);
		TestObjects.set(terrain, "groundCornerHeights", new float[0]);
		TestObjects.set(terrain, "waterDetail", this.waterDetail);
		TestObjects.set(terrain, "waterSettings", HdWater.defaults());
		terrain.minShallowColorApplied = new float[4];
		terrain.maxDeepColorApplied = new float[4];
		final DynamicShadowManager shadows = TestObjects.allocate(DynamicShadowManager.class);
		TestObjects.set(shadows, "night", this.night);
		terrain.renderWater(shadows);
		return water.values;
	}

	private static float[] color(final int red, final int green, final int blue, final int fogMapValue) {
		return new float[] { red / 255f, green / 255f, blue / 255f, fogMapValue / 255f };
	}

	@Test
	void classicWaterTakesTheLightsOfTheUnits() {
		final Map<String, float[]> values = renderWater(GraphicsSet.CLASSIC, false, null);
		assertEquals(UNIT_LIGHTS, this.boundTextures.get((int) values.get("lightTexture")[0]));
		assertEquals(3, values.get("lightCount")[0]);
		assertEquals(5, values.get("lightTextureHeight")[0]);
	}

	@Test
	void packageWaterKeepsTheLightsAndTheFogOfTheGround() {
		for (final GraphicsSet graphics : new GraphicsSet[] { GraphicsSet.REFORGED, GraphicsSet.DE }) {
			final Map<String, float[]> values = renderWater(graphics, false, null);
			assertEquals(TERRAIN_LIGHTS, this.boundTextures.get((int) values.get("lightTexture")[0]));
			assertEquals(7, values.get("lightCount")[0]);
			assertEquals(9, values.get("lightTextureHeight")[0]);
			assertEquals(0, values.get("u_objectFog")[0]);
		}
	}

	@Test
	void theFogIsAColouredCoverInTheReforgedGraphicsOnly() {
		for (final GraphicsSet graphics : GraphicsSet.values()) {
			assertEquals(graphics == GraphicsSet.REFORGED ? 1 : 0, renderWater(graphics, false, null).get("u_fogOverlay")[0]);
		}
	}

	@Test
	void classicWaterTakesTheFogColourOfObjects() {
		final War3MapViewer shades = TestObjects.allocate(War3MapViewer.class);
		final int fogged = shades.getFogShade((byte) 127) & 0xFF;
		Map<String, float[]> values = renderWater(GraphicsSet.CLASSIC, false, null);
		assertEquals(1, values.get("u_objectFog")[0]);
		assertArrayEquals(color(64, 64, 96, fogged), values.get("u_foggedObject"));
		assertArrayEquals(color(0, 0, 0, 255), values.get("u_maskedObject"));

		values = renderWater(GraphicsSet.CLASSIC, true, null);
		assertArrayEquals(new float[] { 32 / 255f, 32 / 255f, 48 / 255f },
				Arrays.copyOf(values.get("u_maskedObject"), 3));
	}

	@Test
	void theFogColoursComeFromTheData() throws IOException {
		final DataTable misc = new DataTable(null);
		misc.readTXT(new ByteArrayInputStream("[FogOfWar]\nFoggedObject=255,10,20,30\nBlackMaskedObject=255,1,2,3\n"
				.getBytes(StandardCharsets.UTF_8)), true);
		final Map<String, float[]> values = renderWater(GraphicsSet.CLASSIC, false, misc);
		assertArrayEquals(new float[] { 10 / 255f, 20 / 255f, 30 / 255f },
				Arrays.copyOf(values.get("u_foggedObject"), 3));
		assertArrayEquals(color(1, 2, 3, 255), values.get("u_maskedObject"));
	}

	@Test
	void theWavesMoveInTheGraphicsPackagesOnceChosen() {
		for (final GraphicsSet graphics : GraphicsSet.values()) {
			final Map<String, float[]> values = renderWater(graphics, false, null);
			assertEquals(0, values.get("u_waterDetail")[0]);
			assertFalse(values.containsKey("u_waves"));
			assertFalse(this.boundTextures.containsValue(WAVES));
		}
		GameOptions.get().setHdWaterDetail(true);
		assertEquals(0, renderWater(GraphicsSet.CLASSIC, false, null).get("u_waterDetail")[0]);
		Map<String, float[]> values = renderWater(GraphicsSet.REFORGED, false, null);
		assertEquals(0, values.get("u_waterDetail")[0], "the waves are worked out over several pictures");
		for (int picture = 0; (picture < 100) && (values.get("u_waterDetail")[0] == 0); picture++) {
			values = renderWater(GraphicsSet.REFORGED, false, null);
		}
		assertEquals(1, values.get("u_waterDetail")[0]);
		assertEquals(WAVES, this.boundTextures.get((int) values.get("u_waves")[0]));
		assertEquals(0.1f, values.get("u_waterReflection")[0], 1e-6f);
		assertEquals(1, values.get("u_waveStrength")[0]);
		assertEquals(0.05f, values.get("u_waterEdge")[0], 1e-6f);
		assertEquals(0, values.get("u_waterMirror")[0], "no picture of the surroundings: the plain sky colour");
		assertArrayEquals(new float[] { 1, 2, 3 }, values.get("u_waterEye"));
		assertEquals(0.1f, values.get("u_waterGlint")[0], 1e-6f);
		this.night = 1;
		assertEquals(0, renderWater(GraphicsSet.REFORGED, false, null).get("u_waterGlint")[0]);
	}
}

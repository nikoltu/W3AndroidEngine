package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.ScreenVertexArray;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.PointShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xSceneWorldLightManager;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** The cliffs get the colour balance of the ground they stand in. */
class CliffColourTest {
	private GL30 before;

	/** A program that only keeps the single numbers it is given. */
	private static final class Uniforms extends ShaderProgram {
		private Map<String, Float> values;

		private Uniforms() {
			super("", "");
		}

		@Override
		public void setUniformf(final String name, final float value) {
			this.values.put(name, value);
		}

		@Override
		public void setUniformf(final String name, final float x, final float y) {
		}

		@Override
		public void setUniformf(final String name, final float x, final float y, final float z, final float w) {
		}

		@Override
		public void setUniformi(final String name, final int value) {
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
	void drawNothing() {
		this.before = Gdx.gl30;
		Gdx.gl30 = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> method.getReturnType() == int.class ? (Object) 0 : null);
	}

	@AfterEach
	void restore() {
		Gdx.gl30 = this.before;
	}

	private static Map<String, Float> renderCliff(final GraphicsSet graphics) {
		return renderCliff(graphics, 0, new ArrayList<>());
	}

	private static Map<String, Float> renderCliff(final GraphicsSet graphics, final int cliffType,
			final List<CliffMesh> meshes) {
		final DataTexture lights = TestObjects.allocate(DataTexture.class);
		lights.gl = Gdx.gl30;
		final W3xSceneWorldLightManager lightManager = TestObjects.allocate(W3xSceneWorldLightManager.class);
		TestObjects.set(lightManager, "terrainLightsTexture", lights);
		TestObjects.set(lightManager, "pointShadows", TestObjects.allocate(PointShadowManager.class));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "lightManager", lightManager);
		scene.fogSettings = new FogSettings();
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", graphics);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.worldScene = scene;
		viewer.gl = Gdx.gl30;
		TestObjects.set(viewer, "gameDataSource", data);
		TestObjects.set(viewer, "screenVertexArray", new ScreenVertexArray());
		final Camera camera = new Camera();
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		final Uniforms cliff = TestObjects.allocate(Uniforms.class);
		cliff.values = new HashMap<>();
		terrain.cliffShader = cliff;
		TestObjects.set(terrain, "webGL", TestObjects.allocate(WebGL.class));
		TestObjects.set(terrain, "viewer", viewer);
		TestObjects.set(terrain, "camera", camera);
		TestObjects.set(terrain, "centerOffset", new float[2]);
		TestObjects.set(terrain, "groundCornerHeights", new float[4]);
		TestObjects.set(terrain, "waterHeights", new float[4]);
		final Corner[][] corners = new Corner[2][2];
		for (final Corner[] row : corners) {
			Arrays.setAll(row, i -> new Corner());
		}
		terrain.corners = new RenderCorners(corners);
		terrain.corners.setCliffTexture(0, 0, cliffType);
		final List<IVec3> cliffs = new ArrayList<>();
		cliffs.add(new IVec3(0, 0, 0));
		TestObjects.set(terrain, "cliffs", cliffs);
		if (meshes.isEmpty()) {
			meshes.add(new CliffMesh("", null, Gdx.gl30));
		}
		TestObjects.set(terrain, "cliffMeshes", meshes);
		for (int frame = 0; frame < 3; frame++) {
			terrain.renderCliffs();
		}
		return cliff.values;
	}

	@Test
	void aCliffWithoutATypeHasThePictureOfTheSecondOne() {
		for (final int[] typeAndPicture : new int[][] { { 0, 0 }, { 1, 1 }, { 3, 3 }, { 15, 1 } }) {
			final List<CliffMesh> meshes = new ArrayList<>();
			renderCliff(GraphicsSet.CLASSIC, typeAndPicture[0], meshes);
			assertEquals(typeAndPicture[1], ((float[]) TestObjects.get(meshes.get(0), "renderJobs"))[3]);
		}
	}

	@Test
	void aCliffIsWorkedOutOnceForAllFrames() {
		final int[] queued = new int[1];
		final List<CliffMesh> meshes = new ArrayList<>();
		meshes.add(new CliffMesh("", null, Gdx.gl30) {
			@Override
			public void renderQueue(final float[] position) {
				queued[0]++;
				super.renderQueue(position);
			}
		});
		renderCliff(GraphicsSet.CLASSIC, 0, meshes);
		assertEquals(1, queued[0]);
		assertEquals(4, TestObjects.get(meshes.get(0), "renderJobCount"));
	}

	@Test
	void theCliffsAreGradedWithTheReforgedGraphicsAsTheGroundIs() {
		assertEquals(1f, renderCliff(GraphicsSet.REFORGED).get("u_grade"));
	}

	@Test
	void theCliffsOfTheOtherGraphicsAreNotGraded() {
		assertEquals(0f, renderCliff(GraphicsSet.CLASSIC).get("u_grade"));
		assertEquals(0f, renderCliff(GraphicsSet.DE).get("u_grade"));
	}
}

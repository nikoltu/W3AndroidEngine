package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.ScreenVertexArray;
import com.etheller.warsmash.viewer5.gl.StreamBuffer;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** Every shadow is drawn from the buffers of its own model, whatever ground the ones before it fell on. */
class ShadowMeshBindingTest {
	/**
	 * Draws are noted with the buffer of the indices and the one the attributes were set from, both of which belong to
	 * the vertex array object that is bound.
	 */
	private static final class Buffers extends NoDrawing {
		private static final String[] ATTRIBUTES = { "a_position", "a_uv", "a_bones", "a_instance" };
		private int arrayBuffer;
		private final Map<Integer, Integer> elementBuffer = new HashMap<>();
		private final Map<Integer, Integer> attributesFrom = new HashMap<>();
		private int vertexArrays;
		private int madeVertexArrays;
		private int binds;
		private final List<String> draws = new ArrayList<>();

		@Override
		public void glBindBuffer(final int target, final int buffer) {
			if (target == GL20.GL_ARRAY_BUFFER) {
				this.arrayBuffer = buffer;
			}
			else {
				this.binds++;
				this.elementBuffer.put(this.vertexArrays, buffer);
			}
		}

		@Override
		public void glGetProgramiv(final int program, final int name, final IntBuffer params) {
			if (name == GL20.GL_ACTIVE_ATTRIBUTES) {
				params.put(0, ATTRIBUTES.length);
			}
			else {
				super.glGetProgramiv(program, name, params);
			}
		}

		@Override
		public String glGetActiveAttrib(final int program, final int index, final IntBuffer size, final IntBuffer type) {
			return ATTRIBUTES[index];
		}

		@Override
		public void glVertexAttribPointer(final int index, final int size, final int type, final boolean normalized,
				final int stride, final int offset) {
			if (!ATTRIBUTES[index].equals("a_instance")) {
				this.attributesFrom.put(this.vertexArrays, this.arrayBuffer);
			}
		}

		@Override
		public void glVertexAttribPointer(final int index, final int size, final int type, final boolean normalized,
				final int stride, final Buffer offset) {
			if (!ATTRIBUTES[index].equals("a_instance")) {
				this.attributesFrom.put(this.vertexArrays, this.arrayBuffer);
			}
		}

		@Override
		public int glGetAttribLocation(final int program, final String name) {
			return Arrays.asList(ATTRIBUTES).indexOf(name);
		}

		@Override
		public void glGenVertexArrays(final int count, final IntBuffer names) {
			names.put(0, ++this.madeVertexArrays);
		}

		@Override
		public void glBindVertexArray(final int name) {
			this.vertexArrays = name;
		}

		private void drawn() {
			this.draws.add(this.attributesFrom.get(this.vertexArrays) + "/" + this.elementBuffer.get(this.vertexArrays));
		}
	}

	private static final class Caster extends MdxComplexInstance {
		private Caster() {
			super(null);
		}

		@Override
		DataTexture packedBoneTexture() {
			return null;
		}

		@Override
		public boolean bindBones(final ShaderProgram shader) {
			return true;
		}
	}

	private final Buffers driver = new Buffers();
	private Runnable restoreDriver;
	private War3MapViewer viewer;
	private WebGL webGL;
	private final MdxShadowCaster caster = new MdxShadowCaster();

	@BeforeEach
	void setUp() {
		this.restoreDriver = this.driver.install();
		this.webGL = TestObjects.allocate(WebGL.class);
		this.webGL.gl = Gdx.gl;
		TestObjects.set(this.webGL, "shaderPrograms", new HashMap<>());
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		this.viewer.gl = Gdx.gl;
		this.viewer.webGL = this.webGL;
		this.viewer.emitterStream = new StreamBuffer(Gdx.gl30);
		TestObjects.set(this.viewer, "screenVertexArray", new ScreenVertexArray());
		this.webGL.instancedArrays = (ANGLEInstancedArrays) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ANGLEInstancedArrays.class }, (proxy, method, args) -> {
					if (method.getName().startsWith("glDrawElements")) {
						this.driver.drawn();
					}
					return null;
				});
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	/** An HD unit whose shadow's mesh is in these buffers. */
	private MdxComplexInstance unit(final int vertexBuffer, final int indexBuffer) {
		final ShadowMesh mesh = TestObjects.allocate(ShadowMesh.class);
		TestObjects.set(mesh, "vertexBuffer", vertexBuffer);
		TestObjects.set(mesh, "indexBuffer", indexBuffer);
		TestObjects.set(mesh, "first", new int[] { 0 });
		TestObjects.set(mesh, "count", new int[] { 3 });
		TestObjects.set(mesh, "cutout", new boolean[1]);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "handler", new MdxHandler());
		TestObjects.set(model, "viewer", this.viewer);
		TestObjects.set(model, "shadowMeshBuilt", new boolean[] { true, true });
		TestObjects.set(model, "shadowMeshes", new ShadowMesh[] { mesh, mesh });
		final Batch batch = TestObjects.allocate(Batch.class);
		TestObjects.set(batch, "geoset", TestObjects.allocate(Geoset.class));
		TestObjects.set(batch, "layer", TestObjects.allocate(Layer.class));
		model.batches = new ArrayList<>(Arrays.asList(batch));
		final BatchGroup group = new BatchGroup(model, SkinningType.Skin, true);
		group.objects.add(0);
		model.opaqueGroups = new ArrayList<>(Arrays.asList(group));
		model.translucentGroups = new ArrayList<>();
		final Caster unit = TestObjects.allocate(Caster.class);
		unit.model = model;
		unit.geosetColors = new float[][] { { 1, 1, 1, 1 } };
		unit.layerAlphas = new float[] { 1 };
		TestObjects.set(unit, "hasBones", true);
		return unit;
	}

	private void draw() {
		this.caster.drawAdded(this.webGL, new Matrix4(), new Vector3(0, 0, 1));
	}

	@Test
	void aUnitOnLevelGroundBetweenTwoOnASlopeLeavesThemTheirBuffers() {
		final MdxComplexInstance first = unit(1, 2);
		final MdxComplexInstance second = unit(3, 4);
		final MdxComplexInstance third = unit(5, 6);
		this.caster.beginFrame();
		this.caster.add(first, false, 0, false, false);
		this.caster.add(second, false, 0, true, false);
		this.caster.add(third, false, 0, false, false);
		draw();
		this.caster.prepareDepth(this.webGL);
		this.caster.beginFrame();
		this.caster.addDepth(first, false);
		this.caster.addDepth(second, false);
		draw();
		this.caster.beginFrame();
		this.caster.add(second, false, 0, true, false);
		this.caster.add(third, false, 0, true, false);
		draw();
		assertEquals(Arrays.asList("1/2", "3/4", "5/6", "1/2", "3/4", "3/4", "5/6"), this.driver.draws);
	}

	@Test
	void theUnitsOfOneModelOnOneGroundAreBoundOnce() {
		final MdxComplexInstance first = unit(1, 2);
		this.caster.beginFrame();
		for (int i = 0; i < 5; i++) {
			this.caster.add(first, false, 0, false, false);
		}
		draw();
		assertEquals(Collections.nCopies(5, "1/2"), this.driver.draws, "none of them lies in the texture all share");
		assertEquals(1, this.driver.binds);
		this.caster.beginFrame();
		this.caster.add(first, false, 0, false, false);
		draw();
		assertEquals(2, this.driver.binds, "whatever a frame's other drawing bound is not taken for the mesh");
	}
}

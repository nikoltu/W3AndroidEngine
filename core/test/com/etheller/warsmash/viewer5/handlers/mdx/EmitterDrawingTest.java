package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.RawOpenGLTextureResource;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.StreamBuffer;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.blp.EmptyParts;
import com.etheller.warsmash.viewer5.handlers.blp.MipLevels;
import com.etheller.warsmash.viewer5.handlers.w3x.TestLights;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/** The particles, ribbons, splats and ubersplats of a model are born, moved and drawn without making anything new. */
class EmitterDrawingTest {
	private static final float FRAME = 1 / 60f;
	private Runnable restoreDriver;
	private byte[] uploaded = new byte[0];
	private boolean keepUpload = true;
	private MdxComplexInstance instance;
	private MdxModel model;
	private ShaderProgram shader;
	private EmitterLocations locations;
	private boolean blending;

	@BeforeEach
	void aModelInAScene() {
		final NoDrawing gl = new NoDrawing() {
			@Override
			public void glEnable(final int state) {
				EmitterDrawingTest.this.blending |= state == GL20.GL_BLEND;
			}

			@Override
			public void glDisable(final int state) {
				EmitterDrawingTest.this.blending &= state != GL20.GL_BLEND;
			}

			@Override
			public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
				if (EmitterDrawingTest.this.keepUpload) {
					EmitterDrawingTest.this.uploaded = new byte[size];
					((ByteBuffer) data).duplicate().get(EmitterDrawingTest.this.uploaded);
				}
			}
		};
		this.restoreDriver = gl.install();
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.gl = gl;
		viewer.webGL = TestObjects.allocate(WebGL.class);
		viewer.webGL.gl = gl;
		viewer.webGL.instancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
			}
		};
		TestObjects.set(viewer.webGL, "emptyTexture", NoTexture.make());
		viewer.buffer = new ClientBuffer(gl);
		viewer.emitterStream = new StreamBuffer(gl);
		this.model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(this.model, "viewer", viewer);
		TestObjects.set(this.model, "textures", new ArrayList<>(Arrays.asList((Object) null)));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "camera", new Camera());
		TestObjects.set(scene, "emitterObjectUpdater", new EmittedObjectUpdater());
		scene.fogSettings = new FogSettings();
		TestObjects.set(scene, "lightManager", new TestLights(new DataTexture(gl, 4, 4, 1)));
		this.instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(this.instance, "model", this.model);
		this.instance.scene = scene;
		this.instance.sequence = -1;
		this.instance.allowParticleSpawn = true;
		this.instance.textureMapper = new TextureMapper(this.model);
		TestObjects.set(this.instance, "replaceableTextures",
				new com.etheller.warsmash.viewer5.Texture[com.etheller.warsmash.util.WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT]);
		this.instance.nodes = new MdxNode[4];
		final MdxNode root = new MdxNode(new float[16], 0, new float[7], 0);
		for (int i = 0; i < 4; i++) {
			final MdxNode node = new MdxNode(new float[16], 0, new float[7], 0);
			node.parent = root;
			node.pivot = new Vector3();
			this.instance.nodes[i] = node;
		}
		this.shader = new CachedShaderProgram("", "");
		this.locations = EmitterLocations.of(this.shader);
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private <T extends GenericObject> T emitterObject(final Class<T> type, final int index) {
		final T object = TestObjects.allocate(type);
		TestObjects.set(object, "model", this.model);
		TestObjects.set(object, "index", index);
		TestObjects.set(object, "timelineIds", new int[0]);
		return object;
	}

	private ParticleEmitter2 particles() {
		final ParticleEmitter2Object object = emitterObject(ParticleEmitter2Object.class, 0);
		object.emissionRate = 200;
		object.lifeSpan = 0.5f;
		object.speed = 100;
		object.latitude = 30;
		object.headOrTail = HeadOrTail.BOTH;
		object.colors = new float[3][4];
		object.intervals = new float[4][3];
		object.scaling = new float[3];
		return new ParticleEmitter2(this.instance, object);
	}

	private RibbonEmitter ribbon() {
		final RibbonEmitterObject object = emitterObject(RibbonEmitterObject.class, 1);
		object.ok = true;
		object.emissionRate = 60;
		object.lifeSpan = 0.5f;
		object.columns = 1;
		object.rows = 1;
		object.color = new float[] { 1, 1, 1 };
		object.layer = TestObjects.allocate(Layer.class);
		TestObjects.set(object.layer, "model", this.model);
		return new RibbonEmitter(this.instance, object);
	}

	private EventObjectEmitterObject eventObject(final int index, final int type) {
		final EventObjectEmitterObject object = emitterObject(EventObjectEmitterObject.class, index);
		TestObjects.set(object, "geometryEmitterType", type);
		TestObjects.set(object, "lifeSpan", 0.5f);
		TestObjects.set(object, "scale", 10f);
		TestObjects.set(object, "intervalTimes", new float[3]);
		TestObjects.set(object, "intervals", new float[2][3]);
		TestObjects.set(object, "colors", new float[3][4]);
		return object;
	}

	private final EmitterStaging staging = new EmitterStaging();
	private final int[] nodes = { 0, 1, 2, 3 };

	private int drawAll() {
		this.staging.add(this.instance.nodes, this.nodes);
		this.staging.upload(this.model.viewer);
		GeometryEmitterFuncs.renderEmitters(this.instance.nodes, this.nodes, this.model.viewer, this.shader,
				this.locations);
		int drawn = 0;
		for (final int node : this.nodes) {
			drawn += ((MdxEmitter<?, ?, ?>) this.instance.nodes[node].object).drawn;
		}
		return drawn;
	}

	private void hang(final MdxEmitter<?, ?, ?>... emitters) {
		for (int i = 0; i < emitters.length; i++) {
			this.instance.nodes[i].object = emitters[i];
		}
	}

	@Test
	void aFrameAllocatesNothing() {
		final ParticleEmitter2 particles = particles();
		final RibbonEmitter ribbon = ribbon();
		final EventObjectSplEmitter blood = new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT));
		final EventObjectUbrEmitter crater = new EventObjectUbrEmitter(this.instance,
				eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT));
		hang(particles, ribbon, blood, crater);
		final int[] drawn = new int[1];
		final int[] frame = new int[1];
		final Runnable draw = () -> {
			particles.update(FRAME, true);
			ribbon.update(FRAME, true);
			if ((frame[0]++ % 5) == 0) {
				blood.emitObject(0);
				crater.emitObject(0);
			}
			this.instance.scene.emitterObjectUpdater.update(FRAME);
			this.model.viewer.frame++;
			drawn[0] = drawAll();
		};
		for (int i = 0; i < 200; i++) {
			draw.run();
		}
		this.keepUpload = false;
		final long bytes = AllocatedBytes.perRun(draw);
		assertTrue(drawn[0] > 100, "drawn " + drawn[0]);
		assertEquals(0, bytes);
	}

	/** What the program has for each draw, and how often it was told something. */
	private static final class ToldShader extends CachedShaderProgram {
		private final Map<Integer, String> values = new TreeMap<>();
		private int told;

		private ToldShader() {
			super("", "");
		}

		private void tell(final int location, final Object value) {
			this.told++;
			this.values.put(location, value.toString());
		}

		@Override
		public void setUniformi(final int location, final int value) {
			tell(location, value);
		}

		@Override
		public void setUniformf(final int location, final float value) {
			tell(location, value);
		}

		@Override
		public void setUniformf(final int location, final float x, final float y, final float z, final float w) {
			tell(location, Arrays.asList(x, y, z, w));
		}

		@Override
		public void setUniform3fv(final int location, final float[] values, final int offset, final int length) {
			tell(location, Arrays.toString(Arrays.copyOfRange(values, offset, offset + length)));
		}

		@Override
		public void setUniform4fv(final int location, final float[] values, final int offset, final int length) {
			tell(location, Arrays.toString(Arrays.copyOfRange(values, offset, offset + length)));
		}
	}

	private ParticleEmitter2 particlesOf(final ParticleEmitter2Object kind) {
		final ParticleEmitter2 particles = new ParticleEmitter2(this.instance, kind);
		for (int i = 0; i < 10; i++) {
			particles.update(FRAME, true);
		}
		return particles;
	}

	/** Two passes over the scene, between which the fog and the camera change. */
	private List<String> drawnWith(final ToldShader told, final boolean known, final int... order) {
		final List<String> draws = new ArrayList<>();
		this.model.viewer.webGL.instancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
				draws.add(told.values.toString());
			}
		};
		final EmitterLocations locations = EmitterLocations.of(told);
		for (int pass = 1; pass <= 2; pass++) {
			this.instance.scene.fogSettings.end = 1000 * pass;
			this.instance.scene.camera.vectors[1].x = pass;
			this.instance.scene.camera.billboardedVectors[6].x = pass;
			if (known) {
				DrawState.begin();
			}
			try {
				for (final int node : order) {
					GeometryEmitterFuncs.renderEmitters(this.instance.nodes, new int[] { node }, this.model.viewer, told,
							locations);
				}
			}
			finally {
				DrawState.end();
			}
		}
		return draws;
	}

	@Test
	void particlesOfOneKindAreDescribedToTheDriverOnceAPass() {
		final ParticleEmitter2 one = particles();
		TestObjects.set(one.emitterObject, "xYQuad", 1);
		final ParticleEmitter2 other = particles();
		other.emitterObject.lifeSpan = 0.7f;
		final RibbonEmitter ribbon = ribbon();
		hang(particlesOf(one.emitterObject), particlesOf(one.emitterObject), particlesOf(other.emitterObject), ribbon);
		for (int i = 0; i < 10; i++) {
			ribbon.update(FRAME, true);
		}
		this.staging.add(this.instance.nodes, this.nodes);
		this.staging.upload(this.model.viewer);
		final int[] order = { 0, 1, 2, 0, 3, 1, 0 };
		final List<String> draws = drawnWith(new ToldShader(), true, order);
		assertEquals(2 * order.length, draws.size());
		assertEquals(drawnWith(new ToldShader(), false, order), draws);

		final ToldShader few = new ToldShader();
		drawnWith(few, true, 0);
		final ToldShader many = new ToldShader();
		drawnWith(many, true, 0, 1, 0, 1, 0, 1);
		// the kind of the emitter is still said for each
		assertEquals(few.told + (2 * 5), many.told);
	}

	@Test
	void ribbonsFallDownAsFarAtAnyFrameRate() {
		for (final int framesPerSecond : new int[] { 15, 30, 60, 120 }) {
			final RibbonEmitter ribbon = ribbon();
			ribbon.emitterObject.lifeSpan = 5;
			ribbon.emitterObject.gravity = 100;
			ribbon.emitterObject.heightAbove = 10;
			ribbon.emit();
			final float[] vertices = ribbon.first.vertices;
			for (int i = 0; i < framesPerSecond; i++) {
				ribbon.first.update(1f / framesPerSecond);
			}
			assertArrayEquals(new float[] { 0, 10, -50, 0, 0, -50 }, vertices, 1e-2f, framesPerSecond + " a second");
		}
	}

	@Test
	void aRibbonBrighterThanWhiteIsWhite() {
		final RibbonEmitter ribbon = ribbon();
		ribbon.emitterObject.color = new float[] { 1.1f, 0.5f, -0.1f };
		ribbon.emitterObject.alpha = 1.01f;
		ribbon.readLook();
		assertArrayEquals(new byte[] { -1, 127, 0, -1 }, ribbon.color);
	}

	/** The program takes the column and the row from the cell. */
	@Test
	void aRibbonShowsTheCellOfItsFile() {
		final RibbonEmitter ribbon = ribbon();
		ribbon.emitterObject.columns = 4;
		ribbon.emitterObject.rows = 4;
		ribbon.emitterObject.textureSlot = 6;
		hang(ribbon);
		for (int i = 0; i < 5; i++) {
			ribbon.emit();
		}
		this.instance.scene.emitterObjectUpdater.update(0.01f);
		final int[] alone = { 0 };
		this.staging.add(this.instance.nodes, alone);
		this.staging.upload(this.model.viewer);
		final int[][] leftRightAndCell = { { 191, 255, 6 }, { 128, 191, 6 }, { 64, 128, 6 }, { 0, 64, 6 } };
		for (int piece = 0; piece < 4; piece++) {
			for (int i = 0; i < 3; i++) {
				assertEquals(leftRightAndCell[piece][i],
						this.uploaded[(piece * GeometryEmitterFuncs.BYTES_PER_OBJECT)
								+ GeometryEmitterFuncs.BYTE_OFFSET_LEFT_RIGHT_TOP + i] & 0xff);
			}
		}
		assertTrue(MdxShaders.vsParticles().contains("floor((a_leftRightTop[2] + 0.5) / u_columns)"));
	}

	/** One that shines through the fog was drawn before them. */
	@Test
	void ribbonsAndSplatsAreInTheFogWhateverWasDrawnBefore() {
		final ParticleEmitter2 particles = particles();
		TestObjects.set(particles.emitterObject, "unfogged", 1);
		final RibbonEmitter ribbon = ribbon();
		final EventObjectSplEmitter blood = new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT));
		final EventObjectUbrEmitter crater = new EventObjectUbrEmitter(this.instance,
				eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT));
		hang(particlesOf(particles.emitterObject), ribbon, blood, crater);
		ribbon.emitObject(0);
		ribbon.kill(ribbon.objects.get(0));
		for (int i = 0; i < 10; i++) {
			ribbon.update(FRAME, true);
		}
		blood.emitObject(0);
		crater.emitObject(0);
		this.staging.add(this.instance.nodes, this.nodes);
		this.staging.upload(this.model.viewer);
		final ToldShader told = new ToldShader();
		final int unfogged = EmitterLocations.of(told).unfogged;
		final int fog = EmitterLocations.of(told).fogParams;
		for (int first = 1; first < 4; first++) {
			final List<String> draws = drawnWith(told, true, first, 0, first);
			assertTrue(draws.get(1).contains(unfogged + "=1"));
			for (final int draw : new int[] { 0, 2, 3, 5 }) {
				assertTrue(draws.get(draw).contains(unfogged + "=0"), first + ": " + draws.get(draw));
				assertTrue(draws.get(draw).matches(".*[{ ]" + fog + "=\\[[^]]*" + (draw < 3 ? "1000" : "2000") + ".*"),
						first + ": " + draws.get(draw));
			}
		}
		ribbon.emitterObject.layer.unfogged = 1;
		assertTrue(drawnWith(told, true, 1).get(0).contains(unfogged + "=1"));
	}

	@Test
	void particlesAreBlendedAfterARibbonThatIsNot() {
		final RibbonEmitter ribbon = ribbon();
		hang(particlesOf(particles().emitterObject), ribbon);
		for (int i = 0; i < 10; i++) {
			ribbon.update(FRAME, true);
		}
		final int[] both = { 1, 0 };
		this.staging.add(this.instance.nodes, both);
		this.staging.upload(this.model.viewer);
		final List<Boolean> blended = new ArrayList<>();
		this.model.viewer.webGL.instancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
				blended.add(EmitterDrawingTest.this.blending);
			}
		};
		GeometryEmitterFuncs.renderEmitters(this.instance.nodes, both, this.model.viewer, this.shader, this.locations);
		assertEquals(Arrays.asList(false, true), blended);
	}

	/** A size of 5, or half of that up, and a color that is half gone in the middle of the life. */
	private static void giveLook(final ParticleEmitter2 particles) {
		particles.emitterObject.look = new ParticleLook(new ParticleLook.Course(new float[][] { { 1, 0.5f } }, 5, 5),
				new ParticleLook.Course(new float[][] { { 1, 2, 3 }, { 0, 0, 0 } }, 2, 2),
				new ParticleLook.Course(new float[][] { { 1 }, { 0 } }, 1, 1));
		particles.emitterObject.tint = new float[] { 1, 1, 0.5f, 0.8f };
	}

	/** What the first of the uploaded heads has in the places of a tail's end and width. */
	private float[] shapeOfAHead(final HeadShape shape) {
		final ParticleEmitter2 particles = particles();
		particles.emitterObject.headOrTail = HeadOrTail.HEAD;
		particles.emitterObject.headShape = shape;
		giveLook(particles);
		particles.emitObject(HeadOrTail.HEAD.ordinal());
		hang(particles, ribbon(), new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT)), new EventObjectUbrEmitter(this.instance,
						eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT)));
		particles.objects.get(0).scale.set(7, 8, 9);
		assertEquals(1, drawAll());
		final ByteBuffer drawn = ByteBuffer.wrap(this.uploaded).order(ByteOrder.nativeOrder());
		final float[] told = new float[6];
		for (int i = 0; i < told.length; i++) {
			told[i] = drawn.getFloat(12 + (4 * i));
		}
		return told;
	}

	/** The unit is twice as large as its model and looks to the left. */
	private ParticleEmitter2 particlesInModelSpace() {
		final float[] matrix = new float[SkeletalNode.MATRIX_STRIDE];
		final float[] rotationAndScale = new float[SkeletalNode.EXTRA_STRIDE];
		final MdxNode node = new MdxNode(matrix, 0, rotationAndScale, 0);
		System.arraycopy(new Matrix4().rotate(0, 0, 1, 90).scale(2, 2, 2).val, 0, matrix, 0, matrix.length);
		Arrays.fill(rotationAndScale, rotationAndScale.length - 3, rotationAndScale.length, 2);
		node.pivot = new Vector3();
		this.instance.nodes[0] = node;
		final ParticleEmitter2 particles = particles();
		particles.emitterObject.headOrTail = HeadOrTail.HEAD;
		particles.emitterObject.latitude = 0;
		TestObjects.set(particles.emitterObject, "modelSpace", 1);
		hang(particles, ribbon(), new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT)), new EventObjectUbrEmitter(this.instance,
						eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT)));
		return particles;
	}

	@Test
	void flatHeadsInModelSpaceLieAlongTheirWayInTheWorld() {
		final ParticleEmitter2 particles = particlesInModelSpace();
		TestObjects.set(particles.emitterObject, "xYQuad", 1);
		particles.emitObject(HeadOrTail.HEAD.ordinal());
		particles.objects.get(0).velocity.set(10, 0, 0);
		assertEquals(1, drawAll());
		final ByteBuffer drawn = ByteBuffer.wrap(this.uploaded).order(ByteOrder.nativeOrder());
		assertEquals(0, drawn.getFloat(12), 1e-3f);
		assertEquals(20, drawn.getFloat(16), 1e-3f);
	}

	@Test
	void particlesInModelSpaceFallTwiceAsFarFromAUnitTwiceAsLarge() {
		final ParticleEmitter2 particles = particlesInModelSpace();
		particles.emitterObject.speed = 0;
		particles.emitterObject.gravity = 100;
		particles.emitObject(HeadOrTail.HEAD.ordinal());
		particles.objects.get(0).update(0.1f);
		assertEquals(1, drawAll());
		assertEquals(-2, ByteBuffer.wrap(this.uploaded).order(ByteOrder.nativeOrder()).getFloat(8), 1e-3f);
	}

	@Test
	void theFarthestParticlesAreDrawnFirstWhereTheFileAsksForIt() {
		final ParticleEmitter2 particles = particlesInModelSpace();
		TestObjects.set(particles.emitterObject, "modelSpace", 0);
		particles.emitterObject.lifeSpan = 100;
		particles.emitterObject.sorted = true;
		final Vector3 toViewer = this.instance.scene.camera.directionZ.set(0.6f, 0, 0.8f);
		final int[] order = { 3, 9, 1, 7, 7, 2, 8, 5, 4, 6 };
		for (final int nearness : order) {
			particles.emitObject(HeadOrTail.HEAD.ordinal());
			particles.objects.get(particles.alive - 1).location.set(toViewer).scl(nearness);
		}
		// one dies in the middle, and the last takes its place
		particles.objects.get(4).health = 0;
		this.instance.scene.emitterObjectUpdater.update(0);
		for (int times = 0; times < 2; times++) {
			assertEquals(9, drawAll());
			final ByteBuffer drawn = ByteBuffer.wrap(this.uploaded).order(ByteOrder.nativeOrder());
			final Vector3 place = new Vector3();
			float before = 0;
			for (int i = 0; i < 9; i++) {
				final int at = i * GeometryEmitterFuncs.BYTES_PER_OBJECT;
				final float nearness = place.set(drawn.getFloat(at), drawn.getFloat(at + 4), drawn.getFloat(at + 8))
						.dot(toViewer);
				assertTrue(nearness >= before, nearness + " after " + before);
				before = nearness;
				assertEquals(i, particles.objects.get(i).index);
			}
		}
	}

	@Test
	void onlyHeadsWithAShapeOfTheirOwnAreToldIt() {
		assertArrayEquals(new float[] { 0, 0, 0, 7, 8, 9 }, shapeOfAHead(null));
		assertArrayEquals(new float[] { -5, 0, 0, 0, 2.5f, 0 },
				shapeOfAHead(HeadShape.of(HeadShape.Kind.PLANE, new float[][] { { 0, 1, 0 } },
						new float[][] { { 0, 0, -1 } }, null)), 1e-5f);
	}

	@Test
	void aHeadHasTheColorOfItsAge() {
		final ParticleEmitter2 particles = particles();
		particles.emitterObject.headShape = HeadShape.turned(null);
		giveLook(particles);
		particles.emitObject(HeadOrTail.HEAD.ordinal());
		particles.objects.get(0).health = particles.emitterObject.lifeSpan / 2;
		final ClientBuffer buffer = this.model.viewer.buffer;
		buffer.reserve(GeometryEmitterFuncs.BYTES_PER_OBJECT);
		GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0);
		assertArrayEquals(new float[] { 1, 2, 1.5f }, Arrays.copyOfRange(buffer.staging, 9, 12), 1e-5f);
		assertEquals(102, buffer.byteView.get(GeometryEmitterFuncs.BYTE_OFFSET_COLOR));
	}

	/** Only what is blended by its alpha: what is added whole is seen without one too. */
	@Test
	void aHeadThatIsNotSeenCoversNoPixels() {
		final ParticleEmitter2 particles = particles();
		final ParticleEmitter2Object object = particles.emitterObject;
		object.headOrTail = HeadOrTail.HEAD;
		giveLook(particles);
		object.tint = new float[] { 1, 1, 1, 0 };
		particles.emitObject(HeadOrTail.HEAD.ordinal());
		particles.objects.get(0).location.set(100, 20, 3);
		final ClientBuffer buffer = this.model.viewer.buffer;
		buffer.reserve(3 * GeometryEmitterFuncs.BYTES_PER_OBJECT);
		for (final HeadShape shape : new HeadShape[] { HeadShape.of(HeadShape.Kind.PLANE, new float[][] { { 0, 1, 0 } },
				new float[][] { { 0, 0, -1 } }, null),
				HeadShape.of(HeadShape.Kind.CAPSULE, new float[][] { { 6, 0, 0 } }, null, null) }) {
			object.headShape = shape;
			object.blendSrc = GL20.GL_ONE;
			GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0);
			assertTrue(new Vector3(Arrays.copyOfRange(buffer.staging, 3, 6)).len() > 0);
			object.blendSrc = GL20.GL_SRC_ALPHA;
			GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0);
			for (int piece = 0; piece < GeometryEmitterFuncs.drawCount(particles); piece++) {
				final int at = piece * GeometryEmitterFuncs.FLOATS_PER_OBJECT;
				assertArrayEquals(new float[] { 100, 20, 3, 0, 0, 0, 0, 0, 0 },
						Arrays.copyOfRange(buffer.staging, at, at + 9));
			}
		}
	}

	/** Its middle reaches from one end of the axis to the other, where a square on its corner gives half of itself. */
	@Test
	void aCapsuleIsDrawnInThreePieces() {
		final ParticleEmitter2 particles = particles();
		particles.emitterObject.headOrTail = HeadOrTail.HEAD;
		particles.emitterObject.headShape = HeadShape.of(HeadShape.Kind.CAPSULE, new float[][] { { 6, 0, 0 } }, null,
				null);
		giveLook(particles);
		particles.emitObject(HeadOrTail.HEAD.ordinal());
		particles.objects.get(0).location.set(100, 20, 3);
		assertEquals(3, GeometryEmitterFuncs.drawCount(particles));
		final ClientBuffer buffer = this.model.viewer.buffer;
		buffer.reserve(3 * GeometryEmitterFuncs.BYTES_PER_OBJECT);
		GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0);
		final float[] across = Arrays.copyOfRange(buffer.staging, 3, 6);
		assertEquals(5, new com.badlogic.gdx.math.Vector3(across).len(), 1e-4f);
		assertArrayEquals(new float[] { 100, 20, 3 }, Arrays.copyOf(buffer.staging, 3));
		assertArrayEquals(new float[] { 3, 0, 0 }, Arrays.copyOfRange(buffer.staging, 6, 9), 1e-4f);
		for (int piece = 0; piece < 3; piece++) {
			final int at = piece * GeometryEmitterFuncs.FLOATS_PER_OBJECT;
			assertEquals(piece + 1, buffer.byteView
					.get((piece * GeometryEmitterFuncs.BYTES_PER_OBJECT) + GeometryEmitterFuncs.BYTE_OFFSET_LEFT_RIGHT_TOP));
			if (piece > 0) {
				assertEquals(piece == 1 ? 103 : 97, buffer.staging[at], 1e-4f);
				for (int i = 0; i < 3; i++) {
					assertEquals(across[i], buffer.staging[at + 3 + i] - buffer.staging[at + 6 + i], 1e-4f);
				}
			}
		}
	}

	private static final class RoundTexture extends RawOpenGLTextureResource {
		private final EmptyParts empty;

		private RoundTexture(final War3MapViewer viewer, final EmptyParts empty) {
			super(viewer, ".dds", null, "a.dds", null);
			this.empty = empty;
		}

		@Override
		public EmptyParts getEmptyParts() {
			return this.empty;
		}

		@Override
		protected void lateLoad() {
		}

		@Override
		protected void load(final java.io.InputStream src, final Object options) {
		}

		@Override
		protected void error(final Exception e) {
			throw new AssertionError(e);
		}
	}

	/** Only by the program of soft particles, and only where nothing of the picture changes. */
	@Test
	void theEmptyCornersOfSoftSmokeAreNotFilledIn() {
		final ParticleEmitter2 particles = particles();
		final ParticleEmitter2Object object = particles.emitterObject;
		object.headOrTail = HeadOrTail.HEAD;
		object.headShape = HeadShape.turned(new HeadTurn(0, 1, 0, 1, 0, 1));
		TestObjects.set(object, "emitterUsesMdlOrUnshaded", 1);
		object.blendSrc = GL20.GL_SRC_ALPHA;
		object.columns = 1;
		object.rows = 1;
		final int side = 64;
		final int[] pixels = new int[side * side];
		for (int y = 16; y < 48; y++) {
			for (int x = 16; x < 48; x++) {
				pixels[(y * side) + x] = -1;
			}
		}
		final MipLevels levels = MipLevels.ofPicture(new ArgbImage(side, side, pixels), 0);
		levels.findEmptyParts();
		object.internalTexture = new RoundTexture((War3MapViewer) this.model.viewer, levels.getEmptyParts());
		this.instance.scene.camera.rect.set(0, 0, 800, 600);
		this.instance.scene.setRenderScale(0.5f);
		giveLook(particles);
		final List<String> draws = new ArrayList<>();
		this.model.viewer.webGL.instancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
				draws.add(first + "+" + count);
			}
		};
		final ToldShader told = new ToldShader();
		final EmitterLocations soft = EmitterLocations.of(told);
		TestObjects.set(soft, "cut", 77);
		final Runnable draw = () -> GeometryEmitterFuncs.renderEmitter(particles, 1, this.model.viewer, told, soft);
		draw.run();
		assertEquals("[0.46875, 128.0, 200.0, 150.0]", told.values.get(77));
		TestObjects.set(object, "emitterUsesMdlOrUnshaded", 0);
		draw.run();
		TestObjects.set(object, "emitterUsesMdlOrUnshaded", 1);
		object.blendSrc = GL20.GL_ONE;
		draw.run();
		object.blendSrc = GL20.GL_SRC_ALPHA;
		object.headShape = HeadShape.of(HeadShape.Kind.CAPSULE, new float[][] { { 6, 0, 0 } }, null, null);
		draw.run();
		object.headShape = null;
		draw.run();
		object.headShape = HeadShape.turned(new HeadTurn(0, 1, 0, 1, 0, 1));
		TestObjects.set(soft, "cut", -1);
		draw.run();
		assertEquals(Arrays.asList("6+18", "0+6", "0+6", "0+6", "0+6", "0+6"), draws);
	}

	/** All particles of an emitter are in the space of one node, which is not read again for each of them. */
	@Test
	void theSpaceOfTheHeadsIsReadOnceForAll() {
		final ParticleEmitter2 particles = particles();
		particles.emitterObject.headOrTail = HeadOrTail.HEAD;
		particles.emitterObject.headShape = HeadShape.of(HeadShape.Kind.HALF_AXES, new float[][] { { 0, 1, 0 } },
				new float[][] { { 0, 0, 1 } }, null);
		giveLook(particles);
		for (int i = 0; i < 50; i++) {
			particles.emitObject(HeadOrTail.HEAD.ordinal());
		}
		final ClientBuffer buffer = this.model.viewer.buffer;
		buffer.reserve(particles.alive * GeometryEmitterFuncs.BYTES_PER_OBJECT);
		GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0);
		final float[] heads = Arrays.copyOf(buffer.staging, particles.alive * GeometryEmitterFuncs.FLOATS_PER_OBJECT);
		final float[] extras = (float[]) TestObjects.get(particles.node, "extras");
		final int turn = (int) TestObjects.get(particles.node, "extraBase");
		particles.objects = new ArrayList<Particle2>(particles.objects) {
			@Override
			public Particle2 get(final int index) {
				if (index == 1) {
					// a quarter turn, which only a second look at the node would see
					extras[turn] = extras[turn + 3] = (float) Math.sqrt(0.5);
				}
				return super.get(index);
			}
		};
		GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0);
		assertArrayEquals(heads, Arrays.copyOf(buffer.staging, heads.length));
	}

	@Test
	void headsWithAShapeOfTheirOwnAllocateNothing() {
		final ParticleEmitter2 particles = particles();
		particles.emitterObject.headOrTail = HeadOrTail.HEAD;
		giveLook(particles);
		for (int i = 0; i < 100; i++) {
			particles.emitObject(HeadOrTail.HEAD.ordinal());
		}
		final ClientBuffer buffer = this.model.viewer.buffer;
		buffer.reserve(particles.alive * GeometryEmitterFuncs.BYTES_PER_OBJECT * 3);
		final float[][] axis0 = { { 0, 1, 0 }, { 0, 2, 1 } };
		final float[][] axis1 = { { 0, 0, 1 } };
		final HeadTurn turn = new HeadTurn(0, 1, 0, 1, 0, 1);
		final HeadShape[] shapes = { HeadShape.turned(turn),
				HeadShape.of(HeadShape.Kind.HALF_AXES, axis0, axis1, null),
				HeadShape.of(HeadShape.Kind.SPHEROID, axis0, null, null),
				HeadShape.of(HeadShape.Kind.CAPSULE, axis0, null, null),
				HeadShape.of(HeadShape.Kind.PLANE, axis0, axis1, turn),
				HeadShape.scattered(HeadShape.Kind.CAPSULE, new AxisSpread(axis0, new ParticleLook.Course(
						new float[][] { { 1 } }, 1, 2))),
				HeadShape.chosen(HeadShape.Kind.PLANE, new float[][][] { axis0, axis1 }, new float[][][] { axis1, axis0 },
						turn),
				HeadShape.alongWay(HeadShape.Kind.AXIAL, new float[] { 0, 1 }) };
		for (final HeadShape shape : shapes) {
			particles.emitterObject.headShape = shape;
			assertEquals(0, AllocatedBytes.perRun(
					() -> GeometryEmitterFuncs.bindParticleEmitter2Buffer(particles, buffer, 0)), shape.getKind().name());
		}
	}

	/** The places of the dead are kept for the next ones; they are not drawn, and nothing is copied for them. */
	@Test
	void onlyTheLivingSplatsAreHandedToTheDriver() {
		final EventObjectSplEmitter blood = new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT));
		final EventObjectUbrEmitter crater = new EventObjectUbrEmitter(this.instance,
				eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT));
		hang(particles(), ribbon(), blood, crater);
		for (int i = 0; i < 100; i++) {
			blood.emitObject(0);
			crater.emitObject(0);
		}
		this.instance.scene.emitterObjectUpdater.update(1);
		assertEquals(0, blood.alive);
		crater.emitObject(0);
		blood.emitObject(0).vertices[0] = 77;
		crater.objects.get(0).vertices[0] = 88;
		assertEquals(2, drawAll());
		final ByteBuffer drawn = ByteBuffer.wrap(this.uploaded).order(ByteOrder.nativeOrder());
		assertEquals(2 * GeometryEmitterFuncs.BYTES_PER_OBJECT, this.uploaded.length);
		assertEquals(77, drawn.getFloat(0));
		assertEquals(88, drawn.getFloat(GeometryEmitterFuncs.BYTES_PER_OBJECT));
		assertEquals(0.5f, drawn.getFloat(GeometryEmitterFuncs.BYTE_OFFSET_HEALTH));
	}
}

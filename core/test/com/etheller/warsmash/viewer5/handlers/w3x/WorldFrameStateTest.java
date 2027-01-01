package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.CountingDrawing.Kind;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxEmitter;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.CliffMesh;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.IVec3;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.RenderCorners;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxRibbonEmitter;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/** What a frame of a fight asks the driver for that it was asked for already. */
class WorldFrameStateTest extends WorldFrameRig {
	static final String SHADOW = "shadow, start";
	static final String SOLID = "models, solid";
	static final String SEE_THROUGH = "models, see-through and particles";

	static CountingDrawing counted;
	private boolean forgetful;
	boolean hd;
	private Fire fire = Fire.OF_THE_RIG;
	private int kinds;
	/** Of the solid part the picture lies on the team colour. */
	private boolean painted;
	/** All are of one model, whose fire is out. */
	private boolean oneKind;
	private MdxModel only;

	private enum Fire {
		OF_THE_RIG, ADDS, MIXED
	}

	private static final class DrawnGround extends Terrain {
		private DrawnGround() throws Exception {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public void update(final float deltaTime) {
		}

		@Override
		public void renderGround(final DynamicShadowManager dynamicShadowManager) {
			counted.pass("terrain");
			super.renderGround(dynamicShadowManager);
		}

		@Override
		public void renderCliffs() {
			counted.pass("cliffs");
			super.renderCliffs();
		}

		@Override
		public void renderUberSplats(final boolean onTopLayer) {
			counted.pass("splats");
			super.renderUberSplats(onTopLayer);
			counted.pass(onTopLayer ? "end" : SOLID);
		}

		@Override
		public void renderWater(final DynamicShadowManager dynamicShadowManager) {
			counted.pass("water");
			super.renderWater(dynamicShadowManager);
			counted.pass(SEE_THROUGH);
		}
	}

	@Override
	NoDrawing driver() {
		return counted = this.forgetful ? new CountingDrawing() {
			@Override
			protected void drawn(final String call) {
				super.drawn(call);
				if (DrawState.isTracking()) {
					DrawState.begin();
				}
			}
		} : new CountingDrawing();
	}

	@Override
	Terrain ground() throws Exception {
		final DrawnGround ground = TestObjects.allocate(DrawnGround.class);
		final WebGL webGL = this.map.webGL;
		TestObjects.set(ground, "groundShader",
				webGL.createShaderProgram(TerrainShaders.Terrain.vert(), TerrainShaders.Terrain.frag));
		TestObjects.set(ground, "cliffShader",
				webGL.createShaderProgram(TerrainShaders.Cliffs.vert(), TerrainShaders.Cliffs.frag));
		TestObjects.set(ground, "waterShader",
				webGL.createShaderProgram(TerrainShaders.Water.vert(), TerrainShaders.Water.frag));
		TestObjects.set(ground, "groundTextures", new ArrayList<>());
		TestObjects.set(ground, "groundSlots", new int[64]);
		TestObjects.set(ground, "shownTiles", new int[4]);
		TestObjects.set(ground, "groundBanks", TestObjects.get(new Banks(), "banks"));
		final java.lang.reflect.Constructor<?> waves = Class
				.forName(Terrain.class.getPackage().getName() + ".WaterDetail").getDeclaredConstructor();
		waves.setAccessible(true);
		TestObjects.set(ground, "waterDetail", waves.newInstance());
		for (final String color : new String[] { "minShallowColorApplied", "maxShallowColorApplied", "minDeepColorApplied",
				"maxDeepColorApplied", "shaderMapBounds" }) {
			TestObjects.set(ground, color, new float[4]);
		}
		int name = 9000;
		for (final String picture : new String[] { "groundHeight", "groundCornerHeight", "groundTextureData", "shadowMap",
				"fogOfWarMap", "waterHeight", "waterExists", "waterTextureArray", "cliffTextureArray", "quadVertexBuffer",
				"quadIndexBuffer", "groundCornerHeightLinear" }) {
			TestObjects.set(ground, picture, name++);
		}
		final Corner[][] corners = new Corner[65][65];
		for (final Corner[] column : corners) {
			for (int i = 0; i < column.length; i++) {
				column[i] = TestObjects.allocate(Corner.class);
			}
		}
		TestObjects.set(ground, "corners", new RenderCorners(corners));
		final List<CliffMesh> meshes = new ArrayList<>();
		final List<IVec3> cliffs = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			final CliffMesh mesh = new CliffMesh("", null, Gdx.gl30);
			mesh.vertexBuffer = name++;
			mesh.uvBuffer = name++;
			mesh.normalBuffer = name++;
			mesh.indexBuffer = name++;
			mesh.instanceBuffer = name++;
			meshes.add(mesh);
			for (int k = 0; k < 10; k++) {
				// in the middle of the picture: the others are left out
				cliffs.add(new IVec3(20 + i, 30 + k, i));
			}
		}
		TestObjects.set(ground, "cliffMeshes", meshes);
		TestObjects.set(ground, "cliffs", cliffs);
		return ground;
	}

	/** The solid part of each model with the six pictures and the weights of an HD one. */
	@Override
	MdxModel build(final MdlxModel file) throws Exception {
		if (this.painted) {
			final MdlxTexture team = new MdlxTexture();
			team.setPath("");
			team.setReplaceableId(1);
			file.getTextures().add(team);
			final MdlxLayer color = new MdlxLayer();
			color.setFilterMode(MdlxLayer.FilterMode.NONE);
			color.setTextureId(1);
			final List<MdlxLayer> layers = file.getMaterials().get(0).getLayers();
			layers.get(0).setFilterMode(MdlxLayer.FilterMode.BLEND);
			layers.add(0, color);
		}
		if (this.oneKind) {
			if (this.only == null) {
				file.getParticleEmitters2().get(0).setEmissionRate(0);
				this.only = super.build(file);
			}
			return this.only;
		}
		if (this.fire != Fire.OF_THE_RIG) {
			light(file, this.kinds++);
		}
		if (this.hd) {
			file.version = 1000;
			final MdlxMaterial material = file.getMaterials().get(0);
			material.shader = "Shader_HD_DefaultUnit";
			while (material.getLayers().size() < 6) {
				material.getLayers().add(material.getLayers().get(0));
			}
			final MdlxGeoset geoset = file.getGeosets().get(0);
			geoset.tangents = new float[12];
			geoset.skin = new short[24];
		}
		return super.build(file);
	}

	/** Glows and fires that add their light; and in a mixed crowd some that do not, and trails, which leave values unset. */
	private void light(final MdlxModel file, final int kind) {
		final boolean mixed = this.fire == Fire.MIXED;
		final MdlxMaterial glow = file.getMaterials().get(1);
		glow.getLayers().get(0).setFilterMode(!mixed || ((kind % 7) != 0) ? MdlxLayer.FilterMode.ADDITIVE
				: kind == 0 ? MdlxLayer.FilterMode.MODULATE : MdlxLayer.FilterMode.BLEND);
		final MdlxParticleEmitter2 fire = file.getParticleEmitters2().get(0);
		fire.setFilterMode(!mixed || (kind != 5) ? MdlxParticleEmitter2.FilterMode.ADDITIVE
				: MdlxParticleEmitter2.FilterMode.BLEND);
		if (!mixed) {
			return;
		}
		// unshaded, and every other one without the fog
		fire.setFlags((kind % 2) == 0 ? 0x8000 : 0x48000);
		if ((kind % 9) == 3) {
			// so that the trail comes after the fire of another
			fire.setEmissionRate(0);
			final MdlxMaterial trace = new MdlxMaterial();
			final MdlxLayer layer = new MdlxLayer();
			layer.setFilterMode((kind % 2) == 0 ? MdlxLayer.FilterMode.ADDITIVE : MdlxLayer.FilterMode.BLEND);
			layer.setTextureId(0);
			trace.getLayers().add(layer);
			final MdlxRibbonEmitter trail = new MdlxRibbonEmitter();
			trail.setName("Trail");
			trail.setObjectId(2);
			trail.setHeightAbove(20);
			trail.setAlpha(1);
			trail.setLifeSpan(0.5f);
			trail.setEmissionRate(20);
			trail.setRows(1);
			trail.setColumns(1);
			trail.setMaterialId(file.getMaterials().size());
			file.getMaterials().add(trace);
			file.getRibbonEmitters().add(trail);
			file.getPivotPoints().add(new float[3]);
		}
	}

	private static final class Banks {
		private final Object banks;

		private Banks() throws Exception {
			final java.lang.reflect.Constructor<?> constructor = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.environment.GroundBanks").getDeclaredConstructor();
			constructor.setAccessible(true);
			this.banks = constructor.newInstance();
		}
	}

	/** A texture of its own for each model, which the files of the rig do not have. */
	static final class Picture extends Texture {
		private final int handle = Gdx.gl.glGenTexture();

		Picture(final ModelViewer viewer) {
			super(viewer, ".blp", null, null, null);
		}

		@Override
		public void bind(final int unit) {
			this.viewer.webGL.bindTexture(this, unit);
		}

		@Override
		public void internalBind() {
			Gdx.gl.glBindTexture(getGlTarget(), this.handle);
		}

		@Override
		public int getWidth() {
			return 1;
		}

		@Override
		public int getHeight() {
			return 1;
		}

		@Override
		public int getGlTarget() {
			return GL20.GL_TEXTURE_2D;
		}

		@Override
		public int getGlHandle() {
			return this.handle;
		}

		@Override
		public void setWrapS(final boolean wrapS) {
		}

		@Override
		public void setWrapT(final boolean wrapT) {
		}

		@Override
		protected void lateLoad() {
		}

		@Override
		protected void load(final java.io.InputStream src, final Object options) {
		}

		@Override
		protected void error(final Exception e) {
		}
	}

	void paint() {
		final Set<MdxModel> painted = new HashSet<>();
		for (final ModelInstance instance : this.map.worldScene.instances) {
			final MdxModel model = (MdxModel) instance.model;
			if (painted.add(model)) {
				final Picture picture = new Picture(this.map);
				model.getTextures().set(0, picture);
				for (final ParticleEmitter2Object fire : model.particleEmitters2) {
					TestObjects.set(fire, "internalTexture", picture);
				}
			}
		}
	}

	/** The first frame puts everything into the scene. */
	private void shadeAndPaint() {
		frame();
		paint();
		this.map.getDynamicShadowManager().setModelShadows(true);
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).groundShadow = true;
		}
		for (int i = 0; i < 100; i++) {
			frame();
		}
		counted.forgetCounts();
		counted.pass(SHADOW);
	}

	static void print() {
		final StringBuilder head = new StringBuilder("BENCH pass");
		for (final Kind kind : Kind.values()) {
			head.append(" | ").append(kind);
		}
		System.out.println(head + " | bytes");
		for (final Map.Entry<String, CountingDrawing.Pass> entry : counted.passes.entrySet()) {
			final StringBuilder line = new StringBuilder("BENCH " + entry.getKey());
			for (final Kind kind : Kind.values()) {
				line.append(" | ").append(entry.getValue().calls(kind)).append(" (").append(entry.getValue().again(kind))
						.append(")");
			}
			System.out.println(line + " | " + entry.getValue().uploadedBytes);
		}
	}

	static int sum(final Kind kind, final boolean onlyAgain, final String... names) {
		int sum = 0;
		for (final String name : names) {
			final CountingDrawing.Pass pass = counted.passes.get(name);
			sum += onlyAgain ? pass.again(kind) : pass.calls(kind);
		}
		return sum;
	}

	@Test
	void aHoleTileThatComesInLaterBringsItsGroundShader() throws Exception {
		final Terrain ground = this.map.terrain;
		final Object plain = TestObjects.get(ground, "groundShader");
		final Map<String, Integer> tiles = new HashMap<>();
		tiles.put("Ldrt", 0);
		TestObjects.set(ground, "groundTextureToId", tiles);
		TestObjects.set(ground, "groundShaderBanks", 3);
		final Method find = Terrain.class.getDeclaredMethod("findHoleImage");
		find.setAccessible(true);
		find.invoke(ground);
		assertSame(plain, TestObjects.get(ground, "groundShader"));
		assertEquals(3, TestObjects.get(ground, "groundShaderBanks"));
		tiles.put("Maph", 1);
		find.invoke(ground);
		final Object withHoles = TestObjects.get(ground, "groundShader");
		assertNotSame(plain, withHoles);
		assertEquals(0, TestObjects.get(ground, "groundShaderBanks"), "a new shader has none of its samplers set");
		find.invoke(ground);
		assertSame(withHoles, TestObjects.get(ground, "groundShader"));
	}

	@Test
	void theModelsBindNothingThatIsBound() {
		shadeAndPaint();
		frame();
		print();
		final String[] models = { SHADOW, SOLID, SEE_THROUGH };
		assertTrue(sum(Kind.DRAW, false, SEE_THROUGH) >= 1000);
		// the few that are left are the first of each pass, where nothing is known of what was before
		for (final Kind kind : new Kind[] { Kind.TEXTURE, Kind.BUFFER, Kind.ATTRIBUTE, Kind.UNIFORM }) {
			assertTrue(sum(kind, true, models) <= 10, () -> kind + " set again " + sum(kind, true, models));
		}
		assertTrue(sum(Kind.TEXTURE_UNIT, false, models) <= 20);
	}

	/** The fires between the models have their arrays in an object of their own. */
	@Test
	void theArraysAreNotSetUpAnewForEachFire() {
		shadeAndPaint();
		frame();
		assertTrue(sum(Kind.DRAW, false, SEE_THROUGH) >= 1000);
		assertEquals(0, sum(Kind.DIVISOR, false, SEE_THROUGH));
		// the blending and the depth mask change with each, the enabled arrays do not
		assertTrue(sum(Kind.SWITCH, false, SEE_THROUGH) <= 1100, () -> sum(Kind.SWITCH, false, SEE_THROUGH) + " switches");
	}

	/** A shadow is as dark where a mesh covers it twice, and a solid part casts the same in every team colour. */
	@Test
	void whatIsPaintedOnASolidPartCastsNoShadowOfItsOwn() throws Exception {
		this.painted = true;
		fightAgain();
		shadeAndPaint();
		final Picture[] teams = { new Picture(this.map), new Picture(this.map), new Picture(this.map) };
		int i = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			final MdxComplexInstance model = (MdxComplexInstance) instance;
			model.replaceableTextures = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
			model.replaceableTextures[1] = teams[i++ % 3];
		}
		frame();
		counted.forgetCounts();
		counted.pass(SHADOW);
		counted.draws = new ArrayList<>();
		frame();
		assertEquals(4, sum(Kind.DRAW, false, SHADOW), "the solid part and the see-through one of missiles and effects");
		final long all = counted.draws.stream().filter(draw -> draw.startsWith(SHADOW)).count();
		assertEquals(all / 2, cutOut(), "of each its see-through part");
		// where the team colour is not shown the paint is all there is to cast
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).layerAlphas[0] = 0;
		}
		counted.pass(SHADOW);
		counted.draws = new ArrayList<>();
		frame();
		assertEquals(all, cutOut());
	}

	private static long cutOut() {
		return counted.draws.stream().filter(draw -> draw.startsWith(SHADOW) && draw.contains("uniform u_cutout=1")).count();
	}

	/** Of neighbours of one kind that differ only in a picture each is a draw, from the arrays that are bound. */
	@Test
	void neighboursOfOneKindDoNotBindTheirArraysAgain() throws Exception {
		this.oneKind = true;
		fightAgain();
		shadeAndPaint();
		final Picture other = new Picture(this.map);
		int i = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			if ((i++ % 2) == 0) {
				instance.textureMapper = new TextureMapper(instance.model,
						Collections.singletonMap(((MdxModel) instance.model).getTextures().get(0), other));
			}
		}
		frame();
		counted.forgetCounts();
		counted.pass(SHADOW);
		frame();
		assertTrue(sum(Kind.DRAW, false, SEE_THROUGH) >= 400, () -> sum(Kind.DRAW, false, SEE_THROUGH) + " draws");
		assertEquals(0, sum(Kind.VERTEX_ARRAYS, true, SEE_THROUGH));
		assertTrue(sum(Kind.VERTEX_ARRAYS, false, SEE_THROUGH) <= 10,
				() -> sum(Kind.VERTEX_ARRAYS, false, SEE_THROUGH) + " binds");
	}

	/** Each kind of glow or fire that adds its light is one draw, wherever its models stand among the others. */
	@Test
	void lightThatIsAddedIsOneDrawOfEachKind() throws Exception {
		this.fire = Fire.ADDS;
		fightAgain();
		shadeAndPaint();
		int i = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).setVertexColor(new float[] { 1, (i++ % 7) / 7f, 1, 1 });
		}
		frame();
		counted.forgetCounts();
		counted.pass(SHADOW);
		frame();
		print();
		// 14 kinds of models, each with a glow and a fire
		assertEquals(28, sum(Kind.DRAW, false, SEE_THROUGH));
		assertTrue(sum(Kind.PROGRAM, false, SEE_THROUGH) <= 3, () -> sum(Kind.PROGRAM, false, SEE_THROUGH) + " programs");
		assertTrue(sum(Kind.VERTEX_ARRAYS, false, SEE_THROUGH) <= 17);
		assertTrue(sum(Kind.ATTRIBUTE, false, SEE_THROUGH) <= 14 * (2 + 6),
				() -> sum(Kind.ATTRIBUTE, false, SEE_THROUGH) + " attributes");
		assertTrue(sum(Kind.BUFFER, false, SEE_THROUGH) <= 4, () -> sum(Kind.BUFFER, false, SEE_THROUGH) + " buffers");
		assertTrue(sum(Kind.UNIFORM, false, SEE_THROUGH) <= 60, () -> sum(Kind.UNIFORM, false, SEE_THROUGH) + " uniforms");
	}

	/** Where each blends over the one before, every draw stays, but asks for little. */
	@Test
	void whatIsBlendedInItsOrderKeepsItsStateFromDrawToDraw() {
		shadeAndPaint();
		frame();
		print();
		assertEquals(1000, sum(Kind.DRAW, false, SEE_THROUGH));
		assertTrue(sum(Kind.ATTRIBUTE, false, SEE_THROUGH) <= 500 * (2 + 6),
				() -> sum(Kind.ATTRIBUTE, false, SEE_THROUGH) + " attributes");
		assertTrue(sum(Kind.BUFFER, false, SEE_THROUGH) <= 4, () -> sum(Kind.BUFFER, false, SEE_THROUGH) + " buffers");
		assertTrue(sum(Kind.UNIFORM, false, SEE_THROUGH) <= 40, () -> sum(Kind.UNIFORM, false, SEE_THROUGH) + " uniforms");
	}

	/** The draws of the see-through parts, of the world as it stands now; light that is added in one order. */
	List<String> seeThroughDraws(final boolean inParts) {
		TestObjects.set(TestObjects.get(this.map, "mdxHandler"), "instancedUnsupported", !inParts);
		// what the frame before left to the first trail is the same
		this.map.render();
		counted.draws = new ArrayList<>();
		this.map.render();
		final List<String> draws = new ArrayList<>();
		for (final String draw : counted.draws) {
			if (draw.startsWith(SEE_THROUGH)) {
				draws.add(draw);
			}
		}
		int from = 0;
		for (int i = 0; i <= draws.size(); i++) {
			if ((i == draws.size()) || !draws.get(i).contains("blend=" + GL20.GL_SRC_ALPHA + " " + GL20.GL_ONE + ",")
					|| !draws.get(i).contains("depth mask=false")) {
				Collections.sort(draws.subList(from, i));
				from = i + 1;
			}
		}
		return draws;
	}

	private void assertSeeThroughAsAlone() throws Exception {
		this.fire = Fire.MIXED;
		fightAgain();
		shadeAndPaint();
		int i = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).setVertexColor(new float[] { 1, (i % 7) / 7f, 0.25f, (i % 11) == 0 ? 0.5f : 1 });
			i++;
		}
		// seen aslant the kinds of models take turns from the farthest to the nearest
		this.map.worldScene.camera.moveToAndFace(new Vector3(0, -2000, 2500), new Vector3(), new Vector3(0, 0, 1));
		for (int k = 0; k < 40; k++) {
			frame();
		}
		counted.forgetCounts();
		final List<String> inParts = seeThroughDraws(true);
		final int calls = sum(Kind.DRAW, false, SEE_THROUGH);
		counted.forgetCounts();
		final List<String> alone = seeThroughDraws(false);
		assertTrue(alone.size() > 1500, alone.size() + " parts and particles");
		assertTrue(alone.stream().filter(draw -> draw.contains("uniform u_emitter=1.0")).count() > 100, "trails");
		final int callsAlone = sum(Kind.DRAW, false, SEE_THROUGH);
		assertTrue(calls < callsAlone, calls + " draws of " + callsAlone);
		assertEquals(alone.size(), inParts.size());
		for (int k = 0; k < alone.size(); k++) {
			assertEquals(alone.get(k), inParts.get(k));
		}
	}

	/** What blends is joined with the one directly before it, and never with one before that. */
	@Test
	void onlyNeighboursThatLookAlikeAreBlendedInOneDraw() throws Exception {
		this.fire = Fire.MIXED;
		fightAgain();
		shadeAndPaint();
		final List<ModelInstance> instances = this.map.worldScene.instances;
		final MdxModel blended = (MdxModel) instances.stream().map(instance -> instance.model)
				.filter(model -> ((MdxModel) model).batches.get(1).layer.blendDst == GL20.GL_ONE_MINUS_SRC_ALPHA).findFirst()
				.get();
		instances.removeIf(instance -> instance.model != blended);
		assertTrue(instances.size() >= 20);
		int looks = 0;
		for (int i = 0; i < instances.size(); i++) {
			final MdxComplexInstance instance = (MdxComplexInstance) instances.get(i);
			// one, one, another, one, one, another
			// those at rest share theirs
			final float[][] places = instance.uvAnims.clone();
			places[blended.batches.get(1).layer.index] = new float[] { (i % 3) == 2 ? 0.5f : 0, 0, 0, 1, 1, 1 };
			TestObjects.set(instance, "uvAnims", places);
			looks += (i == 0) || ((i % 3) != 1) ? 1 : 0;
			((MdxEmitter<?, ?, ?>) instance.nodes[blended.particleEmitters2.get(0).index].object).alive = 0;
		}
		final List<String> inParts = seeThroughDraws(true);
		counted.forgetCounts();
		counted.pass(SEE_THROUGH);
		TestObjects.set(TestObjects.get(this.map, "mdxHandler"), "instancedUnsupported", false);
		this.map.render();
		assertEquals(looks, sum(Kind.DRAW, false, SEE_THROUGH));
		assertEquals(seeThroughDraws(false), inParts);
	}

	/** In the same order, with the same colours, textures, fog and particles as if nothing was put together. */
	@Test
	void seeThroughPartsAreDrawnAsEachAlone() throws Exception {
		assertSeeThroughAsAlone();
	}

	@Test
	void seeThroughPartsInHdAreDrawnAsEachAlone() throws Exception {
		this.hd = true;
		assertSeeThroughAsAlone();
	}

	/** Hundreds of effects are in a fight, and the layers of each were asked twice whether they are shown. */
	@Test
	void eachSeeThroughPartIsAskedOnceWhetherItIsShown() {
		shadeAndPaint();
		final int[] asked = new int[1];
		final Set<MdxModel> models = new HashSet<>();
		int parts = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			final MdxModel model = (MdxModel) instance.model;
			final Object order = TestObjects.get(model, "depthOrder");
			if (order == null) {
				continue;
			}
			for (final int node : (int[]) TestObjects.get(order, "nodeIndices")) {
				parts += node < 0 ? 1 : 0;
			}
			if (models.add(model)) {
				TestObjects.set(model, "batches", new ArrayList<Object>((List<?>) TestObjects.get(model, "batches")) {
					private static final long serialVersionUID = 1L;

					@Override
					public Object get(final int index) {
						boolean shown = false;
						for (final StackTraceElement line : new Throwable().getStackTrace()) {
							shown |= line.getMethodName().equals("isShown");
							asked[0] += shown && line.getMethodName().equals("putDownSeeThrough") ? 1 : 0;
						}
						return super.get(index);
					}
				});
			}
		}
		frame();
		assertTrue(parts > 100, parts + " parts");
		assertEquals(parts, asked[0]);
	}

	@Test
	void theArraysOfThePartsGoWithTheirModel() {
		shadeAndPaint();
		final MdxModel model = (MdxModel) this.map.worldScene.instances.get(0).model;
		final int before = counted.deletedVertexArrays;
		model.dispose();
		assertEquals(before + 1, counted.deletedVertexArrays);
	}

	/** The places of a particle are read together, not each on its own. */
	@Test
	void theParticlesOfAModelAskForSixAttributes() {
		shadeAndPaint();
		frame();
		print();
		assertTrue(sum(Kind.ATTRIBUTE, false, SEE_THROUGH) < 5000,
				() -> sum(Kind.ATTRIBUTE, false, SEE_THROUGH) + " attributes");
	}

	@Test
	void theParticlesOfAllModelsAreUploadedTogether() {
		shadeAndPaint();
		frame();
		assertTrue(counted.passes.get(SEE_THROUGH).uploadedBytes > 100000);
		assertTrue(sum(Kind.UPLOAD, false, SEE_THROUGH) <= 2, () -> sum(Kind.UPLOAD, false, SEE_THROUGH) + " uploads");
	}

	@Test
	void theArraysOfTheCliffsAreSetUpOnce() {
		shadeAndPaint();
		frame();
		assertEquals(20, sum(Kind.DRAW, false, "cliffs"));
		assertEquals(0, sum(Kind.ATTRIBUTE, false, "cliffs"));
		assertEquals(0, sum(Kind.DIVISOR, false, "cliffs"));
		assertEquals(0, sum(Kind.BUFFER, false, "cliffs"));
	}

	@Test
	void cliffsOutOfThePictureAreNotDrawn() {
		shadeAndPaint();
		this.map.worldScene.camera.ortho(2000, 4000, 1000, 3000, -3000, 3000);
		frame();
		assertEquals(0, sum(Kind.DRAW, false, "cliffs"));
	}

	/** The screens and the launcher each have one of their own, which nobody tells the viewer. */
	@Test
	void theVertexArrayObjectOfTheScreenIsBoundAgain() {
		shadeAndPaint();
		for (final int screen : new int[] { 77, 78 }) {
			Gdx.gl30.glBindVertexArray(screen);
			frame();
			assertEquals(screen, counted.vertexArrays());
			assertTrue(sum(Kind.VERTEX_ARRAYS, false, SEE_THROUGH) >= 1000);
		}
	}

	private void fightAgain() throws Exception {
		restore();
		this.units.clear();
		this.missiles.clear();
		startAgain();
		aFight();
	}

	/** A map may bring HD models of its own to Classic graphics. */
	@Test
	void noFrameWaitsForTheProgramsOfAMapsOwnHdModels() throws Exception {
		for (final boolean receive : new boolean[] { false, true }) {
			for (final boolean own : new boolean[] { false, true }) {
				this.hd = own;
				fightAgain();
				this.map.getDynamicShadowManager().setReceiveShadows(receive);
				this.map.getDynamicShadowManager().setModelShadows(true);
				final int loaded = this.map.webGL.shaderPrograms.size();
				this.map.prepareModelShaders();
				final int prepared = this.map.webGL.shaderPrograms.size();
				shadeAndPaint();
				assertEquals(prepared, this.map.webGL.shaderPrograms.size());
				// who has no such model does not wait for them
				assertEquals(own, ((MdxHandler) TestObjects.get(this.map, "mdxHandler")).hasHdModel());
				assertTrue(prepared > loaded);
			}
		}
	}

	/** An HD model does not turn the blending on for its layers, of which each sets what it needs. */
	@Test
	void solidModelsInHdDoNotSwitchTheBlending() throws Exception {
		this.hd = true;
		fightAgain();
		shadeAndPaint();
		frame();
		assertTrue(sum(Kind.DRAW, false, SOLID) >= 14);
		assertTrue(sum(Kind.SWITCH, false, SOLID) <= 20, () -> sum(Kind.SWITCH, false, SOLID) + " switches");
	}

	/** 500 models of 14 kinds in the world, of which 160 cast a shadow. */
	@Test
	void modelsThatLookAlikeAreOneDraw() {
		shadeAndPaint();
		frame();
		print();
		assertTrue(sum(Kind.DRAW, false, SOLID) <= 50, () -> sum(Kind.DRAW, false, SOLID) + " draws");
		assertTrue(sum(Kind.DRAW, false, SHADOW) <= 28, () -> sum(Kind.DRAW, false, SHADOW) + " draws");
		assertTrue(sum(Kind.UNIFORM, false, SHADOW, SOLID) <= 60, () -> sum(Kind.UNIFORM, false, SHADOW, SOLID) + " uniforms");
		assertTrue(sum(Kind.ATTRIBUTE, false, SHADOW, SOLID) <= 300,
				() -> sum(Kind.ATTRIBUTE, false, SHADOW, SOLID) + " attributes");
		assertEquals(2, sum(Kind.UPLOAD, false, SHADOW, SOLID));
	}

	private static final String BONE_BASE = "uniform u_boneBase=";

	/** The draws of the solid parts of the models, of the world as it stands now. */
	List<String> solidDraws(final boolean together) {
		TestObjects.set(TestObjects.get(this.map, "mdxHandler"), "instancedUnsupported", !together);
		counted.draws = new ArrayList<>();
		this.map.render();
		final List<String> solid = new ArrayList<>();
		for (final String draw : counted.draws) {
			if (draw.startsWith(SOLID)) {
				solid.add(draw);
			}
		}
		return solid;
	}

	/** Units of other colours and some that fade, whose place among the others shows. */
	private void assertDrawnAsAlone() {
		shadeAndPaint();
		int i = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			if ((i % 5) == 1) {
				((MdxComplexInstance) instance).setVertexColor(new float[] { 1, 0.5f, 0.25f, 1 });
			}
			if ((i % 100) == 2) {
				((MdxComplexInstance) instance).setVertexColor(new float[] { 1, 1, 1, 0.5f });
			}
			i++;
		}
		frame();
		// the matrices of what moves lie elsewhere in each frame, so both are drawn from one
		counted.forgetCounts();
		final List<String> together = solidDraws(true);
		assertTrue(sum(Kind.DRAW, false, SOLID) <= 170, () -> sum(Kind.DRAW, false, SOLID) + " draws");
		final List<String> alone = solidDraws(false);
		assertTrue(alone.size() >= 500, alone.size() + " draws");
		assertEquals(alone.size(), together.size());
		final String blends = "enabled " + GL20.GL_BLEND + "=true";
		int from = 0;
		int faded = 0;
		for (int at = 0; at <= alone.size(); at++) {
			if ((at < alone.size()) && !alone.get(at).contains(blends)) {
				continue;
			}
			Collections.sort(alone.subList(from, at));
			Collections.sort(together.subList(from, at));
			assertEquals(alone.subList(from, at), together.subList(from, at));
			if (at < alone.size()) {
				assertEquals(alone.get(at), together.get(at));
				faded++;
			}
			from = at + 1;
		}
		assertTrue(faded >= 5, faded + " fade");
	}

	/** Each model with its own bones, colour and textures, and before and after what fades as if none was put together. */
	@Test
	void modelsDrawnTogetherAreDrawnAsEachAlone() {
		assertDrawnAsAlone();
	}

	private static float boneBase(final ModelInstance instance) {
		return (Integer) TestObjects.get(instance, "packedBase");
	}

	/** Of two surfaces in one place the one drawn last shows: an effect on a unit, pictures laid over each other. */
	@Test
	void modelsInOnePlaceAreDrawnInTheirOrder() {
		shadeAndPaint();
		// seen aslant the kinds of models take turns from the farthest to the nearest
		this.map.worldScene.camera.moveToAndFace(new Vector3(0, -2000, 2500), new Vector3(), new Vector3(0, 0, 1));
		// the units stand by their effects again, as at the start of the fight
		startAgain();
		frame();
		// a look that comes only after the first effect was drawn
		final List<ModelInstance> instances = this.map.worldScene.instances;
		for (int i = instances.size() / 2; i < instances.size(); i++) {
			((MdxComplexInstance) instances.get(i)).setVertexColor(new float[] { 1, 0.5f, (i % 3) * 0.25f, 1 });
		}
		frame();
		counted.forgetCounts();
		final List<String> draws = solidDraws(true);
		draws.removeIf(draw -> !draw.contains(BONE_BASE));
		assertTrue(sum(Kind.DRAW, false, SOLID) <= 200, () -> sum(Kind.DRAW, false, SOLID) + " draws");
		final Map<Float, int[]> drawn = new HashMap<>();
		for (int i = 0; i < draws.size(); i++) {
			final String draw = draws.get(i);
			final int at = draw.indexOf(BONE_BASE) + BONE_BASE.length();
			final int[] place = drawn.computeIfAbsent(Float.valueOf(draw.substring(at).split("[,}]")[0]),
					base -> new int[] { Integer.MAX_VALUE, 0 });
			place[0] = Math.min(place[0], i);
			place[1] = Math.max(place[1], i);
		}
		int pairs = 0;
		int wrong = 0;
		for (int i = 0; i < instances.size(); i++) {
			for (int k = i + 1; k < instances.size(); k++) {
				if (instances.get(i).worldLocation.dst(instances.get(k).worldLocation) < 50) {
					final int[] before = drawn.get(boneBase(instances.get(i)));
					final int[] after = drawn.get(boneBase(instances.get(k)));
					if (before[1] >= after[0]) {
						wrong++;
					}
					pairs++;
				}
			}
		}
		assertTrue(pairs >= 20, pairs + " pairs");
		assertEquals(0, wrong, "of " + pairs);
	}

	@Test
	void modelsInHdDrawnTogetherAreDrawnAsEachAlone() throws Exception {
		this.hd = true;
		fightAgain();
		assertDrawnAsAlone();
	}

	private List<String> drawsOfAFrame() {
		shadeAndPaint();
		counted.draws = new ArrayList<>();
		frame();
		return counted.draws;
	}

	/** The state at each draw is the one there is when every draw sets all of its own. */
	@Test
	void everyDrawIsMadeWithTheSameState() throws Exception {
		final List<String> draws = drawsOfAFrame();
		this.forgetful = true;
		fightAgain();
		final List<String> alone = drawsOfAFrame();
		assertTrue(draws.size() > 1800);
		assertEquals(alone.size(), draws.size());
		for (int i = 0; i < draws.size(); i++) {
			assertEquals(alone.get(i), draws.get(i));
		}
	}

	/** The next frame may have another fog than the one the programs still hold. */
	@Test
	void theModelsOfTheNextFrameAreInItsFog() {
		drawsOfAFrame();
		this.map.worldScene.fogSettings.end = 4321;
		counted.draws.clear();
		counted.forgetCounts();
		frame();
		final int modelDraws = counted.passes.get(SOLID).calls(Kind.DRAW) + counted.passes.get(SEE_THROUGH).calls(Kind.DRAW);
		assertTrue(modelDraws > 500, modelDraws + " draws");
		assertTrue(counted.draws.stream().filter(draw -> draw.contains("4321.0")).count() >= modelDraws);
	}

	/** The shader knows eleven banks of ground images, and all of them need an array, also where the map has fewer. */
	@Test
	void theGroundBindsTheBanksTheMapHas() {
		shadeAndPaint();
		final Object banks = TestObjects.get(this.map.terrain, "groundBanks");
		final int program = (Integer) TestObjects.get(TestObjects.get(this.map.terrain, "groundShader"), "program");
		for (int count = 1; count <= 3; count++) {
			frame();
			counted.forgetCounts();
			frame();
			assertEquals(6 + count, sum(Kind.TEXTURE, false, "terrain"));
			for (int bank = 0; bank < 11; bank++) {
				final int unit = counted.unitOf(program, "groundBank" + bank);
				assertEquals(3 + Math.min(bank, count - 1), unit);
				assertTrue(counted.isBound(unit, GL30.GL_TEXTURE_2D_ARRAY));
			}
			for (int slot = 0; slot < 6; slot++) {
				TestObjects.call(banks, "allocateSlot", new Class<?>[0]);
			}
			if (count == 1) {
				TestObjects.call(banks, "allocateSlot", new Class<?>[0]);
			}
		}
	}

	@Test
	void nothingIsMadeReadyForNoCliffsAndNoSplats() {
		((List<?>) TestObjects.get(this.map.terrain, "cliffs")).clear();
		((List<?>) TestObjects.get(this.map.terrain, "uberSplatModelsList")).clear();
		frame();
		counted.forgetCounts();
		frame();
		for (final Kind kind : new Kind[] { Kind.PROGRAM, Kind.TEXTURE, Kind.UNIFORM, Kind.BUFFER }) {
			assertEquals(0, sum(kind, false, "cliffs", "splats"), kind.toString());
		}
	}
}

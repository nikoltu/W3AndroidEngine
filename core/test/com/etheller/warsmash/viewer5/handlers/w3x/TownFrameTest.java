package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.CountingDrawing.Kind;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.handlers.mdx.Batch;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer.FilterMode;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/** What a frame of a town of 300 units and buildings of four players in the classic look asks the driver for. */
class TownFrameTest extends WorldFrameRig {
	private static final int KINDS = 12;
	/** The first of the kinds that are buildings. */
	private static final int BUILDINGS = 5;
	private static final int HERO = 4;
	private static final int SKIN = 0;
	private static final int TEAM_COLOR = 1;
	private static final int TEAM_GLOW = 2;

	private final WorldFrameStateTest rig = new WorldFrameStateTest();
	private int kinds;

	@Override
	NoDrawing driver() {
		return this.rig.driver();
	}

	@Override
	Terrain ground() throws Exception {
		this.rig.map = this.map;
		return this.rig.ground();
	}

	@Override
	boolean walks(final int index) {
		return !this.map.isGamePaused() && ((index % KINDS) < BUILDINGS);
	}

	/** The team colour under a skin with holes, a part of the skin alone, a glow and a chimney. */
	@Override
	MdxModel build(final MdlxModel file) throws Exception {
		final int kind = this.kinds++;
		final MdlxGeoset mesh = file.getGeosets().get(0);
		final MdlxParticleEmitter2 smoke = file.getParticleEmitters2().get(0);
		file.getGeosets().clear();
		file.getMaterials().clear();
		for (int replaceable = TEAM_COLOR; replaceable <= TEAM_GLOW; replaceable++) {
			final MdlxTexture texture = new MdlxTexture();
			texture.setPath("");
			texture.setReplaceableId(replaceable);
			file.getTextures().add(texture);
		}
		final float size = kind < BUILDINGS ? 50 : 100;
		file.getExtent().setMin(new float[] { -size, -size, 0 });
		file.getExtent().setMax(new float[] { size, size, size * 2 });
		file.getExtent().setBoundsRadius(size);
		part(file, mesh, layer(FilterMode.NONE, TEAM_COLOR), layer(FilterMode.BLEND, SKIN));
		part(file, mesh, layer((kind % 2) == 0 ? FilterMode.NONE : FilterMode.TRANSPARENT, SKIN));
		if (kind == HERO) {
			part(file, mesh, layer(FilterMode.ADDITIVE, TEAM_GLOW));
		}
		if (kind >= BUILDINGS) {
			part(file, mesh, layer(FilterMode.NONE, TEAM_COLOR), layer(FilterMode.BLEND, SKIN));
			if ((kind % 4) == 2) {
				part(file, mesh, layer(FilterMode.ADDITIVE, SKIN));
			}
		}
		if ((kind == BUILDINGS) || (kind == (BUILDINGS + 3))) {
			smoke.setFilterMode(MdlxParticleEmitter2.FilterMode.BLEND);
		}
		else {
			smoke.setEmissionRate(0);
		}
		return super.build(file);
	}

	private static MdlxLayer layer(final FilterMode mode, final int texture) {
		final MdlxLayer layer = new MdlxLayer();
		layer.setFilterMode(mode);
		layer.setTextureId(texture);
		return layer;
	}

	private static void part(final MdlxModel file, final MdlxGeoset mesh, final MdlxLayer... layers) {
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.setVertices(mesh.getVertices());
		geoset.setNormals(mesh.getNormals());
		geoset.setFaces(mesh.getFaces());
		geoset.setFaceTypeGroups(mesh.getFaceTypeGroups());
		geoset.setFaceGroups(mesh.getFaceGroups());
		geoset.setVertexGroups(mesh.getVertexGroups());
		geoset.setMatrixGroups(mesh.getMatrixGroups());
		geoset.setMatrixIndices(mesh.getMatrixIndices());
		geoset.setUvSets(mesh.getUvSets());
		geoset.setMaterialId(file.getMaterials().size());
		file.getGeosets().add(geoset);
		final MdlxMaterial material = new MdlxMaterial();
		for (final MdlxLayer layer : layers) {
			material.getLayers().add(layer);
		}
		file.getMaterials().add(material);
	}

	/** Seen as in a game, the four towns side by side. */
	private void settle() {
		for (int i = 0; i < UNITS; i++) {
			if (!walks(i)) {
				this.map.terrain.addUberSplat("splat" + (i % 3) + ".blp", this.units.get(i).getX(), this.units.get(i).getY(),
						1, 150, false, false, false, false);
			}
		}
		frame();
		this.map.projectiles.clear();
		this.map.textTags.clear();
		final Texture[][] teams = new Texture[4][WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
		for (final Texture[] team : teams) {
			team[TEAM_COLOR] = new WorldFrameStateTest.Picture(this.map);
			team[TEAM_GLOW] = new WorldFrameStateTest.Picture(this.map);
		}
		final Map<MdxModel, Texture> skins = new HashMap<>();
		for (final ModelInstance instance : new ArrayList<>(this.map.worldScene.instances)) {
			if (!isOfAUnit(instance)) {
				instance.detach();
			}
		}
		for (final RenderUnit unit : this.map.units) {
			final MdxComplexInstance instance = (MdxComplexInstance) unit.instance;
			final MdxModel model = (MdxModel) instance.model;
			if (!skins.containsKey(model)) {
				final Texture skin = new WorldFrameStateTest.Picture(this.map);
				skins.put(model, skin);
				model.getTextures().set(SKIN, skin);
				for (final ParticleEmitter2Object smoke : model.particleEmitters2) {
					TestObjects.set(smoke, "internalTexture", skin);
				}
			}
			final int team = (instance.worldLocation.x < 0 ? 0 : 1) + (instance.worldLocation.y < 0 ? 0 : 2);
			instance.replaceableTextures = teams[team];
			instance.groundShadow = true;
		}
		this.map.getDynamicShadowManager().setModelShadows(true);
		this.map.worldScene.camera.ortho(-3000, 3000, -3000, 3000, -6000, 9000);
		this.map.worldScene.camera.moveToAndFace(new Vector3(0, -2000, 2500), new Vector3(), new Vector3(0, 0, 1));
		for (int i = 0; i < 100; i++) {
			frame();
		}
	}

	private boolean isOfAUnit(final ModelInstance instance) {
		return this.map.units.stream().anyMatch(unit -> unit.instance == instance);
	}

	private static int calls(final Kind kind, final String pass) {
		return WorldFrameStateTest.sum(kind, false, pass);
	}

	/** Neighbours, whose walls do not touch, are drawn together, and nothing is bound that is bound already. */
	@Test
	void housesSideBySideAreDrawnTogether() {
		settle();
		final CountingDrawing counted = WorldFrameStateTest.counted;
		counted.forgetCounts();
		counted.pass(WorldFrameStateTest.SHADOW);
		frame();
		WorldFrameStateTest.print();
		assertEquals(UNITS, this.map.worldScene.instances.size());
		final String solid = WorldFrameStateTest.SOLID;
		final String seeThrough = WorldFrameStateTest.SEE_THROUGH;
		assertTrue(calls(Kind.DRAW, solid) <= 200, () -> calls(Kind.DRAW, solid) + " draws");
		assertTrue(calls(Kind.UNIFORM, solid) <= 230, () -> calls(Kind.UNIFORM, solid) + " uniforms");
		assertTrue(calls(Kind.VERTEX_ARRAYS, seeThrough) < calls(Kind.DRAW, seeThrough));
		assertEquals(0, WorldFrameStateTest.sum(Kind.VERTEX_ARRAYS, true, solid, seeThrough));
		assertEquals(2, calls(Kind.UPLOAD, solid) + calls(Kind.UPLOAD, seeThrough));
	}

	/** Houses of one kind and team whose skins do not move are put together without a look at each of their parts. */
	@Test
	void whatStandsStillIsNotComparedPartByPart() {
		settle();
		final int[] asked = new int[1];
		for (final ModelInstance instance : this.map.worldScene.instances) {
			final MdxModel model = (MdxModel) instance.model;
			if (model.batches.getClass() == ArrayList.class) {
				model.batches = new ArrayList<Batch>(model.batches) {
					@Override
					public Batch get(final int index) {
						asked[0]++;
						return super.get(index);
					}
				};
			}
		}
		frame();
		asked[0] = 0;
		frame();
		assertTrue(asked[0] < 7000, asked[0] + " parts asked for " + UNITS + " units");
	}

	@Test
	void theTownIsDrawnAsEachHouseAlone() {
		settle();
		final CountingDrawing counted = WorldFrameStateTest.counted;
		counted.forgetCounts();
		final List<String> together = this.rig.solidDraws(true);
		final int calls = calls(Kind.DRAW, WorldFrameStateTest.SOLID);
		final List<String> alone = this.rig.solidDraws(false);
		assertTrue(calls < (alone.size() / 3), calls + " draws of " + alone.size());
		Collections.sort(together);
		Collections.sort(alone);
		assertEquals(alone, together);
		assertEquals(this.rig.seeThroughDraws(false), this.rig.seeThroughDraws(true));
	}

	/** Smoke stands in the air and nobody walks: what the driver has is drawn again. */
	@Test
	void aPausedGameSendsNothingAgain() {
		settle();
		this.map.setGamePaused(War3MapViewer.PauseSource.PLAYER, true);
		for (int i = 0; i < 5; i++) {
			frame();
		}
		final CountingDrawing counted = WorldFrameStateTest.counted;
		counted.forgetCounts();
		counted.pass(WorldFrameStateTest.SHADOW);
		frame();
		final int draws = calls(Kind.DRAW, WorldFrameStateTest.SEE_THROUGH);
		WorldFrameStateTest.print();
		long bytes = 0;
		for (final CountingDrawing.Pass pass : counted.passes.values()) {
			bytes += pass.uploadedBytes;
		}
		assertEquals(0, bytes);
		assertTrue(draws > 0);
		this.map.setGamePaused(War3MapViewer.PauseSource.PLAYER, false);
		counted.forgetCounts();
		counted.pass(WorldFrameStateTest.SHADOW);
		frame();
		assertTrue(calls(Kind.UPLOAD, WorldFrameStateTest.SEE_THROUGH) > 0);
	}
}

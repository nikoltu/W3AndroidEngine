package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.RenderCorners;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFogGhost;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/**
 * A building seen at the start and never drawn leaves a ghost in the fog before its model is built: the ghost must not
 * build it in the frame that makes it, and stands as the building would once it is built.
 */
class FogGhostOfUnbuiltModelTest extends WorldFrameRig {
	private static final class UnbuiltModel extends MdxModel {
		private boolean built;

		private UnbuiltModel(final MdxHandler handler, final War3MapViewer map) {
			super(handler, map, ".mdx", map.wc3PathSolver, "");
		}

		@Override
		public ModelInstance addInstance() {
			if (!this.built) {
				fail("the model was built on the spot");
			}
			return super.addInstance();
		}
	}

	private UnbuiltModel model;
	private RenderUnit building;
	private RenderUnitType type;

	private RenderFogGhost leaveABuilding() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Portrait", 2000));
		file.getSequences().add(sequence("Stand", 0));
		this.model = new UnbuiltModel((MdxHandler) TestObjects.get(this.map, "mdxHandler"), this.map);
		final Application app = Gdx.app;
		Gdx.app = null;
		this.model.load(file);
		Gdx.app = app;
		TestObjects.set(this.model, "pending", true);
		this.type = new RenderUnitType(this.model, null, null, null, null, 0, 0, 0, 0, false, 0, 270, 200,
				1, null, null, 0, EnumSet.noneOf(AnimationTokens.SecondaryTag.class),
				EnumSet.noneOf(AnimationTokens.SecondaryTag.class), null, null, new Vector3(1, 1, 1), 1, 0, 0, 0.15f);
		this.building = new RenderUnit(this.map, 100, 200, 0, 0, 0, true, 1, this.units.get(0), this.type, null, 100, 200,
				270, 1);
		lookIntoTheFog();
		return new RenderFogGhost(this.map, this.building);
	}

	/** What a ghost takes its colour from. */
	private void lookIntoTheFog() throws Exception {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.CLASSIC);
		TestObjects.set(this.map, "gameDataSource", data);
		final DataTable colors = new DataTable(StringBundle.EMPTY);
		colors.readTXT(new ByteArrayInputStream("[FogOfWar]\nFoggedObject=255,64,64,96\n".getBytes(StandardCharsets.UTF_8)),
				true);
		this.map.miscData = colors;
		TestObjects.set(this.map, "replayVisionPlayer", TestObjects.get(this.map, "REPLAY_VISION_NONE"));
		final Corner[][] corners = new Corner[65][65];
		for (final Corner[] row : corners) {
			for (int x = 0; x < row.length; x++) {
				row[x] = new Corner();
			}
		}
		TestObjects.set(this.map.terrain, "corners", new RenderCorners(corners));
	}

	/** What the viewer does with the instances that waited, once the model is built. */
	private void build() {
		this.model.built = true;
		TestObjects.set(this.model, "ok", true);
		TestObjects.set(this.model, "pending", false);
		final List<?> waiting = (List<?>) TestObjects.get(this.model, "preloadedInstances");
		for (final Object instance : waiting) {
			((ModelInstance) instance).load();
			TestObjects.set(instance, "waiting", false);
			TestObjects.call(instance, "modelLoaded", new Class<?>[0]);
		}
	}

	@Test
	void theGhostWaitsForTheModelAndThenStandsStill() throws Exception {
		final RenderFogGhost ghost = leaveABuilding();
		final MdxComplexInstance instance = (MdxComplexInstance) TestObjects.get(ghost, "instance");
		assertTrue(instance.isWaiting());
		build();
		assertEquals(1, instance.sequence, "the ghost stands, as the building does");
		assertEquals(((MdxComplexInstance) this.building.getInstance()).frame, instance.frame);
		assertEquals(0f, instance.getAnimationSpeed());
	}

	@Test
	void aGameSavedBeforeTheModelIsBuiltStandsWhenLoaded() throws Exception {
		final RenderFogGhost ghost = leaveABuilding();
		final RenderUnitTypeData types = TestObjects.allocate(RenderUnitTypeData.class);
		final Map<War3ID, RenderUnitType> made = new HashMap<>();
		made.put(new War3ID(1), this.type);
		TestObjects.set(types, "unitIdToTypeData", made);
		TestObjects.set(this.map, "renderUnitTypeData", types);
		final SavedFogGhost saved = ghost.capture(this.map);
		assertFalse(this.model.built, "saving built the model");
		build();
		saved.unit = null;
		final RenderFogGhost loaded = RenderFogGhost.restore(this.map, saved);
		assertEquals(1, ((MdxComplexInstance) TestObjects.get(loaded, "instance")).sequence);
	}
}

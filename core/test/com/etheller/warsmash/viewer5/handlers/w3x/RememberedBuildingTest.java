package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.RenderCorners;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** What becomes of a building of another player in the fog is not seen before its place is. */
class RememberedBuildingTest extends WorldFrameRig {
	private RenderUnit building;
	private CUnit simulated;
	private CPlayerFogOfWar fog;
	private int standing;

	@BeforeEach
	void aBuildingLeftInTheFog() throws Exception {
		this.building = this.map.units.get(0);
		this.simulated = this.units.get(0);
		this.fog = this.map.simulation.getPlayer(0).getFogOfWar();
		TestObjects.set(this.map.simulation, "sharedVisions", new LongMap<>());
		TestObjects.set(this.map.simulation, "fogEnabled", true);
		TestObjects.set(this.map.simulation, "fogMaskEnabled", true);
		TestObjects.set(this.map, "replayVisionPlayer", War3MapViewer.REPLAY_VISION_NONE);
		TestObjects.set(this.map, "fogGhosts", new ArrayList<>());
		TestObjects.set(this.simulated, "structure", true);
		TestObjects.set(this.simulated, "playerIndex", 1);
		fogColors();
		seen(CFogState.VISIBLE);
		this.building.updateAnimations(this.map);
		assertFalse(this.building.instance.hidden());
		this.building.instance.setFrame(this.building.instance.frame + 300);
		this.standing = this.building.instance.frame;
		seen(CFogState.FOGGED);
		this.building.updateAnimations(this.map);
		assertTrue(this.building.instance.hidden());
		assertEquals(1, this.map.getFogGhosts().size());
	}

	private void fogColors() throws Exception {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.CLASSIC);
		TestObjects.set(this.map, "gameDataSource", data);
		final DataTable colors = new DataTable(StringBundle.EMPTY);
		colors.readTXT(new ByteArrayInputStream("[FogOfWar]\nFoggedObject=255,64,64,96\n".getBytes(StandardCharsets.UTF_8)),
				true);
		this.map.miscData = colors;
		final Corner[][] corners = new Corner[65][65];
		for (final Corner[] row : corners) {
			for (int x = 0; x < row.length; x++) {
				row[x] = new Corner();
			}
		}
		TestObjects.set(this.map.terrain, "corners", new RenderCorners(corners));
	}

	private void seen(final CFogState state) {
		this.fog.setVisible(this.map.simulation.getPathingGrid(), this.simulated.getX(), this.simulated.getY(), state);
	}

	private void pictures() {
		final List<RenderFogGhost> ghosts = this.map.getFogGhosts();
		for (int i = 0; i < 3; i++) {
			this.building.updateAnimations(this.map);
			ghosts.removeIf(ghost -> ghost.update(this.map));
		}
	}

	private MdxComplexInstance image() {
		assertEquals(1, this.map.getFogGhosts().size());
		final MdxComplexInstance image = (MdxComplexInstance) TestObjects.get(this.map.getFogGhosts().get(0), "instance");
		assertNotNull(image);
		assertFalse(image.hidden());
		return image;
	}

	private void standsAsSeen() {
		pictures();
		assertEquals(0, image().sequence);
		assertEquals(this.standing, image().frame);
		assertTrue(this.building.instance.hidden());
	}

	@Test
	void oneDestroyedUnseenStandsUntilItsPlaceIsSeen() {
		TestObjects.set(this.simulated, "life", 0f);
		standsAsSeen();
		seen(CFogState.VISIBLE);
		pictures();
		assertTrue(this.map.getFogGhosts().isEmpty());
		assertFalse(this.building.instance.hidden());
		assertEquals(DEATH, this.building.instance.sequence);
	}

	@Test
	void oneGoneUnseenLeavesItsImageUntilItsPlaceIsSeen() {
		this.building.onRemove(this.map);
		this.map.getFogGhosts().get(0).update(this.map);
		assertEquals(this.standing, image().frame);
		seen(CFogState.VISIBLE);
		this.map.getFogGhosts().removeIf(ghost -> ghost.update(this.map));
		assertTrue(this.map.getFogGhosts().isEmpty());
	}

	@Test
	void oneThatChangesUnseenIsRememberedAsItWas() {
		this.simulated.getUnitAnimationListener().playAnimation(true, AnimationTokens.PrimaryTag.ATTACK, SequenceUtils.EMPTY,
				1, true);
		this.building.instance.setVertexColor(0.5f, 0.5f, 0.5f, 1);
		this.building.setPlayerColor(5);
		standsAsSeen();
		assertEquals(0, image().vertexColor[3] - 1, 0.01f);
		seen(CFogState.VISIBLE);
		pictures();
		assertTrue(this.map.getFogGhosts().isEmpty());
		assertFalse(this.building.instance.hidden());
	}

	@Test
	void oneUnderTheBlackMaskIsNotRemembered() {
		seen(CFogState.MASKED);
		pictures();
		assertFalse(this.building.hasShownFogGhost());
		seen(CFogState.FOGGED);
		standsAsSeen();
	}
}

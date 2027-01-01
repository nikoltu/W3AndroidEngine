package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;

/** The minimap shows the picture of a neutral building until a player takes it, with and without frames. */
class MinimapLandmarkOwnerTest {
	private final StepBenchWorld world = new StepBenchWorld();
	private final SimFrameWriter writer = new SimFrameWriter(null, 0);
	private final int players = this.world.game.getPlayers().size();
	private final War3MapViewer map = TestObjects.allocate(War3MapViewer.class);

	MinimapLandmarkOwnerTest() throws IOException {
		this.map.simulation = this.world.game;
	}

	private void assertShown(final int expected, final CUnit unit, final RenderUnit peer) {
		assertEquals(expected, peer.getMinimapLandmarkKind(), "owner " + unit.getPlayerIndex());
		final SimFrame frame = new SimFrame();
		this.writer.write(this.world.game, frame);
		assertEquals(expected, frame.units.landmark[frame.units.indexOf(unit.getHandleId(), unit.getCreationSerial())],
				"frame, owner " + unit.getPlayerIndex());
	}

	private RenderUnit peer(final CUnit unit) {
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(peer, "simulationUnit", unit);
		TestObjects.set(peer, "landmarkMap", this.map);
		TestObjects.set(peer, "landmarkAbilityCount", -1);
		return peer;
	}

	@Test
	void aNeutralBuildingAPlayerOwnsIsAnOrdinaryOne() {
		final CUnit shop = this.world.unit(StepBenchWorld.HALL, this.players - 1, 3000, 3000);
		TestObjects.set(shop.getUnitType(), "neutralBuildingShowMinimapIcon", true);
		final RenderUnit peer = peer(shop);
		assertShown(RenderUnit.LANDMARK_NEUTRAL_BUILDING, shop, peer);
		for (final int owner : new int[] { 0, this.players - 1, 1, this.players - 4 }) {
			shop.setPlayerIndex(this.world.game, owner, true);
			assertShown(owner < 2 ? RenderUnit.LANDMARK_NONE : RenderUnit.LANDMARK_NEUTRAL_BUILDING, shop, peer);
		}
	}

	@Test
	void aBuildingIsMarkedAsAScriptSays() {
		final CUnit shop = this.world.unit(StepBenchWorld.HALL, this.players - 1, 3000, 3000);
		final RenderUnit peer = peer(shop);
		final boolean type = shop.getUnitType().isNeutralBuildingShowMinimapIcon();
		assertShown(type ? RenderUnit.LANDMARK_NEUTRAL_BUILDING : RenderUnit.LANDMARK_NONE, shop, peer);
		shop.setNeutralBuildingShowMinimapIcon(!type);
		assertShown(type ? RenderUnit.LANDMARK_NONE : RenderUnit.LANDMARK_NEUTRAL_BUILDING, shop, peer);
		shop.setNeutralBuildingShowMinimapIcon(type);
		assertShown(type ? RenderUnit.LANDMARK_NEUTRAL_BUILDING : RenderUnit.LANDMARK_NONE, shop, peer);
	}

	@Test
	void aMineKeepsItsPictureWhoeverOwnsIt() {
		final CUnit mine = this.world.unit(StepBenchWorld.MINE, this.players - 1, 3000, 3000);
		final RenderUnit peer = peer(mine);
		assertShown(RenderUnit.LANDMARK_GOLD_MINE, mine, peer);
		mine.setPlayerIndex(this.world.game, 0, true);
		assertShown(RenderUnit.LANDMARK_GOLD_MINE, mine, peer);
	}
}

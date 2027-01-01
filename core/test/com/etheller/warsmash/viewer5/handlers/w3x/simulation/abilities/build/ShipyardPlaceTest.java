package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** A building that needs water near it, asked for at the middle of the map. */
class ShipyardPlaceTest {
	private static final int CELLS = 64;
	private static final float SITE = (CELLS / 2) * 32f;
	private static final War3ID SHIPYARD = War3ID.fromString("hshy");
	private static final short DEEP = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final CUnitType shipyard = TestObjects.allocate(CUnitType.class);
	private PathingGrid grid;

	@BeforeEach
	void makeDryLand() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		final short[] land = new short[CELLS * CELLS];
		Arrays.fill(land, PathingFlags.UNSWIMABLE);
		wpm.setPathing(land);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision",
				new CWorldCollision(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f), 64f));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "buildingAngle", 270f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID rawcode) {
				return ShipyardPlaceTest.this.shipyard;
			}
		});
		final int[] pixels = new int[4 * 4];
		Arrays.fill(pixels, 0xFFFF00FF);
		TestObjects.set(this.shipyard, "abilityList", List.of());
		TestObjects.set(this.shipyard, "buildingPathingPixelMap", new ArgbImage(4, 4, pixels));
		TestObjects.set(this.shipyard, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(this.shipyard, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		this.shipyard.setRequireWaterRadius(384f);
	}

	/** Whether the place is free and a worker's order takes it: the two answer alike. */
	private boolean takes() {
		final boolean free = !AbstractCAbilityBuild.isBuildLocationObstructed(this.game, this.shipyard,
				this.shipyard.getBuildingPathingPixelMap(), false, SITE, SITE, null, null);
		final boolean[] ordered = new boolean[1];
		@SuppressWarnings("unchecked")
		final AbilityTargetCheckReceiver<AbilityPointTarget> receiver = (AbilityTargetCheckReceiver<AbilityPointTarget>) Proxy
				.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { AbilityTargetCheckReceiver.class },
						(proxy, method, args) -> {
							ordered[0] |= method.getName().equals("targetOk");
							return null;
						});
		new CAbilityHumanBuild(1, List.of(SHIPYARD)).checkCanTarget(this.game, null, 0, SHIPYARD.getValue(), false,
				new AbilityPointTarget(SITE, SITE), receiver);
		assertEquals(free, ordered[0]);
		return free;
	}

	/** The middles of cells are 16 off the site: the cell 11 to the right is 368 away, the next one 400. */
	private void ground(final int cellsRight, final int cellsUp, final short pathing) {
		this.grid.setCellPathing((CELLS / 2) + cellsRight, (CELLS / 2) + cellsUp, pathing);
	}

	@Test
	void waterWithinTheDistanceIsEnoughAndWaterJustOutsideIsNot() {
		assertFalse(takes(), "no water");
		ground(12, 0, DEEP);
		ground(-13, 0, DEEP);
		ground(9, 9, DEEP);
		assertFalse(takes(), "400 away, and 429 on the diagonal");
		ground(11, 0, DEEP);
		assertTrue(takes(), "368 away");
	}

	@Test
	void everySideCounts() {
		for (final int[] cell : new int[][] { { -12, 0 }, { 0, 11 }, { 0, -12 }, { 7, 7 }, { -8, -8 } }) {
			ground(cell[0], cell[1], DEEP);
			assertTrue(takes(), cell[0] + ", " + cell[1]);
			ground(cell[0], cell[1], PathingFlags.UNSWIMABLE);
			assertFalse(takes());
		}
	}

	@Test
	void shallowWaterIsNotEnough() {
		ground(5, 0, (short) 0);
		assertFalse(takes());
	}

	@Test
	void aBuildingWithoutTheFieldNeedsNoWater() {
		this.shipyard.setRequireWaterRadius(0f);
		assertTrue(takes());
	}

	@Test
	void theDistanceOfTheMapCounts() {
		ground(11, 0, DEEP);
		this.shipyard.setRequireWaterRadius(300f);
		assertFalse(takes());
		this.shipyard.setRequireWaterRadius(1000f);
		ground(11, 0, PathingFlags.UNSWIMABLE);
		ground(30, 0, DEEP);
		assertTrue(takes());
		// farther than the map is wide
		this.shipyard.setRequireWaterRadius(Float.POSITIVE_INFINITY);
		assertTrue(takes());
	}
}

package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResourcesLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** Where the computer player puts its structures. */
class AIBuildingSiteTest {
	private static final int CELLS = 160;
	private static final float SIZE = CELLS * 32f;
	/** The town, in the lower left part of the map: its structures begin toward the middle of the map. */
	private static final float TOWN = 1600f;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final CUnitType farm = structure(4);
	private PathingGrid grid;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "buildingAngle", 270f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "attackCaptain", new AICaptain());
		TestObjects.set(this.ai, "buildJobs", new ArrayList<AIBuildJob>());
	}

	private static CUnitType structure(final int cells) {
		final int[] pixels = new int[cells * cells];
		Arrays.fill(pixels, 0xFFFF00FF);
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "abilityList", List.of());
		TestObjects.set(type, "buildingPathingPixelMap", new ArgbImage(cells, cells, pixels));
		TestObjects.set(type, "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		return type;
	}

	private static CUnit mine(final float x, final float y) {
		final CUnit mine = TestObjects.allocate(CUnit.class);
		TestObjects.set(mine, "unitType", structure(8));
		TestObjects.set(mine, "x", x);
		TestObjects.set(mine, "y", y);
		return mine;
	}

	/** The site the town would get for the next structure of the type. */
	private AbilityPointTarget site(final CUnitType type, final AITown town) {
		try {
			final Method find = AIConstruction.class.getDeclaredMethod("findBuildLocation", AIController.class,
					CUnitType.class, CUnit.class, AITown.class);
			find.setAccessible(true);
			return (AbilityPointTarget) find.invoke(null, this.ai, type, null, town);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private void block(final int cellX, final int cellY, final int width, final int height) {
		for (int y = cellY; y < (cellY + height); y++) {
			for (int x = cellX; x < (cellX + width); x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNBUILDABLE);
			}
		}
	}

	private static double angle(final AbilityPointTarget site) {
		return Math.toDegrees(Math.atan2(site.y - TOWN, site.x - TOWN));
	}

	private static double distance(final AbilityPointTarget site) {
		return Math.hypot(site.x - TOWN, site.y - TOWN);
	}

	private static void assertAt(final float x, final float y, final AbilityPointTarget site) {
		assertNotNull(site);
		assertEquals(x + ", " + y, site.x + ", " + site.y);
	}

	/** The cells of the structure are free; it may stand wall to wall with others. */
	private void assertFree(final AbilityPointTarget site, final int cells) {
		final int left = this.grid.getCellX(site.x) - (cells / 2);
		final int low = this.grid.getCellY(site.y) - (cells / 2);
		for (int along = 0; along < cells; along++) {
			for (int across = 0; across < cells; across++) {
				assertEquals(0, this.grid.getCellPathing(left + across, low + along), "at " + site.x + ", " + site.y);
			}
		}
	}

	/** The cells of a hall and three more beyond each of its sides are free. */
	private void assertRoom(final AbilityPointTarget site, final int cells) {
		final int left = this.grid.getCellX(site.x) - (cells / 2);
		final int low = this.grid.getCellY(site.y) - (cells / 2);
		for (int along = 0; along < cells; along++) {
			for (int across = -3; across < (cells + 3); across++) {
				assertEquals(0, this.grid.getCellPathing(left + across, low + along), "beside " + site.x + ", " + site.y);
				assertEquals(0, this.grid.getCellPathing(left + along, low + across),
						"above or below " + site.x + ", " + site.y);
			}
		}
	}

	/** How far out the square is that the site is on: its middle is 32 west and south of the hall's. */
	private static float ring(final AbilityPointTarget site) {
		return Math.max(Math.abs(site.x - (TOWN - 32)), Math.abs(site.y - (TOWN - 32)));
	}

	private AITown townWithHall(final CUnit mine) {
		this.grid.blitRemovablePathingOverlayTexture(TOWN, TOWN, 270, structure(16).getBuildingPathingPixelMap());
		return new AITown(0, TOWN, TOWN, mine);
	}

	private void build(final CUnitType type, final AbilityPointTarget site) {
		this.grid.blitRemovablePathingOverlayTexture(site.x, site.y, 270, type.getBuildingPathingPixelMap());
	}

	@Test
	void theFirstSiteIsOnTheSmallestSquareTowardTheMiddleOfTheMap() {
		assertAt(TOWN + 512, TOWN + 320, site(this.farm, townWithHall(null)));
	}

	@Test
	void theNextSitesOfTheSquareAreTriedOnThatSideThenOppositeThenOnTheOthers() {
		final AITown town = townWithHall(mine(TOWN + 450, TOWN + 640));
		final List<Integer> sides = new ArrayList<>();
		AbilityPointTarget site = site(this.farm, town);
		while (ring(site) == 544) {
			assertFree(site, 4);
			final int side = site.x == (TOWN + 512) ? AIConstruction.EAST : site.x == (TOWN - 576) ? AIConstruction.WEST
					: site.y == (TOWN + 512) ? AIConstruction.NORTH : AIConstruction.SOUTH;
			if (!sides.contains(side)) {
				sides.add(side);
			}
			else {
				assertEquals(sides.get(sides.size() - 1), side, "back on a side already left");
			}
			build(this.farm, site);
			site = site(this.farm, town);
		}
		assertEquals(List.of(AIConstruction.EAST, AIConstruction.WEST, AIConstruction.SOUTH, AIConstruction.NORTH),
				sides);
		assertEquals(608, ring(site), "the next square");
	}

	@Test
	void theEastAndWestSidesAreFilledDownwardAndTheSouthSideEastward() {
		final AITown town = townWithHall(mine(TOWN + 450, TOWN + 640));
		final List<Integer> east = new ArrayList<>();
		final List<Integer> west = new ArrayList<>();
		final List<Integer> south = new ArrayList<>();
		final List<Integer> north = new ArrayList<>();
		AbilityPointTarget site = site(this.farm, town);
		while (ring(site) == 544) {
			if (site.x == (TOWN + 512)) {
				east.add((int) (site.y - TOWN));
			}
			else if (site.x == (TOWN - 576)) {
				west.add((int) (site.y - TOWN));
			}
			else if (site.y == (TOWN - 576)) {
				south.add((int) (site.x - TOWN));
			}
			else {
				north.add((int) (site.x - TOWN));
			}
			build(this.farm, site);
			site = site(this.farm, town);
		}
		assertEquals(List.of(320, 192, 64, -64, -192), west.subList(0, 5));
		assertEquals(List.of(-192, -64, 64), south.subList(0, 3));
		assertEquals(List.of(320, 192, 64, -64, -192), east.subList(0, 5));
		assertEquals(List.of(0, 128, -128, -256, -384), north, "from the middle outward");
	}

	@Test
	void aRingWithoutRoomIsLeftForTheNext() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		block(30, 30, 40, 40);
		final AbilityPointTarget site = site(this.farm, town);
		assertFree(site, 4);
		assertTrue(distance(site) >= ((20 + 2) * 32), "at " + distance(site));
		assertTrue(distance(site) < 1100, "at " + distance(site));
	}

	@Test
	void theGroundOfASiteIsFree() {
		final Random random = new Random(17);
		int found = 0;
		for (int round = 0; round < 60; round++) {
			for (int y = 0; y < CELLS; y++) {
				for (int x = 0; x < CELLS; x++) {
					this.grid.setCellPathing(x, y, random.nextInt(120) == 0 ? PathingFlags.UNBUILDABLE : 0);
				}
			}
			final int cells = 4 + (2 * random.nextInt(3));
			final AbilityPointTarget site = site(structure(cells), new AITown(0, TOWN, TOWN, null));
			if (site != null) {
				assertFree(site, cells);
				found++;
			}
		}
		assertTrue(found > 40, "found " + found);
	}

	@Test
	void noSiteIsFoundWhereNothingCanBeBuilt() {
		block(0, 0, CELLS, CELLS);
		assertNull(site(this.farm, new AITown(0, TOWN, TOWN, null)));
	}

	@Test
	void aShipyardIsPutWhereWaterIsNear() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		final CUnitType shipyard = structure(4);
		shipyard.setRequireWaterRadius(384f);
		assertNull(site(shipyard, town), "there is no water");
		// the first site of a farm is east of the town, the water west of it
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < 15; x++) {
				this.grid.setCellPathing(x, y, (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE));
			}
		}
		final AbilityPointTarget site = site(shipyard, town);
		assertNotNull(site);
		assertTrue((site.x - this.grid.getWorldX(14)) <= 384f, "at " + site.x);
		assertAt(TOWN + 512, TOWN + 320, site(this.farm, town));
	}

	@Test
	void structuresStartOnASideOfTheHallThatFacesTheMine() {
		assertFirstFarm(450, 640, AIConstruction.EAST);
		assertFirstFarm(-450, -640, AIConstruction.SOUTH);
		assertFirstFarm(800, 0, AIConstruction.EAST);
		assertFirstFarm(-800, 0, AIConstruction.WEST);
		assertFirstFarm(0, 800, AIConstruction.NORTH);
		assertFirstFarm(0, -800, AIConstruction.SOUTH);
		assertFirstFarm(-640, 450, AIConstruction.WEST);
		assertFirstFarm(450, -640, AIConstruction.SOUTH);
	}

	private void assertFirstFarm(final float mineX, final float mineY, final int side) {
		final AbilityPointTarget site = site(this.farm, townWithHall(mine(TOWN + mineX, TOWN + mineY)));
		final String message = "mine at " + mineX + ", " + mineY + ": " + (site.x - TOWN) + ", " + (site.y - TOWN);
		assertEquals(544, ring(site), message);
		switch (side) {
		case AIConstruction.EAST:
			assertEquals(TOWN + 512, site.x, message);
			break;
		case AIConstruction.WEST:
			assertEquals(TOWN - 576, site.x, message);
			break;
		case AIConstruction.NORTH:
			assertEquals(TOWN + 512, site.y, message);
			break;
		default:
			assertEquals(TOWN - 576, site.y, message);
			break;
		}
	}

	@Test
	void theWayToTheMineStaysClear() {
		final CUnit mine = mine(TOWN + 800, TOWN);
		final AITown town = townWithHall(mine);
		for (int i = 0; i < 25; i++) {
			final AbilityPointTarget site = site(this.farm, town);
			assertNotNull(site, "structure " + i);
			final boolean between = (site.x > TOWN) && (site.x < mine.getX());
			assertTrue(!between || (Math.abs(site.y - TOWN) >= (64 + 96)), "in the way to the mine");
			assertFree(site, 4);
			build(this.farm, site);
		}
	}

	@Test
	void theRecordedPlacesAreAllowed() {
		final AITown northEast = townWithHall(mine(TOWN + 450, TOWN + 640));
		assertAllowed(northEast, 512, 128, 512, -64, 512, -192, 512, 320);
		assertAllowed(northEast, -576, 320, -576, 192, -576, 64, -576, -64, -576, -192);
		assertAllowed(northEast, -192, -576, -64, -576, 64, -576);
		assertAllowed(northEast, 0, 512, 128, 512);
		final AITown southWest = new AITown(0, TOWN, TOWN, mine(TOWN - 450, TOWN - 640));
		assertAllowed(southWest, 64, -576);
		assertAllowed(southWest, -576, -128, -576, 0, -704, 128, -576, 128, -640, 256);
	}

	private void assertAllowed(final AITown town, final float... places) {
		for (int i = 0; i < places.length; i += 2) {
			assertTrue(
					AIConstruction.isTownSite(this.ai, this.farm, null, town, List.of(),
							new AbilityPointTarget(TOWN + places[i], TOWN + places[i + 1])),
					places[i] + ", " + places[i + 1]);
		}
	}

	@Test
	void aLumberMillStandsNearerToTheHallThanAFarm() {
		final AbilityPointTarget site = site(structure(10), townWithHall(mine(TOWN + 450, TOWN + 640)));
		assertEquals(512, ring(site));
		assertEquals(TOWN + 480, site.x);
	}

	@Test
	void structuresOfATownAlsoStandWhereTheArmyGathers() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		final AbilityPointTarget before = site(this.farm, town);
		this.ai.attackCaptain.setHome(before.x, before.y);
		assertAt(before.x, before.y, site(this.farm, town));
	}

	@Test
	void farmsOfASideStandWallToWall() {
		final AITown town = townWithHall(mine(TOWN + 450, TOWN + 640));
		final AbilityPointTarget first = site(this.farm, town);
		build(this.farm, first);
		final AbilityPointTarget second = site(this.farm, town);
		assertEquals(first.x, second.x);
		assertEquals(128, Math.abs(first.y - second.y));
	}

	@Test
	void theSiteOfAStructureNotYetLaidDownIsTaken() {
		final AITown town = new AITown(0, TOWN, TOWN, null);
		for (int i = 0; i < 8; i++) {
			final AbilityPointTarget site = site(this.farm, town);
			for (final AIBuildJob job : this.ai.buildJobs) {
				assertTrue((Math.abs(job.getX() - site.x) >= (64 + 64 + 64))
						|| (Math.abs(job.getY() - site.y) >= (64 + 64 + 64)), "structure " + i);
			}
			this.ai.buildJobs.add(new AIBuildJob(null, this.farm, site.x, site.y, 0, 0));
		}
	}

	@Test
	void theFirstTownsHallGoesBackToItsPlace() {
		final CUnitType hall = structure(8);
		final CUnit mine = mine(TOWN + 800, TOWN);
		assertAt(TOWN, TOWN, AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(0, TOWN, TOWN, mine)));
		block(50, 50, 1, 1);
		assertAtMine(mine, AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(0, TOWN, TOWN, mine)));
		assertNull(AIConstruction.findTownStructureLocation(this.ai, hall, null, new AITown(0, TOWN, TOWN, null)));
	}

	@Test
	void anotherTownsHallGoesToItsMine() {
		final CUnit mine = mine(TOWN, TOWN);
		final AbilityPointTarget site = AIConstruction.findTownStructureLocation(this.ai, structure(8), null,
				new AITown(1, 300, 300, mine));
		assertAtMine(mine, site);
		assertEquals(45, angle(site), 5, "on the side toward the middle of the map");
	}

	@Test
	void anExpansionsHallStandsOnADiagonalFromItsMine() {
		// The middle of the map is at 2544; the longer offset lies along the longer way to it.
		assertDiagonal(1600, 1408, 512, 576);
		assertDiagonal(1408, 1600, 576, 512);
		assertDiagonal(3200, 1600, -512, 576);
		assertDiagonal(3520, 1600, -576, 512);
		assertDiagonal(3520, 3712, -512, -576);
		assertDiagonal(1600, 3712, 512, -576);
	}

	private void assertDiagonal(final float x, final float y, final float offsetX, final float offsetY) {
		assertAt(x + offsetX, y + offsetY, AIConstruction.findTownStructureLocation(this.ai, structure(16), null,
				new AITown(1, x, y, mine(x, y))));
	}

	@Test
	void anExpansionsHallWithoutRoomOnTheDiagonalGoesToThatSideOfTheMine() {
		final CUnit mine = mine(TOWN, TOWN);
		// One cell in the farthest corner of the hall's place.
		block(75, 73, 1, 1);
		final AbilityPointTarget site = AIConstruction.findTownStructureLocation(this.ai, structure(16), null,
				new AITown(1, TOWN, TOWN, mine));
		assertAtMine(mine, site);
		assertEquals(45, angle(site), 20, "on the side toward the middle of the map");
	}

	/** Two halves of eight cells and 160 between them, less what the grid of 64 takes, and at most 384 more. */
	private static void assertAtMine(final CUnit mine, final AbilityPointTarget site) {
		assertNotNull(site);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue((distance > (416 - 91)) && (distance <= (416 + 384 + 91)), "at " + distance);
	}

	@Test
	void aStructureThatStandsOnAMineGoesToTheMinesPlace() {
		final CUnitType haunted = structure(8);
		TestObjects.set(haunted, "canBeBuiltOnThem", true);
		final AITown town = new AITown(1, 300, 300, mine(TOWN, TOWN));
		assertAt(TOWN, TOWN, AIConstruction.findTownStructureLocation(this.ai, haunted, null, town));
		assertNull(AIConstruction.findTownStructureLocation(this.ai, haunted, null, new AITown(1, 300, 300, null)));
	}

	/** A hall of 16 cells that takes gold, for a town whose mine of the same size stands left of the map's middle. */
	private AbilityPointTarget hallSite(final CUnit mine) {
		return AIConstruction.findTownStructureLocation(this.ai, goldHall(mine), null, new AITown(1, 300, 300, mine));
	}

	private CUnitType goldHall(final CUnit mine) {
		final War3ID returnGold = War3ID.fromString("Argd");
		final CAbilityData abilities = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilities, "aliasToAbilityType", new HashMap<>(Map.of(returnGold, new CAbilityTypeReturnResources(
				returnGold, War3ID.fromString("Artn"), Collections.singletonList(new CAbilityTypeReturnResourcesLevelData(
						EnumSet.noneOf(CTargetType.class), true, true))))));
		TestObjects.set(this.game, "abilityData", abilities);
		TestObjects.set(this.game, "units", new ArrayList<>(List.of(mine)));
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		final CUnitType hall = structure(16);
		TestObjects.set(hall, "typeId", War3ID.fromString("htow"));
		TestObjects.set(hall, "abilityList", List.of(returnGold));
		return hall;
	}

	private CUnit goldMine() {
		final CUnit mine = new CUnit(1, 15, TOWN, SIZE / 2, 100f, War3ID.fromString("ngol"), 0f, 0f, 100, 0f, 0, 0, 0, 0,
				goldMineType());
		TestObjects.set(mine, "abilities", new ArrayList<>(List.of(
				new CAbilityGoldMine(2, War3ID.fromString("Agld"), War3ID.fromString("Agld"), 12500, 1f, 1))));
		this.grid.blitRemovablePathingOverlayTexture(TOWN, SIZE / 2, 270, mine.getUnitType().getBuildingPathingPixelMap());
		return mine;
	}

	private static CUnitType goldMineType() {
		final CUnitType type = structure(16);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return type;
	}

	@Test
	void aHallThatTakesGoldStandsNoFartherFromItsMineThanAnOrderAsks() {
		final CUnit mine = goldMine();
		final AbilityPointTarget site = hallSite(mine);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue((distance > 750) && (distance < 800), "at " + distance);
	}

	/** The gold mine under a Haunted Gold Mine is hidden; a second hall right beside it would stand on the Acolytes. */
	@Test
	void aSecondHallKeepsAwayFromAHauntedMineToo() {
		final CUnit mine = goldMine();
		final CUnitType hall = goldHall(mine);
		final AITown town = new AITown(0, TOWN + 800, SIZE / 2, mine);
		final double open = Math.hypot(site(hall, town).x - mine.getX(), site(hall, town).y - mine.getY());
		TestObjects.set(mine, "hidden", true);
		final CUnit haunted = new CUnit(3, 0, mine.getX(), mine.getY(), 100f, War3ID.fromString("ugol"), 0f, 0f, 100, 0f, 0, 0,
				0, 0, goldMineType());
		TestObjects.set(haunted, "abilities", new ArrayList<>(List.of(new CAbilityBlightedGoldMine(4,
				War3ID.fromString("Abgm"), War3ID.fromString("Abgm"), 10, 1f, 5, 200f))));
		TestObjects.set(this.game, "units", new ArrayList<>(List.of(mine, haunted)));
		final AbilityPointTarget site = site(hall, town);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue(distance > 750, "at " + distance);
		assertEquals(open, distance);
	}

	@Test
	void aHallGoesPastTheTreesInFrontOfItsMine() {
		final CUnit mine = goldMine();
		block(70, 74, 4, 12);
		final AbilityPointTarget site = hallSite(mine);
		assertNotNull(site);
		final double distance = Math.hypot(site.x - mine.getX(), site.y - mine.getY());
		assertTrue((distance > 750) && (distance <= (1056 + 91)), "at " + distance);
		assertRoom(site, 16);
	}

	@Test
	void aSiteLiesInsideTheMap() {
		for (final float corner : new float[] { 128, SIZE - 128 }) {
			final AITown town = new AITown(0, corner, corner, null);
			for (int i = 0; i < 12; i++) {
				final AbilityPointTarget site = site(this.farm, town);
				assertNotNull(site, "structure " + i);
				for (final float at : new float[] { site.x, site.y }) {
					assertTrue((at >= 64) && (at <= (SIZE - 64)), site.x + ", " + site.y);
				}
				this.grid.blitRemovablePathingOverlayTexture(site.x, site.y, 270, this.farm.getBuildingPathingPixelMap());
			}
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/** The slots of Footmen (rows 144 apart, lanes 192) ordered east, as distances ahead and to the left of the point. */
class CGroupMoveSlotsTest {
	private static final int CELLS = 192;
	private static final float X = 4000f;
	private static final float Y = 3000f;

	private short[] pathing;
	private WalkingWorld world;
	private final List<CUnit> units = new ArrayList<>();

	@BeforeEach
	void openGround() throws IOException {
		world(new short[CELLS * CELLS]);
	}

	private void world(final short[] ground) throws IOException {
		this.pathing = ground;
		this.units.clear();
		this.world = new WalkingWorld(CELLS, ground);
		final DataTable table = new DataTable(null);
		final Element behind = new Element("hrif", table);
		behind.setField("formation", "2");
		table.put("hrif", behind);
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitData", table);
		TestObjects.set(this.world.simulation, "unitData", unitData);
	}

	/** Units in one column, the leftmost first. */
	private void column(final int count, final float x) {
		for (int i = 0; i < count; i++) {
			this.units.add(this.world.unit(x, Y + ((((count - 1) / 2f) - i) * 70f), 0f, 270, 31f, 0.6f, 1.05f));
		}
	}

	private void riflemen(final int count, final float x) {
		final int first = this.units.size();
		column(count, x);
		for (final CUnit unit : this.units.subList(first, first + count)) {
			TestObjects.set(unit, "typeId", War3ID.fromString("hrif"));
		}
	}

	private void assertSlots(final float... aheadAndLeft) {
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(aheadAndLeft.length, slots.length);
		for (int i = 0; i < slots.length; i += 2) {
			assertEquals(aheadAndLeft[i], slots[i] - X, 0.1f, "ahead of unit " + (i / 2));
			assertEquals(aheadAndLeft[i + 1], slots[i + 1] - Y, 0.1f, "left of unit " + (i / 2));
		}
	}

	@Test
	void theMeanOfFiveSlotsLiesOnThePoint() {
		column(3, 3100f);
		column(2, 3000f);
		assertSlots(57.6f, 192f, 57.6f, 0f, 57.6f, -192f, -86.4f, 192f, -86.4f, -192f);
	}

	@Test
	void theMeanOfEightSlotsLiesOnThePoint() {
		column(3, 3200f);
		column(3, 3100f);
		column(2, 3000f);
		assertSlots(126f, 192f, 126f, 0f, 126f, -192f, -18f, 192f, -18f, 0f, -18f, -192f, -162f, 192f, -162f,
				-192f);
	}

	@Test
	void fullRowsStandAsBefore() {
		column(3, 3100f);
		column(3, 3000f);
		assertSlots(72f, 192f, 72f, 0f, 72f, -192f, -72f, 192f, -72f, 0f, -72f, -192f);
	}

	@Test
	void aRowOfThreeSpreadsEvenlyOverFourLanes() {
		column(4, 3200f);
		column(4, 3100f);
		column(3, 3000f);
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(288f, slots[17] - Y, 0.1f);
		assertEquals(0f, slots[19] - Y, 0.1f);
		assertEquals(-288f, slots[21] - Y, 0.1f);
	}

	@Test
	void anotherRankBeginsAnotherRow() {
		riflemen(2, 3100f);
		column(4, 3000f);
		// three lanes, yet the four Footmen stand in one row and the Riflemen reach as far out
		assertSlots(-117.33f, 288f, -117.33f, -288f, 58.67f, 288f, 58.67f, 96f, 58.67f, -96f, 58.67f, -288f);
	}

	@Test
	void unitsOfOneRankShareRowsAndTheNextRankStandsTheSameWayBackWhateverTheSizes() {
		column(3, 3200f);
		riflemen(3, 3100f);
		riflemen(2, 3000f);
		for (final CUnit unit : this.units.subList(6, 8)) {
			size(unit, 16f);
		}
		assertSlots(146f, 192f, 146f, 0f, 146f, -192f, -30f, 192f, -30f, 0f, -30f, -192f, -174f, 192f, -174f, -192f);
	}

	@Test
	void aRankOfLargeUnitsIsSpacedByItsOwnSizeAndLevelWithTheWidestOne() {
		column(2, 3100f);
		for (final CUnit unit : this.units) {
			size(unit, 48f);
		}
		riflemen(3, 3000f);
		assertSlots(105.6f, 176f, 105.6f, -176f, -70.4f, 192f, -70.4f, 0f, -70.4f, -192f);
	}

	private static void size(final CUnit unit, final float collision) {
		TestObjects.set(unit.getUnitType(), "collisionSize", collision);
	}

	@Test
	void unitsFarApartMakeTheirOwnFormations() {
		column(2, 3000f);
		column(2, 1000f);
		assertSlots(0f, 96f, 0f, -96f, 0f, 96f, 0f, -96f);
	}

	@Test
	void oneAfterAnotherWithinReachIsOneFormation() {
		column(1, 2000f);
		column(1, 1000f);
		column(1, 100f);
		assertSlots(0f, 192f, 0f, 0f, 0f, -192f);
	}

	@Test
	void aWallBetweenThemThatIsALongWayRoundPartsThem() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int row = 30; row < 160; row++) {
			ground[(row * CELLS) + 50] = (short) 0x000A;
		}
		world(ground);
		column(1, 1500f);
		column(1, 1700f);
		assertSlots(0f, 0f, 0f, 0f);
	}

	@Test
	void aSlotBehindAWallIsNotTaken() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int column = 0; column < CELLS; column++) {
			ground[(96 * CELLS) + column] = (short) 0x000A;
		}
		world(ground);
		column(3, 3000f - 200f);
		// the wall is at 72 to 104 left of the point; the left slot would be at 184
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(X, slots[0], 16f);
		assertEquals(Y + 56f, slots[1], 0.1f);
		assertEquals(Y, slots[3], 0.1f);
		assertEquals(Y - 192f, slots[5], 0.1f);
	}

	@Test
	void aSlotALongWayRoundAWallIsGivenUpForThePoint() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int column = 115; column < 135; column++) {
			ground[(96 * CELLS) + column] = (short) 0x000A;
		}
		world(ground);
		column(3, 2800f);
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		assertEquals(X, slots[0], 0.1f);
		assertEquals(Y, slots[1], 0.1f);
	}

	private void square(final int side, final float x) {
		for (int i = 0; i < side; i++) {
			column(side, x + (i * 70f));
		}
	}

	/** Every unit has a place no other one stands in. */
	private void assertPlaceForEach() {
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		for (int i = 0; i < slots.length; i += 2) {
			for (int k = 0; k < i; k += 2) {
				assertTrue(Math.max(Math.abs(slots[i] - slots[k]), Math.abs(slots[i + 1] - slots[k + 1])) >= 64f,
						"units " + (k / 2) + " and " + (i / 2) + " at " + slots[i] + ", " + slots[i + 1]);
			}
		}
	}

	@Test
	void eachOfALargeGroupHasAPlaceOfItsOwn() {
		square(8, 500f);
		assertPlaceForEach();
	}

	@Test
	void eachOfALargeGroupHasAPlaceOfItsOwnBesideAWall() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int row = 98; row < 104; row++) {
			for (int column = 0; column < CELLS; column++) {
				ground[(row * CELLS) + column] = (short) 0x000A;
			}
		}
		world(ground);
		square(5, 1500f);
		assertPlaceForEach();
	}

	private void hallAtThePoint() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		final int hallColumn = (int) (X / 32);
		final int hallRow = (int) (Y / 32);
		for (int row = hallRow - 4; row < (hallRow + 4); row++) {
			for (int column = hallColumn - 4; column < (hallColumn + 4); column++) {
				ground[(row * CELLS) + column] = (short) 0x000A;
			}
		}
		world(ground);
	}

	/** The computer's groups are sent at the middle of a town hall. */
	@Test
	void aSlotInTheBuildingTheGroupIsSentAtGoesBesideIt() throws IOException {
		hallAtThePoint();
		column(4, 1500f);
		column(4, 1430f);
		column(4, 1360f);
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y);
		int moved = 0;
		for (int i = 0; i < slots.length; i += 2) {
			assertTrue(this.world.simulation.getPathingGrid().isPathable(slots[i], slots[i + 1], MovementType.FOOT, 31f),
					"unit " + (i / 2) + " at " + (slots[i] - X) + ", " + (slots[i + 1] - Y));
			assertTrue(Math.hypot(slots[i] - X, slots[i + 1] - Y) < 500);
			moved += Math.max(Math.abs(slots[i] - X), Math.abs(slots[i + 1] - Y)) < 200f ? 1 : 0;
		}
		assertTrue(moved > 0, "some stand right beside it");
	}

	@Test
	void aSmallGroupOfAScriptKeepsItsPlacesInTheBuilding() throws IOException {
		hallAtThePoint();
		column(4, 1500f);
		final float[] slots = CGroupMove.slots(this.world.simulation, this.units, X, Y, false);
		int inside = 0;
		for (int i = 0; i < slots.length; i += 2) {
			inside += this.world.simulation.getPathingGrid().isPathable(slots[i], slots[i + 1], MovementType.FOOT, 31f) ? 0
					: 1;
		}
		assertTrue(inside > 0);
	}

	/** On a long way all search for the group's point. */
	@Test
	void thePointTheGroupSharesIsBesideTheBuildingToo() throws IOException {
		hallAtThePoint();
		column(4, 1500f);
		column(4, 1430f);
		column(4, 1360f);
		final PathingGrid grid = this.world.simulation.getPathingGrid();
		CGroupMove.order(this.world.simulation, this.units, OrderIds.move, X, Y, (unit, x, y) -> {
			this.world.order(unit, new AbilityPointTarget(x, y));
			return true;
		});
		this.world.step();
		for (final CUnit unit : this.units) {
			final CPathPoint shared = (CPathPoint) TestObjects.get(unit.getMoveBehavior(), "sharedGoal");
			assertTrue(grid.isPathable(shared.x, shared.y, MovementType.FOOT, 31f), shared.x + ", " + shared.y);
		}
		final float before = this.units.get(0).getX();
		for (int i = 0; i < 400; i++) {
			this.world.step();
		}
		assertTrue(this.units.get(0).getX() > (before + 1000f));
	}
}

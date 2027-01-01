package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** The way to a point in the middle of a crowd is found without looking at all the ground round it. */
class TakenGoalSearchTest {
	private static final int CELLS = 200;
	private static final float GOAL_X = 5136;
	private static final float GOAL_Y = 3216;

	private final short[] pathing = new short[CELLS * CELLS];
	private int lookedAt;
	private CPathfindingEquivalenceTest.Result result;

	private void search(final int side, final float startX, final float startY) throws Exception {
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(CELLS, CELLS, this.pathing);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f), 64f);
		for (int i = 0; i < (side * side); i++) {
			collision.addUnit(CPathfindingCrowdEquivalenceTest.unit(GOAL_X + (((i % side) - (side / 2)) * 34f),
					GOAL_Y + (((i / side) - (side / 2)) * 34f), 16f, MovementType.FOOT));
		}
		search(grid, collision, null, startX, startY, GOAL_X, GOAL_Y);
	}

	private void search(final PathingGrid grid, final CWorldCollision collision, final CUnit target, final float startX,
			final float startY, final float goalX, final float goalY) throws Exception {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "units", new ArrayList<CUnit>());
		TestObjects.set(simulation, "players", new ArrayList<Object>(Collections.nCopies(16, null)));
		final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision,
				new CPathfindingProcessor.SharedGraph());
		this.result = new CPathfindingEquivalenceTest.Result();
		processor.findNaiveSlowPath(null, target, startX, startY, new CPathPoint(goalX, goalY), MovementType.FOOT, 16f,
				true, new CPathfindingEquivalenceTest.RecordingMove(this.result));
		// a unit made here counts as walking in the first ticks
		for (int tick = 100; processor.queueLength() > 0; tick++) {
			TestObjects.set(simulation, "gameTurnTick", tick);
			processor.update(simulation);
		}
		this.lookedAt = PathBenchWorld.LOOKED_AT.getInt(processor);
	}

	private double endToGoal() {
		final CPathPoint end = this.result.waypoints.get(this.result.waypoints.size() - 1);
		return StrictMath.hypot(end.x - GOAL_X, end.y - GOAL_Y);
	}

	private double length(final float startX, final float startY) {
		double length = 0;
		float x = startX;
		float y = startY;
		for (final CPathPoint point : this.result.waypoints) {
			length += StrictMath.hypot(point.x - x, point.y - y);
			x = point.x;
			y = point.y;
		}
		return length;
	}

	/** The ends and lengths are those of the search that looked at all of it. */
	@Test
	void aCrowdOnTheGoalCostsNoMoreThanAFreeOneOnOpenGround() throws Exception {
		search(0, 500, 2000);
		final int free = this.lookedAt;
		final double[][] answers = { { 3, 81.6, 4975.8 }, { 5, 113.1, 4950.5 }, { 7, 144.9, 4925.2 },
				{ 9, 176.7, 4900.4 } };
		for (final double[] answer : answers) {
			search((int) answer[0], 500, 2000);
			assertTrue(this.lookedAt <= free, answer[0] + " units a side: " + this.lookedAt + " points, " + free
					+ " without them");
			assertEquals(answer[1], endToGoal(), 0.1, answer[0] + " units a side");
			assertEquals(answer[2], length(500, 2000), 0.1, answer[0] + " units a side");
		}
	}

	@Test
	void theWayRoundAWallToACrowdIsFoundWithHalfTheWork() throws Exception {
		for (int y = 50; y < 132; y++) {
			this.pathing[(y * CELLS) + 90] = PathingFlags.UNWALKABLE;
			this.pathing[(y * CELLS) + 91] = PathingFlags.UNWALKABLE;
		}
		search(5, 700, 3216);
		assertTrue(this.lookedAt < 8000, this.lookedAt + " points");
		assertEquals(112, endToGoal(), 0.1);
		assertEquals(5078.6, length(700, 3216), 0.1);
	}

	/** The ground the unit can walk on is a pocket of 20 by 20 points; the ground behind its walls is no way. */
	@Test
	void aUnitWalledInLooksOnlyAtThePocketItIsIn() throws Exception {
		for (int i = 30; i <= 52; i++) {
			this.pathing[(30 * CELLS) + i] = PathingFlags.UNWALKABLE;
			this.pathing[(52 * CELLS) + i] = PathingFlags.UNWALKABLE;
			this.pathing[(i * CELLS) + 30] = PathingFlags.UNWALKABLE;
			this.pathing[(i * CELLS) + 52] = PathingFlags.UNWALKABLE;
		}
		search(0, 1296, 1296);
		assertTrue(this.lookedAt < 1000, this.lookedAt + " points");
		assertTrue(endToGoal() < StrictMath.hypot(GOAL_X - 1296, GOAL_Y - 1296) - 300, "end at " + endToGoal());
	}

	/** Units close off the spot beside the building that is nearest to the start; the other sides are free. */
	@Test
	void aUnitGoesToAnotherSideOfABuildingWhenUnitsCloseOffTheNearestSpot() throws Exception {
		final float middle = 100 * 32f;
		for (int y = 96; y < 104; y++) {
			for (int x = 96; x < 104; x++) {
				this.pathing[(y * CELLS) + x] = PathingFlags.UNWALKABLE;
			}
		}
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f), 64f);
		for (int i = 0; i < 6; i++) {
			collision.addUnit(CPathfindingCrowdEquivalenceTest.unit((middle - 85) + (i * 34f), middle - 250, 16f, MovementType.FOOT));
		}
		for (int i = 1; i < 4; i++) {
			for (int side = -1; side <= 1; side += 2) {
				collision.addUnit(CPathfindingCrowdEquivalenceTest.unit(middle + (side * 85), (middle - 250) + (i * 34f), 16f,
						MovementType.FOOT));
			}
		}
		final CUnit building = CPathfindingCrowdEquivalenceTest.unit(middle, middle, 16f, MovementType.FOOT);
		TestObjects.set(building, "structure", true);
		search(CPathfindingEquivalenceTest.grid(CELLS, CELLS, this.pathing), collision, building, middle, middle - 600, middle,
				middle);
		final CPathPoint end = this.result.waypoints.get(this.result.waypoints.size() - 1);
		assertTrue(Math.max(Math.abs(end.x - middle), Math.abs(end.y - middle)) < 170, "end at " + end.x + "," + end.y);
		assertTrue(this.lookedAt < 500, this.lookedAt + " points");
	}

	/** A unit of the size of a Footman goes for an enemy that others stand round, after so many searches in vain. */
	private void chase(final int searchesBefore, final float middleX, final float middleY, final float... others)
			throws Exception {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f), 64f);
		final CUnit enemy = CPathfindingCrowdEquivalenceTest.unit(middleX, middleY, 31f, MovementType.FOOT);
		collision.addUnit(enemy);
		for (int i = 0; i < others.length; i += 2) {
			collision.addUnit(CPathfindingCrowdEquivalenceTest.unit(middleX + others[i], middleY + others[i + 1], 31f,
					MovementType.FOOT));
		}
		final CUnit chaser = CPathfindingCrowdEquivalenceTest.unit(middleX - 200, middleY, 31f, MovementType.FOOT);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "units", new ArrayList<CUnit>());
		TestObjects.set(simulation, "players", new ArrayList<Object>(Collections.nCopies(16, null)));
		final CPathfindingProcessor processor = new CPathfindingProcessor(
				CPathfindingEquivalenceTest.grid(CELLS, CELLS, this.pathing), collision,
				new CPathfindingProcessor.SharedGraph());
		this.result = new CPathfindingEquivalenceTest.Result();
		final CBehaviorMove move = new CPathfindingEquivalenceTest.RecordingMove(this.result);
		TestObjects.set(move, "unit", chaser);
		if (searchesBefore >= 0) {
			TestObjects.set(move, "followUnit", enemy);
			TestObjects.set(move, "rangedBehavior", TestObjects.allocate(CBehaviorAttack.class));
			TestObjects.set(move, "searchCycles", searchesBefore);
		}
		processor.findNaiveSlowPath(chaser, enemy, chaser.getX(), chaser.getY(), new CPathPoint(middleX, middleY),
				MovementType.FOOT, 31f, true, move);
		for (int tick = 100; processor.queueLength() > 0; tick++) {
			TestObjects.set(simulation, "gameTurnTick", tick);
			processor.update(simulation);
		}
		this.lookedAt = PathBenchWorld.LOOKED_AT.getInt(processor);
	}

	@Test
	void aChaseOfAnEnemyOthersStandCloseToLooksNoFurtherThanPastThem() throws Exception {
		// as they stood in a fight: one covers the point of the grid nearest the enemy's middle, which is open beside it
		final float[] close = { -61.1f, -50.9f, 13.1f, 60.8f, -17.9f, 107.3f };
		final float[] ring = { -64, -64, 0, -64, 64, -64, -64, 0, 64, 0, -64, 64, 0, 64, 64, 64 };
		looksNoFurtherThanPastThem(3227.97f, 3221.45f, 46, close);
		looksNoFurtherThanPastThem(3222, 3222, 130, ring);
	}

	private void looksNoFurtherThanPastThem(final float x, final float y, final double nearest, final float[] others)
			throws Exception {
		chase(1, x, y, others);
		final int again = this.lookedAt;
		final CPathPoint end = lastPoint();
		assertTrue(again < 1500, again + " points");
		assertTrue(StrictMath.hypot(end.x - x, end.y - y) < nearest, "end at " + end.x + "," + end.y);
		chase(0, x, y, others);
		assertTrue(this.lookedAt < (again * 0.6), this.lookedAt + " points at first, " + again + " later");
		assertEquals(end.x, lastPoint().x);
		assertEquals(end.y, lastPoint().y);
	}

	private CPathPoint lastPoint() {
		return this.result.waypoints.get(this.result.waypoints.size() - 1);
	}

	/** A wall on three sides of the enemy, in the side towards the unit a gap. */
	private void wallRoundTheEnemy(final boolean gap) {
		for (int y = 90; y < 111; y++) {
			this.pathing[(y * CELLS) + 97] = gap && (y >= 99) && (y <= 101) ? 0 : PathingFlags.UNWALKABLE;
		}
		for (int x = 97; x < 112; x++) {
			this.pathing[(90 * CELLS) + x] = PathingFlags.UNWALKABLE;
			this.pathing[(110 * CELLS) + x] = PathingFlags.UNWALKABLE;
		}
	}

	private boolean leadsToTheEnemy() {
		return this.result.reachesGoal;
	}

	@Test
	void theFirstSearchOfAChaseFindsTheLongWayRoundAWall() throws Exception {
		wallRoundTheEnemy(false);
		chase(0, 3222, 3222);
		assertTrue(leadsToTheEnemy(), this.lookedAt + " points, to " + lastPoint().x + "," + lastPoint().y);
		assertTrue(this.lookedAt > 1024, this.lookedAt + " points");
	}

	@Test
	void theSecondSearchOfAChaseFindsTheLongWayPastUnitsInAGapTheFirstGaveUp() throws Exception {
		wallRoundTheEnemy(true);
		final float[] inTheGap = { -96, 0 };
		chase(0, 3222, 3222, inTheGap);
		assertTrue(!leadsToTheEnemy() && (this.lookedAt < 1500), this.lookedAt + " points");
		chase(1, 3222, 3222, inTheGap);
		assertTrue(leadsToTheEnemy(), this.lookedAt + " points, to " + lastPoint().x + "," + lastPoint().y);
	}
}

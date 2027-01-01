package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/** Which path searches wait in the queues, and whose turn it is. */
@DisabledIfSystemProperty(named = "warsmash.path.twostage", matches = "true",
		disabledReason = "looks inside the search on cells")
class PathQueueTest {
	private static final int CELLS = 200;

	/** Lanes between long walls with the gaps at their ends, so that a way through all of them is a long search. */
	private static WalkingWorld windingWorld() throws IOException {
		final short wall = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		final short[] cells = new short[CELLS * CELLS];
		for (int x = 20; x < CELLS; x += 20) {
			for (int y = 0; y < CELLS; y++) {
				if (((x / 20) % 2) == 0 ? (y >= 8) : (y < (CELLS - 8))) {
					cells[(y * CELLS) + x] = wall;
				}
			}
		}
		return new WalkingWorld(CELLS, cells);
	}

	private static CUnit unit(final WalkingWorld world, final int side, final int place) {
		return world.unit(side, 100 + ((place % 8) * 60), 400 + ((place / 8) * 60) + (side * 1200), 0, 270, 16f, 0.6f, 1f);
	}

	private static void orderFar(final WalkingWorld world, final CUnit unit) {
		world.order(unit, new AbilityPointTarget((CELLS * 32) - 200, 1000 + (unit.getHandleId() * 40)));
	}

	private static int queued(final WalkingWorld world, final int side) {
		final CPathfindingProcessor processor = world.simulation.getPathfindingProcessors()[side];
		return processor == null ? 0 : processor.queueLength();
	}

	@Test
	void theSearchOfAUnitThatNoLongerWalksLeavesTheQueue() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		final int before = queued(world, 0);
		assertTrue(before >= 6, "queued " + before);
		for (int i = 2; i < 8; i++) {
			world.halt(units.get(i));
		}
		assertEquals(before - 6, queued(world, 0));
	}

	@Test
	void theSearchOfAUnitTakenOutOfTheGameLeavesTheQueue() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		final int before = queued(world, 0);
		TestObjects.set(world.simulation.getPlayer(0), "foodWaiters", new HashMap<>());
		TestObjects.set(units.get(3), "life", 0f);
		units.get(3).onRemove(world.simulation);
		assertEquals(before - 1, queued(world, 0));
	}

	@Test
	void aSearchAskedForByAnEarlierOwnerLeavesItsQueue() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		final int before = queued(world, 0);
		TestObjects.set(units.get(5), "playerIndex", 1);
		world.order(units.get(5), new AbilityPointTarget(1200, 5000));
		world.step();
		assertTrue(world.simulation.getPathfindingProcessors()[0].getMoveQueue().stream()
				.noneMatch(job -> job.getIgnoreIntersectionsWithThisUnit() == units.get(5)));
		assertTrue(queued(world, 0) < before);
	}

	/** A move order given again and again (a player clicking on) lets the search under way go on. */
	@Test
	void theSameOrderGivenAgainDoesNotStartTheSearchOver() throws IOException {
		final WalkingWorld world = windingWorld();
		final CUnit unit = unit(world, 0, 0);
		orderFar(world, unit);
		world.step();
		final CPathfindingProcessor.PathfindingJob job = world.simulation.getPathfindingProcessors()[0].getMoveQueue()
				.get(0);
		unit.getMoveBehavior().reset(OrderIds.move,
				new AbilityPointTarget((CELLS * 32) - 200, 1000 + (unit.getHandleId() * 40)));
		unit.beginBehavior(world.simulation, unit.getMoveBehavior(), true);
		world.step();
		assertTrue(world.simulation.getPathfindingProcessors()[0].getMoveQueue().contains(job));
	}

	/** The same for an attack-move, unless the unit finds somebody to fight at the second order. */
	@Test
	void theSameAttackMoveGivenAgainDoesNotStartTheSearchOver() throws IOException {
		for (final boolean fights : new boolean[] { false, true }) {
			final WalkingWorld world = windingWorld();
			final CUnit unit = unit(world, 0, 0);
			orderFar(world, unit);
			final CBehaviorAttackMove attackMove = new CBehaviorAttackMove(unit);
			attackMove.reset(new AbilityPointTarget((CELLS * 32) - 200, 1000));
			WalkingWorld.setBehavior(unit, attackMove.update(world.simulation));
			world.step();
			final CPathfindingProcessor.PathfindingJob job = world.simulation.getPathfindingProcessors()[0]
					.getMoveQueue().get(0);
			attackMove.reset(new AbilityPointTarget((CELLS * 32) - 200, 1000));
			unit.beginBehavior(world.simulation, attackMove, true);
			if (fights) {
				unit.beginBehavior(world.simulation, unit.orders.defaultBehavior, true);
				assertEquals(0, queued(world, 0));
				continue;
			}
			WalkingWorld.setBehavior(unit, attackMove.update(world.simulation));
			world.step();
			assertTrue(world.simulation.getPathfindingProcessors()[0].getMoveQueue().contains(job));
		}
	}

	@Test
	void aWalkBegunAgainAtOnceKeepsItsPlace() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		world.halt(units.get(2));
		orderFar(world, units.get(2));
		world.step();
		final List<CPathfindingProcessor.PathfindingJob> queue = world.simulation.getPathfindingProcessors()[0]
				.getMoveQueue();
		int place = -1;
		int next = -1;
		for (int i = 0; i < queue.size(); i++) {
			place = queue.get(i).getIgnoreIntersectionsWithThisUnit() == units.get(2) ? i : place;
			next = queue.get(i).getIgnoreIntersectionsWithThisUnit() == units.get(3) ? i : next;
		}
		assertTrue((place >= 0) && (place < next), place + " before " + next);
	}

	private static int place(final WalkingWorld world, final CUnit unit) {
		final List<CPathfindingProcessor.PathfindingJob> queue = world.simulation.getPathfindingProcessors()[0]
				.getMoveQueue();
		for (int i = 0; i < queue.size(); i++) {
			if (queue.get(i).getIgnoreIntersectionsWithThisUnit() == unit) {
				return i;
			}
		}
		return -1;
	}

	/** The unit asks for the way to an enemy near by. */
	private static void asksForAnEnemyNearBy(final WalkingWorld world, final CUnit unit) {
		final CBehaviorMove chase = new CBehaviorMove(unit) {
			@Override
			public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
					final boolean reachesGoal, final CSimulation simulation) {
			}
		};
		TestObjects.set(chase, "followUnit", unit);
		TestObjects.set(chase, "rangedBehavior", TestObjects.allocate(CBehaviorAttack.class));
		world.simulation.getPathfindingProcessors()[0].findNaiveSlowPath(unit, null, unit.getX(), unit.getY(),
				new CPathPoint(unit.getX(), unit.getY() + 300), MovementType.FOOT, 16f, true, chase);
	}

	@Test
	void theSearchForTheWayToAnEnemyNearByGoesBeforeTheFirstOnesOfAFarMarch() throws IOException {
		final WalkingWorld world = windingWorld();
		for (int i = 0; i < 8; i++) {
			orderFar(world, unit(world, 0, i));
		}
		world.step();
		final CUnit first = unit(world, 0, 8);
		final CUnit second = unit(world, 0, 10);
		asksForAnEnemyNearBy(world, first);
		asksForAnEnemyNearBy(world, second);
		assertEquals(1, place(world, first), "only the search under way goes before it");
		assertEquals(2, place(world, second));
	}

	@Test
	void aSearchThatHasWaitedLongIsNotPassedOverAnyMore() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> marching = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			marching.add(unit(world, 0, i));
			orderFar(world, marching.get(i));
		}
		for (int i = 0; i < 20; i++) {
			world.step();
		}
		final CUnit late = unit(world, 0, 16);
		orderFar(world, late);
		for (int i = 0; i < 20; i++) {
			world.step();
		}
		// a click anew does not make the wait begin anew
		world.halt(marching.get(15));
		orderFar(world, marching.get(15));
		world.step();
		final CUnit near = unit(world, 0, 18);
		asksForAnEnemyNearBy(world, near);
		assertTrue(place(world, marching.get(15)) > 0, "the march still waits");
		assertEquals(place(world, marching.get(15)) + 1, place(world, near));
		assertTrue(place(world, near) < place(world, late));
	}

	/** One side's crowd does not hold up the others: each waits for a search of every other side at most. */
	@Test
	void theFloodOfOneSideDoesNotStarveTheOthers() throws IOException {
		final WalkingWorld world = windingWorld();
		for (int i = 0; i < 40; i++) {
			orderFar(world, unit(world, 0, i));
		}
		final CUnit[] single = new CUnit[4];
		for (int side = 1; side < 4; side++) {
			single[side] = unit(world, side, 0);
			orderFar(world, single[side]);
		}
		world.step();
		final int crowd = queued(world, 0);
		for (int step = 0; (step < 400)
				&& ((queued(world, 1) + queued(world, 2) + queued(world, 3)) > 0); step++) {
			world.step();
		}
		assertEquals(0, queued(world, 1) + queued(world, 2) + queued(world, 3));
		assertTrue((crowd - queued(world, 0)) <= 4, "the crowd got " + (crowd - queued(world, 0)));
		assertTrue(queued(world, 0) > 30);
	}

	/**
	 * On a very large map a computer player's search across it takes many steps. A human player's orders, given one after
	 * the other, are answered in the step they are given in: they do not wait for it.
	 */
	@Test
	void onAVeryLargeMapAHumanOrderDoesNotWaitForALongSearchOfAComputerPlayer() throws IOException {
		final int cells = 1100;
		final short wall = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		final short[] pathing = new short[cells * cells];
		for (int x = 100; x < cells; x += 100) {
			for (int y = 0; y < cells; y++) {
				if (((x / 100) % 2) == 0 ? (y >= 8) : (y < (cells - 8))) {
					pathing[(y * cells) + x] = wall;
				}
			}
		}
		final WalkingWorld world = new WalkingWorld(cells, pathing);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "mapControl", i == 0 ? CMapControl.USER : CMapControl.COMPUTER);
			players.add(player);
		}
		TestObjects.set(world.simulation, "players", players);
		final CUnit human = unit(world, 0, 0);
		final CUnit computer = unit(world, 1, 0);
		world.order(computer, new AbilityPointTarget((cells * 32) - 200, 1000));
		world.step();
		for (int i = 0; i < 6; i++) {
			world.order(human, new AbilityPointTarget(1000 + (i * 100), 1500));
			world.step();
			assertEquals(1, queued(world, 1), "the long search goes on");
			assertEquals(0, queued(world, 0), "order " + i);
		}
	}
}

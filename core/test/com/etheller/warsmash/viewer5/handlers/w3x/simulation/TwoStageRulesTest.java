package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.SearchPath;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;

/** How units start, meet each other and go in groups with the two-stage path search switched on. */
class TwoStageRulesTest extends SimulationTestWorld {
	private void switchedOn() throws Exception {
		setUp();
		TestObjects.set(this.game, "twoStagePathing",
				new TwoStagePathing(this.grid, this.game.getWorldCollision(), PLAYERS));
	}

	private CUnit walker(final float x, final float y, final float facing) {
		final CUnit unit = create(WISP, OWNER, x, y);
		unit.setFacing(facing);
		return unit;
	}

	private void send(final CUnit unit, final float x, final float y) {
		assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(x, y)));
	}

	private static boolean walks(final CUnit unit) {
		return unit.getCurrentBehavior() == unit.getMoveBehavior();
	}

	private static double distance(final CUnit unit, final float x, final float y) {
		return StrictMath.hypot(unit.getX() - x, unit.getY() - y);
	}

	private static int of(final CUnit unit, final String field) {
		return (Integer) TestObjects.get(unit.getMoveBehavior(), field);
	}

	private static int lastSearch(final CUnit unit) {
		return (Integer) TestObjects.get(unit.getMoveBehavior().getLongWay(), "localTick");
	}

	private int walkTick() {
		return TwoStagePathing.walkTick(this.game, this.game.getGameTurnTick());
	}

	private static String points(final CUnit unit) {
		final SearchPath points = (SearchPath) TestObjects.get(unit.getMoveBehavior().getLongWay(), "points");
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < points.size(); i++) {
			text.append(points.getX(i)).append(',').append(points.getY(i)).append(' ');
		}
		return text.toString();
	}

	/** Searches left to the other search keep its rule, or a computer player's units wait while a player gives orders. */
	@Test
	void aSearchLeftToTheOtherSearchStaysAPlayersOrder() throws Exception {
		switchedOn();
		this.game.getPlayer(OWNER).setController(CMapControl.USER);
		final CUnit unit = walker(1000, 1000, 0);
		this.game.findPathOnCells(unit, null, unit.getX(), unit.getY(), new CPathPoint(3000, 1000),
				unit.getMovementType(), unit.getUnitType().getCollisionSize(), true, unit.getMoveBehavior());
		final Object[] processors = (Object[]) TestObjects.get(this.game, "pathfindingProcessors");
		final List<?> queue = (List<?>) TestObjects.get(processors[OWNER], "moveQueue");
		assertTrue((Boolean) TestObjects.get(queue.get(0), "humanOrder"));
	}

	private String longWayPastUnits(final boolean units) throws Exception {
		switchedOn();
		trees(60, 0, 61, 60);
		trees(60, 66, 61, 200);
		if (units) {
			for (int y = 60; y < 68; y++) {
				walker((60 * 32) + 16, (y * 32) + 16, 0);
			}
			run(5);
		}
		final CUnit unit = walker(1000, 1000, 0);
		send(unit, 3000, 1000);
		run(2);
		return points(unit);
	}

	@Test
	void unitsDoNotChangeTheLongWay() throws Exception {
		final String way = longWayPastUnits(false);
		assertEquals(way, longWayPastUnits(true));
		// its bends stay: a point for each square it comes through, the goal the last
		assertTrue(way.split(" ").length > 4, way);
	}

	/** The order counts from the next step on, and the unit sets out in that. */
	@Test
	void aUnitStandsUntilItHasItsWay() throws Exception {
		switchedOn();
		final CUnit unit = walker(1000, 1000, 0);
		send(unit, 3000, 1000);
		run(1);
		run(1);
		assertFalse(unit.getMoveBehavior().isPathfindingActive());
		assertTrue(unit.getX() > 1000, describe(unit));
		// a player whose searches are used up: the unit turns to its goal and stays where it is
		switchedOn();
		trees(128, 0, 129, 240);
		trees(60, 25, 61, 40);
		for (int i = 0; i < 40; i++) {
			send(create(WISP, OWNER, 300 + ((i % 8) * 100), 5000 + ((i / 8) * 100)), 7000, 300 + (i * 60));
		}
		final CUnit last = walker(1000, 1000, 180);
		send(last, 3000, 1000);
		run(3);
		assertTrue(last.getMoveBehavior().isPathfindingActive());
		assertEquals(1000f, last.getX());
		assertEquals(1000f, last.getY());
		assertNotEquals(180f, last.getFacing());
		run(200);
		assertTrue(last.getX() > 1500, describe(last));
	}

	@Test
	void aUnitWithoutAnyWayStays() throws Exception {
		switchedOn();
		trees(28, 28, 35, 29);
		trees(28, 34, 35, 35);
		trees(28, 28, 29, 35);
		trees(34, 28, 35, 35);
		final CUnit unit = walker(1000, 1000, 0);
		send(unit, 3000, 1000);
		run(60);
		assertFalse(walks(unit));
		assertTrue(distance(unit, 1000, 1000) < 80, describe(unit));
	}

	/** The steps after the unit is stopped until it asks for a way past the one before it, or -1. */
	private int stepsUntilSearch(final CUnit unit) {
		int blocked = -1;
		int search = -1;
		for (int step = 0; step < 80; step++) {
			final int waited = of(unit, "waitForWalkersTicks");
			run(1);
			if ((waited == 0) && (of(unit, "waitForWalkersTicks") > 0)) {
				blocked = step;
				search = lastSearch(unit);
			}
			else if ((blocked == -1) ? (of(unit, "searchCycles") > 0) : (lastSearch(unit) != search)) {
				assertTrue(blocked != -1, "it does not wait at all");
				return step - blocked;
			}
		}
		assertTrue(blocked != -1, "nothing stops it");
		return -1;
	}

	@Test
	void ofTwoThatMeetTheFasterGoesRoundAndTheSlowerWaits() throws Exception {
		switchedOn();
		trees(0, 29, 200, 30);
		trees(0, 37, 200, 38);
		final CUnit faster = walker(1000, 1072, 0);
		final CUnit slower = walker(1600, 1072, 180);
		faster.setSpeed(300);
		slower.setSpeed(150);
		send(faster, 4000, 1072);
		send(slower, 300, 1072);
		// it looks once more in the next step
		assertEquals(2, stepsUntilSearch(faster));
		assertEquals(20, of(slower, "letsRoundTicks"));
		run(60);
		assertEquals(0, of(slower, "searchCycles"));
		assertTrue(faster.getX() > (slower.getX() + 100), describe(faster) + " and " + describe(slower));
	}

	@Test
	void aUnitWaitsFourWalkStepsBehindOneThatGoesItsWay() throws Exception {
		switchedOn();
		final CUnit unit = walker(1000, 1072, 0);
		final CUnit before = walker(1200, 1072, 0);
		before.setSpeed(100);
		send(before, 4000, 1072);
		send(unit, 4000, 1072);
		run(3);
		// on its way, but it does not come on for now
		TestObjects.set(before.getMoveBehavior(), "giveUpUntilTurnTick", 1000);
		final int steps = stepsUntilSearch(unit);
		assertTrue((steps == 2) || (steps == 3), steps + " steps");
		run(60);
		assertTrue(unit.getX() > (before.getX() + 100), describe(unit));
	}

	@Test
	void aPushedUnitSearchesAgainAfterAWhile() throws Exception {
		switchedOn();
		trees(80, 20, 81, 60);
		final CUnit unit = walker(1000, 1000, 0);
		send(unit, 4000, 1000);
		run(20);
		final int search = lastSearch(unit);
		unit.setPointAndCheckUnstuck(unit.getX(), 1300, this.game);
		final float x = unit.getX();
		run(1);
		final int pushed = walkTick();
		assertNull(TestObjects.get(unit.getMoveBehavior(), "path"));
		while (lastSearch(unit) == search) {
			assertEquals(x, unit.getX());
			run(1);
			assertTrue(walkTick() < (pushed + 20));
		}
		assertTrue(lastSearch(unit) >= (pushed + 8), lastSearch(unit) + " after " + pushed);
		run(400);
		assertTrue(distance(unit, 4000, 1000) < 16, describe(unit));
	}

	/** Sends two units, of which the first is shut in by others; the walk steps until that one ends its order. */
	private int letGo(final float goalX) throws Exception {
		switchedOn();
		final CUnit unit = walker(1000, 1000, 0);
		for (int i = -2; i <= 2; i++) {
			for (int j = -2; j <= 2; j++) {
				if (Math.max(Math.abs(i), Math.abs(j)) == 2) {
					walker(1000 + (i * 32), 1000 + (j * 32), 0);
				}
			}
		}
		final CUnit other = walker(1000, 2000, 0);
		run(20);
		send(unit, goalX, 1000);
		send(other, goalX, 2000);
		CGroupMove.linkMoving(Arrays.asList(unit, other), false);
		final int start = walkTick();
		for (int step = 0; (step < 400) && walks(unit); step++) {
			run(1);
		}
		assertFalse(walks(unit));
		assertTrue(walks(other) || (goalX < 2000), describe(other));
		return walkTick() - start;
	}

	@Test
	void aUnitOfAGroupOthersLeaveNoWayIsLetGo() throws Exception {
		final int far = letGo(4000);
		assertTrue((far >= 20) && (far <= 300), far + " walk steps");
	}

	@Test
	void aGroupComesToItsSlots() throws Exception {
		switchedOn();
		trees(128, 0, 129, 100);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			units.add(walker(500 + ((i % 4) * 60), 3000 + ((i / 4) * 60), 0));
		}
		for (int i = 0; i < 12; i++) {
			send(units.get(i), 7000 + ((i % 3) * 110), 3000 + ((i / 3) * 124));
		}
		CGroupMove.linkMoving(units, false);
		run(900);
		for (int i = 0; i < 12; i++) {
			assertFalse(walks(units.get(i)));
			assertTrue(distance(units.get(i), 7110, 3186) < 320, describe(units.get(i)));
			for (int j = 0; j < i; j++) {
				assertTrue(distance(units.get(i), units.get(j).getX(), units.get(j).getY()) > 90,
						describe(units.get(i)) + " and " + describe(units.get(j)));
			}
		}
	}

	/** A unit that belongs further to the back lets those pass that belong before it. */
	@Test
	void aGroupStartsWithItsFrontRank() throws Exception {
		switchedOn();
		trees(128, 0, 129, 100);
		final CUnit front = create(GNOLL, OWNER, 1000, 3000);
		final CUnit back = walker(1200, 3100, 0);
		this.formationRanks.put(WISP, 3);
		send(front, 7000, 3000);
		send(back, 7000, 3100);
		CGroupMove.linkMoving(Arrays.asList(front, back), false);
		run(10);
		assertTrue(front.getX() > 1050, describe(front));
		assertEquals(1200f, back.getX());
		run(60);
		assertTrue(back.getX() > 1250, describe(back));
		assertTrue(front.getX() > (back.getX() + 60), describe(front) + " and " + describe(back));
	}

	/** All of it holds only with the two-stage search. */
	@Test
	@DisabledIfSystemProperty(named = "warsmash.path.twostage", matches = "true",
			disabledReason = "the walk with the switch off")
	void switchedOffAUnitWalksAtOnce() throws Exception {
		setUp();
		final CUnit unit = walker(1000, 1000, 0);
		send(unit, 3000, 1000);
		run(1);
		assertEquals(1000f, unit.getX());
		run(1);
		assertTrue(unit.getX() > 1000);
		run(5);
		final CBehaviorMove move = unit.getMoveBehavior();
		unit.setPointAndCheckUnstuck(unit.getX(), 1300, this.game);
		run(1);
		assertTrue(TestObjects.get(move, "path") != null);
	}
}

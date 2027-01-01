package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CWayGatePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.PlayerSearches.Kind;

/**
 * Answers the path searches of ground units and ships with the two-stage search instead of CPathfindingProcessor, off unless the
 * game is started with warsmash.path.twostage=true. A unit gets its long way first and then the pieces of it that the
 * local searches find round the other units, each when it has walked the one before (see {@link LongWay}). Searches
 * whose answer was measured in the original are left to CPathfindingProcessor.
 */
public final class TwoStagePathing {
	private static final boolean ENABLED = Boolean.getBoolean("warsmash.path.twostage");

	private static final class Search {
		private final boolean isLong;
		private final CUnit targetUnit;
		private final CPathPoint goal;
		private final MovementType movementType;
		private final float collisionRadius;
		private final boolean allowSmoothing;
		private final CBehaviorMove move;
		@SavedDefault("false")
		private boolean straightTried;

		private Search(final boolean isLong, final CUnit targetUnit, final CPathPoint goal,
				final MovementType movementType, final float collisionRadius, final boolean allowSmoothing,
				final CBehaviorMove move) {
			this.isLong = isLong;
			this.targetUnit = targetUnit;
			this.goal = goal;
			this.movementType = movementType;
			this.collisionRadius = collisionRadius;
			this.allowSmoothing = allowSmoothing;
			this.move = move;
		}

		private Search as(final boolean asLong) {
			return new Search(asLong, this.targetUnit, this.goal, this.movementType, this.collisionRadius,
					this.allowSmoothing, this.move);
		}
	}

	private static final class Player {
		private final PlayerSearches<Search> searches = new PlayerSearches<>();
		/** In the order they were asked for: they join a queue once the gap since the unit's last search is over. */
		private final List<Search> early = new ArrayList<>();
		/** The walk tick the queues were last counted from zero for. */
		@SavedDefault("-1")
		private int begun = -1;
	}

	private final PathingGrid grid;
	private final CWorldCollision worldCollision;
	private final Player[] players;
	@SavedTransient
	private transient TwoStageSearch search;
	@SavedTransient
	private transient UnitField field;

	public TwoStagePathing(final PathingGrid grid, final CWorldCollision worldCollision, final int playerCount) {
		this.grid = grid;
		this.worldCollision = worldCollision;
		this.players = new Player[playerCount];
	}

	public static boolean isEnabled() {
		return ENABLED;
	}

	/** Units that are compared by the cells they stand on, and so walk in formation and wait for walkers. */
	public static boolean handles(final MovementType movementType) {
		return (movementType == MovementType.FOOT) || (movementType == MovementType.HORSE)
				|| (movementType == MovementType.HOVER) || (movementType == MovementType.AMPHIBIOUS);
	}

	/** Units whose way it finds; the others keep the other search. */
	public static boolean findsWayFor(final MovementType movementType) {
		return handles(movementType) || (movementType == MovementType.FLOAT);
	}

	/** The number of the last walk tick before the end of a game step. */
	public static int walkTick(final CSimulation simulation, final int step) {
		return simulation.getUnitClock().indexAt((step + 1) * (double) WarsmashConstants.SIMULATION_STEP_TIME);
	}

	/**
	 * Puts the search of a unit in its player's queue; {@link #update} answers it. A unit that still has its long way
	 * makes a local search only. Returns false for a search that is left to CPathfindingProcessor.
	 */
	public boolean request(final CSimulation simulation, final CUnit targetUnit, final CPathPoint goal,
			final MovementType movementType, final float collisionRadius, final boolean allowSmoothing,
			final CBehaviorMove move) {
		if (!findsWayFor(movementType) || move.goesOnByCells()
				|| CPathfindingProcessor.searchesShort(simulation, move.getUnit())
				|| standsOnAnother(simulation, move.getUnit(), movementType, collisionRadius)
				|| isMeasured(simulation, targetUnit, goal, movementType, collisionRadius, move)) {
			return false;
		}
		final int playerIndex = move.getUnit().getPlayerIndex();
		if (this.players[playerIndex] == null) {
			this.players[playerIndex] = new Player();
		}
		this.players[playerIndex].early.add(new Search(
				!move.getLongWay().leadsTo(this.grid, goal, targetUnit, movementType, collisionRadius), targetUnit,
				goal, movementType, collisionRadius, allowSmoothing, move));
		return true;
	}

	/** Ways the original was measured to take, for which the other search has rules of its own. */
	private boolean isMeasured(final CSimulation simulation, final CUnit targetUnit, final CPathPoint goal,
			final MovementType movementType, final float collisionRadius, final CBehaviorMove move) {
		if (targetUnit != null) {
			return move.walksRowsToStandingTarget(simulation);
		}
		return isTaken(simulation, goal.x, goal.y, move.getUnit(), movementType, collisionRadius);
	}

	/** No cell beside such a unit is free; the other search has the rule how it walks off. */
	private boolean standsOnAnother(final CSimulation simulation, final CUnit unit, final MovementType movementType,
			final float collisionRadius) {
		return isTaken(simulation, unit.getX(), unit.getY(), unit, movementType, collisionRadius);
	}

	private boolean isTaken(final CSimulation simulation, final float x, final float y, final CUnit unit,
			final MovementType movementType, final float collisionRadius) {
		if (movementType == MovementType.FLOAT) {
			prepare();
			this.field.set(this.grid, this.worldCollision, movementType, collisionRadius, unit, null,
					simulation.getGameTurnTick());
			final boolean taken = this.field.isTakenByShip(x, y);
			this.field.clearUnits();
			return taken;
		}
		return this.worldCollision.intersectsFootprintOtherThan(this.grid, x, y, PathFootprint.cells(collisionRadius),
				unit, null, movementType, simulation.getGameTurnTick());
	}

	/** The long way of units that go together, from one of them; null when it leads through a way gate. */
	public LongWay findGroupWay(final CSimulation simulation, final CUnit unit, final float collisionRadius,
			final float goalX, final float goalY) {
		prepare();
		final MovementType movementType = unit.getMovementType();
		this.search.findLongWay(movementType, collisionRadius, unit.getX(), unit.getY(), goalX, goalY,
				PathSearchConstants.LONG_LIMIT_MOVE,
				WayGateEdges.of(simulation.getWayGates(), this.grid, movementType, goalX, goalY));
		final SearchPath found = this.search.getLongWay();
		for (int i = 0; i < found.size(); i++) {
			if (found.getGate(i) != null) {
				return null;
			}
		}
		if (this.search.getLongSearch().hasMetScripted() || (found.size() < 2)) {
			return null;
		}
		final LongWay way = new LongWay();
		way.getPoints().copyAfterStart(found);
		way.begin(this.search.getLongSearch().isReached(), unit.getX(), unit.getY());
		return way;
	}

	/** Takes the search of a unit back, also one it asked for under an owner it had before. */
	public void withdraw(final CBehaviorMove move) {
		for (final Player player : this.players) {
			if (player != null) {
				for (int i = player.early.size() - 1; i >= 0; i--) {
					if (player.early.get(i).move == move) {
						player.early.remove(i);
					}
				}
				player.searches.withdraw(move.getUnit());
			}
		}
	}

	public int getQueueLength(final int playerIndex) {
		final Player player = this.players[playerIndex];
		return player == null ? 0 : player.early.size() + player.searches.size();
	}

	public void update(final CSimulation simulation) {
		final int step = simulation.getGameTurnTick();
		final int last = walkTick(simulation, step);
		for (int tick = walkTick(simulation, step - 1) + 1; tick <= last; tick++) {
			for (final Player player : this.players) {
				if (player != null) {
					answer(player, tick, simulation);
				}
			}
		}
	}

	/** Answers what a player's units have asked for as far as its turn comes at once, so that they set out in this step. */
	public void answerNow(final CSimulation simulation, final int playerIndex) {
		final Player player = this.players[playerIndex];
		if (player != null) {
			answer(player, walkTick(simulation, simulation.getGameTurnTick() - 1) + 1, simulation);
		}
	}

	private void answer(final Player player, final int tick, final CSimulation simulation) {
		if (player.begun != tick) {
			player.begun = tick;
			player.searches.beginTick(tick);
		}
		queue(player, tick, simulation);
		runAll(player, Kind.CHEAP_LONG, tick, simulation);
		runAll(player, Kind.LONG, tick, simulation);
		runAll(player, Kind.LONG_TO_UNIT, tick, simulation);
		// a unit that got its long way goes on to its first local search
		queue(player, tick, simulation);
		runAll(player, Kind.LOCAL, tick, simulation);
	}

	private void prepare() {
		if (this.search == null) {
			this.search = new TwoStageSearch(this.grid);
			this.field = new UnitField();
		}
	}

	private void queue(final Player player, final int tick, final CSimulation simulation) {
		if (player.early.isEmpty()) {
			return;
		}
		int left = 0;
		for (int i = 0; i < player.early.size(); i++) {
			final Search next = player.early.get(i);
			if (next.isLong && !next.straightTried) {
				next.straightTried = true;
				if (goesStraight(next, tick, simulation)) {
					continue;
				}
			}
			final LongWay longWay = next.move.getLongWay();
			if (!(next.isLong ? longWay.isLongGapOver(tick) : longWay.isLocalGapOver(tick))) {
				player.early.set(left++, next);
			}
			else if (next.isLong) {
				player.searches.putLong(
						PlayerSearches.longKind(PathSearchConstants.LONG_LIMIT_MOVE, next.targetUnit != null),
						next.move.getUnit(), next);
			}
			else {
				player.searches.get(Kind.LOCAL).put(next.move.getUnit(), next);
			}
		}
		for (int i = player.early.size() - 1; i >= left; i--) {
			player.early.remove(i);
		}
	}

	private void runAll(final Player player, final Kind kind, final int tick, final CSimulation simulation) {
		final SearchPot<Search> pot = player.searches.get(kind);
		for (Search next = pot.takeNext(); next != null; next = pot.takeNext()) {
			prepare();
			if (next.isLong) {
				searchLong(next, player, pot, tick, simulation);
			}
			else {
				searchPiece(next, player, pot, tick, simulation);
			}
		}
	}

	/**
	 * Measured: a unit that comes over nothing but wide open ground on the straight line to its goal walks that line,
	 * however far it is, and need not wait for it. With a tree 80 beside the line it sets out from cell to cell, although the line is free.
	 */
	private boolean goesStraight(final Search next, final int tick, final CSimulation simulation) {
		prepare();
		final CUnit unit = next.move.getUnit();
		if (gatesFor(next, simulation) != null) {
			// only a search finds out whether a gate leads there sooner
			return false;
		}
		if (!this.search.isOpenInLine(next.movementType, next.collisionRadius, unit.getX(), unit.getY(), next.goal.x,
				next.goal.y)) {
			return false;
		}
		this.field.set(this.grid, this.worldCollision, next.movementType, next.collisionRadius, unit, next.targetUnit,
				simulation.getGameTurnTick());
		final boolean free = WayStraightener.isLineFree(this.grid, this.field, unit.getX(), unit.getY(), next.goal.x,
				next.goal.y);
		this.field.clearUnits();
		if (!free) {
			return false;
		}
		final LongWay longWay = next.move.getLongWay();
		final SearchPath points = longWay.getPoints();
		longWay.longSearched(tick, 0);
		points.clear();
		points.add(next.goal.x, next.goal.y);
		longWay.setGoal(next.goal, next.targetUnit, next.movementType, next.collisionRadius,
				this.grid.getOverlayVersion());
		longWay.begin(true, unit.getX(), unit.getY());
		longWay.goAhead();
		longWay.setPiece(true, false, false, false);
		final List<CPathPoint> way = new ArrayList<>();
		way.add(new CPathPoint(next.goal.x, next.goal.y));
		answer(next, way, true, simulation);
		return true;
	}

	private WayGateEdges gatesFor(final Search next, final CSimulation simulation) {
		return next.move.mayTakeWayGates() ? WayGateEdges.of(simulation.getWayGates(), this.grid, next.movementType,
				next.goal.x, next.goal.y) : null;
	}

	private void searchLong(final Search next, final Player player, final SearchPot<Search> pot, final int tick,
			final CSimulation simulation) {
		final CBehaviorMove move = next.move;
		final CUnit unit = move.getUnit();
		final LongWay longWay = move.getLongWay();
		final WayGateEdges gates = gatesFor(next, simulation);
		this.search.findLongWay(next.movementType, next.collisionRadius, unit.getX(), unit.getY(), next.goal.x,
				next.goal.y, PathSearchConstants.LONG_LIMIT_MOVE, gates);
		final LongSearch longSearch = this.search.getLongSearch();
		pot.use(longSearch.getNodesTaken());
		longWay.longSearched(tick, longSearch.getNodesTaken());
		if (longSearch.hasMetScripted()) {
			// how far a unit finds its way round such a wall was measured: the other search has the rule for it
			longWay.forget();
			simulation.findPathOnCells(unit, next.targetUnit, unit.getX(), unit.getY(), next.goal, next.movementType,
					next.collisionRadius, next.allowSmoothing, move);
			return;
		}
		final boolean reached = longSearch.isReached();
		longWay.getPoints().copyAfterStart(this.search.getLongWay());
		if (!move.longWayFound(next.goal, longWay.getPoints(), reached, simulation)) {
			longWay.forget();
			return;
		}
		longWay.setGoal(next.goal, next.targetUnit, next.movementType, next.collisionRadius,
				this.grid.getOverlayVersion());
		longWay.begin(reached, unit.getX(), unit.getY());
		if (longWay.hasMore()) {
			player.early.add(next.as(false));
		}
		else {
			answer(next, new ArrayList<>(), false, simulation);
			longWay.setPiece(true, false, true, false);
		}
	}

	private void searchPiece(final Search next, final Player player, final SearchPot<Search> pot, final int tick,
			final CSimulation simulation) {
		final CUnit unit = next.move.getUnit();
		final LongWay longWay = next.move.getLongWay();
		this.field.set(this.grid, this.worldCollision, next.movementType, next.collisionRadius, unit, next.targetUnit,
				simulation.getGameTurnTick());
		longWay.aim();
		this.field.gather(this.search.getSquares(next.movementType, false));
		this.search.findCells(this.field, unit.getX(), unit.getY(), longWay.getAheadX(), longWay.getAheadY());
		pot.use(this.search.getLocalNodes());
		if ((this.search.getWay().size() == 0) && !this.search.getLocalSearch().isAtTarget() && longWay.hasMore()
				&& (longWay.getGate() == null) && (longWay.getTerrainVersion() == this.grid.getOverlayVersion())) {
			// something stands on the point ahead, or before it: the way may still lead past that
			this.field.clearUnits();
			longWay.localSearched(tick, pot.getUsed());
			longWay.goAhead();
			player.early.add(next);
			return;
		}
		this.field.clearUnits();
		longWay.localSearched(tick, pot.getUsed());
		final boolean atTarget = this.search.getLocalSearch().isAtTarget();
		final boolean toAhead = this.search.getLocalSearch().isReached();
		final SearchPath way = this.search.getWay();
		final boolean moves = way.size() > 0;
		if (!moves && !atTarget && (longWay.getTerrainVersion() != this.grid.getOverlayVersion())) {
			// something was built on the long way since it was found
			longWay.forget();
			player.early.add(next.as(true));
			return;
		}
		final boolean goesOn = moves && !atTarget && longWay.hasMore();
		final List<CPathPoint> points = new ArrayList<>(way.size());
		final CWayGatePoint gate = toAhead ? longWay.getGate() : null;
		for (int i = 0; i < way.size(); i++) {
			points.add((gate != null) && (i == (way.size() - 1)) ? gate : new CPathPoint(way.getX(i), way.getY(i)));
		}
		answer(next, points, goesOn || atTarget || (toAhead && longWay.isReached() && !longWay.hasMore()),
				simulation);
		final boolean more = longWay.hasMore();
		longWay.setPiece(toAhead, goesOn, !atTarget && !longWay.isReached() && !more, !moves && !atTarget && more);
	}

	/** Leaves out the first points of a local way that the unit can walk past in a straight line from x, y. */
	public void straighten(final CSimulation simulation, final CUnit unit, final CUnit targetUnit,
			final MovementType movementType, final float x, final float y, final List<CPathPoint> way) {
		prepare();
		this.field.set(this.grid, this.worldCollision, movementType, unit.getUnitType().getCollisionSize(), unit,
				targetUnit, simulation.getGameTurnTick());
		if (way.size() > 2) {
			this.field.gather(this.search.getSquares(movementType, false));
		}
		int past = 0;
		while (((past + 1) < way.size()) && !(way.get(past) instanceof CWayGatePoint) && WayStraightener
				.isLineFree(this.grid, this.field, x, y, way.get(past + 1).x, way.get(past + 1).y)) {
			past++;
		}
		this.field.clearUnits();
		if (past > 0) {
			way.subList(0, past).clear();
		}
	}

	private static void answer(final Search next, final List<CPathPoint> points, final boolean reachesGoal,
			final CSimulation simulation) {
		if (points.isEmpty()) {
			// a unit that stays gets the point it stands on
			points.add(new CPathPoint(next.move.getUnit().getX(), next.move.getUnit().getY()));
		}
		next.move.wayPieceFound(next.goal, points, reachesGoal, simulation);
	}
}

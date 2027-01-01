package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distanceToSegment;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CBuildingPlaceSearch;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;

/**
 * Structures the computer player builds: choosing the worker, finding the place in a town and following the worker
 * until the structure is laid down.
 */
final class AIConstruction {
	private static final float BUILDING_GAP = 96f;
	private static final int BUILD_JOB_TIMEOUT_TICKS = CTimer.wholeSteps(90);
	private static final int BUILD_JOB_GRACE_TICKS = CTimer.wholeSteps(2);

	/**
	 * So long a walk given up counts against the worker, and against the site and what is near it: a place in the town is
	 * left for another one after the first, a mine, of which there are few, after the second.
	 */
	private static final int GIVEN_UP_TICKS = CTimer.wholeSteps(300);
	private static final int GIVEN_UP_MINE_WALKS = 2;
	/** With so many given up of late the town is blocked, often by the army that stands in it: the next one waits. */
	private static final int GIVEN_UP_PAUSE_WALKS = 3;
	private static final int GIVEN_UP_PAUSE_TICKS = CTimer.wholeSteps(60);
	private static final float GIVEN_UP_RADIUS = 320f;
	private static final float GIVEN_UP_MINE_RADIUS = 1200f;
	/** Workers from so many places cut off from each other are tried for one building. */
	private static final int MOST_POCKETS = 4;
	/** A worker this near the edge of its site was at it and stopped for another reason. */
	private static final float SITE_REACH = 100f;

	/** Fewer open cells than this are no room for even the smallest structure and the search for its place. */
	private static final int ROOM_CELLS = 64;
	private static final int ROOM_REACH = 12;
	private static final float CELL = 32f;
	private static final float EXPANSION_HALL_LONG = 576f;
	private static final float EXPANSION_HALL_SHORT = 512f;

	/** Recorded: the squares of places lie round a point this far west and south of the hall's centre. */
	private static final float RING_CENTER_SHIFT = 32f;
	private static final float RING_FIRST = 544f;
	private static final float RING_FIRST_10X10 = 512f;
	private static final float RING_LAST = 1800f;
	private static final float RING_STEP = 64f;
	private static final float RING_SITE_STEP = 128f;
	private static final float RING_ACROSS_START = 320f;
	private static final float RING_SOUTH_START = -192f;
	/** The widest whole cells beside the way to the mine that leave all recorded places allowed. */
	private static final float MINE_WAY_GAP = 96f;

	static final int EAST = 0;
	static final int NORTH = 1;
	static final int WEST = 2;
	static final int SOUTH = 3;

	private AIConstruction() {
	}

	/**
	 * @param type null for any worker that can build
	 * @param byDistance whether the nearest worker wins, or the first in the order units are claimed in
	 */
	static CUnit findBuilder(final AIController ai, final CUnitType type, final float x, final float y,
			final int preferredTown, final boolean byDistance) {
		return findBuilder(ai, type, x, y, preferredTown, byDistance, null);
	}

	/** @param without a worker that gets to no place, and neither do those it can walk to; or null */
	private static CUnit findBuilder(final AIController ai, final CUnitType type, final float x, final float y,
			final int preferredTown, final boolean byDistance, final List<CUnit> without) {
		CUnit best = null;
		float bestScore = Float.MAX_VALUE;
		final boolean anyGivenUp = hasGivenUpWalks(ai);
		for (final CUnit unit : AIUnits.inClaimOrder(ai)) {
			if (!ai.isOurs(unit) || unit.isHidden() || ai.isBuildJobWorker(unit) || AIUnits.isBuilding(unit)
					|| ai.attackCaptain.isMember(unit)) {
				continue;
			}
			final AbstractCAbilityBuild build = AIUnits.getBuildAbility(unit);
			if ((build == null) || ((type != null) && !build.getStructuresBuilt().contains(type.getTypeId()))) {
				continue;
			}
			float score = byDistance ? distance(x, y, unit.getX(), unit.getY()) : 0;
			final int[] job = ai.harvestJobs.get(unit);
			if (job == null) {
				score -= 4000;
			}
			else if (job[0] == AIHarvest.WOOD) {
				score -= 2000;
			}
			if ((preferredTown != -1) && (AITowns.townOf(ai, unit.getX(), unit.getY()) != preferredTown)) {
				score += 3000;
			}
			if (hasGivenUp(ai, unit)) {
				score += 10000;
			}
			if ((score < bestScore) && !isWalledIn(ai, unit) && !isCutOffWith(ai, unit, without)
					&& (!anyGivenUp || !isHeld(ai, unit))) {
				bestScore = score;
				best = unit;
			}
		}
		return best;
	}

	/**
	 * A worker that structures laid down around it have shut in never gets to a site: chosen again after each failed
	 * way, it would keep the player from building anything.
	 */
	private static boolean isWalledIn(final AIController ai, final CUnit worker) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		final MovementType movement = worker.getMovementType();
		final int left = grid.getCellX(worker.getX()) - ROOM_REACH;
		final int top = grid.getCellY(worker.getY()) - ROOM_REACH;
		if (!isOpen(grid, movement, left + ROOM_REACH, top + ROOM_REACH)) {
			// a Wisp in its tree or an Acolyte at its mine stands on blocked ground and leaves it when ordered
			return false;
		}
		final int size = (2 * ROOM_REACH) + 1;
		final boolean[] seen = new boolean[size * size];
		final int[] cells = new int[ROOM_CELLS];
		cells[0] = (ROOM_REACH * size) + ROOM_REACH;
		seen[cells[0]] = true;
		int found = 1;
		for (int i = 0; i < found; i++) {
			final int x = cells[i] % size;
			final int y = cells[i] / size;
			if ((x == 0) || (y == 0) || (x == (size - 1)) || (y == (size - 1))) {
				return false;
			}
			for (int side = 0; side < 4; side++) {
				final int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
				final int ny = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
				final int cell = (ny * size) + nx;
				if (seen[cell] || !isOpen(grid, movement, left + nx, top + ny)) {
					continue;
				}
				if (found == ROOM_CELLS) {
					return false;
				}
				seen[cell] = true;
				cells[found++] = cell;
			}
		}
		return true;
	}

	private static boolean isCutOffWith(final AIController ai, final CUnit unit, final List<CUnit> others) {
		if (others != null) {
			for (final CUnit other : others) {
				if (unit == other) {
					return true;
				}
				final AbilityPointTarget place = wayOut(ai, other);
				if (canWalk(ai, unit, place.x, place.y, 0)) {
					return true;
				}
			}
		}
		return false;
	}

	/** In a crowd that stands, or deep in a wood it did not get out of the last time. */
	private static boolean isHeld(final AIController ai, final CUnit worker) {
		return isHemmedIn(ai, worker)
				|| (hasGivenUp(ai, worker) && !ai.simulation.getPathingGrid().isPathable(worker.getX(), worker.getY(),
						worker.getMovementType(), worker.getUnitType().getCollisionSize()));
	}

	/** A Wisp in its tree or an Acolyte at its mine stands on blocked ground: where it comes to when it leaves. */
	private static AbilityPointTarget wayOut(final AIController ai, final CUnit worker) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		final float size = worker.getUnitType().getCollisionSize();
		final AbilityPointTarget place = new AbilityPointTarget(worker.getX(), worker.getY());
		if (!grid.isPathable(place.x, place.y, worker.getMovementType(), size)) {
			int nearest = Integer.MAX_VALUE;
			for (int ring = 1; (ring <= ROOM_REACH) && (nearest == Integer.MAX_VALUE); ring++) {
				for (int y = -ring; y <= ring; y++) {
					for (int x = -ring; x <= ring; x += (Math.abs(y) == ring) ? 1 : (2 * ring)) {
						final int away = (x * x) + (y * y);
						if ((away < nearest) && grid.isPathable(worker.getX() + (x * CELL), worker.getY() + (y * CELL),
								worker.getMovementType(), size)) {
							nearest = away;
							place.x = worker.getX() + (x * CELL);
							place.y = worker.getY() + (y * CELL);
						}
					}
				}
			}
		}
		return place;
	}

	private static boolean canWalk(final AIController ai, final CUnit worker, final float x, final float y,
			final float reach) {
		final AbilityPointTarget from = wayOut(ai, worker);
		return ai.simulation.canWalkBetween(worker, from.x, from.y, x, y, reach);
	}

	/** Whether units that stand around it leave the worker no way out of their crowd, on the cells it really takes. */
	private static boolean isHemmedIn(final AIController ai, final CUnit worker) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		final MovementType movement = worker.getMovementType();
		final int cells = PathingGrid.getFootprintCells(worker.getUnitType().getCollisionSize());
		final int left = grid.getFootprintCellX(worker.getX(), cells) - ROOM_REACH;
		final int top = grid.getFootprintCellY(worker.getY(), cells) - ROOM_REACH;
		final int size = (2 * ROOM_REACH) + 1;
		// the first cells of the footprints that would be on a unit
		final boolean[] seen = new boolean[size * size];
		for (final CUnit unit : ai.simulation.getUnits()) {
			if ((unit != worker) && !unit.isDead() && !unit.isHidden() && !unit.isBuilding()
					&& (unit.getMovementType() == movement) && !CBehaviorMove.isUnderWay(unit)) {
				final int other = PathingGrid.getFootprintCells(unit.getUnitType().getCollisionSize());
				final int unitX = grid.getFootprintCellX(unit.getX(), other) - left;
				final int unitY = grid.getFootprintCellY(unit.getY(), other) - top;
				for (int y = Math.max(0, (unitY - cells) + 1); y < Math.min(size, unitY + other); y++) {
					for (int x = Math.max(0, (unitX - cells) + 1); x < Math.min(size, unitX + other); x++) {
						seen[(y * size) + x] = true;
					}
				}
			}
		}
		final int[] found = new int[size * size];
		int count = 1;
		found[0] = (ROOM_REACH * size) + ROOM_REACH;
		if (!grid.isFootprintPathable(left + ROOM_REACH, top + ROOM_REACH, cells, movement)) {
			return false;
		}
		seen[found[0]] = true;
		for (int i = 0; i < count; i++) {
			final int x = found[i] % size;
			final int y = found[i] / size;
			if ((x == 0) || (y == 0) || (x == (size - 1)) || (y == (size - 1))) {
				return false;
			}
			for (int side = 0; side < 4; side++) {
				final int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
				final int ny = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
				final int cell = (ny * size) + nx;
				if (!seen[cell] && grid.isFootprintPathable(left + nx, top + ny, cells, movement)) {
					seen[cell] = true;
					found[count++] = cell;
				}
			}
		}
		return true;
	}

	private static boolean isOpen(final PathingGrid grid, final MovementType movement, final int x, final int y) {
		return (x >= 0) && (y >= 0) && (x < grid.getWidth()) && (y < grid.getHeight())
				&& movement.isPathable(grid.getCellPathing(x, y));
	}

	static boolean buildStructures(final AIController ai, final int qty, final CUnitType type, final int townId) {
		if (!AIProduction.requirementsMet(ai, type)) {
			return false;
		}
		// Measured: one builder at a time; until it has laid its structure down, another structure is refused.
		if (AIProduction.canAfford(ai, type) && (hasBuilderOnTheWay(ai) || isPausing(ai))) {
			return false;
		}
		int started = 0;
		for (int i = 0; i < qty; i++) {
			if (!AIProduction.canAfford(ai, type)) {
				// Measured: short of money it is still true, with nothing started.
				return true;
			}
			AITown town = AITowns.getTown(ai, townId == -1 ? 0 : townId);
			if (type.isCanBeBuiltOnThem() && (townId == -1)) {
				town = AITowns.townNeedingOverlay(ai);
			}
			if (town == null) {
				break;
			}
			CUnit builder = findBuilder(ai, type, town.getCenterX(), town.getCenterY(), town.getId(), false);
			AbilityPointTarget location = builder == null ? null : findLocation(ai, type, builder, town);
			if ((builder != null) && (location == null) && hasGivenUpWalks(ai)) {
				final List<CUnit> cutOff = new ArrayList<>(MOST_POCKETS);
				while ((builder != null) && (location == null) && (cutOff.size() < (MOST_POCKETS - 1))) {
					cutOff.add(builder);
					builder = findBuilder(ai, type, town.getCenterX(), town.getCenterY(), town.getId(), false, cutOff);
					location = builder == null ? null : findLocation(ai, type, builder, town);
				}
			}
			if ((location == null) || !orderBuild(ai, builder, type, location, town.getId())) {
				break;
			}
			started++;
		}
		return started > 0;
	}

	private static AbilityPointTarget findLocation(final AIController ai, final CUnitType type, final CUnit builder,
			final AITown town) {
		if (type.isCanBeBuiltOnThem() || (type.getClassifications().contains(CUnitClassification.TOWNHALL)
				&& !AITowns.townHasHall(ai, town.getId()))) {
			return findTownStructureLocation(ai, type, builder, town);
		}
		return findBuildLocation(ai, type, builder, town);
	}

	static boolean orderBuild(final AIController ai, final CUnit builder, final CUnitType type,
			final AbilityPointTarget location, final int town) {
		if (!builder.order(ai.simulation, type.getTypeId().getValue(), location)) {
			return false;
		}
		ai.harvestJobs.remove(builder);
		ai.buildJobs.add(
				new AIBuildJob(builder, type, location.x, location.y, town, ai.simulation.getGameTurnTick()));
		ai.countCache.clear();
		return true;
	}

	static boolean isLaidDown(final AIController ai, final AIBuildJob job) {
		for (final CUnit unit : ai.simulation.getUnitsOf(ai.playerIndex)) {
			if (ai.isOurs(unit) && unit.getTypeId().equals(job.getTypeId())
					&& (distance(unit.getX(), unit.getY(), job.getX(), job.getY()) < 64)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasBuilderOnTheWay(final AIController ai) {
		updateBuildJobs(ai);
		return !ai.buildJobs.isEmpty();
	}

	static boolean isBuilderOnTheWayTo(final AIController ai, final AITown town) {
		for (final AIBuildJob job : ai.buildJobs) {
			if (job.getTown() == town.getId()) {
				return true;
			}
		}
		return false;
	}

	static boolean canBeBuiltByUs(final AIController ai, final CUnitType type) {
		for (final CUnit unit : ai.simulation.getUnitsOf(ai.playerIndex)) {
			if (ai.isOurs(unit)) {
				final AbstractCAbilityBuild build = AIUnits.getBuildAbility(unit);
				if ((build != null) && build.getStructuresBuilt().contains(type.getTypeId())) {
					return true;
				}
			}
		}
		return false;
	}

	static void updateBuildJobs(final AIController ai) {
		final int tick = ai.simulation.getGameTurnTick();
		for (final Iterator<AIBuildJob> iterator = ai.buildJobs.iterator(); iterator.hasNext();) {
			final AIBuildJob job = iterator.next();
			final CUnit worker = job.getWorker();
			boolean finished = !ai.isOurs(worker) || isLaidDown(ai, job)
					|| ((tick - job.getIssuedTick()) > BUILD_JOB_TIMEOUT_TICKS);
			if (!finished && ((tick - job.getIssuedTick()) > BUILD_JOB_GRACE_TICKS)) {
				final COrder order = worker.getCurrentOrder();
				finished = (order == null) || (order.getOrderId() != job.getTypeId().getValue());
				finished &= !AIUnits.isBuilding(worker);
				if (finished && AIUnits.isIdle(worker) && !worker.isHidden() && isFarFromSite(worker, job)) {
					rememberWalk(ai, job);
				}
			}
			if (finished) {
				iterator.remove();
			}
		}
	}

	private static boolean isFarFromSite(final CUnit worker, final AIBuildJob job) {
		return distance(worker.getX(), worker.getY(), job.getX(), job.getY()) > (SITE_REACH
				+ Math.max(halfWidth(job.getType()), halfHeight(job.getType())));
	}

	/** The search for a place would find the same one again at once, and the worker walk there in vain for ever. */
	private static void rememberWalk(final AIController ai, final AIBuildJob job) {
		if (ai.givenUpWalks == null) {
			ai.givenUpWalks = new ArrayList<>();
		}
		ai.givenUpWalks.removeIf((walk) -> (ai.ticks - walk[2]) > GIVEN_UP_TICKS);
		// The site is not to blame when the units around hold the worker.
		final boolean hemmedIn = isHemmedIn(ai, job.getWorker());
		ai.givenUpWalks.add(new int[] { hemmedIn ? Integer.MAX_VALUE : (int) job.getX(),
				hemmedIn ? Integer.MAX_VALUE : (int) job.getY(), ai.ticks, job.getWorker().getHandleId() });
	}

	private static boolean isOutOfReach(final AIController ai, final float x, final float y, final float radius,
			final int walks) {
		if (ai.givenUpWalks == null) {
			return false;
		}
		int count = 0;
		for (final int[] walk : ai.givenUpWalks) {
			if (((ai.ticks - walk[2]) <= GIVEN_UP_TICKS) && (distance(x, y, walk[0], walk[1]) < radius)) {
				count++;
			}
		}
		return count >= walks;
	}

	/** After walks in vain one after the other, for a new town as for any other structure. */
	static boolean isPausing(final AIController ai) {
		if (!hasGivenUpWalks(ai)
				|| ((ai.ticks - ai.givenUpWalks.get(ai.givenUpWalks.size() - 1)[2]) >= GIVEN_UP_PAUSE_TICKS)) {
			return false;
		}
		int count = 0;
		for (final int[] walk : ai.givenUpWalks) {
			if ((ai.ticks - walk[2]) <= GIVEN_UP_TICKS) {
				count++;
			}
		}
		return count >= GIVEN_UP_PAUSE_WALKS;
	}

	private static boolean hasGivenUpWalks(final AIController ai) {
		return (ai.givenUpWalks != null) && !ai.givenUpWalks.isEmpty()
				&& ((ai.ticks - ai.givenUpWalks.get(ai.givenUpWalks.size() - 1)[2]) <= GIVEN_UP_TICKS);
	}

	/** Once a walk was given up only what the worker can walk to is a place for it. */
	private static boolean isCutOff(final AIController ai, final CUnit builder, final float x, final float y) {
		return hasGivenUpWalks(ai) && !canWalk(ai, builder, x, y, 0);
	}

	/** It may be the worker that has no way out, not the site that has none in: another one goes first. */
	private static boolean hasGivenUp(final AIController ai, final CUnit worker) {
		if (ai.givenUpWalks != null) {
			for (final int[] walk : ai.givenUpWalks) {
				if ((walk[3] == worker.getHandleId()) && ((ai.ticks - walk[2]) <= GIVEN_UP_TICKS)) {
					return true;
				}
			}
		}
		return false;
	}

	private static int halfWidth(final CUnitType type) {
		final ArgbImage map = type.getBuildingPathingPixelMap();
		return map == null ? 64 : (map.getWidth() * 16);
	}

	private static int halfHeight(final CUnitType type) {
		final ArgbImage map = type.getBuildingPathingPixelMap();
		return map == null ? 64 : (map.getHeight() * 16);
	}

	private static boolean isObstructed(final AIController ai, final CUnitType type, final CUnit builder,
			final float x, final float y) {
		return AbstractCAbilityBuild.isBuildLocationObstructed(ai.simulation, type, type.getBuildingPathingPixelMap(),
				type.isCanBeBuiltOnThem(), x, y, builder, BuildOnBuildingIntersector.INSTANCE.reset(x, y));
	}

	/** The same without the distances to gold mines and to water. */
	private static boolean isGroundObstructed(final AIController ai, final CUnitType type, final CUnit builder,
			final float x, final float y) {
		return AbstractCAbilityBuild.isBuildGroundObstructed(ai.simulation, type, type.getBuildingPathingPixelMap(),
				type.isCanBeBuiltOnThem(), x, y, builder, BuildOnBuildingIntersector.INSTANCE.reset(x, y), false);
	}

	private static boolean overlapsBuildJob(final AIController ai, final CUnitType type, final float x,
			final float y) {
		for (final AIBuildJob job : ai.buildJobs) {
			if ((Math.abs(job.getX() - x) < (halfWidth(type) + halfWidth(job.getType()) + 64))
					&& (Math.abs(job.getY() - y) < (halfHeight(type) + halfHeight(job.getType()) + 64))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Haunted mines go on the gold mine, town halls at a mining distance from it; the start town's hall goes back
	 * to the start location.
	 */
	static AbilityPointTarget findTownStructureLocation(final AIController ai, final CUnitType type,
			final CUnit builder, final AITown town) {
		if (type.isCanBeBuiltOnThem()) {
			final CUnit mine = town.getMine();
			return (mine == null) || isOutOfReach(ai, mine.getX(), mine.getY(), GIVEN_UP_RADIUS, GIVEN_UP_MINE_WALKS)
					|| (hasGivenUpWalks(ai) && !canWalk(ai, builder, mine.getX(), mine.getY(),
							halfWidth(mine.getUnitType()) + SITE_REACH)) ? null
					: new AbilityPointTarget(mine.getX(), mine.getY());
		}
		if (town.getId() == 0) {
			final AbilityPointTarget start = new AbilityPointTarget(town.getX(), town.getY());
			AbstractCAbilityBuild.roundTargetPoint(start, type);
			if (!isObstructed(ai, type, builder, start.x, start.y)
					&& !isOutOfReach(ai, start.x, start.y, GIVEN_UP_RADIUS, 1) && !isCutOff(ai, builder, start.x, start.y)) {
				return start;
			}
		}
		final CUnit mine = town.getMine();
		if ((mine == null) || isOutOfReach(ai, mine.getX(), mine.getY(), GIVEN_UP_MINE_RADIUS, GIVEN_UP_MINE_WALKS)) {
			return null;
		}
		final float minRadius = halfWidth(mine.getUnitType()) + halfWidth(type) + 160;
		final float middleX = mapCenterX(ai) - mine.getX();
		final float middleY = mapCenterY(ai) - mine.getY();
		float awayAngle = (float) StrictMath.atan2(middleY, middleX);
		if (town.getId() != 0) {
			// Measured: an expansion's hall stands on a diagonal from its mine, in the quarter towards the map's middle.
			// Which of the two offsets is the longer one is not measured: here the one along the longer way to the middle.
			final boolean wide = Math.abs(middleX) >= Math.abs(middleY);
			final float offsetX = (wide ? EXPANSION_HALL_LONG : EXPANSION_HALL_SHORT) * ((middleX < 0) ? -1 : 1);
			final float offsetY = (wide ? EXPANSION_HALL_SHORT : EXPANSION_HALL_LONG) * ((middleY < 0) ? -1 : 1);
			final AbilityPointTarget diagonal = new AbilityPointTarget(mine.getX() + offsetX, mine.getY() + offsetY);
			AbstractCAbilityBuild.roundTargetPoint(diagonal, type);
			if (isSiteFree(ai, type, builder, CBuildingPlaceSearch.minesToAvoid(ai.simulation, type), diagonal)) {
				return diagonal;
			}
			awayAngle = (float) StrictMath.atan2(offsetY, offsetX);
		}
		return searchLocation(ai, type, builder, mine.getX(), mine.getY(), minRadius, minRadius + 384, awayAngle);
	}

	/** Whether nothing stands there, nobody is about to build there and a cell of room is left around it. */
	private static boolean isSiteFree(final AIController ai, final CUnitType type, final CUnit builder,
			final List<CUnit> minesToAvoid, final AbilityPointTarget point) {
		return isPlaceFree(ai, type, builder, minesToAvoid, point) && (type.isCanBeBuiltOnThem()
				|| (!isGroundObstructed(ai, type, builder, point.x + BUILDING_GAP, point.y)
						&& !isGroundObstructed(ai, type, builder, point.x - BUILDING_GAP, point.y)
						&& !isGroundObstructed(ai, type, builder, point.x, point.y + BUILDING_GAP)
						&& !isGroundObstructed(ai, type, builder, point.x, point.y - BUILDING_GAP)));
	}

	private static boolean isPlaceFree(final AIController ai, final CUnitType type, final CUnit builder,
			final List<CUnit> minesToAvoid, final AbilityPointTarget point) {
		return (type.isCanBeBuiltOnThem() || !CBuildingPlaceSearch.isMineNear(minesToAvoid, point.x, point.y))
				&& !overlapsBuildJob(ai, type, point.x, point.y)
				&& !isOutOfReach(ai, point.x, point.y, GIVEN_UP_RADIUS, 1)
				&& !isGroundObstructed(ai, type, builder, point.x, point.y)
				&& !CBuildingPlaceSearch.isTooFarFromWater(ai.simulation, type, point.x, point.y)
				&& !isCutOff(ai, builder, point.x, point.y);
	}

	private static float mapCenterX(final AIController ai) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		return (grid.getWorldX(0) + grid.getWorldX(grid.getWidth() - 1)) / 2;
	}

	private static float mapCenterY(final AIController ai) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		return (grid.getWorldY(0) + grid.getWorldY(grid.getHeight() - 1)) / 2;
	}

	/**
	 * Squares round the hall, the smallest first; on each the side toward the gold mine (or the middle of the map), the
	 * one opposite, then the other two.
	 */
	private static AbilityPointTarget findBuildLocation(final AIController ai, final CUnitType type,
			final CUnit builder, final AITown town) {
		final float cx = town.getCenterX();
		final float cy = town.getCenterY();
		final CUnit mine = town.getMine();
		final float towardX = (mine == null ? mapCenterX(ai) : mine.getX()) - cx;
		final float towardY = (mine == null ? mapCenterY(ai) : mine.getY()) - cy;
		final int first = firstSide(towardX, towardY);
		final boolean firstIsAcross = (first == EAST) || (first == WEST);
		final int third = firstIsAcross ? (towardY >= 0 ? SOUTH : NORTH) : (towardX >= 0 ? WEST : EAST);
		final List<CUnit> minesToAvoid = CBuildingPlaceSearch.minesToAvoidAlsoTaken(ai.simulation, type);
		final AbilityPointTarget point = new AbilityPointTarget(0, 0);
		final boolean is10x10 = (halfWidth(type) == 160) && (halfHeight(type) == 160);
		for (float ring = is10x10 ? RING_FIRST_10X10 : RING_FIRST; ring <= RING_LAST; ring += RING_STEP) {
			for (int i = 0; i < 4; i++) {
				final int side = ((i < 2 ? first : third) + ((i & 1) * 2)) & 3;
				final boolean across = (side == EAST) || (side == WEST);
				final float out = ((side == EAST) || (side == NORTH) ? ring : -ring) - RING_CENTER_SHIFT;
				// the corners belong to the east and west sides
				final int steps = (int) ((across ? ring : ring - RING_STEP) / RING_SITE_STEP);
				for (int step = 0; step <= (2 * steps); step++) {
					final float along = alongSide(side, step, steps * RING_SITE_STEP);
					if (Math.abs(along) > (steps * RING_SITE_STEP)) {
						break;
					}
					point.x = cx + (across ? out : along);
					point.y = cy + (across ? along : out);
					AbstractCAbilityBuild.roundTargetPoint(point, type);
					if (isTownSite(ai, type, builder, town, minesToAvoid, point)) {
						return point;
					}
				}
			}
		}
		return null;
	}

	/**
	 * How far from the middle of its side a place is; beyond the limit once the side has no more. Recorded: the east and
	 * west sides are filled from 320 above the hall's middle downward, the south side from 192 west of it eastward. The
	 * few places on the other side of the start come after those. The north side goes from its middle outward.
	 */
	private static float alongSide(final int side, final int step, final float limit) {
		if (side == NORTH) {
			return ((step & 1) == 0 ? -1 : 1) * ((step + 1) / 2) * RING_SITE_STEP;
		}
		final float start = side == SOUTH ? RING_SOUTH_START : RING_ACROSS_START;
		final int way = side == SOUTH ? 1 : -1;
		final int onward = (int) ((limit - (way * start)) / RING_SITE_STEP);
		return start + (way * (step <= onward ? step : onward - step) * RING_SITE_STEP);
	}

	/**
	 * Recorded: with the mine north-east of the hall the east side comes first, with it south-west the south side. For
	 * other directions the side the mine is farthest out on.
	 */
	private static int firstSide(final float towardX, final float towardY) {
		final float acrossX = Math.abs(towardX);
		final float acrossY = Math.abs(towardY);
		final boolean diagonal = (2 * Math.min(acrossX, acrossY)) >= Math.max(acrossX, acrossY);
		if (diagonal && ((towardX > 0) == (towardY > 0))) {
			return towardX > 0 ? EAST : SOUTH;
		}
		if (acrossX >= acrossY) {
			return towardX >= 0 ? EAST : WEST;
		}
		return towardY >= 0 ? NORTH : SOUTH;
	}

	/**
	 * Whether the place is free and off the way between mine and hall. Recorded: the structures of a town stand wall
	 * to wall, also where the army gathers.
	 */
	static boolean isTownSite(final AIController ai, final CUnitType type, final CUnit builder, final AITown town,
			final List<CUnit> minesToAvoid, final AbilityPointTarget point) {
		final float cx = town.getCenterX();
		final float cy = town.getCenterY();
		final CUnit mine = town.getMine();
		final float size = Math.max(halfWidth(type), halfHeight(type));
		if ((mine != null) && (distanceToSegment(point.x, point.y, cx, cy, mine.getX(),
				mine.getY()) < (size + MINE_WAY_GAP))) {
			return false;
		}
		return isPlaceFree(ai, type, builder, minesToAvoid, point);
	}

	private static boolean isWhereTheArmyGathers(final AIController ai, final float size,
			final AbilityPointTarget point) {
		return ai.attackCaptain.isHomeSet() && (distance(point.x, point.y, ai.attackCaptain.getHomeX(),
				ai.attackCaptain.getHomeY()) < (size + 400f));
	}

	/**
	 * Rings outward from the center, starting each ring at the preferred angle, for the first spot that is free
	 * with a cell of room around it and is not taken by another worker's pending building. A hall keeps the distance to gold mines that an order asks for,
	 * from its own place, not from the room around it.
	 */
	private static AbilityPointTarget searchLocation(final AIController ai, final CUnitType type,
			final CUnit builder, final float cx, final float cy, final float minRadius, final float maxRadius,
			final float preferredAngle) {
		final AbilityPointTarget point = new AbilityPointTarget(0, 0);
		final List<CUnit> minesToAvoid = CBuildingPlaceSearch.minesToAvoidAlsoTaken(ai.simulation, type);
		final float size = Math.max(halfWidth(type), halfHeight(type));
		for (float radius = minRadius; radius <= maxRadius; radius += 64f) {
			final int steps = Math.max(8, (int) ((2 * Math.PI * radius) / 96f));
			for (int step = 0; step < steps; step++) {
				final int side = ((step & 1) == 0) ? 1 : -1;
				final double angle = preferredAngle + (side * ((step + 1) / 2) * ((2 * Math.PI) / steps));
				point.x = cx + (float) (StrictMath.cos(angle) * radius);
				point.y = cy + (float) (StrictMath.sin(angle) * radius);
				AbstractCAbilityBuild.roundTargetPoint(point, type);
				if (isWhereTheArmyGathers(ai, size, point)) {
					continue;
				}
				if (!isSiteFree(ai, type, builder, minesToAvoid, point)) {
					continue;
				}
				return new AbilityPointTarget(point.x, point.y);
			}
		}
		return null;
	}
}

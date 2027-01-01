package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.LongWay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;

/**
 * With the two-stage search: units ordered together have one long way, and take up their formation anew at every point
 * some way ahead on it. Each of them finds its own way to its place there. The next point follows when one of them has
 * come to its place and the others are near theirs, or a while after that.
 */
final class CGroupMarch {
	/** How far from its place a unit may be when the group goes on without waiting for it. */
	private static final float NEAR_PLACE = 512f;
	/** Walk ticks after the first unit came to its place. */
	private static final int NEXT_POINT_TICKS = 99;
	/** Walk ticks for which nobody waits for those before it, once something has held one of them up. */
	private static final int OUT_OF_ORDER_TICKS = 66;
	/** How much room a unit leaves before itself and behind. */
	private static final float ROOM = 32f;

	private final CGroupMove group;
	private final List<CUnit> units;
	private final CPathPoint[] places;
	private final boolean[] there;
	private final LongWay way;
	private float pointX;
	private float pointY;
	private float directionX;
	private float directionY;
	private int firstThereTick;
	private int heldUpTick = Integer.MIN_VALUE / 2;
	private int lastEndTick = Integer.MIN_VALUE / 2;
	private int step = -1;

	CGroupMarch(final CSimulation simulation, final CGroupMove group, final List<CUnit> units, final LongWay way,
			final float middleX, final float middleY) {
		this.group = group;
		this.units = units;
		this.places = new CPathPoint[units.size()];
		this.there = new boolean[units.size()];
		this.way = way;
		this.pointX = middleX;
		this.pointY = middleY;
		goOn(simulation);
	}

	private void goOn(final CSimulation simulation) {
		this.way.goAhead();
		final float x = this.way.getAheadX();
		final float y = this.way.getAheadY();
		final float wayX = x - this.pointX;
		final float wayY = y - this.pointY;
		final float length = (float) Math.sqrt((wayX * wayX) + (wayY * wayY));
		if (length > 0) {
			this.directionX = wayX / length;
			this.directionY = wayY / length;
		}
		this.pointX = x;
		this.pointY = y;
		this.firstThereTick = 0;
		this.units.removeIf((unit) -> !isOnTheWay(unit) && !this.group.isFighting(unit));
		final float[] slots = CGroupMove.formationSlots(simulation, this.units, x, y, this.directionX, this.directionY, false);
		for (int i = 0; i < this.units.size(); i++) {
			this.places[i] = new CPathPoint(slots[i * 2], slots[(i * 2) + 1]);
			this.there[i] = false;
		}
	}

	private boolean isOnTheWay(final CUnit unit) {
		return !unit.isDead() && !unit.isLoaded() && !unit.isRemovedFromGame() && (unit.getMoveBehavior() != null)
				&& (unit.getCurrentBehavior() == unit.getMoveBehavior())
				&& (unit.getMoveBehavior().getGroup() == this.group) && !unit.getMoveBehavior().goesOnByCells();
	}

	/** Whether the places are those at the end of the way. */
	boolean isLastPoint() {
		return !this.way.hasMoreAhead();
	}

	/** What the others know of their places stays as it is. */
	void letGo(final CUnit unit) {
		final int index = this.units.indexOf(unit);
		if (index < 0) {
			return;
		}
		this.units.remove(index);
		for (int i = index; i < this.units.size(); i++) {
			this.places[i] = this.places[i + 1];
			this.there[i] = this.there[i + 1];
		}
	}

	/** Where the unit goes next; null for one that has left the group's way for a while and is to go on by itself. */
	CPathPoint getPlace(final CUnit unit) {
		final int index = this.units.indexOf(unit);
		return index < 0 ? null : this.places[index];
	}

	boolean isThere(final CUnit unit) {
		final int index = this.units.indexOf(unit);
		return (index >= 0) && this.there[index];
	}

	/** The unit has come to its place, or as near to it as it gets. */
	void comesToPlace(final CSimulation simulation, final CUnit unit) {
		final int index = this.units.indexOf(unit);
		if (index >= 0) {
			this.there[index] = true;
			if (this.firstThereTick == 0) {
				this.firstThereTick = TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick());
			}
		}
	}

	/** Once in every step: whether the group goes on to its next point. */
	void update(final CSimulation simulation) {
		if (this.step == simulation.getGameTurnTick()) {
			return;
		}
		this.step = simulation.getGameTurnTick();
		final int tick = TwoStagePathing.walkTick(simulation, this.step);
		for (final CUnit unit : this.units) {
			if (isOnTheWay(unit) && unit.getMoveBehavior().isHeldUp()) {
				this.heldUpTick = tick;
			}
		}
		if ((this.firstThereTick == 0) || isLastPoint()) {
			return;
		}
		if ((tick - this.firstThereTick) <= NEXT_POINT_TICKS && isInOrder(tick)) {
			for (int i = 0; i < this.units.size(); i++) {
				final CUnit unit = this.units.get(i);
				if (!this.there[i] && isOnTheWay(unit)
						&& (unit.distance(this.places[i].x, this.places[i].y) >= NEAR_PLACE)) {
					return;
				}
			}
		}
		goOn(simulation);
		for (final CUnit unit : new ArrayList<>(this.units)) {
			if (isOnTheWay(unit)) {
				unit.getMoveBehavior().goOnWithGroup(simulation);
			}
		}
	}

	private boolean isInOrder(final int tick) {
		return (tick - this.heldUpTick) >= OUT_OF_ORDER_TICKS;
	}

	/** Whether a unit that belongs further to the front has yet to get past this one. */
	boolean standsBefore(final CSimulation simulation, final CUnit unit) {
		if (!isInOrder(TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick()))) {
			return false;
		}
		final int rank = simulation.getUnitData().getFormationRank(unit.getTypeId());
		if (rank == 0) {
			return false;
		}
		final float front = along(unit) + unit.getUnitType().getCollisionSize() + ROOM;
		for (int i = 0; i < this.units.size(); i++) {
			final CUnit other = this.units.get(i);
			if (!this.there[i] && isOnTheWay(other)
					&& (simulation.getUnitData().getFormationRank(other.getTypeId()) < rank)
					&& ((along(other) - other.getUnitType().getCollisionSize() - ROOM) < front)) {
				return true;
			}
		}
		return false;
	}

	private float along(final CUnit unit) {
		return (unit.getX() * this.directionX) + (unit.getY() * this.directionY);
	}

	/** Whether a unit that cannot come to its place at the end ends its order; if not, it tries on. */
	boolean letsGo(final CSimulation simulation, final CUnit unit) {
		final int tick = TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick());
		final CPathPoint place = getPlace(unit);
		int underWay = 0;
		for (final CUnit other : this.units) {
			underWay += isOnTheWay(other) ? 1 : 0;
		}
		if ((place == null) || (underWay < 2) || (unit.distance(place.x, place.y) <= END_NEAR_PLACE)
				|| ((tick - this.lastEndTick) > END_APART_TICKS)) {
			this.lastEndTick = tick;
			return true;
		}
		return false;
	}

	private static final float END_NEAR_PLACE = 512f;
	private static final int END_APART_TICKS = 19;

	void ends(final CSimulation simulation) {
		this.lastEndTick = TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick());
	}
}

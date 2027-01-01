package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.WarsmashConstants;

/**
 * Flyers and ships that stand close push each other apart, by the repulse fields of their types. A walking unit neither
 * pushes nor is pushed. Every value is measured in pathing cells of 32.
 */
final class CRepulsion {
	private static final float CELL = 32f;
	/** A unit is looked at once in this many milliseconds. */
	private static final int PERIOD_MILLIS = 60;
	/** The looks a unit that walked or came to rest lets pass. */
	private static final int REST = 7;
	private static final float DECAY = 0.7f;
	private static final float WEIGHT = 0.4f;
	private static final float LEAST_PUSH = 0.01f;
	/** The values of repulseParam that push; how far and how much goes by them. */
	private static final int PARAMS = 5;
	private static final float SAME_PLACE = 0.001f;
	private static final double GOLDEN_ANGLE = 2.399963229728653;

	private CRepulsion() {
	}

	static void update(final CSimulation game) {
		final int tick = game.getGameTurnTick();
		final int millis = StrictMath.round(WarsmashConstants.SIMULATION_STEP_TIME * 1000);
		if (((tick + 1L) * millis / PERIOD_MILLIS) == (((long) tick * millis) / PERIOD_MILLIS)) {
			return;
		}
		// Who walks is settled before anyone is pushed: a push is a step as well.
		final List<CUnit> standing = new ArrayList<>();
		final List<CUnit> walking = new ArrayList<>();
		final List<CUnit> units = game.getUnits();
		for (int i = 0; i < units.size(); i++) {
			final CUnit unit = units.get(i);
			if (takesPart(unit)) {
				(unit.walkedAt(tick) ? walking : standing).add(unit);
			}
		}
		for (int i = 0; i < walking.size(); i++) {
			final CUnit unit = walking.get(i);
			if (unit.repulseRest > 0) {
				unit.repulseRest--;
			}
			else {
				unit.restRepulsion(REST);
			}
		}
		for (int i = 0; i < standing.size(); i++) {
			look(game, standing.get(i), standing);
		}
	}

	private static boolean takesPart(final CUnit unit) {
		final CUnitType type = unit.getUnitType();
		return type.isRepulsing() && (type.getRepulseParam() >= 0) && (type.getRepulseParam() < PARAMS)
				&& !unit.isDead() && !unit.isHidden() && !unit.isPaused() && !unit.isMovementDisabled() && !unit.isPathingDisabled();
	}

	private static void look(final CSimulation game, final CUnit unit, final List<CUnit> standing) {
		if (unit.repulseRest > 0) {
			unit.repulseRest--;
			return;
		}
		if ((unit.repulseX != 0) || (unit.repulseY != 0)) {
			move(game, unit, unit.getX() + (unit.repulseX * CELL), unit.getY() + (unit.repulseY * CELL));
		}
		final CUnitType type = unit.getUnitType();
		final int param = type.getRepulseParam();
		final float radius = param == 0 ? 5 : 6 + param;
		float x = unit.repulseX;
		float y = unit.repulseY;
		final float reach = radius * CELL;
		for (int i = 0; i < standing.size(); i++) {
			final CUnit other = standing.get(i);
			if ((Math.abs(unit.getX() - other.getX()) >= reach) || (Math.abs(unit.getY() - other.getY()) >= reach)) {
				continue;
			}
			final CUnitType otherType = other.getUnitType();
			if ((other == unit) || (otherType.getRepulseGroup() != type.getRepulseGroup())
					|| (otherType.getRepulsePrio() < type.getRepulsePrio())
					|| (otherType.getCollisionSize() <= 0)) {
				continue;
			}
			float dx = (unit.getX() - other.getX()) / CELL;
			float dy = (unit.getY() - other.getY()) / CELL;
			float distance = (float) StrictMath.sqrt((dx * dx) + (dy * dy));
			if (distance < SAME_PLACE) {
				// Two units on one spot part by a direction of their own, the opposite one for each.
				final int low = Math.min(unit.getHandleId(), other.getHandleId());
				final int high = Math.max(unit.getHandleId(), other.getHandleId());
				final double angle = ((low * 31) + high) * GOLDEN_ANGLE;
				final float side = unit.getHandleId() == low ? 1 : -1;
				dx = (float) StrictMath.cos(angle) * side;
				dy = (float) StrictMath.sin(angle) * side;
				distance = 0;
			}
			else {
				dx /= distance;
				dy /= distance;
			}
			if (distance < radius) {
				final float near = 1 - (distance / radius);
				final float weight = WEIGHT * near * near;
				x += dx * weight;
				y += dy * weight;
			}
		}
		final float length = (float) StrictMath.sqrt((x * x) + (y * y));
		final float decayed = length * DECAY;
		if (decayed < LEAST_PUSH) {
			unit.restRepulsion(REST);
			return;
		}
		final float scale = Math.min(decayed, param == 0 ? 0.5f : 0.2f) / length;
		unit.repulseX = x * scale;
		unit.repulseY = y * scale;
	}

	private static void move(final CSimulation game, final CUnit unit, final float x, final float y) {
		if (game.getPathingGrid().contains(x, y) && game.getPathingGrid().isPathable(x, y, unit.getMovementType(),
				unit.getUnitType().getCollisionSize())) {
			unit.walkTo(x, y, game.getWorldCollision(), game.getRegionManager(), game.getGameTurnTick());
		}
	}
}

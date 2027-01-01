package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

class FootprintUnitsTest {
	private static final float CELL = CPathfindingEquivalenceTest.CELL;

	private static Object state(final String name) throws ReflectiveOperationException {
		final java.lang.reflect.Constructor<?> constructor = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation." + name).getDeclaredConstructor();
		constructor.setAccessible(true);
		return constructor.newInstance();
	}

	private static CUnit unit(final float x, final float y) throws ReflectiveOperationException {
		return unit(x, y, 16f);
	}

	private static CUnit unit(final float x, final float y, final float collisionSize)
			throws ReflectiveOperationException {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", state("CUnitPlacementState"));
		TestObjects.set(unit, "death", state("CUnitDeathState"));
		TestObjects.set(unit, "movement", state("CUnitMovementState"));
		TestObjects.set(unit, "orders", state("CUnitOrderState"));
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "playerIndex", 0);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		return unit;
	}

	@Test
	void aStepOnTheCellsAUnitHoldsAlreadyAsksNobody() throws Exception {
		final int size = 32;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final CUnit other = unit(10 * CELL, 12 * CELL);
		collision.addUnit(other);
		final int cells = PathingGrid.getFootprintCells(16f);
		final float x = other.getX() - 2;
		final float y = other.getY() - 2;
		// without its type the other one cannot be asked
		final Object type = TestObjects.get(other, "unitType");
		TestObjects.set(other, "unitType", null);
		assertFalse(collision.intersectsFootprintFrom(grid, x + 1, y + 1, x, y, cells, null, MovementType.FOOT));
		TestObjects.set(other, "unitType", type);
		assertNull(collision.getFootprintBlocker());
		assertTrue(collision.intersectsFootprintOtherThan(grid, x, y, cells, null, MovementType.FOOT));
	}

	/** Blocked is a step onto more of the other one's cells that does not lead away from it. */
	@Test
	void aStepIsBlockedByTheUnitItComesOnto() throws Exception {
		final int size = 32;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final Random random = new Random(3);
		int blocked = 0;
		for (int i = 0; i < 20000; i++) {
			final float half = 16f * (1 + random.nextInt(3));
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			final CUnit other = unit(500 + (random.nextFloat() * 60), 500 + (random.nextFloat() * 60), half);
			collision.addUnit(other);
			final int cells = PathingGrid.getFootprintCells(half);
			final int own = PathingGrid.getFootprintCells(16f);
			final float fromX = 400 + (random.nextFloat() * 260);
			final float fromY = 400 + (random.nextFloat() * 260);
			final float toX = fromX + (random.nextFloat() * 40) - 20;
			final float toY = fromY + (random.nextFloat() * 40) - 20;
			boolean more = false;
			boolean before = false;
			for (int cx = 0; cx < cells; cx++) {
				for (int cy = 0; cy < cells; cy++) {
					final int atX = grid.getFootprintCellX(other.getX(), cells) + cx;
					final int atY = grid.getFootprintCellY(other.getY(), cells) + cy;
					final boolean held = holds(grid, fromX, fromY, own, atX, atY);
					before |= held;
					more |= !held && holds(grid, toX, toY, own, atX, atY);
				}
			}
			final boolean away = Math.hypot(toX - other.getX(), toY - other.getY()) >= Math
					.hypot(fromX - other.getX(), fromY - other.getY());
			final boolean expected = more && !(before && away);
			assertEquals(expected, collision.intersectsFootprintFrom(grid, fromX, fromY, toX, toY, own, null,
					MovementType.FOOT), "step " + i);
			assertEquals(expected ? other : null, collision.getFootprintBlocker(), "step " + i);
			blocked += expected ? 1 : 0;
		}
		assertTrue(blocked > 500, blocked + " blocked");
	}

	private static boolean holds(final PathingGrid grid, final float x, final float y, final int cells, final int atX,
			final int atY) {
		final int firstX = grid.getFootprintCellX(x, cells);
		final int firstY = grid.getFootprintCellY(y, cells);
		return (atX >= firstX) && (atX < (firstX + cells)) && (atY >= firstY) && (atY < (firstY + cells));
	}

	@Test
	void theUnitsOfASearchAreLetGoWhenTheNextSearchStartsAfresh() throws Exception {
		final int size = 32;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final CUnit unit = unit(10 * CELL, 12 * CELL);
		collision.addUnit(unit);
		final int cells = PathingGrid.getFootprintCells(16f);
		final FootprintUnits footprints = new FootprintUnits();
		// Ticks after the first few, as a unit counts as walking for two ticks after its last step.
		footprints.prepare(grid, collision, 1, 100, cells, MovementType.FOOT);
		assertTrue(footprints.intersects(unit.getX(), unit.getY(), null, null));
		assertFalse(footprints.intersects(unit.getX(), unit.getY(), unit, null));
		assertTrue(holds(footprints, unit));

		// The next tick: the unit died and left the collision trees, and this search never reaches its square.
		collision.removeUnit(unit);
		footprints.prepare(grid, collision, 1, 101, cells, MovementType.FOOT);
		assertFalse(holds(footprints, unit));
		assertFalse(footprints.intersects(unit.getX(), unit.getY(), null, null));
	}

	private static boolean holds(final FootprintUnits footprints, final CUnit unit) throws Exception {
		final Field bucketsField = FootprintUnits.class.getDeclaredField("buckets");
		bucketsField.setAccessible(true);
		for (final Object bucket : (Object[]) bucketsField.get(footprints)) {
			if (bucket == null) {
				continue;
			}
			final Field unitsField = bucket.getClass().getDeclaredField("units");
			unitsField.setAccessible(true);
			final CUnit[] units = (CUnit[]) unitsField.get(bucket);
			if (units == null) {
				continue;
			}
			for (final CUnit held : units) {
				if (held == unit) {
					return true;
				}
			}
		}
		return false;
	}

	@Test
	void anEmptySquareIsLetGoToo() throws Exception {
		final int size = 32;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final FootprintUnits footprints = new FootprintUnits();
		footprints.prepare(grid, collision, 1, 0, 1, MovementType.FOOT);
		assertFalse(footprints.intersects(5 * CELL, 5 * CELL, null, null));
		footprints.prepare(grid, collision, 1, 1, 1, MovementType.FOOT);
		assertFalse(footprints.intersects(5 * CELL, 5 * CELL, null, null));
	}

	@Test
	void searchesInOtherPartsOfTheMapUseTheSquaresOfEarlierOnes() throws Exception {
		final int size = 256;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		for (int cell = 4; cell < size; cell += 8) {
			collision.addUnit(unit(cell * CELL, cell * CELL));
		}
		final int cells = PathingGrid.getFootprintCells(16f);
		final FootprintUnits footprints = new FootprintUnits();
		for (int search = 0; search < 30; search++) {
			footprints.prepare(grid, collision, search, 100 + search, cells, MovementType.FOOT);
			for (int i = 0; i < 2; i++) {
				final float at = (((search + i) * 8) + 4) * CELL;
				assertTrue(footprints.intersects(at, at, null, null));
				assertFalse(footprints.intersects(at, at + (4 * CELL), null, null));
			}
		}
		assertTrue(squares(footprints, "buckets") <= 4);
		assertTrue((squares(footprints, "buckets") + squares(footprints, "spare")) <= 6);
	}

	private static int squares(final FootprintUnits footprints, final String name) throws Exception {
		final Field field = FootprintUnits.class.getDeclaredField(name);
		field.setAccessible(true);
		int count = 0;
		for (final Object bucket : (Object[]) field.get(footprints)) {
			count += bucket == null ? 0 : 1;
		}
		return count;
	}

	@Test
	void theAnswersAreThoseOfTheTrees() throws Exception {
		final Random random = new Random(5);
		int blocked = 0;
		int asked = 0;
		for (int round = 0; round < 60; round++) {
			final int size = 40;
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			final List<CUnit> units = new ArrayList<>();
			for (int i = random.nextInt(90); i >= 0; i--) {
				final CUnit unit = unit(place(random, size), place(random, size), COLLISIONS[random.nextInt(
						COLLISIONS.length)]);
				units.add(unit);
				collision.addUnit(unit);
			}
			final FootprintUnits footprints = new FootprintUnits();
			for (int search = 0; search < 6; search++) {
				final int cells = 1 + random.nextInt(4);
				final int tick = 100 + search;
				footprints.prepare(grid, collision, 1, tick, cells, MovementType.FOOT);
				for (int i = 0; i < 1500; i++) {
					final CUnit near = units.get(random.nextInt(units.size()));
					final boolean close = random.nextBoolean();
					final float x = close ? near.getX() + (random.nextInt(161) - 80) : place(random, size);
					final float y = close ? near.getY() + (random.nextInt(161) - 80) : place(random, size);
					if ((x < 0) || (y < 0) || (x > (size * CELL)) || (y > (size * CELL))) {
						continue; // the trees end at the edge of the map
					}
					final CUnit first = random.nextInt(3) == 0 ? null : near;
					final CUnit second = random.nextInt(3) == 0 ? units.get(random.nextInt(units.size())) : null;
					final boolean expected = collision.intersectsFootprintOtherThan(grid, x, y, cells, first, second,
							MovementType.FOOT, tick);
					assertEquals(expected, footprints.intersects(x, y, first, second), x + ", " + y);
					blocked += expected ? 1 : 0;
					asked++;
				}
				final CUnit moved = units.get(random.nextInt(units.size()));
				collision.removeUnit(moved);
				collision.addUnit(moved);
			}
		}
		assertTrue((blocked > (asked / 10)) && (blocked < (asked - (asked / 10))), blocked + " of " + asked);
	}

	private static final float[] COLLISIONS = { 0f, 8f, 16f, 24f, 31f, 32f, 48f, 64f };

	/** On an edge of a cell as often as not, where the rounding matters. */
	private static float place(final Random random, final int size) {
		final float cell = random.nextInt(size + 2) * CELL;
		return random.nextBoolean() ? cell : cell + (random.nextInt(320) / 10f);
	}
}

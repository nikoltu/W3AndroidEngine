package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityStandDown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Units that come out of a building or a transport, or are put down by a script, where others stand already. */
class CrowdedExitsTest extends SimulationTestWorld {
	private static final War3ID TREE = War3ID.fromString("LTlt");
	private static final War3ID HOLD = War3ID.fromString("Atst");
	private static final float X = 4096;
	private static final float Y = 4096;
	private static final float RALLY_X = X + 1500;

	private enum Rally {
		OPEN_GROUND, FOREST, WATER, OWN_UNIT, AMONG_BUILDINGS
	}

	private final List<CUnit> out = new ArrayList<>();

	@BeforeEach
	void makeWorld() throws Exception {
		setUp();
		TestObjects.set(this.types.get(STRONG), "collisionSize", 32f);
		TestObjects.set(this.types.get(STRONG), "cargoSize", 1);
		TestObjects.set(this.types.get(MURLOC), "cargoSize", 1);
		destructableType(TREE, CTargetType.TREE, 50, 0, closed(2, 2), null);
	}

	/** Rings of standing units round the middle of the map, closed or with a lane to the west. */
	private void crowd(final int rings, final boolean lane) {
		float radius = 210;
		for (int ring = 0; ring < rings; ring++, radius += 80) {
			final int count = (int) ((2 * Math.PI * radius) / 76);
			for (int i = 0; i < count; i++) {
				final double angle = (2 * Math.PI * i) / count;
				final float x = (float) (X + (radius * Math.cos(angle)));
				final float y = (float) (Y + (radius * Math.sin(angle)));
				if (!lane || (x > X) || (Math.abs(y - Y) > 100)) {
					create(STRONG, 0, x, y);
				}
			}
		}
		run(5);
	}

	private AbilityTarget rally(final Rally kind) {
		switch (kind) {
		case FOREST:
			for (int tree = 0; tree < 81; tree++) {
				destructable(TREE, (RALLY_X - 256) + ((tree % 9) * 64), (Y - 256) + ((tree / 9) * 64));
			}
			break;
		case WATER:
			for (int cell = 0; cell < (40 * 40); cell++) {
				this.grid.setCellPathing((int) (RALLY_X / 32) - 6 + (cell % 40), (int) (Y / 32) - 20 + (cell / 40),
						PathingFlags.UNWALKABLE);
			}
			break;
		case OWN_UNIT:
			return create(GIANT, 0, RALLY_X, Y);
		case AMONG_BUILDINGS:
			for (int i = 0; i < 9; i++) {
				if (i != 4) {
					create(HALL, 0, (RALLY_X - 320) + ((i % 3) * 320), (Y - 320) + ((i / 3) * 320));
				}
			}
			break;
		default:
			break;
		}
		return new AbilityPointTarget(RALLY_X, Y);
	}

	private void assertStandsFree(final CUnit unit) {
		final float size = unit.getUnitType().getCollisionSize();
		assertTrue(this.grid.isPathable(unit.getX(), unit.getY(), unit.getMovementType(), size),
				"in a wall: " + describe(unit));
		assertEquals(false, CUnitPlacement.blockedByUnit(unit, unit.getX(), unit.getY(), this.game.getWorldCollision(),
				this.grid, size, unit.getMovementType()), "in another one: " + describe(unit));
	}

	@ParameterizedTest
	@EnumSource(Rally.class)
	void everybodyTrainedInACrowdGetsToTheRallyPoint(final Rally kind) {
		final CUnit hall = create(HALL, 0, X, Y);
		crowd(3, false);
		final AbilityTarget rally = rally(kind);
		for (int i = 0; i < 20; i++) {
			final CUnit unit = create((i % 3) == 0 ? STRONG : MURLOC, 0, X, Y);
			CUnitProduction.placeTrainedUnit(unit, this.game, hall, rally);
			this.out.add(unit);
			assertStandsFree(unit);
			assertTrue(unit.order(this.game, OrderIds.smart, rally));
			run(SECOND);
		}
		run(40 * SECOND);
		for (final CUnit unit : this.out) {
			assertStandsFree(unit);
			assertTrue(unit.distance(rally.getX(), rally.getY()) < 600, describe(unit));
			assertTrue((kind == Rally.OWN_UNIT) || (unit.getCurrentBehavior() == unit.getStopBehavior()), describe(unit));
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void everybodySetDownInACrowdStandsFreeAndGetsAway(final boolean flies) {
		final CUnit transport = create(flies ? FLYER : HALL, 0, X, Y);
		final CAbilityCargoHold hold = new CAbilityCargoHold(this.game.getHandleIdAllocator().createId(), HOLD, HOLD, 8,
				0.5f, 100f, 200f, EnumSet.of(CTargetType.GROUND));
		transport.add(this.game, hold);
		transport.add(this.game, new CAbilityStandDown(this.game.getHandleIdAllocator().createId(), HOLD,
				HOLD));
		transport.add(this.game, new CAbilityDrop(this.game.getHandleIdAllocator().createId(), HOLD, HOLD, 100f));
		for (int i = 0; i < 8; i++) {
			final CUnit unit = create((i % 2) == 0 ? STRONG : MURLOC, 0, 1000 + (i * 100), 1000);
			this.out.add(unit);
			assertTrue(CAbilityLoad.loadUnit(this.game, transport, unit, false));
		}
		crowd(4, true);
		if (flies) {
			assertTrue(transport.order(this.game, OrderIds.unloadall, new AbilityPointTarget(X, Y)));
		}
		else {
			// a burrow lets all of them out at once
			transport.order(this.game, OrderIds.standdown, null);
		}
		run(10 * SECOND);
		for (final CUnit unit : this.out) {
			assertTrue(!unit.isLoaded() && !unit.isHidden(), describe(unit));
			assertStandsFree(unit);
			assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(RALLY_X, Y)));
		}
		run(30 * SECOND);
		for (final CUnit unit : this.out) {
			assertStandsFree(unit);
			assertTrue(unit.distance(RALLY_X, Y) < 300, describe(unit));
		}
	}

	/** SetUnitPosition gives each a place of its own, SetUnitX and SetUnitY leave them where they are until they walk. */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void unitsPutOnOnePointByAScriptComeApartAtTheirFirstStep(final boolean position) {
		for (int i = 0; i < 40; i++) {
			this.out.add(create((i % 4) == 0 ? STRONG : MURLOC, 0, 1000 + ((i % 10) * 120), 1000 + ((i / 10) * 120)));
		}
		run(3);
		for (final CUnit unit : this.out) {
			if (position) {
				CUnitScriptPlacement.place(unit, X, Y, this.game);
				assertStandsFree(unit);
			}
			else {
				CUnitScriptPlacement.setX(unit, X, this.game);
				CUnitScriptPlacement.setY(unit, Y, this.game);
				assertEquals(0, unit.distance(X, Y), 1, describe(unit));
			}
		}
		for (final CUnit unit : this.out) {
			unit.order(this.game, OrderIds.move, new AbilityPointTarget(RALLY_X, Y));
		}
		run(2);
		this.out.forEach(this::assertStandsFree);
		run(40 * SECOND);
		for (final CUnit unit : this.out) {
			assertStandsFree(unit);
			assertTrue(unit.distance(RALLY_X, Y) < 600, describe(unit));
			assertTrue(unit.getCurrentBehavior() == unit.getStopBehavior(), describe(unit));
		}
	}
}

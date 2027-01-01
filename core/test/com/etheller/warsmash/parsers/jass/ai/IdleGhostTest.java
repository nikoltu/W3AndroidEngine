package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** A ghost without a weapon (a Shade) that stands idle leaves the enemies beside it alone. */
class IdleGhostTest {
	private static final int SECOND = 20;
	private static final float X = 6000;
	private static final float Y = 6900;

	private AIPlayersWorld world;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts(
				"function main takes nothing returns nothing\ncall StopGathering()\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		this.world.game.update();
	}

	private CUnit unit(final String type, final int player, final float x) {
		final CUnit unit = this.world.game.createUnit(War3ID.fromString(type), player, x, Y, 0);
		assertNotNull(unit);
		return unit;
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.world.game.update();
		}
	}

	private static boolean isWalking(final CUnit unit) {
		return unit.getCurrentBehavior() instanceof CBehaviorMove;
	}

	@Test
	void itStaysWhereItIsBesideEnemies() {
		final CUnit shade = unit("xSha", 0, X);
		unit("aFoo", 1, X + 300);
		unit("aFoo", 1, X - 120);
		steps(10 * SECOND);
		assertFalse(isWalking(shade));
		assertEquals(X, shade.getX());
		assertNull(shade.getCurrentOrder());
	}
}

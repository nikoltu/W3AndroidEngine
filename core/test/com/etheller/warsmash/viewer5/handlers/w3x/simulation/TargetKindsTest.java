package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

class TargetKindsTest extends SimulationTestWorld {
	/** A map's boarding order against a ship that is targeted as a ground unit, a hero, mechanical and ancient. */
	@Test
	void whatAUnitIsBesideItsKindRefusesNothing() {
		final CUnit source = create(GIANT, 0, 1024, 1024);
		final CUnit ship = create(GNOLL, 1, 1300, 1024);
		final EnumSet<CTargetType> board = EnumSet.of(CTargetType.GROUND, CTargetType.MECHANICAL, CTargetType.NOTSELF,
				CTargetType.ORGANIC, CTargetType.STRUCTURE);
		ship.getTargetedAs().clear();
		ship.getTargetedAs().addAll(EnumSet.of(CTargetType.ANCIENT, CTargetType.GROUND, CTargetType.HERO,
				CTargetType.MECHANICAL));
		assertTrue(ship.canBeTargetedBy(this.game, source, board));
		ship.getTargetedAs().clear();
		ship.getTargetedAs().addAll(EnumSet.of(CTargetType.AIR, CTargetType.HERO));
		assertFalse(ship.canBeTargetedBy(this.game, source, board));
	}
}

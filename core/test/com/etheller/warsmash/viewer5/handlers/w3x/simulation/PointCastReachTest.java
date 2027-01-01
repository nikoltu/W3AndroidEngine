package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

class PointCastReachTest {
	@Test
	void aPointSpellOfNoRangeBeginsOnceTheCasterIsThere() {
		final CUnit caster = TestObjects.allocate(CUnit.class);
		assertTrue(caster.canCastReach(new AbilityPointTarget(10, 5), 0));
		assertFalse(caster.canCastReach(new AbilityPointTarget(40, 0), 0));
		assertFalse(caster.canCastReach(new AbilityPointTarget(101, 0), 100));
		assertTrue(caster.canCastReach(new AbilityPointTarget(99, 0), 100));
	}
}

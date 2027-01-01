package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

class WeaponTargetFlagsTest extends SimulationTestWorld {
	@Test
	void onlyAWeaponThatNamesInvulnerableIsTurnedOnAnInvulnerableUnitUnasked() {
		this.game.setGameTimeOfDay(12);
		final CUnit plain = create(GIANT, 0, 1024, 1024);
		final CUnit naming = create(GIANT, 0, 1024, 3024);
		for (final CUnitAttack attack : naming.getCurrentAttacks()) {
			attack.setTargetsAllowed(EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES, CTargetType.INVULNERABLE));
		}
		create(GNOLL, 1, 1100, 1024).setInvulnerable(this.game, true);
		create(GNOLL, 1, 1100, 3024).setInvulnerable(this.game, true);
		run(3 * SECOND);
		assertFalse(plain.getCurrentBehavior() instanceof CBehaviorAttack);
		assertTrue(naming.getCurrentBehavior() instanceof CBehaviorAttack);
	}

	@Test
	void whatAUnitIsBesidesItsKindDoesNotKeepItFromBeingATarget() {
		final CUnit source = create(GIANT, 0, 1024, 1024);
		final CUnit target = create(GNOLL, 1, 1300, 1024);
		final EnumSet<CTargetType> ground = EnumSet.of(CTargetType.GROUND);
		target.getTargetedAs().clear();
		target.getTargetedAs().addAll(Arrays.asList(CTargetType.GROUND, CTargetType.HERO, CTargetType.MECHANICAL,
				CTargetType.ANCIENT));
		assertTrue(target.canBeTargetedBy(this.game, source, ground));
		target.getTargetedAs().add(CTargetType.STRUCTURE);
		assertTrue(target.canBeTargetedBy(this.game, source, ground));
		target.getTargetedAs().clear();
		target.getTargetedAs().add(CTargetType.AIR);
		assertFalse(target.canBeTargetedBy(this.game, source, ground));
	}
}
package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** A unit aboard a transport is hidden; a missile on its way or a poison still hurts it. */
class HiddenUnitIsHitTest extends SimulationTestWorld {
	@Test
	void itDoesNotStrikeBack() {
		for (final boolean hidden : new boolean[] { false, true }) {
			final CUnit unit = create(GNOLL, 0, 3000, hidden ? 3000 : 5000);
			unit.setAcquisitionRange(0);
			final CUnit enemy = create(GNOLL, 1, unit.getX() + 300, unit.getY());
			enemy.setAcquisitionRange(0);
			run(2);
			unit.setHidden(hidden);
			unit.damage(this.game, enemy, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null, 1);
			run(2);
			final CBehavior does = unit.getCurrentBehavior();
			assertEquals(!hidden, (does instanceof CBehaviorAttack) || ((does instanceof CBehaviorMove)
					&& (((CBehaviorMove) does).getRangedBehavior() instanceof CBehaviorAttack)), describe(unit));
		}
	}
}

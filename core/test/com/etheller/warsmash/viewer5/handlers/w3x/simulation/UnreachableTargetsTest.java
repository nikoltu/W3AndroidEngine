package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

class UnreachableTargetsTest extends SimulationTestWorld {
	private CUnit seeker() {
		return create(GNOLL, OWNER, 1000, 1000);
	}

	private CUnit far(final int number) {
		return create(MURLOC, OWNER, 3000 + (number * 200), 6000);
	}

	@Test
	void eachOfTheTargetsIsLeftForFiveSecondsOfItsOwn() {
		final CUnit seeker = seeker();
		final CUnit first = far(0);
		final CUnit second = far(1);
		// so that no look round empties the list
		seeker.setPaused(true, this.game);
		seeker.rememberUnreachable(this.game, first);
		run(2 * SECOND);
		seeker.rememberUnreachable(this.game, second);
		assertTrue(seeker.isKnownUnreachable(this.game, first));
		run((3 * SECOND) + 1);
		assertFalse(seeker.isKnownUnreachable(this.game, first));
		assertTrue(seeker.isKnownUnreachable(this.game, second));
	}

	@Test
	void theNinthTargetTakesTheRoomOfTheOldest() {
		final CUnit seeker = seeker();
		final List<CUnit> targets = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			targets.add(far(i));
			seeker.rememberUnreachable(this.game, targets.get(i));
		}
		assertFalse(seeker.isKnownUnreachable(this.game, targets.get(0)));
		for (int i = 1; i < 9; i++) {
			assertTrue(seeker.isKnownUnreachable(this.game, targets.get(i)));
		}
	}

	/** Measured: an idle look round that finds nothing empties the list, one that finds an enemy does not. */
	@Test
	void anIdleLookThatFindsNothingEndsWhatTheUnitKnows() {
		final CUnit seeker = seeker();
		final CUnit away = create(MURLOC, OWNER + 1, 3000, 6000);
		run(2);
		seeker.rememberUnreachable(this.game, away);
		run(1);
		assertTrue(seeker.isKnownUnreachable(this.game, away), "before the look");
		run(SECOND / 2);
		assertFalse(seeker.isKnownUnreachable(this.game, away), "after it");

		create(MURLOC, OWNER + 1, 1200, 1000);
		seeker.rememberUnreachable(this.game, away);
		run(SECOND);
		assertTrue(seeker.getCurrentBehavior() != seeker.getStopBehavior());
		assertTrue(seeker.isKnownUnreachable(this.game, away), "with an enemy beside it");
	}

	/** Whether a unit at its place goes for the enemy that hits it from afar. */
	private boolean turnsTo(final boolean foundNoWayTo) {
		final CUnit seeker = seeker();
		final CUnit archer = create(MURLOC, OWNER + 1, 3000, 6000);
		run(2);
		if (foundNoWayTo) {
			seeker.rememberUnreachable(this.game, archer);
		}
		seeker.damage(this.game, archer, new CGenericDamageFlags(true, true), CAttackType.NORMAL, CDamageType.NORMAL, null, 5);
		run(1);
		return seeker.getCurrentBehavior() != seeker.getStopBehavior();
	}

	@Test
	void theHitOfAnEnemyItFoundNoWayToDoesNotTurnTheUnit() {
		assertTrue(turnsTo(false));
		run(10 * SECOND);
		assertFalse(turnsTo(true));
	}
}

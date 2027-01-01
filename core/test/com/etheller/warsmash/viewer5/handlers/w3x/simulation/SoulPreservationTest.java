package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.malganis.CAbilitySoulPreservation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A creep casts Soul Preservation unasked on units of its type, which then pass to the caster and die. */
class SoulPreservationTest extends SimulationTestWorld {
	private int creeps() {
		int index = 0;
		while (!this.game.isNeutralAggressive(index)) {
			index++;
		}
		return index;
	}

	private CUnit give(final War3ID unitType, final int owner) {
		// Creeps sleep at night.
		this.game.setGameTimeOfDay(12);
		final CUnit caster = create(GIANT, owner, 1024, 1024);
		final CAbilitySoulPreservation ability = new CAbilitySoulPreservation(
				this.game.getHandleIdAllocator().createId(), War3ID.fromString("ANsl"));
		TestObjects.set(ability, "preservedUnitId", unitType);
		TestObjects.set(ability, "buffId", War3ID.fromString("BNsl"));
		TestObjects.set(ability, "castRange", 1000f);
		TestObjects.set(ability, "duration", 3f);
		TestObjects.set(ability, "heroDuration", 3f);
		TestObjects.set(ability, "targetsAllowed", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(ability, "requirements", Collections.emptyList());
		caster.add(this.game, ability);
		return caster;
	}

	@Test
	void unitOfTheTypeIsTakenAndDies() {
		final CUnit zombie = create(GNOLL, 0, 1300, 1024);
		give(GNOLL, creeps());
		run(2 * SECOND);
		assertFalse(zombie.isDead(), "three seconds have not passed");
		run(4 * SECOND);
		assertTrue(zombie.isDead());
		assertEquals(creeps(), zombie.getPlayerIndex());
	}

	@Test
	void otherTypesAreLeftAlone() {
		final CUnit other = create(MURLOC, 0, 1300, 1024);
		give(GNOLL, creeps());
		run(6 * SECOND);
		assertFalse(other.isDead());
		assertEquals(0, other.getPlayerIndex());
	}

	@Test
	void aPlayersCasterWaitsForTheOrder() {
		final CUnit zombie = create(GNOLL, 0, 1300, 1024);
		final CUnit caster = give(GNOLL, 1);
		run(6 * SECOND);
		assertFalse(zombie.isDead());
		assertTrue(caster.order(this.game, OrderIds.soulpreservation, zombie));
		run(6 * SECOND);
		assertTrue(zombie.isDead());
		assertEquals(1, zombie.getPlayerIndex());
	}
}

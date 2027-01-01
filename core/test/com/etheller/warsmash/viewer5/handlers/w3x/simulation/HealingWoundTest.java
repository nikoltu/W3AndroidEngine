package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffHealingWound;

/** A healing wound leaves only its multiple of a heal and takes nothing off a loss. */
class HealingWoundTest extends SimulationTestWorld {
	@Test
	void healsAreScaledWhileTheWoundLasts() {
		final CUnit unit = create(GNOLL, 0, 1024, 1024);
		unit.setLife(this.game, 500);
		unit.add(this.game, new CBuffHealingWound(this.game.getHandleIdAllocator().createId(),
				War3ID.fromString("BIhm"), 3, 0.65f));
		unit.heal(this.game, 100);
		assertEquals(565, unit.getLife(), 0.01f);
		unit.heal(this.game, -100);
		assertEquals(465, unit.getLife(), 0.01f);
		run(4 * SECOND);
		unit.setLife(this.game, 500);
		unit.heal(this.game, 100);
		assertEquals(600, unit.getLife(), 0.01f);
	}
}

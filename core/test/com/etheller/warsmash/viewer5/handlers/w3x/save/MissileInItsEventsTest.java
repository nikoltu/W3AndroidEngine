package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** The scenes of {@link AttackInItsEventsTest} with a missile or a spell, a class of their own to be played beside it. */
class MissileInItsEventsTest {
	@Test
	void whateverAScriptDoesADeathIsOneDeath() throws IOException {
		final int scenes = AttackInItsEventsTest.playAll(true);
		assertTrue(scenes > 13500, "only " + scenes + " scenes came about");
	}
}

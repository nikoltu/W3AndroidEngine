package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AimedAreaTest {
	@Test
	void aSpellWhoseCircleCouldNotBeSeenIsAimedWithTheCursor() {
		assertFalse(MeleeUICommands.isCircleSeen(Float.NaN));
		assertFalse(MeleeUICommands.isCircleSeen(0));
		assertFalse(MeleeUICommands.isCircleSeen(1));
		assertTrue(MeleeUICommands.isCircleSeen(100));
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.simulation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CStartLocPrio;

class StartLocationPrioritiesTest {
	@Test
	void aCountOfBillionsKeepsWhatWasSet() {
		final War3MapConfigStartLoc location = new War3MapConfigStartLoc();
		location.setStartLocPrioCount(24);
		location.setEnemyStartLocPrioCount(24);
		location.setStartLocPrio(23, 5, CStartLocPrio.HIGH);
		location.setEnemyStartLocPrio(23, 6, CStartLocPrio.LOW);
		location.setStartLocPrioCount(Integer.MAX_VALUE);
		location.setEnemyStartLocPrioCount(Integer.MAX_VALUE);
		assertEquals(5, location.getStartLocPrioSlot(23));
		assertEquals(CStartLocPrio.HIGH, location.getStartLocPrio(23));
		assertEquals(-1, location.getStartLocPrioSlot(24));
		assertNull(location.getStartLocPrio(Integer.MAX_VALUE - 1));
		location.setStartLocPrioCount(-5000);
		assertEquals(0, location.getStartLocPrioSlot(23));
	}
}

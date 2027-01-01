package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;

class QuickKeyTest {
	@Test
	void altOpensTheMenuPanels() {
		assertEquals(QuickKey.SAVE, QuickKey.of(Input.Keys.S, false, true, false));
		assertEquals(QuickKey.LOAD, QuickKey.of(Input.Keys.L, false, true, false));
		assertEquals(QuickKey.HELP, QuickKey.of(Input.Keys.H, false, true, false));
		assertEquals(QuickKey.OPTIONS, QuickKey.of(Input.Keys.O, false, true, false));
		assertEquals(QuickKey.QUIT, QuickKey.of(Input.Keys.Q, false, true, false));
		assertEquals(QuickKey.CENTER, QuickKey.of(Input.Keys.C, false, true, false));
	}

	@Test
	void controlTurnsSoundsAndCentres() {
		assertEquals(QuickKey.MUSIC, QuickKey.of(Input.Keys.M, true, false, false));
		assertEquals(QuickKey.SOUND, QuickKey.of(Input.Keys.S, true, false, false));
		assertEquals(QuickKey.CENTER, QuickKey.of(Input.Keys.C, true, false, false));
		assertNull(QuickKey.of(Input.Keys.L, true, false, false));
	}

	@Test
	void otherPressesStayFree() {
		assertNull(QuickKey.of(Input.Keys.S, false, false, false));
		assertNull(QuickKey.of(Input.Keys.S, true, true, false));
		assertNull(QuickKey.of(Input.Keys.S, false, true, true));
		assertNull(QuickKey.of(Input.Keys.M, false, true, false));
	}
}

package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The room a slot of the LAN lobby takes, by how much the list has. */
class LanSlotPitchTest {
	@Test
	void slotsThatFitKeepTheirUsualRoom() {
		assertEquals(116, LanPages.slotPitch(1242, 2, 116, 88));
		assertEquals(116, LanPages.slotPitch(1242, 10, 116, 88));
	}

	@Test
	void tenSlotsUnderTwoNamesAreAllShown() {
		assertEquals(112, LanPages.slotPitch(1242 - 120, 10, 116, 88));
		assertEquals(93, LanPages.slotPitch(1242 - 120, 12, 116, 88));
	}

	@Test
	void slotsThatCannotAllBeShownScrollAtTheirUsualRoom() {
		assertEquals(116, LanPages.slotPitch(1242 - 360, 12, 116, 88));
		assertEquals(116, LanPages.slotPitch(0, 0, 116, 88));
	}
}

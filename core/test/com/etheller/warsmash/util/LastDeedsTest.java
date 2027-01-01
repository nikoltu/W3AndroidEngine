package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class LastDeedsTest {
	@Test
	void theNewestDeedsStayInTheirOrderWithTheirTimes() {
		final LastDeeds deeds = new LastDeeds();
		assertEquals("", deeds.text(ZoneId.of("UTC")));
		for (int i = 0; i < (LastDeeds.KEPT + 2); i++) {
			deeds.add("deed " + i, i * 1000L);
		}
		final String[] lines = deeds.text(ZoneId.of("UTC")).split("\n");
		assertEquals(LastDeeds.KEPT, lines.length);
		assertEquals("00:00:02.000 deed 2", lines[0]);
		assertEquals("00:00:31.000 deed 31", lines[LastDeeds.KEPT - 1]);
	}
}

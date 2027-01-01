package com.etheller.warsmash.viewer5.handlers.w3x;

import org.junit.jupiter.api.Test;

/** The other hour of {@link LongDrawnGameTest}, in a class of its own so that both can be played at the same time. */
class LongGameDrawnTest {
	/** Waves of units, spells, items, buildings and trees. */
	@Test
	void aLongGameIsDrawnWithoutGrowing() throws Exception {
		LongDrawnGameTest.playAnHour("../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j", 1700);
	}
}

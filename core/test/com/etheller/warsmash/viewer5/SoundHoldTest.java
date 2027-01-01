package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SoundHoldTest {
	private final List<Boolean> told = new ArrayList<>();
	private final SoundHold hold = new SoundHold(this.told::add);

	@Test
	void theEndOfACallDoesNotTurnTheLoudspeakerOn() {
		this.hold.unplug();
		this.hold.setTaken(true);
		this.hold.setTaken(false);
		assertTrue(this.hold.isSilent());
		assertEquals(Arrays.asList(true), this.told);
		this.hold.allowSpeaker();
		assertEquals(Arrays.asList(true, false), this.told);
	}

	@Test
	void headphonesPluggedInDuringACallStaySilentUntilItEnds() {
		this.hold.setTaken(true);
		this.hold.unplug();
		this.hold.allowSpeaker();
		assertTrue(this.hold.isSilent());
		this.hold.setTaken(false);
		assertEquals(Arrays.asList(true, false), this.told);
	}

	@Test
	void theScreenLeftIsNotTold() {
		this.hold.unplug();
		this.hold.forget();
		assertFalse(this.hold.isSilent());
		assertEquals(Arrays.asList(true), this.told);
	}
}

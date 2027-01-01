package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a phone does to the sound of a game: calls, other players, headphones, the app left and come back to. */
class SoundFocusTest {
	private final List<String> log = new ArrayList<>();
	private SoundFocus.Answer answer = SoundFocus.Answer.GRANTED;
	private SoundFocus focus;

	@BeforeEach
	void phone() {
		this.focus = new SoundFocus(new SoundFocus.Phone() {
			@Override
			public SoundFocus.Answer request() {
				SoundFocusTest.this.log.add("request");
				return SoundFocusTest.this.answer;
			}

			@Override
			public void abandon() {
				SoundFocusTest.this.log.add("abandon");
			}

			@Override
			public void watchUnplugging(final boolean watch) {
				SoundFocusTest.this.log.add("unplugging " + watch);
			}

			@Override
			public void watchDevices(final boolean watch) {
				SoundFocusTest.this.log.add("devices " + watch);
			}
		}, silent -> this.log.add(silent ? "silent" : "sounds"));
	}

	private void happened(final String... expected) {
		assertEquals(Arrays.asList(expected), this.log);
		this.log.clear();
	}

	@Test
	void aCallSilencesTheGameAndItsEndBringsTheSoundBack() {
		this.focus.acquire();
		happened("unplugging true", "request");
		this.focus.lost();
		assertTrue(this.focus.isLost());
		this.focus.gained();
		assertFalse(this.focus.isLost());
		happened("silent", "sounds");
	}

	@Test
	void aGameOpenedDuringACallWaitsForItsEnd() {
		this.answer = SoundFocus.Answer.DELAYED;
		this.focus.acquire();
		assertTrue(this.focus.isLost());
		happened("unplugging true", "request", "silent");
		assertFalse(this.focus.regain());
		happened();
		this.focus.gained();
		happened("sounds");
	}

	@Test
	void aRefusedGamePlaysOnAndHasNothingToGiveBack() {
		this.answer = SoundFocus.Answer.REFUSED;
		this.focus.acquire();
		assertFalse(this.focus.isLost());
		this.focus.release();
		happened("unplugging true", "request", "unplugging false");
	}

	@Test
	void aTouchBringsTheSoundBackOnlyOnceTheSystemGrantsIt() {
		this.focus.acquire();
		assertFalse(this.focus.regain());
		this.focus.lost();
		this.log.clear();
		this.answer = SoundFocus.Answer.REFUSED;
		assertFalse(this.focus.regain());
		happened("request");
		this.answer = SoundFocus.Answer.DELAYED;
		assertFalse(this.focus.regain());
		assertFalse(this.focus.regain());
		happened("request");
		this.focus.lost();
		this.answer = SoundFocus.Answer.GRANTED;
		assertTrue(this.focus.regain());
		happened("request", "sounds");
	}

	@Test
	void aRefusalLeavesTheEarlierRequestToBeGivenBack() {
		this.focus.acquire();
		this.focus.lost();
		this.answer = SoundFocus.Answer.REFUSED;
		this.focus.regain();
		this.log.clear();
		this.focus.release();
		happened("unplugging false", "abandon");
		this.focus.release();
		happened();
	}

	@Test
	void theAppLeftDuringACallAndComeBackToAfterItSounds() {
		this.focus.acquire();
		this.focus.lost();
		this.focus.release();
		this.log.clear();
		this.focus.acquire();
		assertFalse(this.focus.isLost());
		happened("unplugging true", "request");
	}

	@Test
	void headphonesPulledOutSilenceTheGameUntilThereAreSomeAgain() {
		this.focus.acquire();
		this.log.clear();
		this.focus.unplugged();
		// the list the watch begins with still has the ones pulled out
		this.focus.devicesAdded(true);
		this.focus.devicesAdded(false);
		assertTrue(this.focus.isUnplugged());
		happened("silent", "devices true");
		this.focus.devicesAdded(true);
		assertFalse(this.focus.isUnplugged());
		happened("devices false", "sounds");
	}

	@Test
	void aVolumeKeyTurnsTheLoudspeakerOnButNotDuringACall() {
		this.focus.acquire();
		this.focus.unplugged();
		this.focus.lost();
		this.log.clear();
		this.focus.allowSpeaker();
		happened("devices false");
		this.focus.gained();
		happened("sounds");
	}

	@Test
	void theAppLeftWithoutHeadphonesForgetsThem() {
		this.focus.acquire();
		this.focus.unplugged();
		this.log.clear();
		this.focus.release();
		happened("devices false", "unplugging false", "abandon");
		assertFalse(this.focus.isUnplugged());
	}
}

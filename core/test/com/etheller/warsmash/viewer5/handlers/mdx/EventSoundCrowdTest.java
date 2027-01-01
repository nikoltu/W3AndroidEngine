package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.PlayLimit;

/** The steps and cries of a crowd of one model leave voices of the sound device to everything else. */
class EventSoundCrowdTest {
	private final List<Float> playedAt = new ArrayList<>();
	private final AudioContext context = new AudioContext(new AudioContext.Listener.Placed(), null);
	private final EventObjectEmitterObject steps = TestObjects.allocate(EventObjectEmitterObject.class);
	private final Sound file = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
			new Class<?>[] { Sound.class }, (proxy, method, arguments) -> null);
	private AudioExtension saved;
	private float seconds = 30;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		this.context.world = true;
		this.steps.pitch = 1;
		this.steps.volume = 1;
		this.steps.distanceCutoff = 1000;
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public float duration(final Sound buffer) {
				return EventSoundCrowdTest.this.seconds;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				EventSoundCrowdTest.this.playedAt.add(x);
				return EventSoundCrowdTest.this.playedAt.size();
			}

			@Override
			public long playPanned(final Sound buffer, final float volume, final float pitch, final float pan,
					final boolean looping) {
				return play(buffer, volume, pitch, 0, 0, 0, true, 0, 0, looping);
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
	}

	private void crowd(final PlayLimit limit, final int count, final float x) {
		for (int i = 0; i < count; i++) {
			EventObjectSnd.start(this.context, this.steps, this.file, limit, x, 0, 0);
		}
	}

	@Test
	void aCrowdSoundsNoMoreThanAFewTimesAtOnce() {
		crowd(new PlayLimit(), 200, 100);
		assertEquals(PlayLimit.MAX_PLAYS_OF_A_FILE, this.playedAt.size());
	}

	@Test
	void aCrowdOutOfHearingLeavesTheNearOneItsSound() {
		final PlayLimit limit = new PlayLimit();
		crowd(limit, 200, 5000);
		assertEquals(0, this.playedAt.size());
		crowd(limit, 1, 100);
		assertEquals(1, this.playedAt.size());
	}

	@Test
	void aSoundOfUnknownLengthIsAlwaysHeard() {
		this.seconds = 0;
		crowd(new PlayLimit(), 20, 100);
		assertEquals(20, this.playedAt.size());
	}
}

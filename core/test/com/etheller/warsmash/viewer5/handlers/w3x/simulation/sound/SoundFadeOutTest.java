package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;

/** StopSound with a fade: the script has the sound stopped at once, the voice goes down to silence by itself; and
 * StartSoundEx with one, the other way round. */
class SoundFadeOutTest {
	private static final float EPSILON = 0.02f;
	private static final int INTERFACE_CHANNEL = 8;

	private AudioExtension saved;
	private AudioContext context;
	/** How loud each voice is, those that were stopped being gone. */
	private final Map<Long, Float> voices = new HashMap<>();
	private final List<Sound> released = new ArrayList<>();
	private long lastId;
	private CSoundMixer mixer;
	private Sound sound;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		this.mixer = new CSoundMixer();
		this.mixer.makeAudible();
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		this.sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "stop":
						this.voices.remove(args[0]);
						return null;
					case "setVolume":
						this.voices.replace((Long) args[0], (Float) args[1]);
						return null;
					case "setPan":
						this.voices.replace((Long) args[0], (Float) args[2]);
						return null;
					case "equals":
						return proxy == args[0];
					default:
						return null;
					}
				});
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				SoundFadeOutTest.this.voices.put(++SoundFadeOutTest.this.lastId, volume);
				return SoundFadeOutTest.this.lastId;
			}
		};
	}

	@AfterEach
	void tearDown() {
		this.mixer.release();
		Extensions.audio = this.saved;
	}

	private CSoundFilename file(final boolean looping, final int fadeOutRate) {
		return file(looping, 0, fadeOutRate);
	}

	private CSoundFilename file(final boolean looping, final int fadeInRate, final int fadeOutRate) {
		final CSoundFilename voice = new CSoundFilename(this.sound, 60f, this.context, looping, false, fadeInRate,
				fadeOutRate, "");
		voice.setOwner(new CSoundFilename.Owner() {
			@Override
			public void watchKilled(final CSoundFilename handle) {
			}

			@Override
			public void releaseSound(final Sound given) {
				SoundFadeOutTest.this.released.add(given);
			}

			@Override
			public void loopLeft(final Sound left, final long id) {
			}
		});
		return voice;
	}

	private CSoundFromLabel label(final boolean looping, final int fadeOutRate, final float volume) {
		return label(looping, 0, fadeOutRate, volume);
	}

	@SuppressWarnings("unchecked")
	private CSoundFromLabel label(final boolean looping, final int fadeInRate, final int fadeOutRate,
			final float volume) {
		final UnitSound label = new UnitSound(null, volume, 1, 0, 0, 0, 0, false);
		((List<String>) TestObjects.get(label, "soundPaths")).add("Sound/Test.wav");
		((List<Sound>) TestObjects.get(label, "sounds")).add(this.sound);
		((List<Float>) TestObjects.get(label, "durations")).add(60f);
		final CSoundFromLabel voice = new CSoundFromLabel(label, this.context, looping, false, false, fadeInRate,
				fadeOutRate);
		voice.setLoudness(volume);
		return voice;
	}

	/** Stops the sound with a fade and has the frames after it be this long after the stop. */
	private float after(final long stopped, final double seconds) {
		this.mixer.updateFades(stopped + (long) (seconds * 1e9));
		this.context.updateLoops();
		assertTrue(this.voices.size() <= 1, this.voices.toString());
		return this.voices.isEmpty() ? 0 : this.voices.values().iterator().next();
	}

	private long stop(final CSound voice) {
		final long now = System.nanoTime();
		voice.stop(true);
		return now;
	}

	private void assertFades(final CSound voice, final float seconds, final float volume) {
		voice.start(0);
		assertEquals(volume, this.voices.get(this.lastId), 1e-4f);
		final long stopped = stop(voice);
		assertFalse(voice.isPlaying(0));
		assertEquals(volume * 0.75f, after(stopped, seconds * 0.25), EPSILON);
		assertEquals(volume * 0.5f, after(stopped, seconds * 0.5), EPSILON);
		assertTrue(after(stopped, seconds * 0.95) > 0);
		after(stopped, seconds * 1.05);
		assertTrue(this.voices.isEmpty());
	}

	@Test
	void theRateIsHowManyStepsOfTheFullLoudnessGoEachSecond() {
		for (final boolean looping : new boolean[] { false, true }) {
			assertFades(file(looping, 127), 1f, 1f);
			assertFades(file(looping, 10), 12.7f, 1f);
			assertFades(label(looping, 127, 1), 1f, 1f);
			final CSoundFilename quiet = file(looping, 127);
			quiet.setVolume(64);
			assertFades(quiet, 64 / 127f, 64 / 127f);
			assertFades(label(looping, 127, 0.5f), 0.5f, 0.5f);
		}
	}

	@Test
	void aSoundInTheWorldFadesFromTheLoudnessItsDistanceGivesIt() {
		this.context.world = true;
		for (final boolean looping : new boolean[] { false, true }) {
			final CSoundFilename voice = file(looping, 127);
			voice.setPosition(400, 0, 0);
			voice.setDistances(100, 10000);
			assertFades(voice, 1f, 0.25f);
		}
	}

	@Test
	void withoutAFadeOrARateItIsSilentAtOnce() {
		for (final CSound voice : new CSound[] { file(false, 0), file(true, 0), label(false, 0, 1), label(true, 0, 1) }) {
			voice.start(0);
			assertEquals(1, this.voices.size());
			voice.stop(true);
			assertTrue(this.voices.isEmpty());
		}
		for (final CSound voice : new CSound[] { file(false, 127), file(true, 127), label(false, 127, 1),
				label(true, 127, 1) }) {
			voice.start(0);
			voice.stop(false);
			assertTrue(this.voices.isEmpty());
			voice.start(0);
			voice.stop(true);
			assertEquals(1, this.voices.size());
			voice.stop(false);
			assertTrue(this.voices.isEmpty());
		}
	}

	@Test
	void aSecondStopLetsTheFadeGoOn() {
		final CSoundFilename voice = file(true, 127);
		voice.start(0);
		final long stopped = stop(voice);
		after(stopped, 0.5);
		voice.stop(true);
		assertEquals(0.25f, after(stopped, 0.75), EPSILON);
	}

	@Test
	void aStartInTheFadeIsHeardWholeAndTheOldVoiceIsGone() {
		for (final CSound voice : new CSound[] { file(false, 127), file(true, 127), label(false, 127, 1),
				label(true, 127, 1) }) {
			voice.start(0);
			final long first = this.lastId;
			final long stopped = stop(voice);
			after(stopped, 0.5);
			voice.start(1);
			assertEquals(first + 1, this.lastId);
			assertEquals(Map.of(this.lastId, 1f), this.voices);
			assertEquals(1f, after(stopped, 5));
			voice.stop();
			assertTrue(this.voices.isEmpty());
		}
	}

	@Test
	void aKilledSoundIsGivenBackAfterTheFade() {
		final CSoundFilename voice = file(false, 127);
		voice.start(0);
		final long stopped = stop(voice);
		voice.killWhenDone();
		assertFalse(voice.releaseIfDone(1));
		after(stopped, 0.5);
		// a killed sound does not start again, nor does that end its fade
		voice.start(1);
		assertEquals(1, this.voices.size());
		assertFalse(voice.releaseIfDone(1));
		assertTrue(this.released.isEmpty());
		after(stopped, 1.1);
		assertTrue(voice.releaseIfDone(1));
		assertEquals(1, this.released.size());
	}

	@Test
	void aLoopThatFadesFollowsItsVolumeGroup() {
		final CSoundFilename voice = file(true, 127);
		voice.setChannel(INTERFACE_CHANNEL);
		voice.start(0);
		final long stopped = stop(voice);
		assertEquals(0.5f, after(stopped, 0.5), EPSILON);
		this.mixer.setGroupScale(CSoundVolumeGroup.UI, 0.5f);
		assertEquals(0.5f, this.voices.get(this.lastId), EPSILON);
		assertEquals(0.25f, after(stopped, 0.5), EPSILON);
	}

	private long startFadedIn(final CSound voice) {
		final long now = System.nanoTime();
		voice.start(0, true);
		return now;
	}

	private void assertFadesIn(final CSound voice, final float seconds, final float volume) {
		final long started = startFadedIn(voice);
		assertTrue(voice.isPlaying(0));
		assertEquals(0, after(started, 0), EPSILON);
		assertEquals(volume * 0.25f, after(started, seconds * 0.25), EPSILON);
		assertEquals(volume * 0.5f, after(started, seconds * 0.5), EPSILON);
		assertEquals(volume, after(started, seconds * 1.05), 1e-4f);
		assertEquals(1, this.voices.size());
		voice.stop();
		assertTrue(this.voices.isEmpty());
	}

	@Test
	void aSoundFadesInAtItsRate() {
		for (final int fadeOutRate : new int[] { 0, 127 }) {
			for (final boolean looping : new boolean[] { false, true }) {
				this.context.world = false;
				assertFadesIn(file(looping, 127, fadeOutRate), 1f, 1f);
				assertFadesIn(file(looping, 10, fadeOutRate), 12.7f, 1f);
				assertFadesIn(label(looping, 127, fadeOutRate, 0.5f), 0.5f, 0.5f);
				this.context.world = true;
				final CSoundFilename placed = file(looping, 127, fadeOutRate);
				placed.setPosition(400, 0, 0);
				placed.setDistances(100, 10000);
				assertFadesIn(placed, 1f, 0.25f);
			}
		}
	}

	@Test
	void withoutARateOrThePlainStartItIsHeardWholeAtOnce() {
		for (final boolean looping : new boolean[] { false, true }) {
			final CSoundFilename plain = file(looping, 127, 0);
			plain.start(0);
			assertEquals(1f, this.voices.get(this.lastId));
			plain.stop();
			final CSoundFilename noRate = file(looping, 0, 127);
			noRate.start(0, true);
			assertEquals(1f, this.voices.get(this.lastId));
			noRate.stop();
		}
	}

	@Test
	void aStopInTheFadeInGoesDownFromWhereItIs() {
		for (final CSound voice : new CSound[] { file(false, 127, 127), file(true, 127, 127) }) {
			final long started = startFadedIn(voice);
			TestObjects.set(TestObjects.get(voice, "fade"), "startNanos", started - 500_000_000L);
			final long stopped = stop(voice);
			assertEquals(0.5f, after(stopped, 0), EPSILON);
			assertEquals(0.25f, after(stopped, 0.25), EPSILON);
			after(stopped, 0.6);
			assertTrue(this.voices.isEmpty());
		}
		final CSound sudden = file(true, 127, 0);
		startFadedIn(sudden);
		sudden.stop(true);
		assertTrue(this.voices.isEmpty());
	}

	@Test
	void aLoopFollowsItsVolumeGroupAfterTheFadeInAsWell() {
		final CSoundFilename voice = file(true, 127, 0);
		voice.setChannel(INTERFACE_CHANNEL);
		final long started = startFadedIn(voice);
		assertEquals(0.5f, after(started, 0.5), EPSILON);
		this.mixer.setGroupScale(CSoundVolumeGroup.UI, 0.5f);
		assertEquals(0.25f, after(started, 0.5), EPSILON);
		assertEquals(0.5f, after(started, 1.1), 1e-4f);
		this.mixer.setGroupScale(CSoundVolumeGroup.UI, 1f);
		assertEquals(1f, this.voices.get(this.lastId), 1e-4f);
		this.mixer.stopLoops();
		assertTrue(this.voices.isEmpty());
	}

	@Test
	void nothingFadesOnAfterTheGame() {
		final CSoundFilename voice = file(true, 1);
		voice.start(0);
		voice.stop(true);
		assertEquals(1, this.voices.size());
		this.mixer.release();
		assertTrue(this.voices.isEmpty());
		voice.start(1);
		voice.stop();
		assertTrue(this.voices.isEmpty());
	}
}

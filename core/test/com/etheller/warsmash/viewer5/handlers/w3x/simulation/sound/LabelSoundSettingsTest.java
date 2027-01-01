package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.Consumer;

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

/** What a script sets on a sound made from a label is heard; the rest stays as the label has it. */
class LabelSoundSettingsTest {
	private static final float LABEL_VOLUME = 0.5f;
	private static final float LABEL_PITCH = 0.8f;
	private static final int INTERFACE_CHANNEL = 8;

	private AudioExtension saved;
	private CSoundMixer mixer;
	private AudioContext context;
	private float volume;
	private float pitch;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		this.mixer = new CSoundMixer();
		this.mixer.makeAudible();
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				LabelSoundSettingsTest.this.volume = volume;
				LabelSoundSettingsTest.this.pitch = pitch;
				return 1;
			}
		};
	}

	@AfterEach
	void tearDown() {
		this.mixer.release();
		Extensions.audio = this.saved;
	}

	/** Starts a sound of a label heard whole up to 100 away and not beyond the cutoff. */
	@SuppressWarnings("unchecked")
	private void hear(final boolean looping, final float cutoff, final Consumer<CSound> script) {
		final Sound file = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> method.getName().equals("equals") ? (Object) (proxy == args[0]) : null);
		final UnitSound label = new UnitSound(null, LABEL_VOLUME, LABEL_PITCH, 0, 100, 1000, cutoff, false);
		((List<String>) TestObjects.get(label, "soundPaths")).add("Sound/Test.wav");
		((List<Sound>) TestObjects.get(label, "sounds")).add(file);
		((List<Float>) TestObjects.get(label, "durations")).add(60f);
		final CSoundFromLabel voice = new CSoundFromLabel(label, this.context, looping, true, false, 0, 0);
		// the voice of a loaded game takes the same over from the sound the script holds
		final SimSound held = new SimSound(SimSound.Kind.LABEL, "label", looping, true, false, 0, 0, "", null, null,
				60);
		script.accept(held);
		final CSoundFromLabel loaded = new CSoundFromLabel(label, this.context, looping, true, false, 0, 0);
		loaded.getParameters().copyFrom((CSoundParameters) TestObjects.get(held, "parameters"));
		script.accept(voice);
		final float[] heard = new float[4];
		int at = 0;
		for (final CSoundFromLabel one : new CSoundFromLabel[] { voice, loaded }) {
			this.volume = 0;
			this.pitch = 0;
			one.start(0);
			this.context.updateLoops();
			heard[at++] = this.volume;
			heard[at++] = this.pitch;
			one.stop();
		}
		assertEquals(heard[0], heard[2]);
		assertEquals(heard[1], heard[3]);
	}

	@Test
	void volumeAndPitchAreThoseOfTheScript() {
		for (final boolean looping : new boolean[] { false, true }) {
			hear(looping, 1000, sound -> {
			});
			assertEquals(LABEL_VOLUME, this.volume);
			assertEquals(LABEL_PITCH, this.pitch);
			hear(looping, 1000, sound -> sound.setVolume(127));
			assertEquals(1, this.volume);
			assertEquals(LABEL_PITCH, this.pitch);
			hear(looping, 1000, sound -> sound.setPitch(1));
			assertEquals(LABEL_VOLUME, this.volume);
			assertEquals(1, this.pitch);
		}
	}

	@Test
	void theChannelDecidesTheVolumeGroup() {
		this.mixer.setGroupScale(CSoundVolumeGroup.UI, 0.5f);
		for (final boolean looping : new boolean[] { false, true }) {
			hear(looping, 1000, sound -> sound.setChannel(INTERFACE_CHANNEL));
			assertEquals(LABEL_VOLUME * 0.5f, this.volume);
		}
	}

	@Test
	void theDistancesAreThoseOfTheScript() {
		this.context.world = true;
		hear(false, 1000, sound -> sound.setPosition(400, 0, 0));
		assertEquals(LABEL_VOLUME * 0.25f, this.volume);
		hear(false, 1000, sound -> {
			sound.setPosition(400, 0, 0);
			sound.setDistances(200, 1000);
		});
		assertEquals(LABEL_VOLUME * 0.5f, this.volume);
		hear(false, 1000, sound -> {
			sound.setPosition(400, 0, 0);
			sound.setDistanceCutoff(300);
		});
		assertEquals(0, this.volume);
		// a label without a cutoff of its own ends at the maximum distance, whichever that is
		hear(false, 1000, sound -> {
			sound.setPosition(2000, 0, 0);
			sound.setDistances(1000, 3000);
		});
		assertEquals(LABEL_VOLUME * 0.5f, this.volume);
		hear(false, 900, sound -> {
			sound.setPosition(2000, 0, 0);
			sound.setDistances(1000, 3000);
		});
		assertEquals(0, this.volume);
	}

	@Test
	void whatLiesOutsideTheConeIsQuieter() {
		this.context.world = true;
		hear(false, 1000, sound -> {
			sound.setPosition(50, 0, 0);
			sound.setConeAngles(10, 20, 0);
			sound.setConeOrientation(1, 0, 0);
		});
		assertEquals(0, this.volume);
	}
}

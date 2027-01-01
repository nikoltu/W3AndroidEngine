package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;

/** A device with 3D sound plays a stereo file as loud from any distance, so its loudness is worked out here. */
class StereoInWorldTest {
	private final List<Float> volumes = new ArrayList<>();
	private final List<Boolean> placed = new ArrayList<>();
	private boolean stereo;
	private float loopVolume;
	private AudioExtension saved;
	private AudioContext context;
	private Sound sound;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		final AudioContext.Listener camera = new AudioContext.Listener() {
			private float x;

			@Override
			public float getX() {
				return this.x;
			}

			@Override
			public float getY() {
				return 0;
			}

			@Override
			public float getZ() {
				return 0;
			}

			@Override
			public void setPosition(final float x, final float y, final float z) {
				this.x = x;
			}

			@Override
			public void setOrientation(final float forwardX, final float forwardY, final float forwardZ,
					final float upX, final float upY, final float upZ) {
			}

			@Override
			public boolean is3DSupported() {
				return true;
			}
		};
		this.context = new AudioContext(camera, null);
		this.context.world = true;
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public boolean placesInWorld(final Sound buffer) {
				return !StereoInWorldTest.this.stereo;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				StereoInWorldTest.this.volumes.add(volume);
				StereoInWorldTest.this.placed.add(is3DSound);
				return StereoInWorldTest.this.volumes.size();
			}
		};
		this.sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					if (method.getName().equals("setPan")) {
						this.loopVolume = (Float) args[2];
					}
					return null;
				});
	}

	@AfterEach
	void tearDown() {
		SoundLoops.stopAll(this.sound);
		Extensions.audio = this.saved;
	}

	private AudioBufferSource at(final float x) {
		final AudioPanner panner = this.context.createPanner();
		panner.setPosition(x, 0, 0);
		panner.setDistances(3000, 300);
		final AudioBufferSource source = this.context.createBufferSource();
		source.buffer = this.sound;
		source.connect(panner);
		return source;
	}

	@Test
	void aStereoSoundIsQuieterFromAfar() {
		this.stereo = true;
		at(1200).start(0, 0.8f, 1, false);
		assertEquals(0.2f, this.volumes.get(0), 1e-6f);
		assertEquals(false, this.placed.get(0));
	}

	@Test
	void theDeviceDoesItForAMonoSound() {
		at(1200).start(0, 0.8f, 1, false);
		assertEquals(0.8f, this.volumes.get(0), 1e-6f);
		assertEquals(true, this.placed.get(0));
	}

	@Test
	void aStereoLoopFollowsTheCamera() {
		this.stereo = true;
		at(1200).startLoop(0.8f, 0, 1, false);
		assertEquals(0.2f, this.volumes.get(0), 1e-6f);
		this.context.listener.setPosition(600, 0, 0);
		this.context.updateLoops();
		assertEquals(0.4f, this.loopVolume, 1e-6f);
	}
}

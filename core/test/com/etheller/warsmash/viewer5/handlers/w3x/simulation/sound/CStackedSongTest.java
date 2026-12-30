package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;

/** The song of a town, measured on 1.29: RegisterStackedSound for a sound without distances, area 1600 by 1600. */
class CStackedSongTest {
	private static final float STEP = 0.1f;

	private final CStackedSounds sounds = new CStackedSounds();
	private AudioExtension before;
	private boolean playing;
	private float volume;
	private boolean unitThere;

	@BeforeEach
	void register() {
		this.before = Extensions.audio;
		Extensions.audio = (AudioExtension) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { AudioExtension.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("play")) {
						this.playing = true;
						return 1L;
					}
					return method.getReturnType() == float.class ? (Object) 1f : null;
				});
		final Sound sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("stop")) {
						this.playing = false;
					}
					else if (method.getName().equals("setPan")) {
						this.volume = (Float) arguments[2];
					}
					return null;
				});
		final CSoundFilename song = TestObjects.allocate(CSoundFilename.class);
		TestObjects.set(song, "sound", sound);
		TestObjects.set(song, "parameters", new CSoundParameters());
		TestObjects.set(song, "audioContext", TestObjects.allocate(com.etheller.warsmash.viewer5.AudioContext.class));
		this.sounds.register(song, true, 1600, 1600);
	}

	@AfterEach
	void restore() {
		Extensions.audio = this.before;
	}

	private void look(final float x, final float seconds) {
		for (float time = 0; time < (seconds - 0.01f); time += STEP) {
			this.sounds.update(x, 0, 1, 0, STEP, (minX, minY, maxX, maxY) -> this.unitThere && (minX == -800)
					&& (maxX == 800));
		}
	}

	@Test
	void itPlaysOnlyWithTheCameraAndAUnitInTheArea() {
		look(5000, 1);
		assertFalse(this.playing, "camera away, no unit");
		look(0, 1);
		assertFalse(this.playing, "camera there, no unit");
		this.unitThere = true;
		look(5000, 1);
		assertFalse(this.playing, "unit there, camera away");
		look(0, STEP);
		assertTrue(this.playing);
		look(1300, 3);
		assertFalse(this.playing, "camera 500 outside the edge");
	}

	@Test
	void itFadesOut() {
		this.unitThere = true;
		look(0, STEP);
		final float full = this.volume;
		look(5000, 0.6f);
		assertTrue(this.playing);
		assertEquals(full / 2, this.volume, full * 0.02f);
		look(5000, 0.7f);
		assertFalse(this.playing);
	}
}

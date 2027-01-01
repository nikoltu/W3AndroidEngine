package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CStackedSounds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;

/** The sounds of a map's regions (waterfalls, the songs of towns) are heard in a loaded game where they were. */
class StackedSoundsSavedTest {
	/** A viewer that has a sound for every file. */
	private static final class SoundingViewer extends War3MapViewer {
		private Sound sound;

		private SoundingViewer() {
			super(null, null, null, null);
		}

		@Override
		public void getFileSoundLater(final String fileName, final Consumer<Sound> ready) {
			ready.accept(this.sound);
		}

		@Override
		public int getPresentedTick() {
			return 0;
		}
	}

	private AudioExtension before;
	private int playing;

	@BeforeEach
	void setUp() {
		this.before = Extensions.audio;
		Extensions.audio = (AudioExtension) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { AudioExtension.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("play")) {
						this.playing++;
						return 1L;
					}
					return method.getReturnType() == float.class ? (Object) 1f : null;
				});
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.before;
	}

	private SoundingViewer viewer() throws ReflectiveOperationException {
		final SoundingViewer viewer = TestObjects.allocate(SoundingViewer.class);
		viewer.sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("stop")) {
						this.playing--;
					}
					return null;
				});
		final Constructor<UnitSound.ScriptFile> made = UnitSound.ScriptFile.class.getDeclaredConstructor(String.class,
				FileHandle.class, float.class);
		made.setAccessible(true);
		final Map<String, UnitSound.ScriptFile> files = new HashMap<>();
		files.put("song.mp3", made.newInstance("song.mp3", null, 60f));
		TestObjects.set(viewer, "scriptSoundFiles", files);
		TestObjects.set(viewer, "stackedSounds", new CStackedSounds());
		TestObjects.set(viewer, "simulation", TestObjects.allocate(CSimulation.class));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "audioContext", new AudioContext(new AudioContext.Listener.Placed(), null));
		TestObjects.set(viewer, "worldScene", scene);
		return viewer;
	}

	/** How many stacked sounds play with the camera at each of the places. */
	private List<Integer> heardAt(final War3MapViewer viewer, final float... places) {
		final List<Integer> heard = new ArrayList<>();
		for (final float x : places) {
			for (int i = 0; i < 30; i++) {
				viewer.getStackedSounds().update(x, 0, 1, 0, 0.1f, (minX, minY, maxX, maxY) -> true);
			}
			heard.add(this.playing);
		}
		return heard;
	}

	private static SimSound song() {
		return new SimSound(SimSound.Kind.FILE, "song.mp3", true, true, true, 0, 0, "", null, null, 60f);
	}

	private static SoundVoices voices(final War3MapViewer viewer) {
		return new SoundVoices(viewer, null, LocalUiLink.direct(null));
	}

	@Test
	void aLoadedGameHearsThemInTheSameAreas() throws ReflectiveOperationException {
		final SoundingViewer viewer = viewer();
		final SoundVoices voices = voices(viewer);
		final SimSound song = song();
		for (final float x : new float[] { 0, 5000, 10000 }) {
			voices.apply(song, target -> target.setPosition(x, 0, 0));
			voices.stack(song, true, true, 1600, 1600);
		}
		voices.apply(song, target -> target.setPosition(5000, 0, 0));
		voices.stack(song, false, true, 1600, 1600);
		// one that was registered and is no more
		final SimSound gone = song();
		voices.stack(gone, true, false, 0, 0);
		voices.stack(gone, false, false, 0, 0);
		assertEquals(Arrays.asList(1, 0, 1, 0), heardAt(viewer, 0, 5000, 10000, 20000));

		final SoundingViewer loaded = viewer();
		voices(loaded).restoreVoices(Arrays.asList(song, gone));
		assertEquals(Arrays.asList(1, 0, 1, 0), heardAt(loaded, 0, 5000, 10000, 20000));
	}
}

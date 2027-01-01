package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundFilename;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CStackedSounds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;

/** A script does anything to its sounds on a device of few channels, and then ends them all. */
class SoundsByChanceTest {
	private static final int GAMES = 2000;
	private static final int CALLS = 80;
	private static final float STEP = 0.05f;
	private static final float SECONDS = 2;
	private static final String[] FILES = { "Sound\\A.wav", "Sound\\B.wav", "Sound\\C.wav", "Sound\\Missing.wav" };
	private static final int AT_ONCE = 1000000;

	@TempDir
	File temp;

	private static final class Voice {
		private final Object sound;
		private final boolean looping;
		private final float pitch;
		private float volume;
		private float played;
		private boolean over;
		private boolean givenBack;

		private Voice(final Object sound, final float volume, final float pitch, final boolean looping) {
			this.sound = sound;
			this.volume = volume;
			this.pitch = pitch;
			this.looping = looping;
		}
	}

	/** A handle as the script has it, its voice, and the same handle on a machine without sound. */
	private static final class Handle {
		private SimSound sim;
		private SimSound silent;
		private CSoundFilename voice;
		private boolean looping;
		private boolean killed;
		private boolean placed;
		private int volume = 127;
		private float pitch = 1;
		private boolean hadNoPitch;
		private final List<float[]> stacks = new ArrayList<>();

		private void all(final Consumer<CSound> change) {
			change.accept(this.sim);
			change.accept(this.silent);
			change.accept(this.voice);
		}
	}

	private final Map<Long, Voice> voices = new HashMap<>();
	private final Map<Object, Boolean> disposed = new IdentityHashMap<>();
	private final List<Runnable> decoding = new ArrayList<>();
	private final Map<String, UnitSound.ScriptFile> files = new HashMap<>();
	private final List<CSoundFilename> killed = new ArrayList<>();
	private final List<Handle> handles = new ArrayList<>();
	private final List<String> log = new ArrayList<>();
	private int channels;
	private boolean later;
	private long nextId;
	private int tick;
	private long millis;
	private AudioExtension saved;
	private SessionResources.Scope scope;
	private DataSource data;
	private AudioContext world;
	private AudioContext screen;
	private ScriptSounds sounds;
	private CSoundMixer mixer;
	private CStackedSounds stacked;

	@BeforeEach
	void setUp() throws IOException {
		for (int i = 0; i < 3; i++) {
			final File file = new File(this.temp, FILES[i].replace('\\', '/'));
			Files.createDirectories(file.getParentFile().toPath());
			Files.write(file.toPath(), new byte[64]);
		}
		this.data = new FolderDataSource(this.temp.toPath());
		this.saved = Extensions.audio;
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				return startVoice(buffer, volume, pitch, looping);
			}

			@Override
			public float duration(final Sound buffer) {
				return SECONDS;
			}

			@Override
			public void seek(final Sound buffer, final long id, final float seconds) {
				voice(buffer, id).played = seconds;
			}

			@Override
			public Sound newSound(final FileHandle file) {
				return sound();
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				if (SoundsByChanceTest.this.later) {
					SoundsByChanceTest.this.decoding.add(() -> ready.accept(sound()));
				}
				return SoundsByChanceTest.this.later;
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
	}

	private long startVoice(final Object sound, final float volume, final float pitch, final boolean looping) {
		assertTrue(!this.disposed.containsKey(sound), "played after it was freed");
		int busy = 0;
		Voice hit = null;
		for (final Voice voice : this.voices.values()) {
			if (!voice.over) {
				busy++;
				hit = voice.looping ? hit : voice;
			}
		}
		if (busy >= this.channels) {
			if (looping || (hit == null)) {
				return -1;
			}
			hit.over = true;
		}
		this.voices.put(++this.nextId, new Voice(sound, volume, pitch, looping));
		return this.nextId;
	}

	private Voice voice(final Object sound, final long id) {
		final Voice voice = this.voices.get(id);
		assertTrue(voice != null, "no voice " + id);
		assertTrue(voice.sound == sound, "the voice of another sound");
		assertTrue(!voice.givenBack, "voice " + id + " used after it was stopped");
		return voice;
	}

	private Sound sound() {
		return (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "equals":
						return proxy == args[0];
					case "hashCode":
						return System.identityHashCode(proxy);
					case "toString":
						return "sound";
					case "dispose":
						assertTrue(this.disposed.put(proxy, true) == null, "freed twice");
						endAll(proxy);
						return null;
					case "stop":
						if (args == null) {
							endAll(proxy);
						}
						else {
							final Voice voice = voice(proxy, (Long) args[0]);
							voice.over = true;
							voice.givenBack = true;
						}
						return null;
					case "setVolume":
						voice(proxy, (Long) args[0]).volume = (Float) args[1];
						return null;
					case "setPan":
						voice(proxy, (Long) args[0]).volume = (Float) args[2];
						return null;
					default:
						return null;
					}
				});
	}

	private void endAll(final Object sound) {
		for (final Voice voice : this.voices.values()) {
			voice.over |= voice.sound == sound;
		}
	}

	private UnitSound.ScriptFile file(final String path) {
		return this.files.computeIfAbsent(path == null ? "" : path, key -> UnitSound.scriptFile(this.data, key));
	}

	private void begin(final int seed) {
		this.voices.clear();
		this.disposed.clear();
		this.decoding.clear();
		this.files.clear();
		this.killed.clear();
		this.handles.clear();
		this.log.clear();
		this.nextId = 0;
		this.tick = 1;
		this.millis = 0;
		this.channels = 1 + (seed % 6);
		this.later = (seed & 1) == 1;
		beginMachine();
	}

	private void beginMachine() {
		this.scope = SessionResources.begin();
		this.world = new AudioContext(new AudioContext.Listener.Placed(), null);
		this.world.world = true;
		this.screen = new AudioContext(new AudioContext.Listener.Placed(), null);
		this.sounds = new ScriptSounds(this::file);
		this.mixer = new CSoundMixer();
		this.mixer.makeAudible();
		this.stacked = new CStackedSounds();
	}

	private void endMachine() {
		this.stacked.stopAll();
		this.mixer.release();
		this.world.endLoops();
		this.screen.endLoops();
		this.sounds.clear();
		this.scope.dispose();
	}

	/** The game is saved and loaded: nothing of the old one sounds, and the new one goes on. */
	private void load() {
		endMachine();
		decodeAll();
		assertEquals(0, sounding(), "voices of the game that was left");
		this.killed.clear();
		beginMachine();
		for (final Handle handle : this.handles) {
			final SimSound sim = handle.sim;
			handle.voice = voiceOf(handle, sim.getSource(), sim.isStopWhenOutOfRange(), sim.getFadeInRate(),
					sim.getFadeOutRate(), sim.getFileDuration());
			sim.restoreVoice(handle.voice);
			if (!handle.stacks.isEmpty()) {
				this.stacked.register(handle.voice, false, 500, 500);
			}
			handle.voice.resumeAfterLoad(this.tick);
		}
	}

	private Handle make(final Random random) {
		final Handle handle = new Handle();
		final String path = FILES[random.nextInt(FILES.length)];
		handle.looping = random.nextBoolean();
		handle.placed = random.nextBoolean();
		final boolean stops = random.nextBoolean();
		final int in = random.nextBoolean() ? AT_ONCE : 0;
		final int out = random.nextBoolean() ? AT_ONCE : 0;
		final float length = path.contains("Missing") ? 0 : SECONDS;
		handle.sim = new SimSound(SimSound.Kind.FILE, path, handle.looping, handle.placed, stops, in, out, "", null,
				null, length);
		handle.silent = new SimSound(SimSound.Kind.FILE, path, handle.looping, handle.placed, stops, in, out, "",
				null, null, length);
		handle.voice = voiceOf(handle, path, stops, in, out, length);
		this.handles.add(handle);
		return handle;
	}

	private CSoundFilename voiceOf(final Handle handle, final String path, final boolean stops, final int in,
			final int out, final float length) {
		final CSoundFilename voice = new CSoundFilename(null, length, handle.placed ? this.world : this.screen,
				handle.looping, stops, in, out, "");
		voice.setOwner(new CSoundFilename.Owner() {
			@Override
			public void watchKilled(final CSoundFilename one) {
				if (!SoundsByChanceTest.this.killed.contains(one)) {
					SoundsByChanceTest.this.killed.add(one);
				}
			}

			@Override
			public void releaseSound(final Sound sound) {
				SoundsByChanceTest.this.sounds.release(sound, SoundsByChanceTest.this.millis);
			}

			@Override
			public void loopLeft(final Sound sound, final long id) {
				SoundsByChanceTest.this.sounds.loopLeft(sound, id);
			}
		});
		voice.awaitSound();
		this.sounds.acquireLater(path, made -> voice.bindSound(made, this.tick));
		return voice;
	}

	/** A picture, and the steps of the game since the last one: none in a pause, several in a quick game. */
	private void frame(final int steps, final float seconds) {
		this.tick += steps;
		this.millis += (long) (seconds * 1000);
		for (final Voice voice : this.voices.values()) {
			voice.played += seconds * voice.pitch;
			voice.over |= !voice.looping && (voice.played >= SECONDS);
		}
		this.world.updateLoops();
		this.screen.updateLoops();
		this.stacked.update(0, 0, 1, 0, seconds, (minX, minY, maxX, maxY) -> true);
		this.killed.removeIf(one -> one.releaseIfDone(this.tick));
		this.sounds.sweep(this.millis);
		for (final Handle handle : this.handles) {
			for (final CSound other : new CSound[] { handle.silent, handle.voice }) {
				assertEquals(handle.sim.isPlaying(this.tick), other.isPlaying(this.tick), "plays");
				assertEquals(handle.sim.getDuration(), other.getDuration(), "length");
				assertEquals(handle.sim.getRemainingTime(this.tick), other.getRemainingTime(this.tick), "left");
			}
		}
	}

	private void act(final Random random) {
		if (this.handles.isEmpty() || (random.nextInt(8) == 0)) {
			make(random);
			this.log.add("make " + (this.handles.size() - 1) + " of " + this.handles.get(this.handles.size() - 1).sim.getSource()
					+ " looping " + this.handles.get(this.handles.size() - 1).looping);
			return;
		}
		final int index = random.nextInt(this.handles.size());
		final Handle handle = this.handles.get(index);
		final int kind = random.nextInt(15);
		switch (kind) {
		case 0:
		case 1:
		case 2: {
			final boolean fade = random.nextBoolean();
			this.log.add("start " + index + " fade " + fade);
			handle.all(sound -> sound.start(this.tick, fade));
			break;
		}
		case 3: {
			final boolean fade = random.nextBoolean();
			this.log.add("stop " + index + " fade " + fade);
			handle.all(sound -> sound.stop(fade));
			break;
		}
		case 4:
			this.log.add("kill " + index);
			handle.killed = true;
			handle.all(CSound::killWhenDone);
			break;
		case 5: {
			handle.volume = random.nextInt(4) * 42;
			this.log.add("volume " + index + " " + handle.volume);
			handle.all(sound -> sound.setVolume(handle.volume));
			break;
		}
		case 6: {
			handle.pitch = new float[] { 0, 0.5f, 1, 2, -1 }[random.nextInt(5)];
			handle.hadNoPitch |= handle.pitch <= 0;
			this.log.add("pitch " + index + " " + handle.pitch);
			handle.all(sound -> sound.setPitch(handle.pitch));
			break;
		}
		case 7: {
			final float x = random.nextInt(4) * 2000;
			this.log.add("place " + index + " " + x);
			handle.all(sound -> sound.setPosition(x, 0, 0));
			break;
		}
		case 8: {
			final float cut = random.nextInt(3) * 1500;
			this.log.add("cut " + index + " " + cut);
			handle.all(sound -> sound.setDistances(100, 5000));
			handle.all(sound -> sound.setDistanceCutoff(cut));
			break;
		}
		case 9: {
			final CSoundVolumeGroup group = CSoundVolumeGroup.VALUES[random.nextInt(CSoundVolumeGroup.VALUES.length)];
			final float scale = random.nextInt(3) / 2f;
			this.log.add("group " + group + " " + scale);
			this.mixer.setGroupScale(group, scale);
			break;
		}
		case 10: {
			final int channel = random.nextInt(16) - 1;
			this.log.add("channel " + index + " " + channel);
			handle.all(sound -> sound.setChannel(channel));
			break;
		}
		case 11:
			if (handle.stacks.isEmpty()) {
				this.log.add("stack " + index);
				handle.stacks.add(new float[] { 500, 500 });
				this.stacked.register(handle.voice, false, 500, 500);
			}
			else {
				this.log.add("unstack " + index);
				handle.stacks.clear();
				this.stacked.unregister(handle.voice, false, 500, 500);
			}
			break;
		case 12: {
			final float at = random.nextInt(4) * 2000;
			this.log.add("camera " + at);
			this.world.listener.setPosition(at, 0, 0);
			break;
		}
		case 13:
			if (!this.decoding.isEmpty()) {
				this.log.add("decoded");
				this.decoding.remove(random.nextInt(this.decoding.size())).run();
			}
			break;
		default: {
			final int length = (random.nextInt(5) - 1) * 500;
			this.log.add("length " + index + " " + length);
			if (length >= 0) {
				handle.all(sound -> sound.setDuration(length / 1000f));
			}
			else {
				handle.all(sound -> sound.setPlayPosition(500));
			}
			break;
		}
		}
	}

	private int sounding() {
		int count = 0;
		for (final Voice voice : this.voices.values()) {
			count += voice.over ? 0 : 1;
		}
		return count;
	}

	private void decodeAll() {
		while (!this.decoding.isEmpty()) {
			this.decoding.remove(0).run();
		}
	}

	private void play(final Random random) {
		for (int i = random.nextInt(CALLS); i >= 0; i--) {
			act(random);
			if (random.nextInt(3) == 0) {
				final int steps = random.nextInt(3) == 0 ? 0 : random.nextInt(8);
				this.log.add("steps " + steps);
				frame(steps, STEP);
			}
			if (random.nextInt(60) == 0) {
				this.log.add("load");
				load();
			}
		}
	}

	private interface Game {
		void run(Random random);
	}

	private void games(final Game game) {
		for (int seed = 0; seed < GAMES; seed++) {
			begin(seed);
			try {
				game.run(new Random(seed));
			}
			catch (final AssertionError | RuntimeException e) {
				throw new AssertionError("seed " + seed + ", " + this.channels + " channels: " + e + "\n"
						+ String.join("\n", this.log), e);
			}
			finally {
				endMachine();
			}
		}
	}

	@Test
	void nothingSoundsOnceTheScriptHasEndedItsSounds() {
		games(random -> {
			play(random);
			this.log.add("the end");
			decodeAll();
			for (int i = 0; i < 20; i++) {
				frame(10, STEP * 10);
			}
			for (final Voice voice : this.voices.values()) {
				assertTrue(voice.over || voice.looping, "played once and still holds its voice");
			}
			for (final Handle handle : this.handles) {
				if (!handle.stacks.isEmpty()) {
					this.stacked.unregister(handle.voice, false, 500, 500);
				}
				handle.all(sound -> sound.stop(false));
				if (!handle.killed) {
					handle.all(CSound::killWhenDone);
				}
			}
			for (int i = 0; i < 100; i++) {
				frame(10, STEP * 10);
			}
			assertEquals(0, sounding(), "voices still sounding");
			assertEquals(0, ((Collection<?>) TestObjects.get(this.mixer, "playingLoops")).size(), "loops followed");
			assertEquals(0, ((Collection<?>) TestObjects.get(this.mixer, "fades")).size(), "fades");
			assertEquals(0, ((Collection<?>) TestObjects.get(this.world, "loops")).size(), "loops of the world");
			assertEquals(0, ((Collection<?>) TestObjects.get(this.mixer, "waitingLoops")).size(), "loops waiting");
			assertEquals(0, this.killed.size(), "handles held");
			assertEquals(0, ((Map<?, ?>) TestObjects.get(TestObjects.get(this.sounds, "sounds"), "bySound")).size(),
					"files held");
		});
	}

	/** Once there are channels enough again, whatever loops for the script is heard. */
	@Test
	void noLoopIsLostToAFullDevice() {
		games(random -> {
			play(random);
			this.log.add("room for all");
			decodeAll();
			this.channels = 10000;
			for (final CSoundVolumeGroup group : CSoundVolumeGroup.VALUES) {
				this.mixer.setGroupScale(group, 1);
			}
			for (int i = 0; i < 40; i++) {
				frame(1, STEP);
			}
			for (final Handle handle : this.handles) {
				final long id = (Long) TestObjects.get(handle.voice, "lastSoundId");
				if (handle.looping && handle.sim.isPlaying(this.tick) && !handle.sim.getSource().contains("Missing")
						&& !handle.hadNoPitch && !handle.placed) {
					this.log.add("loops " + this.handles.indexOf(handle) + " id " + id);
					assertTrue(id != -1, "handle " + this.handles.indexOf(handle) + " is not heard");
					assertTrue(!SoundLoops.isPlaced(id) ? !this.voices.get(id).over : SoundLoops.isLive(id));
				}
			}
		});
	}
}

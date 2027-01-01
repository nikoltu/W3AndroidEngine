package com.etheller.warsmash.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import com.badlogic.gdx.audio.AudioDevice;
import com.badlogic.gdx.backends.lwjgl.LwjglNativesLoader;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;

/**
 * The sound device of the desktop as it is, in a program of its own whose sound library plays to nowhere or into a
 * file, which it is told before it starts.
 */
class SoundDeviceTest {
	private static final int RATE = 22050;
	private static final int SOURCES = 16;

	/** Arguments: the case. */
	public static void main(final String[] args) throws Exception {
		LwjglNativesLoader.load();
		final OpenALAudio audio = new OpenALAudio(SOURCES, 9, 512);
		if ("late".equals(args[0])) {
			lateDevice(audio, new File(args[1]));
			System.exit(0);
		}
		if (audio.noDevice) {
			System.out.println("no device");
			System.exit(0);
		}
		if ("fight".equals(args[0])) {
			fight(audio);
		}
		else if ("loops".equals(args[0])) {
			loops(audio);
		}
		else if ("music".equals(args[0])) {
			music(audio);
		}
		else if ("seek".equals(args[0])) {
			farIntoTheTrack(audio);
		}
		else if ("damaged".equals(args[0])) {
			damagedMusic(audio);
		}
		else if ("mono".equals(args[0])) {
			monoMusic(audio);
		}
		else if ("stall".equals(args[0])) {
			stalledFilm(audio);
		}
		else if ("quiet".equals(args[0])) {
			quietestEnds(audio);
		}
		else if ("lost".equals(args[0])) {
			lostDevice(audio, new File(args[1]));
		}
		else if ("output".equals(args[0])) {
			changedOutput(audio, new File(args[1]));
		}
		audio.dispose();
		System.exit(0);
	}

	private static OpenALSound tone(final OpenALAudio audio, final int channels, final float seconds) {
		final int frames = (int) (RATE * seconds);
		final ByteBuffer pcm = ByteBuffer.allocate(frames * channels * 2).order(ByteOrder.nativeOrder());
		for (int i = 0; i < (frames * channels); i++) {
			pcm.putShort((short) (16000 * Math.sin((2 * Math.PI * 440 * (i / channels)) / RATE)));
		}
		final OpenALSound sound = new OpenALSound(audio);
		sound.setup(pcm.array(), channels, RATE);
		return sound;
	}

	/** Whether the play still sounds: its source is another's once it was taken. */
	private static boolean isOn(final OpenALAudio audio, final long id) {
		return (id != -1) && audio.isSounding(id);
	}

	private static void fight(final OpenALAudio audio) {
		final OpenALSound alarm = tone(audio, 1, 30);
		final long loop = alarm.loop();
		final long speech = alarm.play();
		int refused = 0;
		long last = -1;
		for (int i = 0; i < (SOURCES * 4); i++) {
			last = tone(audio, 1, 1.5f).play();
			refused += last == -1 ? 1 : 0;
		}
		System.out.println("speech " + isOn(audio, speech) + ", loop " + isOn(audio, loop) + ", last hit "
				+ isOn(audio, last) + ", refused " + refused);
	}

	private static void loops(final OpenALAudio audio) {
		final OpenALSound fire = tone(audio, 1, 1);
		for (int i = 0; i < (SOURCES * 2); i++) {
			fire.loop();
		}
		System.out.println("speech " + isOn(audio, tone(audio, 1, 30).play()) + ", hit "
				+ isOn(audio, tone(audio, 1, 1.5f).play()));
	}

	/** A near hit started first, a far one after it, then nothing but near ones. */
	private static void quietestEnds(final OpenALAudio audio) {
		AL10.alListener3f(AL10.AL_POSITION, 0, 0, 0);
		final OpenALSound hit = tone(audio, 1, 1.5f);
		final long near = hit.play(1, 1, 100, 0, 0, true, 3000, 100, false);
		final long far = hit.play(1, 1, 2500, 0, 0, true, 3000, 100, false);
		for (int i = 0; i < (SOURCES - 1); i++) {
			hit.play(1, 1, 200, 0, 0, true, 3000, 100, false);
		}
		final long farther = hit.play(1, 1, 2900, 0, 0, true, 3000, 100, false);
		final long muted = hit.play(0, 1, 100, 0, 0, true, 3000, 100, false);
		System.out.println("near " + isOn(audio, near) + ", far " + isOn(audio, far) + ", farther "
				+ isOn(audio, farther) + ", muted " + isOn(audio, muted));
	}

	/** A steady tone, which the file the device writes holds as loud as it is heard. */
	private static void monoMusic(final OpenALAudio audio) throws InterruptedException {
		// the camera over a map, and the voices all used by sounds of the world
		AL10.alListener3f(AL10.AL_POSITION, 5000, -3000, 1600);
		for (int i = 0; i < SOURCES; i++) {
			tone(audio, 1, 0.05f).play(0, 1, 5000, -3000, 0, true, 3000, 100, false);
		}
		Thread.sleep(300);
		final Track track = new Track(audio, 5) {
			@Override
			public int read(final byte[] buffer) {
				final int length = super.read(buffer);
				final ByteBuffer samples = ByteBuffer.wrap(buffer).order(ByteOrder.nativeOrder());
				for (int i = 0; i < (length / 2); i++) {
					samples.putShort(i * 2, (short) (16000 * Math.sin((2 * Math.PI * 440 * i) / RATE)));
				}
				return length;
			}
		};
		track.play();
		Thread.sleep(300);
		track.stop();
	}

	/** Headphones put on in the middle of speech: what sounds goes on there, and can be stopped as before. */
	private static void changedOutput(final OpenALAudio audio, final File folder) throws Exception {
		final File file = new File(folder, "speech.wav");
		Files.write(file.toPath(), new OggPcm(new byte[RATE * 2 * 30], 1, RATE).toWav());
		final OpenALSound speech = audio.newSound(new FileHandle(file));
		final long said = speech.play(0.5f, 1, 0);
		speech.setOffset(said, 10);
		final long stopped = speech.play();
		final long held = speech.play();
		speech.setOffset(held, 20);
		speech.pause(held);
		final long ending = speech.play();
		speech.setOffset(ending, 29.9f);
		final long loop = speech.loop(0.25f);
		final Track track = new Track(audio, 60);
		track.play();
		track.setPosition(20);
		audio.outputIs("speakers");
		audio.outputIs("speakers");
		System.out.println("the same " + !audio.noDevice);
		audio.outputIs("headphones");
		System.out.println("another " + audio.noDevice);
		speech.stop(stopped);
		speech.setVolume(said, 0.75f);
		Thread.sleep(200);
		awaitDevice(audio);
		for (int i = 0; (i < 500) && !isOn(audio, said); i++) {
			audio.update();
			Thread.sleep(10);
		}
		System.out.println("speech " + isOn(audio, said) + ", stopped " + isOn(audio, stopped) + ", held "
				+ isOn(audio, held) + ", over " + isOn(audio, ending) + ", loop " + isOn(audio, loop));
		final int source = audio.sourceOf(said);
		final float at = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
		System.out.println("from its place " + ((at > 10) && (at < 25)) + ", as loud "
				+ AL10.alGetSourcef(source, AL10.AL_GAIN) + " " + AL10.alGetSourcef(audio.sourceOf(loop), AL10.AL_GAIN));
		System.out.println("holds at " + Math.round(AL10.alGetSourcef(audio.sourceOf(held), AL11.AL_SEC_OFFSET)) + " "
				+ (AL10.alGetSourcei(audio.sourceOf(held), AL10.AL_SOURCE_STATE) == AL10.AL_PAUSED));
		System.out.println("music " + track.isPlaying() + " from " + Math.round(track.getPosition()));
		speech.stop(said);
		speech.stop(loop);
		System.out.println("then speech " + isOn(audio, said) + ", loop " + isOn(audio, loop));
	}

	private static File waveFile(final File folder) throws Exception {
		final byte[] pcm = new byte[RATE * 2];
		Arrays.fill(pcm, (byte) 40);
		final File file = new File(folder, "tone.wav");
		Files.write(file.toPath(), new OggPcm(pcm, 1, RATE).toWav());
		return file;
	}

	private static void awaitDevice(final OpenALAudio audio) throws InterruptedException {
		for (int i = 0; (i < 1500) && audio.noDevice; i++) {
			audio.update();
			Thread.sleep(10);
		}
		System.out.println("device " + !audio.noDevice);
	}

	private static void sayWhatPlays(final OpenALAudio audio, final OpenALSound sound, final OpenALMusic track) {
		final int state = track.getSourceId() == -1 ? 0
				: AL10.alGetSourcei(track.getSourceId(), AL10.AL_SOURCE_STATE);
		System.out.println("sound " + isOn(audio, sound.play()) + ", loop " + isOn(audio, sound.loop()) + ", length "
				+ sound.duration() + ", music " + (track.isPlaying() && (state == AL10.AL_PLAYING)));
	}

	/** The device opens once the folder of the file it plays into is there. */
	private static void lateDevice(final OpenALAudio audio, final File folder) throws Exception {
		System.out.println("at the start " + !audio.noDevice);
		final OpenALSound sound = audio.newSound(new FileHandle(waveFile(folder)));
		sound.play();
		System.out.println("loop without a device " + sound.loop());
		final Track track = new Track(audio, 60);
		track.play();
		track.setPosition(20);
		System.out.println("music waits " + track.isPlaying());
		assertTrue(new File(folder, "later").mkdir());
		awaitDevice(audio);
		sayWhatPlays(audio, sound, track);
		System.out.println("music from " + Math.round(track.getPosition()));
	}

	private static void lostDevice(final OpenALAudio audio, final File folder) throws Exception {
		final OpenALSound sound = audio.newSound(new FileHandle(waveFile(folder)));
		final long before = sound.loop();
		final Track track = new Track(audio, 60);
		track.play();
		track.setPosition(20);
		audio.deviceLost();
		System.out.println("lost " + audio.noDevice + ", music waits " + track.isPlaying());
		sound.stop();
		awaitDevice(audio);
		System.out.println("old play " + isOn(audio, before));
		sayWhatPlays(audio, sound, track);
		System.out.println("music from " + Math.round(track.getPosition()));
		sound.dispose();
		sound.dispose();
	}

	/**
	 * The player writes what the device takes at once and then stands still until all of it is heard. All of
	 * it is queued before the first of it plays, so that what is ready does not hang on how busy this machine is.
	 */
	private static void stalledFilm(final OpenALAudio audio) throws InterruptedException {
		final AudioDevice device = audio.newAudioDevice(RATE, false);
		final int ready = device.getLatency();
		final short[] samples = new short[ready * 2];
		for (int i = 0; i < samples.length; i++) {
			samples[i] = (short) (16000 * Math.sin((2 * Math.PI * 440 * (i / 2)) / RATE));
		}
		device.writeSamples(samples, 0, samples.length);
		Thread.sleep(2000);
		device.dispose();
	}

	/** Silence of a length. */
	private static class Track extends OpenALMusic {
		private final int bytes;
		private int left;

		private Track(final OpenALAudio audio, final float seconds) {
			super(audio, null);
			this.bytes = (int) (RATE * seconds) * 2;
			this.left = this.bytes;
			setup(1, RATE);
		}

		@Override
		public int read(final byte[] buffer) {
			final int length = Math.min(buffer.length, this.left);
			this.left -= length;
			return length;
		}

		@Override
		public void reset() {
			this.left = this.bytes;
		}
	}

	private static void music(final OpenALAudio audio) {
		final Track first = new Track(audio, 5);
		first.play();
		first.setPosition(1);
		audio.update();
		System.out.println("within " + first.isPlaying());
		first.setPosition(60);
		System.out.println("past the end " + first.isPlaying());
		final Track second = new Track(audio, 5);
		second.play();
		audio.update();
		System.out.println("the next " + second.isPlaying());
		final Track empty = new Track(audio, 0);
		empty.play();
		audio.update();
		System.out.println("an empty one " + empty.isPlaying());
	}

	/** Every piece of the track takes a while to decode. */
	private static final class SlowTrack extends Track {
		private final AtomicInteger atOnce = new AtomicInteger();
		private volatile boolean readByTwo;
		private volatile int reads;

		private SlowTrack(final OpenALAudio audio) {
			super(audio, 600);
		}

		@Override
		public int read(final byte[] buffer) {
			this.readByTwo |= this.atOnce.incrementAndGet() > 1;
			this.reads++;
			LockSupport.parkNanos(3_000_000);
			final int length = super.read(buffer);
			this.atOnce.decrementAndGet();
			return length;
		}

		@Override
		public void reset() {
			this.readByTwo |= this.atOnce.get() > 0;
			super.reset();
		}
	}

	private static void play(final OpenALAudio audio, final SlowTrack track, final float position)
			throws InterruptedException {
		for (int i = 0; i < 1000; i++) {
			audio.update();
			if (AL10.alGetSourcei(track.getSourceId(), AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) {
				break;
			}
			Thread.sleep(10);
		}
		System.out.println("heard from " + position + " " + (Math.abs(track.getPosition() - position) < 1)
				+ ", playing " + track.isPlaying());
	}

	private static void farIntoTheTrack(final OpenALAudio audio) throws InterruptedException {
		final SlowTrack track = new SlowTrack(audio);
		track.play();
		final long start = System.nanoTime();
		track.setPosition(500);
		// all of it takes a second and a half
		System.out.println("the caller goes on " + ((System.nanoTime() - start) < 500_000_000L));
		System.out.println("on its way " + track.isPlaying() + " " + track.getPosition());
		play(audio, track, 500);
		track.setPosition(400);
		play(audio, track, 400);
		track.setPosition(100);
		track.pause();
		for (int i = 0; i < 100; i++) {
			audio.update();
			Thread.sleep(10);
		}
		System.out.println("paused " + track.isPlaying() + " "
				+ (AL10.alGetSourcei(track.getSourceId(), AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING));
		track.play();
		play(audio, track, 100);
		track.setPosition(500);
		track.setPosition(300);
		track.stop();
		final int reads = track.reads;
		Thread.sleep(100);
		System.out.println("stopped " + (track.reads == reads) + ", by two " + track.readByTwo);
	}

	private static void damagedMusic(final OpenALAudio audio) throws InterruptedException {
		final int[] reads = new int[1];
		final Track track = new Track(audio, 60) {
			@Override
			public int read(final byte[] buffer) {
				if (++reads[0] > 3) {
					throw new GdxRuntimeException("made up");
				}
				return super.read(Arrays.copyOf(buffer, 2000)) > 0 ? 2000 : 0;
			}
		};
		track.setOnCompletionListener(music -> System.out.println("it ended"));
		track.play();
		System.out.println("it began " + track.isPlaying());
		for (int i = 0; i < 100; i++) {
			audio.update();
			Thread.sleep(10);
		}
		System.out.println("the program goes on, playing " + track.isPlaying());
	}

	private static String run(final Path folder, final String name) throws Exception {
		final File out = folder.resolve("out.txt").toFile();
		final List<String> command = new ArrayList<>();
		command.add(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath());
		command.add("-cp");
		command.add(System.getProperty("java.class.path"));
		command.add(SoundDeviceTest.class.getName());
		command.add(name);
		command.add(folder.toString());
		final ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(out);
		final Path settings = folder.resolve("alsoft.conf");
		Files.write(settings, ("[wave]\nfile=" + folder.resolve("late".equals(name) ? "later/heard.wav" : "heard.wav") + "\n").getBytes(StandardCharsets.UTF_8));
		builder.environment().put("ALSOFT_CONF", settings.toString());
		builder.environment().put("ALSOFT_DRIVERS", Arrays.asList("mono", "stall", "late").contains(name) ? "wave" : "null");
		final Process process = builder.start();
		assertTrue(process.waitFor(60, TimeUnit.SECONDS));
		final String text = new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8);
		assumeTrue(!text.contains("no device"), text);
		assertEquals(0, process.exitValue(), text);
		return text;
	}

	private static void assertSays(final String text, final String line) {
		assertTrue(text.contains(line), text);
	}

	@Test
	void hitsTakeEachOthersPlaceAndNotThatOfSpeechOrALoop(@TempDir final Path folder) throws Exception {
		assertSays(run(folder, "fight"), "speech true, loop true, last hit true, refused 0");
	}

	@Test
	void theQuietestHitEndsForAnotherAndNotTheOldest(@TempDir final Path folder) throws Exception {
		assertSays(run(folder, "quiet"), "near true, far false, farther false, muted false");
	}

	@Test
	void loopsLeaveRoomForSpeechAndHits(@TempDir final Path folder) throws Exception {
		assertSays(run(folder, "loops"), "speech true, hit true");
	}

	@Test
	void aTrackMovedPastItsEndOrWithoutSoundIsOverAndTheNextOnePlays(@TempDir final Path folder) throws Exception {
		final String text = run(folder, "music");
		assertSays(text, "within true");
		assertSays(text, "past the end false");
		assertSays(text, "the next true");
		assertSays(text, "an empty one false");
	}

	@Test
	void aPlaceFarIntoATrackIsFoundWhileTheGameGoesOn(@TempDir final Path folder) throws Exception {
		final String text = run(folder, "seek");
		assertSays(text, "the caller goes on true");
		assertSays(text, "on its way true 500.0");
		assertSays(text, "heard from 500.0 true, playing true");
		assertSays(text, "heard from 400.0 true, playing true");
		assertSays(text, "paused false false");
		assertSays(text, "heard from 100.0 true, playing true");
		assertSays(text, "stopped true, by two false");
	}

	@Test
	void aTrackDamagedPartWayEndsThere(@TempDir final Path folder) throws Exception {
		final String text = run(folder, "damaged");
		assertSays(text, "it began true");
		assertSays(text, "it ended");
		assertSays(text, "the program goes on, playing false");
	}

	@Test
	void aFilmsSoundHasNoGapWhenTheProgramStandsStill(@TempDir final Path folder) throws Exception {
		run(folder, "stall");
		final ByteBuffer heard = ByteBuffer.wrap(Files.readAllBytes(folder.resolve("heard.wav")))
				.order(ByteOrder.LITTLE_ENDIAN);
		final int rate = heard.getInt(24);
		int first = -1;
		int last = -1;
		int gap = 0;
		for (int frame = 0; ((frame * 8) + 108) <= heard.capacity(); frame++) {
			if (Math.abs(heard.getFloat(100 + (frame * 8))) > 0.01f) {
				first = first < 0 ? frame : first;
				gap = last < 0 ? 0 : Math.max(gap, frame - last);
				last = frame;
			}
		}
		assertTrue((gap * 1000L) < (10L * rate), "silent for " + ((gap * 1000L) / rate) + " ms");
		assertTrue((last - first) > (0.24f * rate),
				"goes on for " + (((last - first) * 1000L) / rate) + " ms while the program stands still");
	}

	@Test
	void aDeviceThatComesLaterPlaysTheSoundsAndTheMusic(@TempDir final Path folder) throws Exception {
		final String text = run(folder, "late");
		assertSays(text, "at the start false");
		assertSays(text, "loop without a device -1");
		assertSays(text, "music waits true");
		assertSays(text, "device true");
		assertSays(text, "sound true, loop true, length 1.0, music true");
		assertSays(text, "music from 20");
	}

	@Test
	void theSoundsAndTheMusicGoOnOnAnotherDevice(@TempDir final Path folder) throws Exception {
		final String text = run(folder, "lost");
		assertSays(text, "lost true, music waits true");
		assertSays(text, "device true");
		assertSays(text, "old play false");
		assertSays(text, "sound true, loop true, length 1.0, music true");
		assertSays(text, "music from 20");
	}

	@Test
	void speechAndMusicGoOnInHeadphonesPutOnMeanwhile(@TempDir final Path folder) throws Exception {
		final String text = run(folder, "output");
		assertSays(text, "the same true");
		assertSays(text, "another true");
		assertSays(text, "speech true, stopped false, held true, over false, loop true");
		assertSays(text, "from its place true, as loud 0.75 0.25");
		assertSays(text, "holds at 20 true");
		assertSays(text, "music true from 20");
		assertSays(text, "then speech false, loop false");
	}

	@Test
	void monoMusicIsHeardWhereverTheCameraIs(@TempDir final Path folder) throws Exception {
		run(folder, "mono");
		final ByteBuffer heard = ByteBuffer.wrap(Files.readAllBytes(folder.resolve("heard.wav")))
				.order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(32, heard.getShort(34), "the device mixes in floats");
		float loudest = 0;
		for (int at = heard.capacity() & ~3; (at -= 4) >= 100;) {
			loudest = Math.max(loudest, Math.abs(heard.getFloat(at)));
		}
		assertTrue((loudest > 0.2f) && (loudest <= 1), "loudest " + loudest);
	}
}

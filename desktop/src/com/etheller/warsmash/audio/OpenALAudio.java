/*******************************************************************************
 * Copyright 2011 See AUTHORS file.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/

package com.etheller.warsmash.audio;

import static org.lwjgl.openal.AL10.AL_BUFFER;
import static org.lwjgl.openal.AL10.AL_BUFFERS_QUEUED;
import static org.lwjgl.openal.AL10.AL_NO_ERROR;
import static org.lwjgl.openal.AL10.AL_ORIENTATION;
import static org.lwjgl.openal.AL10.AL_PAUSED;
import static org.lwjgl.openal.AL10.AL_PLAYING;
import static org.lwjgl.openal.AL10.AL_POSITION;
import static org.lwjgl.openal.AL10.AL_SOURCE_STATE;
import static org.lwjgl.openal.AL10.AL_STOPPED;
import static org.lwjgl.openal.AL10.AL_VELOCITY;
import static org.lwjgl.openal.AL10.alDeleteSources;
import static org.lwjgl.openal.AL10.alGenSources;
import static org.lwjgl.openal.AL10.alGetError;
import static org.lwjgl.openal.AL10.alGetSourcei;
import static org.lwjgl.openal.AL10.alListener;
import static org.lwjgl.openal.AL10.alSourcePause;
import static org.lwjgl.openal.AL10.alSourcePlay;
import static org.lwjgl.openal.AL10.alSourceStop;
import static org.lwjgl.openal.AL10.alSourcei;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;

import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.AudioDevice;
import com.badlogic.gdx.audio.AudioRecorder;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.IntMap;
import com.badlogic.gdx.utils.LongMap;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.StreamUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.WavPcm;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.VoiceSlots;

/** @author Nathan Sweet */
public class OpenALAudio implements Audio {
	/** What a film's sound has ready: a pause of the program within it is not heard. */
	private static final float DEVICE_SECONDS = 0.25f;
	private final int deviceBufferSize;
	private final int deviceBufferCount;
	private IntArray idleSources, allSources;
	private LongMap<Integer> soundIdToSource;
	private IntMap<Long> sourceToSoundId;
	// 0 is what a play without a device gives
	private long nextSoundId = 1;
	private final ObjectMap<String, Class<? extends OpenALSound>> extensionToSoundClass = new ObjectMap();
	private final ObjectMap<String, Class<? extends OpenALMusic>> extensionToMusicClass = new ObjectMap();
	/** The sounds that hold a source, the one started first in front. */
	private final List<Voice> voices = new ArrayList<>();
	/** What sounded on a device that is gone, to go on on the next one under the ids it had. */
	private final List<Voice> carriedOver = new ArrayList<>();
	/** Loops leave one source in this many to sounds that play once, as many as on a phone. */
	private static final int ONE_SHOT_SHARE = 4;
	/** A sound that plays once and lasts this long is speech, or like it, and is not cut off for a short one. */

	private final ConcurrentHashMap<String, CompletableFuture<OggPcm>> prefetchedOgg = new ConcurrentHashMap<>();
	// How many more sounds than one are to be made of a decoded file: each takes the same samples.
	private final Map<String, Integer> prefetchedOggExtraTakes = new HashMap<>();
	private final ConcurrentHashMap<String, CompletableFuture<byte[]>> prefetchedWav = new ConcurrentHashMap<>();
	// The bytes each prefetched file holds on the heap, the file's own until its decoding is done and then the decoded
	// samples. What does not fit the budget is decoded when its sound is made, so that a campaign script with hundreds
	// of lines cannot fill a small heap before the game starts.
	private final ConcurrentHashMap<String, Long> prefetchedSizes = new ConcurrentHashMap<>();
	// The files of the sounds that wait for them to be read ahead.
	private final java.util.Set<String> awaited = ConcurrentHashMap.newKeySet();
	private static final long PREFETCH_BUDGET = Math.max(16L << 20,
			Math.min(128L << 20, Runtime.getRuntime().maxMemory() / 16));
	// What a file grows to when decoded, by the usual bit rates: MP3 and Ogg about twelve times, FLAC about three.
	private static final int LOSSY_EXPANSION = 12;
	private static final int FLAC_EXPANSION = 3;
	private ExecutorService prefetchExecutor;
	/**
	 * A decoded sound of more than this many bytes (an ambient loop of tens of megabytes) is uploaded to OpenAL a
	 * piece at a time over later frames: the upload is a copy that holds the game thread for milliseconds.
	 */
	private static final int SPREAD_THRESHOLD = 3 << 20;
	private static final int SPREAD_CHUNK = 1 << 20;

	Array<OpenALMusic> music = new Array(false, 1, OpenALMusic.class);
	boolean noDevice = false;
	/** Counts the devices opened: what was made on an earlier one is gone with it. */
	int deviceNumber;
	/** The film sounds open, which another thread writes to. */
	private int openDevices;
	private final int simultaneousSources;
	private static final long LOOK_FOR_DEVICE_NANOS = 5_000_000_000L;
	private static final long CHECK_DEVICE_NANOS = 1_000_000_000L;
	/** ALC_CONNECTED of ALC_EXT_disconnect. */
	private static final int ALC_CONNECTED = 0x313;
	private long nextDeviceLookNanos = System.nanoTime() + LOOK_FOR_DEVICE_NANOS;
	private CompletableFuture<Boolean> opening;
	private static final long CHECK_OUTPUT_NANOS = 3_000_000_000L;
	private static final int ALC_DEFAULT_ALL_DEVICES_SPECIFIER = 0x1012;
	private static final int ALC_ALL_DEVICES_SPECIFIER = 0x1013;
	/** Elsewhere the system moves what plays to the output that is chosen by itself. */
	private static final boolean OUTPUT_IS_FOLLOWED = System.getProperty("os.name", "").startsWith("Windows");
	private long nextOutputLookNanos = System.nanoTime();
	private CompletableFuture<String> outputLook;
	/** What the system played to when the device was opened, null until that is known. */
	private String output;
	private final IntBuffer connected = BufferUtils.createIntBuffer(1);
	private final FloatBuffer listenerPosition = BufferUtils.createFloatBuffer(3);

	public OpenALAudio() {
		this(16, 9, 512);
	}

	public OpenALAudio(final int simultaneousSources, final int deviceBufferCount, final int deviceBufferSize) {
		this.deviceBufferSize = deviceBufferSize;
		this.deviceBufferCount = deviceBufferCount;
		this.simultaneousSources = simultaneousSources;

		registerSound("ogg", Ogg.Sound.class);
		registerMusic("ogg", Ogg.Music.class);
		registerSound("wav", Wav.Sound.class);
		registerMusic("wav", Wav.Music.class);
		registerSound("mp3", Mp3.Sound.class);
		registerMusic("mp3", Mp3.Music.class);
		registerSound("flac", Flac.Sound.class);
		registerMusic("flac", Flac.Music.class);

		try {
			AL.create();
		}
		catch (final LWJGLException ex) {
			this.noDevice = true;
			Log.error(ex);
			return;
		}
		deviceOpened();
	}

	private void deviceOpened() {
		this.deviceNumber++;
		this.voices.clear();
		this.allSources = new IntArray(false, this.simultaneousSources);
		for (int i = 0; i < this.simultaneousSources; i++) {
			final int sourceID = alGenSources();
			if (alGetError() != AL_NO_ERROR) {
				break;
			}
			this.allSources.add(sourceID);
		}
		this.idleSources = new IntArray(this.allSources);
		this.soundIdToSource = new LongMap<Integer>();
		this.sourceToSoundId = new IntMap<Long>();

		final FloatBuffer orientation = BufferUtils.createFloatBuffer(6)
				.put(new float[] { 0.0f, 0.0f, -1.0f, 0.0f, 1.0f, 0.0f }).flip();
		alListener(AL_ORIENTATION, orientation);
		final FloatBuffer velocity = BufferUtils.createFloatBuffer(3).put(new float[] { 0.0f, 0.0f, 0.0f }).flip();
		alListener(AL_VELOCITY, velocity);
		final FloatBuffer position = BufferUtils.createFloatBuffer(3).put(new float[] { 0.0f, 0.0f, 0.0f }).flip();
		alListener(AL_POSITION, position);
	}

	public void registerSound(final String extension, final Class<? extends OpenALSound> soundClass) {
		if (extension == null) {
			throw new IllegalArgumentException("extension cannot be null.");
		}
		if (soundClass == null) {
			throw new IllegalArgumentException("soundClass cannot be null.");
		}
		this.extensionToSoundClass.put(extension, soundClass);
	}

	public void registerMusic(final String extension, final Class<? extends OpenALMusic> musicClass) {
		if (extension == null) {
			throw new IllegalArgumentException("extension cannot be null.");
		}
		if (musicClass == null) {
			throw new IllegalArgumentException("musicClass cannot be null.");
		}
		this.extensionToMusicClass.put(extension, musicClass);
	}

	/**
	 * Where the data source allows, a file is opened and read on the helper thread too: the opener is looked up on the
	 * calling thread, as data sources are not for other threads, and is null when the file can only be read there.
	 */
	private static IndependentStream.Opener openerOf(final FileHandle file) {
		try {
			return (file instanceof DataSourceFileHandle) ? ((DataSourceFileHandle) file).opener() : null;
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	private ExecutorService prefetchExecutor() {
		if (this.prefetchExecutor == null) {
			this.prefetchExecutor = Executors.newFixedThreadPool(2, (runnable) -> {
				final Thread thread = new Thread(runnable, "Sound prefetch");
				thread.setDaemon(true);
				return thread;
			});
		}
		return this.prefetchExecutor;
	}

	private <T> CompletableFuture<T> runPrefetch(final Callable<T> task) {
		final CompletableFuture<T> future = new CompletableFuture<>();
		prefetchExecutor().execute(() -> {
			try {
				future.complete(task.call());
			}
			catch (final Exception | LinkageError | OutOfMemoryError e) {
				future.completeExceptionally(e);
			}
		});
		return future;
	}

	private static byte[] readAll(final IndependentStream.Opener opener) throws IOException {
		try (InputStream stream = opener.open()) {
			return StreamUtils.copyStreamToByteArray(stream);
		}
	}

	/**
	 * Decodes an ogg, FLAC or mp3 sound on another thread so that the newSound of it later only has to give the buffer to
	 * OpenAL, which stays on the calling thread; a wav is read there. The file is read on that thread too when the data
	 * source allows, else by this call.
	 */
	public void prefetchSound(final FileHandle file) {
		if (this.noDevice || (file == null) || (prefetchedBytes() >= PREFETCH_BUDGET)) {
			return;
		}
		final IndependentStream.Opener opener = openerOf(file);
		if ("wav".equalsIgnoreCase(file.extension())) {
			// Most of a wav's newSound is reading it out of the game data (an MPQ decompresses it).
			final String path = DataSourceFileHandle.storageKey(file);
			if (!this.prefetchedWav.containsKey(path)) {
				if (opener != null) {
					this.prefetchedSizes.put(path, 0L);
					this.prefetchedWav.put(path, runPrefetch(() -> {
						try {
							final byte[] read = readAll(opener);
							this.prefetchedSizes.replace(path, (long) read.length);
							final byte[] bytes = pcm16Ahead(path, read);
							this.prefetchedSizes.replace(path, (long) bytes.length);
							return bytes;
						}
						catch (final IOException | RuntimeException | OutOfMemoryError e) {
							this.prefetchedSizes.remove(path);
							throw e;
						}
					}));
					return;
				}
				try {
					final byte[] bytes = file.readBytes();
					this.prefetchedWav.put(path, CompletableFuture.completedFuture(bytes));
					this.prefetchedSizes.put(path, (long) bytes.length);
				}
				catch (final RuntimeException e) {
					// Left to newSound, which reports it.
				}
			}
			return;
		}
		final boolean flac = "flac".equalsIgnoreCase(file.extension());
		final boolean mp3 = "mp3".equalsIgnoreCase(file.extension());
		if (!flac && !mp3 && !"ogg".equalsIgnoreCase(file.extension())) {
			return;
		}
		final CompletableFuture<OggPcm> earlier = this.prefetchedOgg.get(DataSourceFileHandle.storageKey(file));
		if ((earlier != null) && skipped(earlier)) {
			forgetPrefetch(DataSourceFileHandle.storageKey(file));
		}
		if (this.prefetchedOgg.containsKey(DataSourceFileHandle.storageKey(file))) {
			this.prefetchedOggExtraTakes.merge(DataSourceFileHandle.storageKey(file), 1, Integer::sum);
			return;
		}
		byte[] readHere = null;
		if (opener == null) {
			try {
				readHere = file.readBytes();
			}
			catch (final RuntimeException e) {
				return;
			}
		}
		final byte[] given = readHere;
		final String path = DataSourceFileHandle.storageKey(file);
		this.prefetchedSizes.put(path, given != null ? given.length : 0L);
		this.prefetchedOgg.put(path, runPrefetch(() -> {
			try {
				final byte[] bytes = given != null ? given : readAll(opener);
				this.prefetchedSizes.replace(path, (long) bytes.length);
				if (!reserveDecoding(path, bytes.length, flac ? FLAC_EXPANSION : LOSSY_EXPANSION)) {
					// Decoded when its sound is made, as every file past the budget is.
					this.prefetchedSizes.remove(path);
					return null;
				}
				final java.io.ByteArrayInputStream stream = new java.io.ByteArrayInputStream(bytes);
				final OggPcm pcm = flac ? Flac.decode(bytes) : mp3 ? Mp3.decode(stream) : Ogg.decode(stream);
				pcm.prepare();
				this.prefetchedSizes.replace(path, (long) pcm.size());
				return pcm;
			}
			catch (final IOException | RuntimeException | OutOfMemoryError e) {
				this.prefetchedSizes.remove(path);
				throw e;
			}
		}));
	}

	/**
	 * Takes room in the budget for a file about to be decoded, counting the samples it will make before they exist:
	 * the files being decoded at once are what a small heap cannot hold, and none is seen by the size check of
	 * {@link #prefetchSound} while it runs.
	 *
	 * @return false when the files held already fill the budget and no sound waits for this one
	 */
	boolean reserveDecoding(final String path, final long fileBytes, final int expansion) {
		long others = 0;
		for (final Map.Entry<String, Long> held : this.prefetchedSizes.entrySet()) {
			if (!held.getKey().equals(path)) {
				others += held.getValue();
			}
		}
		if ((others >= PREFETCH_BUDGET) && !this.awaited.contains(path)) {
			return false;
		}
		this.prefetchedSizes.replace(path, fileBytes * (1 + expansion));
		return true;
	}

	/**
	 * A wav read ahead as 16 bit PCM, so that its sound is made by copying: the encodings that need converting, and
	 * the MP3, Ogg or FLAC streams that maps ship under a .wav name, are decoded here and not by the game thread.
	 */
	private byte[] pcm16Ahead(final String path, final byte[] read) {
		final AudioContent content = AudioContent.of(read);
		final boolean decodes = (content != AudioContent.WAV) ? (content != null)
				: (WavPcm.mpegPayload(read) != null);
		if (decodes && !reserveDecoding(path, read.length, LOSSY_EXPANSION)) {
			return read;
		}
		try {
			return Wav.toPcm16(read);
		}
		catch (final IOException | RuntimeException e) {
			// Unreadable as it is: newSound, given the same bytes, throws the error with the file's name.
			return read;
		}
	}

	/** Whether the file's decoding was left out for the budget: its entry holds no samples, and no sound is made of it. */
	private static boolean skipped(final CompletableFuture<?> pending) {
		return pending.isDone() && !pending.isCompletedExceptionally() && (pending.getNow(null) == null);
	}

	private void forgetPrefetch(final String path) {
		this.prefetchedOgg.remove(path);
		this.prefetchedSizes.remove(path);
		this.prefetchedOggExtraTakes.remove(path);
	}

	/**
	 * Makes a sound without holding the game thread up for reading and decoding its file: those are done on the
	 * helper thread, and the sound is given to the callback on the game thread in a later frame (null when it could
	 * not be made).
	 *
	 * @return false when the sound is to be made with {@link #newSound} now: it is already read ahead, or its file can
	 *         only be read on the game thread
	 */
	public boolean newSoundLater(final FileHandle file, final Consumer<? super OpenALSound> ready) {
		if (this.noDevice || (file == null) || (Gdx.app == null)) {
			return false;
		}
		final String extension = file.extension().toLowerCase(Locale.ROOT);
		final boolean wav = "wav".equals(extension);
		if (!wav && !"ogg".equals(extension) && !"flac".equals(extension) && !"mp3".equals(extension)) {
			return false;
		}
		final String path = DataSourceFileHandle.storageKey(file);
		CompletableFuture<?> pending = wav ? this.prefetchedWav.get(path) : this.prefetchedOgg.get(path);
		if ((pending != null) && !wav && skipped(pending)) {
			forgetPrefetch(path);
			pending = null;
		}
		// Waited for before it starts, so that its decoding is never left out for the budget.
		this.awaited.add(path);
		if (pending == null) {
			if ((openerOf(file) == null) || (prefetchedBytes() >= PREFETCH_BUDGET)) {
				this.awaited.remove(path);
				return false;
			}
			prefetchSound(file);
			pending = wav ? this.prefetchedWav.get(path) : this.prefetchedOgg.get(path);
		}
		if ((pending == null) || (pending.isDone() && !(!wav && isSpread(path)))) {
			this.awaited.remove(path);
			return false;
		}
		pending.whenComplete((result, failure) -> Gdx.app.postRunnable(() -> {
			this.awaited.remove(path);
			OpenALSound sound = null;
			try {
				if (!wav && isSpread(path)) {
					newSoundSpread(file, ready);
					return;
				}
				sound = newSound(file);
			}
			catch (final RuntimeException e) {
				Log.error(e);
			}
			ready.accept(sound);
		}));
		return true;
	}

	/** Whether the sound of this file, decoded ahead, is large enough to be uploaded a piece at a time. */
	private boolean isSpread(final String path) {
		final Long size = this.prefetchedSizes.get(path);
		return (size != null) && (size > SPREAD_THRESHOLD) && !this.prefetchedOggExtraTakes.containsKey(path);
	}

	/** Makes the sound of a large decoded file, a piece uploaded in each frame, and gives it to the callback when whole. */
	private void newSoundSpread(final FileHandle file, final Consumer<? super OpenALSound> ready) {
		final OggPcm pcm = takePrefetched(file);
		if (pcm == null) {
			// a sound made meanwhile by a play took it; decoding the file again here would be the stall avoided
			ready.accept(null);
			return;
		}
		final OpenALSound sound = new OpenALSound(this);
		sound.setFile(file);
		sound.beginSpread(pcm, SPREAD_CHUNK);
		uploadSpread(sound, ready);
	}

	private void uploadSpread(final OpenALSound sound, final Consumer<? super OpenALSound> ready) {
		if (sound.uploadNextChunk()) {
			ready.accept(sound);
		}
		else {
			Gdx.app.postRunnable(() -> uploadSpread(sound, ready));
		}
	}

	/**
	 * @return the sound when its file has been read ahead, else null: nothing is waited for, and no read is started
	 */
	public OpenALSound newSoundIfReady(final FileHandle file) {
		if (this.noDevice || (file == null)) {
			return newSound(file);
		}
		final String extension = file.extension().toLowerCase(Locale.ROOT);
		final boolean wav = "wav".equals(extension);
		if (!wav && !"ogg".equals(extension) && !"flac".equals(extension) && !"mp3".equals(extension)) {
			return newSound(file);
		}
		final CompletableFuture<?> pending = wav ? this.prefetchedWav.get(DataSourceFileHandle.storageKey(file))
				: this.prefetchedOgg.get(DataSourceFileHandle.storageKey(file));
		if ((pending != null) && !wav && skipped(pending)) {
			forgetPrefetch(DataSourceFileHandle.storageKey(file));
			return null;
		}
		return (pending != null) && pending.isDone() && (wav || !isSpread(DataSourceFileHandle.storageKey(file))) ? newSound(file) : null;
	}

	private long prefetchedBytes() {
		long total = 0;
		for (final long size : this.prefetchedSizes.values()) {
			total += size;
		}
		return total;
	}

	/** @return the wav file read ahead, handing it over once, or null when there is none */
	byte[] takePrefetchedWav(final FileHandle file) {
		this.prefetchedSizes.remove(DataSourceFileHandle.storageKey(file));
		final CompletableFuture<byte[]> future = this.prefetchedWav.remove(DataSourceFileHandle.storageKey(file));
		if (future == null) {
			return null;
		}
		try {
			return future.get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
		catch (final ExecutionException | CancellationException e) {
			return null;
		}
	}

	/**
	 * Lets go of the sounds read or decoded ahead that nothing has asked for, such as the files of a script's sounds
	 * that it never makes, which would otherwise be held from game to game.
	 */
	public void dropPrefetched() {
		// A file that a sound waits for (newSoundLater) is taken when it is done, so it stays.
		this.prefetchedSizes.keySet().removeIf(path -> !this.awaited.contains(path));
		this.prefetchedOgg.entrySet().removeIf(entry -> {
			if (this.awaited.contains(entry.getKey())) {
				return false;
			}
			entry.getValue().cancel(false);
			return true;
		});
		this.prefetchedWav.entrySet().removeIf(entry -> {
			if (this.awaited.contains(entry.getKey())) {
				return false;
			}
			entry.getValue().cancel(false);
			return true;
		});
		this.prefetchedOggExtraTakes.keySet().removeIf(path -> !this.awaited.contains(path));
	}

	/** @return the sound decoded ahead for this file, handing it over once, or null when there is none */
	OggPcm takePrefetched(final FileHandle file) {
		final Integer extraTakes = this.prefetchedOggExtraTakes.remove(DataSourceFileHandle.storageKey(file));
		final CompletableFuture<OggPcm> future;
		if (extraTakes == null) {
			future = this.prefetchedOgg.remove(DataSourceFileHandle.storageKey(file));
			this.prefetchedSizes.remove(DataSourceFileHandle.storageKey(file));
		}
		else {
			future = this.prefetchedOgg.get(DataSourceFileHandle.storageKey(file));
			if (extraTakes > 1) {
				this.prefetchedOggExtraTakes.put(DataSourceFileHandle.storageKey(file), extraTakes - 1);
			}
		}
		if (future == null) {
			return null;
		}
		try {
			return future.get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
		catch (final ExecutionException | CancellationException e) {
			return null;
		}
	}

	@Override
	public OpenALSound newSound(final FileHandle file) {
		if (file == null) {
			throw new IllegalArgumentException("file cannot be null.");
		}
		final Class<? extends OpenALSound> soundClass = this.extensionToSoundClass.get(file.extension().toLowerCase(Locale.ROOT));
		if (soundClass == null) {
			throw new GdxRuntimeException("Unknown file extension for sound: " + file);
		}
		try {
			final OpenALSound sound = soundClass
					.getConstructor(new Class[] { OpenALAudio.class, FileHandle.class }).newInstance(this, file);
			sound.setFile(file);
			return sound;
		}
		catch (final Exception ex) {
			throw new GdxRuntimeException("Error creating sound " + soundClass.getName() + " for file: " + file, ex);
		}
	}

	@Override
	public OpenALMusic newMusic(final FileHandle file) {
		if (file == null) {
			throw new IllegalArgumentException("file cannot be null.");
		}
		final Class<? extends OpenALMusic> musicClass = this.extensionToMusicClass.get(AudioContent.extensionOf(file));
		if (musicClass == null) {
			throw new GdxRuntimeException("Unknown file extension for music: " + file);
		}
		try {
			return musicClass.getConstructor(new Class[] { OpenALAudio.class, FileHandle.class }).newInstance(this,
					file);
		}
		catch (final Exception ex) {
			throw new GdxRuntimeException("Error creating music " + musicClass.getName() + " for file: " + file, ex);
		}
	}

	private static final class Voice implements VoiceSlots.Holder {
		private final OpenALSound sound;
		private int sourceId;
		private final long soundId;
		private final boolean looping;
		private final boolean dialogue;
		/** Heard from its place in the world, not as part of the interface. */
		private boolean placed;
		private float gain = 1;
		private float pitch = 1;
		private float pan;
		private boolean panned;
		private boolean positioned;
		/** Whether its place is one of the world, and not one before the listener. */
		private boolean inWorld;
		private boolean repeats;
		private boolean paused;
		/** Seconds into the sound at a moment of the clock: a device that is gone does not tell. */
		private double playedSeconds;
		private long playedAtNanos = System.nanoTime();
		private float x, y, z;
		private float refDistance = 1;
		private float maxDistance = Float.MAX_VALUE;
		/** How loud it is heard where the camera is, worked out when a voice has to end. */
		private float loudness;

		private Voice(final OpenALSound sound, final int sourceId, final long soundId, final boolean looping,
				final boolean dialogue) {
			this.sound = sound;
			this.sourceId = sourceId;
			this.soundId = soundId;
			this.looping = looping;
			this.repeats = looping;
			this.dialogue = dialogue;
		}

		private void countPlayed() {
			final long now = System.nanoTime();
			if (!this.paused) {
				this.playedSeconds += ((now - this.playedAtNanos) / 1e9) * this.pitch;
			}
			this.playedAtNanos = now;
		}

		private void setPaused(final boolean paused) {
			countPlayed();
			this.paused = paused;
		}

		private void setPitch(final float pitch) {
			countPlayed();
			this.pitch = pitch;
		}

		private boolean isOver() {
			countPlayed();
			return !this.repeats && (this.playedSeconds >= this.sound.duration());
		}

		@Override
		public boolean isLooping() {
			return this.looping;
		}

		@Override
		public boolean isDialogue() {
			return this.dialogue;
		}

		@Override
		public float loudness() {
			return this.loudness;
		}

		@Override
		public boolean isOfWorld() {
			return this.placed;
		}

		/** As OpenAL's own inverse distance model has it. */
		private void hearFrom(final FloatBuffer listener) {
			this.loudness = this.placed ? heardFrom(listener, this.gain, this.x, this.y, this.z, this.maxDistance,
					this.refDistance) : this.gain;
		}
	}

	private static float heardFrom(final FloatBuffer listener, final float gain, final float x, final float y,
			final float z, final float maxDistance, final float refDistance) {
		if (refDistance <= 0) {
			return gain;
		}
		final float dx = x - listener.get(0);
		final float dy = y - listener.get(1);
		final float dz = z - listener.get(2);
		final float distance = (float) Math.sqrt((dx * dx) + (dy * dy) + (dz * dz));
		return (gain * refDistance) / Math.max(refDistance, Math.min(distance, maxDistance));
	}

	/** How loud a sound of this gain and place is heard where the camera is. */
	float loudnessAt(final float gain, final float x, final float y, final float z, final float maxDistance,
			final float refDistance) {
		if (this.noDevice) {
			return gain;
		}
		AL10.alGetListener(AL_POSITION, this.listenerPosition);
		return heardFrom(this.listenerPosition, gain, x, y, z, maxDistance, refDistance);
	}

	private Voice voice(final long soundId) {
		final Voice sounding = voice(this.voices, soundId);
		return sounding != null ? sounding : voice(this.carriedOver, soundId);
	}

	private static Voice voice(final List<Voice> voices, final long soundId) {
		for (int i = 0; i < voices.size(); i++) {
			if (voices.get(i).soundId == soundId) {
				return voices.get(i);
			}
		}
		return null;
	}

	private boolean hasSource(final long soundId) {
		return !this.noDevice && this.soundIdToSource.containsKey(soundId);
	}

	private static boolean isBusy(final int sourceId) {
		final int state = alGetSourcei(sourceId, AL_SOURCE_STATE);
		return (state == AL_PLAYING) || (state == AL_PAUSED);
	}

	/** A source for music, which it keeps until it frees it: a track that cannot start leaves the playlist quiet. */
	int obtainSource() {
		if (this.noDevice) {
			return 0;
		}
		int index = freeSourceIndex();
		if ((index == -1) && (this.idleSources.size > 0)) {
			forgetEndedVoices();
			final Voice victim = victim(true, OpenALSound.OF_THE_INTERFACE);
			index = victim == null ? 0 : this.idleSources.indexOf(victim.sourceId);
		}
		return index == -1 ? -1 : claimSource(index, null, false);
	}

	/**
	 * A source for a sound. When all are taken it gets that of the quietest short sound; speech and loops stay.
	 * A loop only gets a free one.
	 *
	 * @param loudness how loud a sound of the world will be heard, see {@link #loudnessAt}: one quieter than every other
	 *                 ends none. Speech and the interface's sounds do not give way.
	 * @return -1 when everything that sounds is more important
	 */
	int obtainSource(final OpenALSound sound, final boolean looping, final float loudness) {
		if (this.noDevice) {
			return 0;
		}
		int index = freeSourceIndex();
		if (looping) {
			forgetEndedVoices();
			if ((index == -1) || !VoiceSlots.request(this.voices, this.idleSources.size,
					this.idleSources.size / ONE_SHOT_SHARE, true, false).granted) {
				return -1;
			}
		}
		else if (index == -1) {
			forgetEndedVoices();
			final Voice victim = victim(isDialogue(sound, false), loudness);
			if (victim == null) {
				return -1;
			}
			index = this.idleSources.indexOf(victim.sourceId);
		}
		return claimSource(index, sound, looping);
	}

	/** Goes on with what sounded on a device that is gone, from where it would be by now. */
	private void goOnOnNewDevice() {
		for (int i = this.carriedOver.size() - 1; i >= 0; i--) {
			final Voice voice = this.carriedOver.get(i);
			if (voice.isOver()) {
				this.carriedOver.remove(i);
				continue;
			}
			if (!voice.sound.isReady()) {
				continue;
			}
			final int index = freeSourceIndex();
			if (index == -1) {
				return;
			}
			this.carriedOver.remove(i);
			final int sourceId = claimSource(index, voice.sound, voice);
			voice.sound.attach(sourceId);
			alSourcei(sourceId, AL10.AL_LOOPING, voice.repeats ? AL10.AL_TRUE : AL10.AL_FALSE);
			if (voice.positioned) {
				setSoundPosition(voice.soundId, voice.x, voice.y, voice.z, voice.inWorld, voice.maxDistance,
						voice.refDistance);
			}
			else if (voice.panned) {
				setSoundPan(voice.soundId, voice.pan, voice.gain);
			}
			AL10.alSourcef(sourceId, AL10.AL_GAIN, voice.gain);
			AL10.alSourcef(sourceId, AL10.AL_PITCH, voice.pitch);
			final float duration = voice.sound.duration();
			AL10.alSourcef(sourceId, AL11.AL_SEC_OFFSET,
					(float) (duration > 0 ? voice.playedSeconds % duration : 0));
			alSourcePlay(sourceId);
			if (voice.paused) {
				alSourcePause(sourceId);
			}
		}
	}

	/** All plays of the sound that wait for a device: one that is stopped is not sounded again. */
	void stopCarriedOver(final OpenALSound sound) {
		this.carriedOver.removeIf(voice -> voice.sound == sound);
	}

	void pauseCarriedOver(final OpenALSound sound, final boolean paused) {
		for (final Voice voice : this.carriedOver) {
			if (voice.sound == sound) {
				voice.setPaused(paused);
			}
		}
	}

	private static boolean isDialogue(final OpenALSound sound, final boolean looping) {
		return !looping && VoiceSlots.isDialogue(sound.duration());
	}

	private int freeSourceIndex() {
		for (int i = 0, n = this.idleSources.size; i < n; i++) {
			if (!isBusy(this.idleSources.get(i))) {
				return i;
			}
		}
		return -1;
	}

	private void forgetEndedVoices() {
		for (int i = this.voices.size() - 1; i >= 0; i--) {
			if (!isBusy(this.voices.get(i).sourceId)) {
				this.voices.remove(i);
			}
		}
	}

	/** The voice that ends for a sound that plays once when no source is free, null when none may. */
	private Voice victim(final boolean dialogue, final float loudness) {
		AL10.alGetListener(AL_POSITION, this.listenerPosition);
		for (int i = 0; i < this.voices.size(); i++) {
			this.voices.get(i).hearFrom(this.listenerPosition);
		}
		final Voice victim = VoiceSlots.request(this.voices, this.idleSources.size, 0, false, dialogue,
				loudness != OpenALSound.OF_THE_INTERFACE, loudness).victim;
		if ((victim != null) && !victim.looping) {
			return victim;
		}
		// Only a loop that asks for another source later gives its own up.
		return (victim != null) && SoundLoops.isFollowed(victim.sound, victim.soundId) ? victim : null;
	}

	private void forgetVoice(final int sourceId) {
		for (int i = 0; i < this.voices.size(); i++) {
			if (this.voices.get(i).sourceId == sourceId) {
				final Voice voice = this.voices.remove(i);
				if (voice.looping && isBusy(sourceId)) {
					SoundLoops.voiceLost(voice.sound, voice.soundId);
				}
				return;
			}
		}
	}

	/** @param sound what the source is for, null for music */
	private int claimSource(final int index, final OpenALSound sound, final boolean looping) {
		return claimSource(index, sound, sound == null ? null
				: new Voice(sound, 0, this.nextSoundId++, looping, isDialogue(sound, looping)));
	}

	private int claimSource(final int index, final OpenALSound sound, final Voice voice) {
		final int sourceId = this.idleSources.get(index);
		forgetVoice(sourceId);
		if (sound == null) {
			this.idleSources.removeIndex(index);
		}
		// The id of the sound that last used the source must not reach the music, or the next sound, that gets it.
		if (this.sourceToSoundId.containsKey(sourceId)) {
			final long soundId = this.sourceToSoundId.get(sourceId);
			this.sourceToSoundId.remove(sourceId);
			this.soundIdToSource.remove(soundId);
		}
		if (sound != null) {
			voice.sourceId = sourceId;
			this.voices.add(voice);
			this.sourceToSoundId.put(sourceId, voice.soundId);
			this.soundIdToSource.put(voice.soundId, sourceId);
		}
		alSourceStop(sourceId);
		alSourcei(sourceId, AL_BUFFER, 0);
		AL10.alSourcef(sourceId, AL10.AL_GAIN, 1);
		AL10.alSourcef(sourceId, AL10.AL_PITCH, 1);
		AL10.alSource3f(sourceId, AL10.AL_POSITION, 0, 0, 1f);
		// At the listener until it is placed: the source may have been one of the world, far from where the camera is.
		AL10.alSourcei(sourceId, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
		AL10.alSourcef(sourceId, AL10.AL_REFERENCE_DISTANCE, 1);
		return sourceId;
	}

	void freeSource(final int sourceID) {
		if (this.noDevice) {
			return;
		}
		alSourceStop(sourceID);
		alSourcei(sourceID, AL_BUFFER, 0);
		if (this.sourceToSoundId.containsKey(sourceID)) {
			final long soundId = this.sourceToSoundId.remove(sourceID);
			this.soundIdToSource.remove(soundId);
		}
		this.idleSources.add(sourceID);
	}

	void freeBuffer(final int... bufferIDs) {
		if (this.noDevice) {
			return;
		}
		for (int i = 0, n = this.idleSources.size; i < n; i++) {
			final int sourceID = this.idleSources.get(i);
			// a source that played out a queue of buffers is stopped with them still queued and has no current one
			if (holds(sourceID, bufferIDs) || ((bufferIDs.length > 1) && (alGetSourcei(sourceID, AL_BUFFERS_QUEUED) > 0)
					&& (alGetSourcei(sourceID, AL_SOURCE_STATE) == AL_STOPPED))) {
				if (this.sourceToSoundId.containsKey(sourceID)) {
					final long soundId = this.sourceToSoundId.remove(sourceID);
					this.soundIdToSource.remove(soundId);
				}
				alSourceStop(sourceID);
				alSourcei(sourceID, AL_BUFFER, 0);
			}
		}
	}

	/** Whether the source plays one of the buffers (the one of a queue that it is at, for a sound played in pieces). */
	private static boolean holds(final int sourceID, final int[] bufferIDs) {
		final int current = alGetSourcei(sourceID, AL_BUFFER);
		for (final int id : bufferIDs) {
			if (id == current) {
				return true;
			}
		}
		return false;
	}

	void stopSourcesWithBuffer(final int... bufferIDs) {
		if (this.noDevice) {
			return;
		}
		for (int i = 0, n = this.idleSources.size; i < n; i++) {
			final int sourceID = this.idleSources.get(i);
			if (holds(sourceID, bufferIDs)) {
				if (this.sourceToSoundId.containsKey(sourceID)) {
					final long soundId = this.sourceToSoundId.remove(sourceID);
					this.soundIdToSource.remove(soundId);
				}
				alSourceStop(sourceID);
			}
		}
	}

	void pauseSourcesWithBuffer(final int... bufferIDs) {
		if (this.noDevice) {
			return;
		}
		for (int i = 0, n = this.idleSources.size; i < n; i++) {
			final int sourceID = this.idleSources.get(i);
			if (holds(sourceID, bufferIDs)) {
				alSourcePause(sourceID);
				setPaused(getSoundId(sourceID), true);
			}
		}
	}

	void resumeSourcesWithBuffer(final int... bufferIDs) {
		if (this.noDevice) {
			return;
		}
		for (int i = 0, n = this.idleSources.size; i < n; i++) {
			final int sourceID = this.idleSources.get(i);
			if (holds(sourceID, bufferIDs)) {
				if (alGetSourcei(sourceID, AL_SOURCE_STATE) == AL_PAUSED) {
					alSourcePlay(sourceID);
				}
				setPaused(getSoundId(sourceID), false);
			}
		}
	}

	private void setPaused(final long soundId, final boolean paused) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.setPaused(paused);
		}
	}

	public boolean hasDevice() {
		return !this.noDevice;
	}

	/** A device that came after the start, or in place of one unplugged; opened off this thread, as that takes a while. */
	private void lookForDevice() {
		if (this.opening == null) {
			if ((System.nanoTime() - this.nextDeviceLookNanos) < 0) {
				return;
			}
			final CompletableFuture<Boolean> opened = new CompletableFuture<>();
			this.opening = opened;
			final Thread thread = new Thread(() -> {
				try {
					AL.create();
					this.output = OUTPUT_IS_FOLLOWED ? currentOutput() : null;
					opened.complete(true);
				}
				catch (final LWJGLException | RuntimeException | LinkageError e) {
					opened.complete(false);
				}
			}, "Sound device");
			thread.setDaemon(true);
			thread.start();
			return;
		}
		if (!this.opening.isDone()) {
			return;
		}
		final boolean opened = this.opening.join();
		this.opening = null;
		this.nextDeviceLookNanos = System.nanoTime() + LOOK_FOR_DEVICE_NANOS;
		if (!opened) {
			return;
		}
		Log.info("A sound device was found");
		this.noDevice = false;
		deviceOpened();
		final OpenALMusic[] waiting = this.music.toArray(OpenALMusic.class);
		this.music.clear();
		for (final OpenALMusic track : waiting) {
			track.deviceFound();
		}
	}

	private boolean isDeviceLost() {
		final long now = System.nanoTime();
		if ((now - this.nextDeviceLookNanos) < 0) {
			return false;
		}
		this.nextDeviceLookNanos = now + CHECK_DEVICE_NANOS;
		if (!ALC10.alcIsExtensionPresent(AL.getDevice(), "ALC_EXT_disconnect")) {
			return false;
		}
		this.connected.put(0, 1);
		ALC10.alcGetInteger(AL.getDevice(), ALC_CONNECTED, this.connected);
		return this.connected.get(0) == 0;
	}

	/** The name of what the system plays to now; asking looks through all there is, so not on the thread of the game. */
	private static String currentOutput() {
		try {
			// The default's own name stays that of the last look through the devices.
			ALC10.alcGetString(null, ALC_ALL_DEVICES_SPECIFIER);
			return ALC10.alcGetString(null, ALC_DEFAULT_ALL_DEVICES_SPECIFIER);
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	/** A device stays with the output it was opened for, also when the player puts headphones on. */
	private void followOutput() {
		if (this.outputLook == null) {
			final long now = System.nanoTime();
			if (OUTPUT_IS_FOLLOWED && ((now - this.nextOutputLookNanos) >= 0)) {
				this.nextOutputLookNanos = now + CHECK_OUTPUT_NANOS;
				this.outputLook = runPrefetch(OpenALAudio::currentOutput);
			}
			return;
		}
		if (this.outputLook.isDone()) {
			final String now = this.outputLook.isCompletedExceptionally() ? null : this.outputLook.join();
			this.outputLook = null;
			outputIs(now);
		}
	}

	/** @param now null when it is not known */
	void outputIs(final String now) {
		if ((now == null) || now.isEmpty() || now.equals(this.output)) {
			return;
		}
		if (this.output == null) {
			this.output = now;
			return;
		}
		if (this.openDevices > 0) {
			return;
		}
		Log.info("The sound goes on on another output: " + now);
		deviceLost();
	}

	/** Lets go of a device that is gone; the sounds are read again and the music goes on once there is another. */
	void deviceLost() {
		if (this.openDevices > 0) {
			// The thread of a film writes to it still.
			return;
		}
		if (this.outputLook != null) {
			// It asks the library that is let go of here.
			try {
				this.outputLook.join();
			}
			catch (final RuntimeException e) {
				// Then the output is not known.
			}
			this.outputLook = null;
		}
		Log.warn("The sound device is gone");
		for (int i = 0; i < this.music.size; i++) {
			this.music.items[i].deviceLost();
		}
		final List<Voice> lost = new ArrayList<>(this.voices);
		this.voices.clear();
		this.soundIdToSource.clear();
		this.sourceToSoundId.clear();
		AL.destroy();
		this.noDevice = true;
		this.nextDeviceLookNanos = System.nanoTime();
		for (final Voice voice : lost) {
			if (!voice.looping || !SoundLoops.isFollowed(voice.sound, voice.soundId)) {
				if (!voice.isOver()) {
					this.carriedOver.add(voice);
				}
			}
			else {
				SoundLoops.voiceLost(voice.sound, voice.soundId);
			}
		}
	}

	void filmSoundOpened() {
		this.openDevices++;
	}

	void filmSoundClosed() {
		this.openDevices--;
	}

	public void update() {
		if (this.noDevice) {
			lookForDevice();
			return;
		}
		if (isDeviceLost()) {
			deviceLost();
			return;
		}
		followOutput();
		if (this.noDevice) {
			return;
		}
		if (!this.carriedOver.isEmpty()) {
			goOnOnNewDevice();
		}
		for (int i = 0; i < this.music.size; i++) {
			this.music.items[i].update();
		}
	}

	public long getSoundId(final int sourceId) {
		if (!this.sourceToSoundId.containsKey(sourceId)) {
			return -1;
		}
		return this.sourceToSoundId.get(sourceId);
	}

	int sourceOf(final long soundId) {
		return this.soundIdToSource.get(soundId);
	}

	boolean isSounding(final long soundId) {
		return this.soundIdToSource.containsKey(soundId) && isBusy(this.soundIdToSource.get(soundId));
	}

	public void stopSound(final long soundId) {
		this.carriedOver.remove(voice(this.carriedOver, soundId));
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);
		alSourceStop(sourceId);
		this.voices.remove(voice(soundId));
	}

	public void pauseSound(final long soundId) {
		setPaused(soundId, true);
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);
		alSourcePause(sourceId);
	}

	public void resumeSound(final long soundId) {
		setPaused(soundId, false);
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);
		if (alGetSourcei(sourceId, AL_SOURCE_STATE) == AL_PAUSED) {
			alSourcePlay(sourceId);
		}
	}

	public void setSoundGain(final long soundId, final float volume) {
		setGain(soundId, volume);
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);
		AL10.alSourcef(sourceId, AL10.AL_GAIN, volume);
	}

	private void setGain(final long soundId, final float volume) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.gain = volume;
		}
	}

	public void setSoundLooping(final long soundId, final boolean looping) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.countPlayed();
			if (voice.repeats && !looping && (voice.sound.duration() > 0)) {
				voice.playedSeconds %= voice.sound.duration();
			}
			voice.repeats = looping;
		}
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);
		alSourcei(sourceId, AL10.AL_LOOPING, looping ? AL10.AL_TRUE : AL10.AL_FALSE);
	}

	public void setSoundPitch(final long soundId, final float pitch) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.setPitch(pitch);
		}
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);
		AL10.alSourcef(sourceId, AL10.AL_PITCH, pitch);
	}

	public void setSoundOffset(final long soundId, final float seconds) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.countPlayed();
			voice.playedSeconds = seconds;
		}
		if (!hasSource(soundId)) {
			return;
		}
		AL10.alSourcef(this.soundIdToSource.get(soundId), AL11.AL_SEC_OFFSET, seconds);
	}

	public void setSoundPan(final long soundId, final float pan, final float volume) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.pan = pan;
			voice.panned = true;
			voice.positioned = false;
			voice.gain = volume;
		}
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);

		AL10.alSource3f(sourceId, AL10.AL_POSITION, MathUtils.cos(((pan - 1) * MathUtils.PI) / 2), 0,
				MathUtils.sin(((pan + 1) * MathUtils.PI) / 2));
		AL10.alSourcef(sourceId, AL10.AL_GAIN, volume);
	}

	/** Whether the sound is one of the world, which may end for another when it is long too. */
	void setPlaced(final long soundId, final boolean placed) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.placed = placed;
		}
	}

	public void setSoundPosition(final long soundId, final float x, final float y, final float z,
			final boolean is3DSound, final float maxDistance, final float refDistance) {
		final Voice voice = voice(soundId);
		if (voice != null) {
			voice.placed = is3DSound;
			voice.inWorld = is3DSound;
			voice.positioned = true;
			voice.x = x;
			voice.y = y;
			voice.z = z;
			voice.refDistance = refDistance;
			voice.maxDistance = maxDistance;
		}
		if (!hasSource(soundId)) {
			return;
		}
		final int sourceId = this.soundIdToSource.get(soundId);

		AL10.alSource3f(sourceId, AL10.AL_POSITION, x, y, z);
		AL10.alSourcef(sourceId, AL10.AL_MAX_DISTANCE, maxDistance);
		AL10.alSourcef(sourceId, AL10.AL_REFERENCE_DISTANCE, refDistance);
		AL10.alSourcef(sourceId, AL10.AL_ROLLOFF_FACTOR, 1.0f);
		AL10.alSourcei(sourceId, AL10.AL_SOURCE_RELATIVE, is3DSound ? AL10.AL_FALSE : AL10.AL_TRUE);
	}

	public void dispose() {
		this.carriedOver.clear();
		if (this.noDevice) {
			return;
		}
		if (this.outputLook != null) {
			try {
				this.outputLook.get(1, TimeUnit.SECONDS);
			}
			catch (final InterruptedException | ExecutionException | TimeoutException e) {
				Log.warn("The sound output was still looked for");
			}
		}
		for (int i = 0, n = this.allSources.size; i < n; i++) {
			final int sourceID = this.allSources.get(i);
			final int state = alGetSourcei(sourceID, AL_SOURCE_STATE);
			if (state != AL_STOPPED) {
				alSourceStop(sourceID);
			}
			alDeleteSources(sourceID);
		}

		this.sourceToSoundId.clear();
		this.soundIdToSource.clear();

		AL.destroy();
		while (AL.isCreated()) {
			try {
				Thread.sleep(10);
			}
			catch (final InterruptedException e) {
				// Shutting down: keep waiting until OpenAL is gone.
			}
		}
	}

	@Override
	public boolean switchOutputDevice(final String deviceIdentifier) {
		return true;
	}

	@Override
	public String[] getAvailableOutputDevices() {
		return new String[0];
	}

	@Override
	public AudioDevice newAudioDevice(final int sampleRate, final boolean isMono) {
		if (this.noDevice) {
			return new AudioDevice() {
				@Override
				public void writeSamples(final float[] samples, final int offset, final int numSamples) {
				}

				@Override
				public void writeSamples(final short[] samples, final int offset, final int numSamples) {
				}

				@Override
				public void setVolume(final float volume) {
				}

				@Override
				public boolean isMono() {
					return isMono;
				}

				@Override
				public int getLatency() {
					return 0;
				}

				@Override
				public void dispose() {
				}

				@Override
				public void pause() {
				}

				@Override
				public void resume() {
				}
			};
		}
		return new OpenALAudioDevice(this, sampleRate, isMono,
				Math.max(this.deviceBufferSize, deviceBufferSize(sampleRate, isMono)), this.deviceBufferCount);
	}

	/** The bytes of each buffer that keep the device playing for {@link #DEVICE_SECONDS} without a write. */
	private int deviceBufferSize(final int sampleRate, final boolean isMono) {
		final int frames = (int) (sampleRate * DEVICE_SECONDS) / this.deviceBufferCount;
		return frames * (isMono ? 2 : 4);
	}

	@Override
	public AudioRecorder newAudioRecorder(final int samplingRate, final boolean isMono) {
		if (this.noDevice) {
			return new AudioRecorder() {
				@Override
				public void read(final short[] samples, final int offset, final int numSamples) {
				}

				@Override
				public void dispose() {
				}
			};
		}
		return new JavaSoundAudioRecorder(samplingRate, isMono);
	}
}

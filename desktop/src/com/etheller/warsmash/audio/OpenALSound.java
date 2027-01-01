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
import static org.lwjgl.openal.AL10.AL_FALSE;
import static org.lwjgl.openal.AL10.AL_FORMAT_MONO16;
import static org.lwjgl.openal.AL10.AL_FORMAT_STEREO16;
import static org.lwjgl.openal.AL10.AL_GAIN;
import static org.lwjgl.openal.AL10.AL_LOOPING;
import static org.lwjgl.openal.AL10.AL_TRUE;
import static org.lwjgl.openal.AL10.alBufferData;
import static org.lwjgl.openal.AL10.alDeleteBuffers;
import static org.lwjgl.openal.AL10.alGenBuffers;
import static org.lwjgl.openal.AL10.alSourceQueueBuffers;
import static org.lwjgl.openal.AL10.alSourcePlay;
import static org.lwjgl.openal.AL10.alSourcef;
import static org.lwjgl.openal.AL10.alSourcei;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import org.lwjgl.BufferUtils;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.util.Log;

/** @author Nathan Sweet */
public class OpenALSound implements Sound {
	/** Instead of the loudness of a sound that is not heard from a place in the world: it never gives way. */
	static final float OF_THE_INTERFACE = Float.MAX_VALUE;

	private int bufferID = -1;
	/** The buffers of a sound filled a few at a time (see {@link #beginSpread}), played queued in this order. */
	private int[] spreadBuffers;
	private IntBuffer spreadQueue;
	private OggPcm spreadSource;
	private int spreadChunkBytes;
	private int spreadUploaded;
	private final OpenALAudio audio;
	private float duration;
	private long decodedBytes;
	private boolean mono = true;
	/** What the sound is read from again for another device; null for one made of samples. */
	private FileHandle file;
	private int deviceNumber;
	private boolean reading;
	private boolean disposed;

	public OpenALSound(final OpenALAudio audio) {
		this.audio = audio;
		this.deviceNumber = audio.noDevice ? 0 : audio.deviceNumber;
	}

	void setFile(final FileHandle file) {
		this.file = file;
	}

	/** Whether the device the sound was made on is gone, and its samples with it. */
	private boolean isOfAnotherDevice() {
		return this.audio.noDevice || (this.deviceNumber != this.audio.deviceNumber);
	}

	/**
	 * Has a sound of a device that is gone read again, off this thread where that can be done; plays until then are
	 * not heard.
	 *
	 * @return whether the sound can play now
	 */
	boolean isReady() {
		if (!isOfAnotherDevice()) {
			return true;
		}
		if (this.disposed || this.reading || (this.file == null)) {
			return false;
		}
		this.reading = true;
		try {
			if (this.audio.newSoundLater(this.file, this::takeOver)) {
				return false;
			}
			takeOver(this.audio.newSound(this.file));
		}
		catch (final RuntimeException e) {
			Log.error(e);
			return false;
		}
		return !isOfAnotherDevice();
	}

	private void takeOver(final OpenALSound made) {
		if (made == null) {
			// not readable, and not tried again
			return;
		}
		this.reading = false;
		if (this.disposed || made.isOfAnotherDevice()) {
			made.dispose();
			return;
		}
		this.bufferID = made.bufferID;
		this.spreadBuffers = made.spreadBuffers;
		this.spreadQueue = made.spreadQueue;
		this.spreadSource = null;
		this.duration = made.duration;
		this.decodedBytes = made.decodedBytes;
		this.mono = made.mono;
		this.deviceNumber = made.deviceNumber;
	}

	void setup(final byte[] pcm, final int channels, final int sampleRate) {
		setup(new OggPcm(pcm, channels, sampleRate));
	}

	void setup(final OggPcm pcm) {
		final ByteBuffer buffer = pcm.buffer();
		this.mono = pcm.channels <= 1;
		final int samples = buffer.limit() / (2 * pcm.channels);
		this.duration = samples / (float) pcm.sampleRate;
		this.decodedBytes = buffer.limit();

		if (this.bufferID == -1) {
			this.bufferID = alGenBuffers();
			alBufferData(this.bufferID, pcm.channels > 1 ? AL_FORMAT_STEREO16 : AL_FORMAT_MONO16, buffer.asShortBuffer(),
					pcm.sampleRate);
		}
	}

	/**
	 * Starts a sound of many megabytes whose buffer is filled a piece at a time, see {@link #uploadNextChunk()}: a
	 * single upload of an ambient loop is a stall on its own. Played, the pieces are queued one after the other, which
	 * also loops seamlessly. The first buffer stands for the sound where sources are looked up by their buffer.
	 */
	void beginSpread(final OggPcm pcm, final int chunkBytes) {
		final int total = pcm.buffer().limit();
		this.spreadSource = pcm;
		this.mono = pcm.channels <= 1;
		this.spreadChunkBytes = chunkBytes;
		this.spreadUploaded = 0;
		this.decodedBytes = total;
		this.duration = (total / (2 * pcm.channels)) / (float) pcm.sampleRate;
		this.spreadBuffers = new int[(total + chunkBytes - 1) / chunkBytes];
		for (int i = 0; i < this.spreadBuffers.length; i++) {
			this.spreadBuffers[i] = alGenBuffers();
		}
		this.bufferID = this.spreadBuffers[0];
		this.spreadQueue = BufferUtils.createIntBuffer(this.spreadBuffers.length);
		this.spreadQueue.put(this.spreadBuffers).flip();
	}

	/** @return whether the sound is complete; false while pieces are left to upload */
	boolean uploadNextChunk() {
		final ByteBuffer all = this.spreadSource.buffer();
		final int from = this.spreadUploaded * this.spreadChunkBytes;
		final int to = Math.min(all.limit(), from + this.spreadChunkBytes);
		final ByteBuffer piece = all.duplicate().order(ByteOrder.nativeOrder());
		piece.limit(to).position(from);
		alBufferData(this.spreadBuffers[this.spreadUploaded],
				this.spreadSource.channels > 1 ? AL_FORMAT_STEREO16 : AL_FORMAT_MONO16, piece.asShortBuffer(),
				this.spreadSource.sampleRate);
		this.spreadUploaded++;
		if (this.spreadUploaded < this.spreadBuffers.length) {
			return false;
		}
		this.spreadSource = null;
		return true;
	}

	private int[] bufferIds() {
		return this.spreadBuffers != null ? this.spreadBuffers : new int[] { this.bufferID };
	}

	void attach(final int sourceID) {
		if (this.spreadBuffers == null) {
			alSourcei(sourceID, AL_BUFFER, this.bufferID);
		}
		else {
			this.spreadQueue.rewind();
			alSourceQueueBuffers(sourceID, this.spreadQueue);
		}
	}

	@Override
	public long play() {
		return play(1);
	}

	@Override
	public long play(final float volume) {
		return start(volume, OF_THE_INTERFACE);
	}

	private long start(final float volume, final float loudness) {
		if (this.audio.noDevice) {
			return 0;
		}
		if (!isReady()) {
			return -1;
		}
		final int sourceID = this.audio.obtainSource(this, false, loudness);
		if (sourceID == -1) {
			return -1;
		}
		final long soundId = this.audio.getSoundId(sourceID);
		attach(sourceID);
		alSourcei(sourceID, AL_LOOPING, AL_FALSE);
		this.audio.setSoundGain(soundId, volume);
		alSourcePlay(sourceID);
		return soundId;
	}

	@Override
	public long loop() {
		return loop(1);
	}

	@Override
	public long loop(final float volume) {
		// one heard from a place asks again later
		if (this.audio.noDevice || !isReady()) {
			return -1;
		}
		final int sourceID = this.audio.obtainSource(this, true, OF_THE_INTERFACE);
		if (sourceID == -1) {
			return -1;
		}
		final long soundId = this.audio.getSoundId(sourceID);
		attach(sourceID);
		alSourcei(sourceID, AL_LOOPING, AL_TRUE);
		this.audio.setSoundGain(soundId, volume);
		alSourcePlay(sourceID);
		return soundId;
	}

	@Override
	public void stop() {
		this.audio.stopCarriedOver(this);
		if (isOfAnotherDevice()) {
			return;
		}
		this.audio.stopSourcesWithBuffer(bufferIds());
	}

	@Override
	public void dispose() {
		this.audio.stopCarriedOver(this);
		this.disposed = true;
		if (isOfAnotherDevice()) {
			return;
		}
		if (this.bufferID == -1) {
			return;
		}
		this.audio.freeBuffer(bufferIds());
		if (this.spreadBuffers != null) {
			for (final int id : this.spreadBuffers) {
				alDeleteBuffers(id);
			}
			this.spreadBuffers = null;
			this.spreadSource = null;
		}
		else {
			alDeleteBuffers(this.bufferID);
		}
		this.bufferID = -1;
	}

	@Override
	public void stop(final long soundId) {
		this.audio.stopSound(soundId);
	}

	@Override
	public void pause() {
		this.audio.pauseCarriedOver(this, true);
		if (isOfAnotherDevice()) {
			return;
		}
		this.audio.pauseSourcesWithBuffer(bufferIds());
	}

	@Override
	public void pause(final long soundId) {
		this.audio.pauseSound(soundId);
	}

	@Override
	public void resume() {
		this.audio.pauseCarriedOver(this, false);
		if (isOfAnotherDevice()) {
			return;
		}
		this.audio.resumeSourcesWithBuffer(bufferIds());
	}

	@Override
	public void resume(final long soundId) {
		this.audio.resumeSound(soundId);
	}

	@Override
	public void setPitch(final long soundId, final float pitch) {
		this.audio.setSoundPitch(soundId, pitch);
	}

	@Override
	public void setVolume(final long soundId, final float volume) {
		this.audio.setSoundGain(soundId, volume);
	}

	@Override
	public void setLooping(final long soundId, final boolean looping) {
		this.audio.setSoundLooping(soundId, looping);
	}

	@Override
	public void setPan(final long soundId, final float pan, final float volume) {
		this.audio.setSoundPan(soundId, pan, volume);
	}

	public void setPosition(final long soundId, final float x, final float y, final float z, final boolean is3DSound,
			final float maxDistance, final float refDistance) {
		this.audio.setSoundPosition(soundId, x, y, z, is3DSound, maxDistance, refDistance);
	}

	public void setOffset(final long soundId, final float seconds) {
		this.audio.setSoundOffset(soundId, seconds);
	}

	@Override
	public long play(final float volume, final float pitch, final float pan) {
		final long id = play();
		setPitch(id, pitch);
		setPan(id, pan, volume);
		return id;
	}

	public long play(final float volume, final float pitch, final float x, final float y, final float z,
			final boolean is3DSound, final float maxDistance, final float refDistance, final boolean looping) {
		final long id = looping ? loop() : start(volume,
				is3DSound ? this.audio.loudnessAt(volume, x, y, z, maxDistance, refDistance)
						: OF_THE_INTERFACE);
		setPitch(id, pitch);
		setVolume(id, volume);
		setPosition(id, x, y, z, is3DSound, maxDistance, refDistance);
		return id;
	}

	/** A sound of the world whose loudness was worked out by the caller. */
	public long playInWorld(final float volume, final float pitch, final boolean looping) {
		final long id = looping ? loop() : start(volume, volume);
		setPitch(id, pitch);
		setVolume(id, volume);
		setPosition(id, 0, 0, 0, false, 1, 1);
		if (!this.audio.noDevice) {
			this.audio.setPlaced(id, true);
		}
		return id;
	}

	@Override
	public long loop(final float volume, final float pitch, final float pan) {
		final long id = loop();
		setPitch(id, pitch);
		setPan(id, pan, volume);
		return id;
	}

	/** The bytes of its samples, which OpenAL holds. */
	public long decodedBytes() {
		return this.decodedBytes;
	}

	/** Whether OpenAL places the sound: it plays stereo as loud from any distance. */
	public boolean isMono() {
		return this.mono;
	}

	/** Returns the length of the sound in seconds. */
	public float duration() {
		return this.duration;
	}
}

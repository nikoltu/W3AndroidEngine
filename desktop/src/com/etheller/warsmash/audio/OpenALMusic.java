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

import static org.lwjgl.openal.AL10.AL_BUFFERS_PROCESSED;
import static org.lwjgl.openal.AL10.AL_BUFFERS_QUEUED;
import static org.lwjgl.openal.AL10.AL_FALSE;
import static org.lwjgl.openal.AL10.AL_FORMAT_MONO16;
import static org.lwjgl.openal.AL10.AL_FORMAT_STEREO16;
import static org.lwjgl.openal.AL10.AL_GAIN;
import static org.lwjgl.openal.AL10.AL_INVALID_VALUE;
import static org.lwjgl.openal.AL10.AL_LOOPING;
import static org.lwjgl.openal.AL10.AL_NO_ERROR;
import static org.lwjgl.openal.AL10.AL_PLAYING;
import static org.lwjgl.openal.AL10.AL_POSITION;
import static org.lwjgl.openal.AL10.AL_SOURCE_STATE;
import static org.lwjgl.openal.AL10.alBufferData;
import static org.lwjgl.openal.AL10.alDeleteBuffers;
import static org.lwjgl.openal.AL10.alGenBuffers;
import static org.lwjgl.openal.AL10.alGetError;
import static org.lwjgl.openal.AL10.alGetSourcef;
import static org.lwjgl.openal.AL10.alGetSourcei;
import static org.lwjgl.openal.AL10.alSource3f;
import static org.lwjgl.openal.AL10.alSourcePause;
import static org.lwjgl.openal.AL10.alSourcePlay;
import static org.lwjgl.openal.AL10.alSourceQueueBuffers;
import static org.lwjgl.openal.AL10.alSourceStop;
import static org.lwjgl.openal.AL10.alSourceUnqueueBuffers;
import static org.lwjgl.openal.AL10.alSourcef;
import static org.lwjgl.openal.AL10.alSourcei;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL11;

import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.util.DataErrors;

/** @author Nathan Sweet */
public abstract class OpenALMusic implements Music {
	static private final int bufferSize = 4096 * 10;
	static private final int bufferCount = 3;
	static private final int bytesPerSample = 2;
	static private final byte[] tempBytes = new byte[bufferSize];
	static private final ByteBuffer tempBuffer = BufferUtils.createByteBuffer(bufferSize);

	/** How long a change of the position decodes on the thread that asks: a longer way goes on on one of its own. */
	static private final long SEEK_ON_CALLER_NANOS = 2_000_000;

	private final FloatArray renderedSecondsQueue = new FloatArray(bufferCount);

	private final OpenALAudio audio;
	private IntBuffer buffers;
	private int sourceID = -1;
	private int format, sampleRate;
	private boolean isLooping, isPlaying;
	private float volume = 1;
	private float pan = 0;
	private float renderedSeconds, maxSecondsPerBuffer;

	/** Without a device: whether it is to play once there is one, and from where. */
	private boolean waiting;
	private float resumeAt;
	/** While it is there the track's stream belongs to it, and nothing of the track is heard. */
	private Seek seek;

	protected final FileHandle file;
	protected int bufferOverhead = 0;

	private OnCompletionListener onCompletionListener;

	/** Decodes the track up to a place: that takes the longer the further in it is. */
	private final class Seek extends Thread {
		private final float position;
		private final boolean fromStart;
		private volatile boolean cancelled;

		private Seek(final float position, final boolean fromStart) {
			super("Music position");
			this.position = position;
			this.fromStart = fromStart;
			setDaemon(true);
		}

		@Override
		public void run() {
			final byte[] bytes = new byte[bufferSize];
			if (this.fromStart) {
				reset();
			}
			while (!this.cancelled && decodeTowards(this.position, bytes)) {
			}
		}
	}

	public OpenALMusic(final OpenALAudio audio, final FileHandle file) {
		this.audio = audio;
		this.file = file;
		this.onCompletionListener = null;
	}

	protected void setup(final int channels, final int sampleRate) {
		this.format = channels > 1 ? AL_FORMAT_STEREO16 : AL_FORMAT_MONO16;
		this.sampleRate = sampleRate;
		this.maxSecondsPerBuffer = (float) (bufferSize - this.bufferOverhead)
				/ (bytesPerSample * channels * sampleRate);
	}

	@Override
	public void play() {
		if (this.audio.noDevice) {
			this.waiting = true;
			if (!this.audio.music.contains(this, true)) {
				this.audio.music.add(this);
			}
			return;
		}
		if (this.sourceID == -1) {
			this.sourceID = this.audio.obtainSource();
			if (this.sourceID == -1) {
				return;
			}

			this.audio.music.add(this);

			if (this.buffers == null) {
				this.buffers = BufferUtils.createIntBuffer(bufferCount);
				// an error some sound left behind is not this track's
				alGetError();
				alGenBuffers(this.buffers);
				final int errorCode = alGetError();
				if (errorCode != AL_NO_ERROR) {
					throw new GdxRuntimeException("Unable to allocate audio buffers. AL Error: " + errorCode);
				}
			}
			alSourcei(this.sourceID, AL_LOOPING, AL_FALSE);
			setPan(this.pan, this.volume);

			boolean filled = false; // Check if there's anything to actually play.
			for (int i = 0; i < bufferCount; i++) {
				final int bufferID = this.buffers.get(i);
				if (!fill(bufferID)) {
					break;
				}
				filled = true;
				alSourceQueueBuffers(this.sourceID, bufferID);
			}
			if (!filled) {
				end();
				return;
			}

			if (alGetError() != AL_NO_ERROR) {
				stop();
				return;
			}
		}
		if (!this.isPlaying) {
			if (this.seek == null) {
				alSourcePlay(this.sourceID);
			}
			this.isPlaying = true;
		}
		if (this.resumeAt > 0) {
			final float position = this.resumeAt;
			this.resumeAt = 0;
			setPosition(position);
		}
	}

	/** Before the device is closed: keeps where the track is. */
	void deviceLost() {
		this.resumeAt = getPosition();
		cancelSeek();
		this.waiting = this.isPlaying;
		this.isPlaying = false;
		this.sourceID = -1;
		this.buffers = null;
		this.renderedSeconds = 0;
		this.renderedSecondsQueue.clear();
		reset();
	}

	void deviceFound() {
		if (this.waiting) {
			this.waiting = false;
			try {
				play();
			}
			catch (final RuntimeException e) {
				DataErrors.report(DataErrors.MISSING_SOUND, String.valueOf(this.file),
						"Music file damaged: " + this.file + " (" + e + ")");
			}
		}
	}

	private void forgetWaiting() {
		this.waiting = false;
		this.resumeAt = 0;
		this.audio.music.removeValue(this, true);
	}

	@Override
	public void stop() {
		if (this.audio.noDevice) {
			forgetWaiting();
			return;
		}
		this.resumeAt = 0;
		if (this.sourceID == -1) {
			return;
		}
		cancelSeek();
		this.audio.music.removeValue(this, true);
		reset();
		this.audio.freeSource(this.sourceID);
		this.sourceID = -1;
		this.renderedSeconds = 0;
		this.renderedSecondsQueue.clear();
		this.isPlaying = false;
	}

	@Override
	public void pause() {
		if (this.audio.noDevice) {
			this.waiting = false;
			return;
		}
		if (this.sourceID != -1) {
			alSourcePause(this.sourceID);
		}
		this.isPlaying = false;
	}

	@Override
	public boolean isPlaying() {
		if (this.audio.noDevice) {
			return this.waiting;
		}
		if (this.sourceID == -1) {
			return false;
		}
		return this.isPlaying;
	}

	@Override
	public void setLooping(final boolean isLooping) {
		this.isLooping = isLooping;
	}

	@Override
	public boolean isLooping() {
		return this.isLooping;
	}

	@Override
	public void setVolume(final float volume) {
		this.volume = volume;
		if (this.audio.noDevice) {
			return;
		}
		if (this.sourceID != -1) {
			alSourcef(this.sourceID, AL_GAIN, volume);
		}
	}

	@Override
	public float getVolume() {
		return this.volume;
	}

	@Override
	public void setPan(final float pan, final float volume) {
		this.volume = volume;
		this.pan = pan;
		if (this.audio.noDevice) {
			return;
		}
		if (this.sourceID == -1) {
			return;
		}
		alSource3f(this.sourceID, AL_POSITION, MathUtils.cos(((pan - 1) * MathUtils.PI) / 2), 0,
				MathUtils.sin(((pan + 1) * MathUtils.PI) / 2));
		alSourcef(this.sourceID, AL_GAIN, volume);
	}

	@Override
	public void setPosition(final float position) {
		if (this.audio.noDevice) {
			this.resumeAt = position;
			return;
		}
		if (this.sourceID == -1) {
			return;
		}
		cancelSeek();
		alSourceStop(this.sourceID);
		alSourceUnqueueBuffers(this.sourceID, this.buffers);
		while (this.renderedSecondsQueue.size > 0) {
			this.renderedSeconds = this.renderedSecondsQueue.pop();
		}
		final boolean fromStart = position <= this.renderedSeconds;
		if (fromStart) {
			this.renderedSeconds = 0;
		}
		else {
			final long start = System.nanoTime();
			boolean further;
			do {
				further = decodeTowards(position, tempBytes);
			}
			while (further && ((System.nanoTime() - start) < SEEK_ON_CALLER_NANOS));
			if (!further) {
				goOnFrom(position);
				return;
			}
		}
		this.seek = new Seek(position, fromStart);
		this.seek.start();
	}

	/** @return whether there is more to decode before the place */
	private boolean decodeTowards(final float position, final byte[] bytes) {
		if ((this.renderedSeconds >= (position - this.maxSecondsPerBuffer)) || (readOn(bytes) <= 0)) {
			return false;
		}
		this.renderedSeconds += this.maxSecondsPerBuffer;
		return true;
	}

	/** Lets go of the stream at once: at most the one piece that is being decoded is waited for. */
	private void cancelSeek() {
		if (this.seek != null) {
			this.seek.cancelled = true;
			awaitSeek();
		}
	}

	private void awaitSeek() {
		boolean interrupted = false;
		while (this.seek != null) {
			try {
				this.seek.join();
				this.seek = null;
			}
			catch (final InterruptedException e) {
				interrupted = true;
			}
		}
		if (interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	/** The stream is at the piece with the place in it. */
	private void goOnFrom(final float position) {
		this.renderedSecondsQueue.add(this.renderedSeconds);
		boolean filled = false;
		for (int i = 0; i < bufferCount; i++) {
			final int bufferID = this.buffers.get(i);
			if (!fill(bufferID)) {
				break;
			}
			filled = true;
			alSourceQueueBuffers(this.sourceID, bufferID);
		}
		this.renderedSecondsQueue.pop();
		if (!filled) {
			end();
			return;
		}
		alSourcef(this.sourceID, AL11.AL_SEC_OFFSET, position - this.renderedSeconds);
		if (this.isPlaying) {
			alSourcePlay(this.sourceID);
		}
	}

	@Override
	public float getPosition() {
		if (this.audio.noDevice || (this.sourceID == -1)) {
			return this.resumeAt;
		}
		if (this.seek != null) {
			return this.seek.position;
		}
		return this.renderedSeconds + alGetSourcef(this.sourceID, AL11.AL_SEC_OFFSET);
	}

	/**
	 * Fills as much of the buffer as possible and returns the number of bytes
	 * filled. Returns <= 0 to indicate the end of the stream.
	 */
	abstract public int read(byte[] buffer);

	/** Resets the stream to the beginning. */
	abstract public void reset();

	/**
	 * By default, does just the same as reset(). Used to add special behaviour in
	 * Ogg.Music.
	 */
	protected void loop() {
		reset();
	}

	public int getChannels() {
		return this.format == AL_FORMAT_STEREO16 ? 2 : 1;
	}

	public int getRate() {
		return this.sampleRate;
	}

	public void update() {
		if (this.audio.noDevice) {
			return;
		}
		if (this.sourceID == -1) {
			return;
		}

		if (this.seek != null) {
			if (this.seek.isAlive()) {
				return;
			}
			final float position = this.seek.position;
			awaitSeek();
			goOnFrom(position);
			return;
		}

		boolean end = false;
		int buffers = alGetSourcei(this.sourceID, AL_BUFFERS_PROCESSED);
		while (buffers-- > 0) {
			final int bufferID = alSourceUnqueueBuffers(this.sourceID);
			if (bufferID == AL_INVALID_VALUE) {
				break;
			}
			this.renderedSeconds = this.renderedSecondsQueue.pop();
			if (end) {
				continue;
			}
			if (fill(bufferID)) {
				alSourceQueueBuffers(this.sourceID, bufferID);
			}
			else {
				end = true;
			}
		}
		if (end && (alGetSourcei(this.sourceID, AL_BUFFERS_QUEUED) == 0)) {
			end();
			return;
		}

		// A buffer underflow will cause the source to stop.
		if (this.isPlaying && (alGetSourcei(this.sourceID, AL_SOURCE_STATE) != AL_PLAYING)) {
			alSourcePlay(this.sourceID);
		}
	}

	/** The track is over, or there is nothing of it to play. */
	private void end() {
		stop();
		if (this.onCompletionListener != null) {
			this.onCompletionListener.onCompletion(this);
		}
	}

	/** A track damaged part way ends there: thrown out of {@link #update()} the error would end the program. */
	private int readOn(final byte[] bytes) {
		try {
			return read(bytes);
		}
		catch (final RuntimeException e) {
			DataErrors.report(DataErrors.MISSING_SOUND, String.valueOf(this.file),
					"Music file damaged: " + this.file + " (" + e + ")");
			return 0;
		}
	}

	private boolean fill(final int bufferID) {
		tempBuffer.clear();
		int length = readOn(tempBytes);
		if (length <= 0) {
			if (this.isLooping) {
				loop();
				length = readOn(tempBytes);
				if (length <= 0) {
					return false;
				}
				if (this.renderedSecondsQueue.size > 0) {
					this.renderedSecondsQueue.set(0, 0);
				}
			}
			else {
				return false;
			}
		}
		final float previousLoadedSeconds = this.renderedSecondsQueue.size > 0 ? this.renderedSecondsQueue.first() : 0;
		final float currentBufferSeconds = (this.maxSecondsPerBuffer * length) / bufferSize;
		this.renderedSecondsQueue.insert(0, previousLoadedSeconds + currentBufferSeconds);

		tempBuffer.put(tempBytes, 0, length).flip();
		alBufferData(bufferID, this.format, tempBuffer, this.sampleRate);
		return true;
	}

	@Override
	public void dispose() {
		final boolean wasPlaying = this.sourceID != -1;
		stop();
		if (!wasPlaying) {
			// Never played: stop() had nothing to close, but the constructor may have opened the file.
			reset();
		}
		if (this.audio.noDevice) {
			return;
		}
		if (this.buffers == null) {
			return;
		}
		alDeleteBuffers(this.buffers);
		this.buffers = null;
		this.onCompletionListener = null;
	}

	@Override
	public void setOnCompletionListener(final OnCompletionListener listener) {
		this.onCompletionListener = listener;
	}

	public int getSourceId() {
		return this.sourceID;
	}
}

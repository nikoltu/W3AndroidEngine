package com.etheller.warsmash.android;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.media.MediaPlayer;
import android.os.SystemClock;
import android.util.Log;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.viewer5.PlayedPlace;
import com.etheller.warsmash.viewer5.gl.LateMusic;

/**
 * Music whose player is opened and prepared on a background thread: MediaPlayer.prepare() takes about a tenth of a
 * second, which the backend's own music spends on the thread that draws, so every change of track dropped frames. What
 * is asked of the track before it is ready (play, position, volume, looping) is kept and applied once it is. The
 * backend pauses its own music when the game leaves the screen; these are paused and resumed by
 * {@link #pauseAll()} and {@link #resumeAll()} the same way.
 */
final class PreparedMusic implements LateMusic {
	private static final String TAG = "Warsmash";
	private static final ExecutorService PREPARER = Executors.newSingleThreadExecutor(runnable -> {
		final Thread thread = new Thread(runnable, "MusicPrepare");
		thread.setDaemon(true);
		return thread;
	});
	/** The media service of the phone takes a few seconds to come back after it died. */
	private static final int TRIES_AFTER_LOSS = 20;
	private static final long RETRY_MILLIS = 500;
	private static final List<PreparedMusic> OPEN = new ArrayList<>();
	/** Guarded by OPEN: a track made while the game is off the screen starts held. */
	private static boolean inBackground;

	private volatile MediaPlayer player;
	private volatile boolean disposed;
	/** The file could not be opened. */
	private volatile boolean failed;
	/** Asked to play and not paused, stopped or finished since. */
	private volatile boolean playing;
	/** The player was started and not paused since; kept here so the thread that draws never asks the player. */
	private volatile boolean started;
	/** Playing when the game left the screen. */
	private volatile boolean pausedInBackground;
	private boolean looping;
	private float volume = 1;
	private float pan;
	/** Seconds to start from, asked for before the track was ready; negative for none. */
	private float pendingPosition = -1;
	private OnCompletionListener listener;
	private final String path;
	private final PlayedPlace place = new PlayedPlace();
	private volatile int length;

	/** @param path a real file; the game data is read only on the thread that asks for the music */
	PreparedMusic(final String path) {
		this.path = path;
		synchronized (OPEN) {
			OPEN.add(this);
			this.pausedInBackground = inBackground;
		}
		PREPARER.execute(() -> prepare(1));
	}

	private void prepare(final int tries) {
		synchronized (this) {
			if (this.disposed) {
				return;
			}
		}
		final MediaPlayer prepared = new MediaPlayer();
		try {
			prepared.setDataSource(this.path);
			prepared.prepare();
		}
		catch (final Exception e) {
			Log.e(TAG, "Unable to open the music", e);
			prepared.release();
			if (tries > 1) {
				SystemClock.sleep(RETRY_MILLIS);
				PREPARER.execute(() -> prepare(tries - 1));
				return;
			}
			this.failed = true;
			return;
		}
		synchronized (this) {
			if (this.disposed) {
				prepared.release();
				return;
			}
			this.player = prepared;
			this.length = prepared.getDuration();
			prepared.setOnCompletionListener(finished -> completed());
			prepared.setOnErrorListener((broken, what, extra) -> (what == MediaPlayer.MEDIA_ERROR_SERVER_DIED) && lost(broken));
			prepared.setLooping(this.looping);
			applyVolume();
			if (this.pendingPosition >= 0) {
				moveTo(this.pendingPosition);
				this.pendingPosition = -1;
			}
			if (this.playing && !this.pausedInBackground) {
				start();
			}
		}
	}

	private void start() {
		this.player.start();
		this.started = true;
		this.place.start(SystemClock.uptimeMillis());
	}

	private void hold() {
		this.player.pause();
		this.started = false;
		this.place.hold(SystemClock.uptimeMillis());
	}

	private void moveTo(final float seconds) {
		this.player.seekTo((int) (seconds * 1000));
		this.place.moveTo((long) (seconds * 1000), SystemClock.uptimeMillis());
	}

	/** The phone's media service died and its players with it: another one goes on where this one was. */
	private synchronized boolean lost(final MediaPlayer broken) {
		if (this.disposed || (this.player != broken)) {
			return true;
		}
		final long now = SystemClock.uptimeMillis();
		this.pendingPosition = this.place.millis(now, this.looping ? this.length : 0) / 1000f;
		this.place.hold(now);
		this.player.release();
		this.player = null;
		this.started = false;
		PREPARER.execute(() -> prepare(TRIES_AFTER_LOSS));
		return true;
	}

	private void completed() {
		final OnCompletionListener completion;
		synchronized (this) {
			if (this.looping || this.disposed) {
				return;
			}
			this.playing = false;
			this.started = false;
			this.place.hold(SystemClock.uptimeMillis());
			this.place.moveTo(0, SystemClock.uptimeMillis());
			completion = this.listener;
		}
		if ((completion != null) && (Gdx.app != null)) {
			Gdx.app.postRunnable(() -> completion.onCompletion(this));
		}
	}

	private void applyVolume() {
		float left = this.volume;
		float right = this.volume;
		if (this.pan < 0) {
			right *= 1 - Math.abs(this.pan);
		}
		else if (this.pan > 0) {
			left *= 1 - Math.abs(this.pan);
		}
		this.player.setVolume(left, right);
	}

	@Override
	public synchronized void play() {
		if (this.disposed) {
			return;
		}
		this.playing = true;
		if ((this.player != null) && !this.pausedInBackground && !this.started) {
			start();
		}
	}

	@Override
	public synchronized void pause() {
		this.playing = false;
		if ((this.player != null) && this.started) {
			hold();
		}
	}

	/** Stops and goes back to the start; the player stays prepared, so playing again needs no new preparation. */
	@Override
	public synchronized void stop() {
		this.playing = false;
		this.pendingPosition = -1;
		if (this.player != null) {
			if (this.started) {
				hold();
			}
			moveTo(0);
		}
	}

	/**
	 * A track asked to play counts as playing while it is prepared, as the backend's music did, whose preparation held
	 * the caller until it was done. One that could not be opened does not play: the next of its list does, and the music
	 * thematic music cut in on comes back.
	 */
	@Override
	public boolean isPlaying() {
		if (this.failed) {
			return false;
		}
		if ((this.player == null) || this.pausedInBackground) {
			return this.playing && !this.disposed;
		}
		return this.playing && this.started;
	}

	@Override
	public boolean isOpening() {
		return (this.player == null) && !this.failed && !this.disposed;
	}

	@Override
	public synchronized void setLooping(final boolean isLooping) {
		this.looping = isLooping;
		if (this.player != null) {
			this.player.setLooping(isLooping);
		}
	}

	@Override
	public synchronized boolean isLooping() {
		return this.looping;
	}

	@Override
	public synchronized void setVolume(final float volume) {
		this.volume = volume;
		this.pan = 0;
		if (this.player != null) {
			applyVolume();
		}
	}

	@Override
	public synchronized float getVolume() {
		return this.volume;
	}

	@Override
	public synchronized void setPan(final float pan, final float volume) {
		this.pan = pan;
		this.volume = volume;
		if (this.player != null) {
			applyVolume();
		}
	}

	@Override
	public synchronized void setPosition(final float position) {
		if (this.player != null) {
			moveTo(position);
		}
		else {
			this.pendingPosition = position;
		}
	}

	@Override
	public synchronized float getPosition() {
		if (this.player != null) {
			return this.player.getCurrentPosition() / 1000f;
		}
		return Math.max(0, this.pendingPosition);
	}

	@Override
	public synchronized void setOnCompletionListener(final OnCompletionListener listener) {
		this.listener = listener;
	}

	@Override
	public void dispose() {
		synchronized (OPEN) {
			OPEN.remove(this);
		}
		synchronized (this) {
			if (this.disposed) {
				return;
			}
			this.disposed = true;
			this.playing = false;
			this.started = false;
			if (this.player != null) {
				this.player.release();
				this.player = null;
			}
		}
	}

	private synchronized void background(final boolean away) {
		if (away) {
			if ((this.player != null) && this.started) {
				hold();
			}
			this.pausedInBackground = true;
		}
		else {
			this.pausedInBackground = false;
			if ((this.player != null) && this.playing && !this.started) {
				start();
			}
		}
	}

	private static List<PreparedMusic> open(final boolean background) {
		synchronized (OPEN) {
			inBackground = background;
			return new ArrayList<>(OPEN);
		}
	}

	static void pauseAll() {
		for (final PreparedMusic music : open(true)) {
			music.background(true);
		}
	}

	static void resumeAll() {
		for (final PreparedMusic music : open(false)) {
			music.background(false);
		}
	}
}

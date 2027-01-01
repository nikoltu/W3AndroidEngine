package com.etheller.warsmash.util;

import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.badlogic.gdx.Gdx;

/**
 * Lets a screen rest while its picture stands still: it is then drawn only a few times a second, and at once when
 * anything asks for a frame, as every touch and key does. The first other picture ends the rest. The cap that the
 * player set on the frames is not touched.
 */
public final class IdleFrames {
	/** So many equal pictures one after the other, about a second, are a still one. */
	static final int STILL_FRAMES = 60;
	/** What no input tells of (a message that fades, a script's timer) is seen this much later at most. */
	static final int REST_MILLIS = 100;

	/** Not the timer of libGDX, which stands still while another window has the focus. */
	private ScheduledThreadPoolExecutor beats;
	private Future<?> beat;
	private boolean beating;
	private boolean resting;
	private int stillFrames;
	private long picture;

	/**
	 * Called at the start of each frame.
	 *
	 * @return whether something woke the screen from a rest, whose time the frame should not make up for
	 */
	public boolean start() {
		final boolean woken = this.resting && !this.beating;
		this.beating = false;
		if (woken) {
			stop();
		}
		return woken;
	}

	/** Whether the time since the last frame was a rest; a frame that was woken from it no longer rests. */
	public boolean isResting() {
		return this.resting;
	}

	/**
	 * Called at the end of each frame.
	 *
	 * @param mayRest whether nothing but the picture itself could show a change
	 * @param picture a number that differs for different pictures
	 */
	public void end(final boolean mayRest, final long picture) {
		this.stillFrames = mayRest && (picture == this.picture) ? this.stillFrames + 1 : 0;
		this.picture = picture;
		if (this.stillFrames < STILL_FRAMES) {
			if (this.resting) {
				stop();
			}
			return;
		}
		if (!this.resting) {
			this.resting = true;
			Gdx.graphics.setContinuousRendering(false);
		}
		if (this.beats == null) {
			this.beats = new ScheduledThreadPoolExecutor(1, runnable -> {
				final Thread thread = new Thread(runnable, "IdleFrames");
				thread.setDaemon(true);
				return thread;
			});
			// no thread is kept for a rest that is over
			this.beats.setKeepAliveTime(1, TimeUnit.SECONDS);
			this.beats.allowCoreThreadTimeOut(true);
		}
		this.beat = this.beats.schedule(() -> Gdx.app.postRunnable(() -> this.beating = true), REST_MILLIS,
				TimeUnit.MILLISECONDS);
	}

	/** Every frame is drawn again, as whatever is shown next expects. */
	public void stop() {
		this.stillFrames = 0;
		if (!this.resting) {
			return;
		}
		this.resting = false;
		this.beating = false;
		if (this.beat != null) {
			this.beat.cancel(false);
			this.beat = null;
		}
		Gdx.graphics.setContinuousRendering(true);
		Gdx.graphics.requestRendering();
	}
}

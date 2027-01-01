package com.etheller.warsmash;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Watches from a thread of its own that the game goes on drawing. When it has drawn nothing for some seconds the log
 * gets what every thread is doing, as the player ends such a game by force and no exception tells of it.
 */
final class GameWatch implements Runnable {
	static final long STALL_NANOS = 5_000_000_000L;
	private static final long LOOK_MILLIS = 1000;
	/** One game does not fill the log with them. */
	private static final int MOST_TOLD = 3;
	private static final int DRAWING_LINES = 80;
	private static final int OTHER_LINES = 12;

	private final Consumer<String> log;
	private final SlownessLog slowness;
	private final long stallNanos;
	private final long lookMillis;
	private volatile Thread drawing;
	private volatile long drawnAt;
	private volatile boolean away = true;
	private volatile boolean ended;
	private Thread thread;
	private long toldOf;
	private long lookedAt;
	private long awakeSince;
	private int told;

	GameWatch(final Consumer<String> log) {
		this(log, null);
	}

	/** @param slowness looked after once a second as well; may be null */
	GameWatch(final Consumer<String> log, final SlownessLog slowness) {
		this(log, STALL_NANOS, LOOK_MILLIS, slowness);
	}

	GameWatch(final Consumer<String> log, final long stallNanos, final long lookMillis) {
		this(log, stallNanos, lookMillis, null);
	}

	private GameWatch(final Consumer<String> log, final long stallNanos, final long lookMillis,
			final SlownessLog slowness) {
		this.slowness = slowness;
		this.log = log;
		this.stallNanos = stallNanos;
		this.lookMillis = lookMillis;
	}

	/** The game begins to draw a picture, on the thread that draws them all. */
	void frame() {
		this.drawnAt = System.nanoTime();
		if (this.away) {
			this.drawing = Thread.currentThread();
			this.away = false;
			if (this.thread == null) {
				this.thread = new Thread(this, "GameWatch");
				this.thread.setDaemon(true);
				this.thread.start();
			}
		}
	}

	/** The game draws nothing until the next {@link #frame()}, and is not expected to. */
	void away() {
		this.away = true;
	}

	void end() {
		this.ended = true;
		if (this.thread != null) {
			this.thread.interrupt();
		}
	}

	@Override
	public void run() {
		while (!this.ended) {
			try {
				Thread.sleep(this.lookMillis);
			}
			catch (final InterruptedException e) {
				continue;
			}
			final long now = System.nanoTime();
			look(now);
			if ((this.slowness != null) && !this.away) {
				this.slowness.look(now);
			}
		}
	}

	void look(final long now) {
		final long drawn = this.drawnAt;
		if ((this.lookedAt == 0) || ((now - this.lookedAt) > (this.stallNanos / 2))) {
			// This thread stood still as well: the whole device slept, or the program was stopped.
			this.awakeSince = now;
		}
		this.lookedAt = now;
		if (this.toldOf != 0) {
			if (drawn != this.toldOf) {
				if (!this.away) {
					this.log.accept("The game draws again after " + ((drawn - this.toldOf) / 1_000_000) + " ms");
				}
				this.toldOf = 0;
			}
			return;
		}
		if (this.away || ((now - drawn) < this.stallNanos) || ((now - this.awakeSince) < this.stallNanos)
				|| (this.told >= MOST_TOLD)) {
			return;
		}
		this.told++;
		this.toldOf = drawn;
		this.log.accept("No picture for " + ((now - drawn) / 1_000_000) + " ms. What the threads do:\n"
				+ stacks(this.drawing));
	}

	private static String stacks(final Thread first) {
		final StringBuilder out = new StringBuilder(8192);
		if (first != null) {
			append(out, first, first.getStackTrace(), DRAWING_LINES);
		}
		for (final Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
			if ((entry.getKey() != first) && (entry.getKey() != Thread.currentThread()) && (entry.getValue().length > 0)) {
				append(out, entry.getKey(), entry.getValue(), OTHER_LINES);
			}
		}
		return out.toString();
	}

	private static void append(final StringBuilder out, final Thread thread, final StackTraceElement[] stack,
			final int most) {
		out.append('"').append(thread.getName()).append("\" ").append(thread.getState()).append('\n');
		for (int i = 0; i < Math.min(most, stack.length); i++) {
			out.append("\tat ").append(stack[i]).append('\n');
		}
	}
}

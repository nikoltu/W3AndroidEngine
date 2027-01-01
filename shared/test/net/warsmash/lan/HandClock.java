package net.warsmash.lan;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.nio.channels.Selector;
import java.nio.channels.spi.SelectorProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

import net.warsmash.lan.transport.LanTime;

/**
 * The time of the network games a test plays, of all that this process plays at once. It stands still while any of
 * their threads has something to do and goes to the next moment one of them waits for as soon as none has: what a
 * machine has to do takes no time, unless it sleeps for it, however long the computer takes for it, and nobody waits
 * for an hour to pass.
 * <p>
 * A thread takes part from {@link #start} or {@link #expect}, or from the first time it waits here. It says what it
 * waits for, so that the clock knows whether it has come, and all that is sent goes over the {@link #network}, where
 * nothing is on its way unseen. A thread that waits for anything else counts as one at work, but for one that is kept
 * out by the lock of a thread that waits here.
 */
public final class HandClock extends LanTime {
	private static final class Actor {
		final Thread thread;
		/** What it waits for: a channel of the selector, or that this is true. */
		HandNetwork.Choice selector;
		BooleanSupplier done;
		long until;
		volatile boolean idle;
		/** The thread whose end it waits for. */
		Thread awaited;
		/** It is kept out by the lock of one that waits, and is not waited for. */
		boolean keptOut;

		Actor(final Thread thread) {
			this.thread = thread;
		}
	}

	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
	/** After so long without a change the threads are printed: one of them waits for something past the clock. */
	private static final long STUCK_NANOS = 120_000_000_000L;

	private static HandClock shared;
	private static int users;

	private final HandNetwork network = new HandNetwork(this);
	private final Map<Thread, Actor> actors = new LinkedHashMap<Thread, Actor>();
	/** Those of threads that were woken while they did not wait there. */
	private final Set<Selector> woken = Collections.newSetFromMap(new WeakHashMap<Selector, Boolean>());
	private volatile long now = System.nanoTime();
	private volatile long lookNanos;
	private volatile boolean open = true;
	private int busy;
	private long changes;

	private HandClock() {
		final Thread watch = new Thread(this::watch, "hand-clock");
		watch.setDaemon(true);
		watch.start();
	}

	/** The clock of all games there are at a time; each gives it back with {@link #giveBack}. */
	public static synchronized HandClock take() {
		if (users++ == 0) {
			shared = new HandClock();
			LanTime.use(shared);
		}
		shared.expect(Thread.currentThread());
		return shared;
	}

	public void giveBack() {
		leave();
		synchronized (HandClock.class) {
			if (--users > 0) {
				return;
			}
			LanTime.use(null);
			shared = null;
		}
		synchronized (this) {
			this.open = false;
			for (final Actor a : this.actors.values()) {
				a.idle = false;
				LockSupport.unpark(a.thread);
			}
		}
	}

	/** The sockets of the games that go by this clock. */
	public HandNetwork network() {
		return this.network;
	}

	@Override
	public SelectorProvider sockets() {
		return this.network;
	}

	/** The time waits for that thread from now on, also before it is started. */
	public synchronized void expect(final Thread thread) {
		if (!this.actors.containsKey(thread)) {
			this.actors.put(thread, new Actor(thread));
			this.busy++;
			this.changes++;
		}
	}

	@Override
	public void start(final Thread thread) {
		expect(thread);
		thread.start();
	}

	/** The calling thread has no more part in the time. */
	public synchronized void leave() {
		remove(this.actors.get(Thread.currentThread()));
		moveOn();
	}

	private void remove(final Actor a) {
		if (a == null) {
			return;
		}
		this.actors.remove(a.thread);
		if (!a.idle && !a.keptOut) {
			this.busy--;
		}
		this.changes++;
	}

	@Override
	public long nanos() {
		if (this.lookNanos > 0) {
			synchronized (this) {
				this.now += this.lookNanos;
			}
		}
		return this.now;
	}

	/**
	 * Each look at the clock takes that long from now on: for a thread that does something over and over until the next
	 * millisecond has come, which it never does while the time waits for that thread.
	 */
	void lookTakes(final long nanos) {
		this.lookNanos = nanos;
	}

	public void sleep(final long ms) {
		sleepNanos(ms * 1_000_000L);
	}

	public void sleepNanos(final long nanos) {
		if (this.open) {
			idle(null, null, null, this.now + Math.max(0, nanos));
		}
		else {
			LockSupport.parkNanos(nanos);
		}
	}

	/** Waits that long at most, or without an end for 0, and says whether it is done; the condition is a quick one. */
	public boolean await(final BooleanSupplier done, final long ms) {
		return await(done, ms, null);
	}

	private boolean await(final BooleanSupplier done, final long ms, final Thread awaited) {
		if (this.open) {
			idle(null, done, awaited, ms > 0 ? this.now + (ms * 1_000_000L) : Long.MAX_VALUE);
		}
		final long end = System.nanoTime() + (ms * 1_000_000L);
		synchronized (this) {
			while (!done.getAsBoolean()) {
				if (this.open || ((ms > 0) && (System.nanoTime() > end))) {
					return false;
				}
				try {
					wait(10);
				}
				catch (final InterruptedException e) {
					Thread.currentThread().interrupt();
					return false;
				}
			}
			return true;
		}
	}

	@Override
	public boolean await(final CountDownLatch latch, final long ms) {
		return await(() -> latch.getCount() == 0, Math.max(1, ms));
	}

	@Override
	public <T> T get(final FutureTask<T> task, final long ms)
			throws InterruptedException, ExecutionException, TimeoutException {
		if (!await(task::isDone, Math.max(1, ms))) {
			throw new TimeoutException();
		}
		return task.get();
	}

	/** The other thread keeps the time from going on until it waits itself or has ended. */
	@Override
	public void join(final Thread thread, final long ms) {
		if (!thread.isAlive()) {
			return;
		}
		expect(thread);
		await(() -> hasEnded(thread), Math.max(1, ms), thread);
	}

	@Override
	public void select(final Selector selector, final long ms) throws IOException {
		if ((ms > 0) && this.open) {
			idle((HandNetwork.Choice) selector, null, null, this.now + (ms * 1_000_000L));
		}
		selector.selectNow();
	}

	@Override
	public void wakeup(final Selector selector) {
		selector.wakeup();
		synchronized (this) {
			for (final Actor a : this.actors.values()) {
				if (a.idle && (a.selector == selector)) {
					wake(a);
					return;
				}
			}
			this.woken.add(selector);
		}
	}

	private void idle(final HandNetwork.Choice selector, final BooleanSupplier done, final Thread awaited,
			final long until) {
		final Actor a;
		synchronized (this) {
			if ((selector != null) && this.woken.remove(selector)) {
				return;
			}
			expect(Thread.currentThread());
			a = this.actors.get(Thread.currentThread());
			comeBack(a);
			a.selector = selector;
			a.done = done;
			a.awaited = awaited;
			a.until = until;
			a.idle = true;
			this.busy--;
			this.changes++;
			moveOn();
		}
		while (a.idle && this.open) {
			LockSupport.park(this);
		}
	}

	private static boolean hasEnded(final Thread thread) {
		return thread.getState() == Thread.State.TERMINATED;
	}

	private void comeBack(final Actor a) {
		if (a.keptOut) {
			a.keptOut = false;
			this.busy++;
			this.changes++;
		}
	}

	private void wake(final Actor a) {
		a.idle = false;
		this.busy++;
		this.changes++;
		LockSupport.unpark(a.thread);
	}

	/** Lets go on whoever has something to do; the time moves when nobody has. */
	private void moveOn() {
		if ((this.busy > 0) || !this.open) {
			return;
		}
		long next = Long.MAX_VALUE;
		for (final Actor a : this.actors.values()) {
			if (a.keptOut) {
				if (!waits(a)) {
					comeBack(a);
				}
			}
			else if (((a.selector != null) && a.selector.hasNews()) || ((a.done != null) && a.done.getAsBoolean())) {
				wake(a);
			}
			else {
				next = Math.min(next, a.until);
			}
		}
		if ((this.busy > 0) || (next == Long.MAX_VALUE)) {
			return;
		}
		this.now = Math.max(this.now, next);
		for (final Actor a : this.actors.values()) {
			if (a.idle && (a.until <= this.now)) {
				wake(a);
			}
		}
	}

	/**
	 * Whether it waits here or for a lock that is held by one that does: that one cannot give it back before it is
	 * woken, which nobody can meanwhile.
	 */
	private boolean waits(final Actor a) {
		Actor at = a;
		for (int i = 0; (at != null) && (i <= this.actors.size()); i++) {
			if (at.idle) {
				return true;
			}
			if (at.thread.getState() != Thread.State.BLOCKED) {
				return false;
			}
			final ThreadInfo info = THREADS.getThreadInfo(at.thread.getId());
			if ((info == null) || (info.getThreadState() != Thread.State.BLOCKED)) {
				return false;
			}
			at = byId(info.getLockOwnerId());
		}
		return false;
	}

	private Actor byId(final long id) {
		for (final Actor a : this.actors.values()) {
			if (a.thread.getId() == id) {
				return a;
			}
		}
		return null;
	}

	/** Sees what no thread tells: that one has ended or is kept out. How soon it looks changes nothing but the wait. */
	private void watch() {
		long seen = -1;
		long since = System.nanoTime();
		while (this.open) {
			look();
			synchronized (this) {
				for (final Actor a : new ArrayList<Actor>(this.actors.values())) {
					if (hasEnded(a.thread)) {
						remove(a);
					}
					else if (!a.idle && !a.keptOut && waits(a)) {
						a.keptOut = true;
						this.busy--;
						this.changes++;
					}
				}
				moveOn();
				if (this.changes != seen) {
					seen = this.changes;
					since = System.nanoTime();
				}
				else if ((System.nanoTime() - since) > STUCK_NANOS) {
					since = Long.MAX_VALUE;
					print();
				}
			}
		}
	}

	/** A moment, or until a thread has ended whose end somebody waits for. */
	private void look() {
		Thread awaited = null;
		synchronized (this) {
			for (final Actor a : this.actors.values()) {
				if (a.idle && (a.awaited != null)) {
					awaited = a.awaited;
				}
			}
		}
		if (awaited == null) {
			LockSupport.parkNanos(1_000_000L);
			return;
		}
		try {
			awaited.join(1);
		}
		catch (final InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	private void print() {
		final StringBuilder s = new StringBuilder("The clock stands still:");
		for (final Actor a : this.actors.values()) {
			s.append('\n').append(a.thread).append(a.idle ? " waits here" : a.keptOut ? " is kept out" : " is at work");
			for (final StackTraceElement at : a.thread.getStackTrace()) {
				s.append("\n\tat ").append(at);
			}
		}
		System.err.println(s);
	}
}

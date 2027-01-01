package net.warsmash.lan.transport;

import java.io.IOException;
import java.nio.channels.Selector;
import java.nio.channels.spi.SelectorProvider;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The time the network code goes by, the way its threads wait and the sockets it opens: the machine's own. A test puts
 * another one in its place, whose time does not depend on how busy the machine is.
 */
public class LanTime {
	private static volatile LanTime current = new LanTime();

	protected LanTime() {
	}

	public static LanTime current() {
		return current;
	}

	/** @param time the time from now on, null for the machine's own */
	public static void use(final LanTime time) {
		current = time == null ? new LanTime() : time;
	}

	public long nanos() {
		return System.nanoTime();
	}

	/** Waits for the selector's channels, for a {@link #wakeup} or that long; not at all for 0. */
	public void select(final Selector selector, final long ms) throws IOException {
		if (ms <= 0) {
			selector.selectNow();
		}
		else {
			selector.select(ms);
		}
	}

	public void wakeup(final Selector selector) {
		selector.wakeup();
	}

	public SelectorProvider sockets() {
		return SelectorProvider.provider();
	}

	/** Starts a thread whose work the network waits for. */
	public void start(final Thread thread) {
		thread.start();
	}

	/** Waits that long at most for what another thread works out. */
	public <T> T get(final FutureTask<T> task, final long ms)
			throws InterruptedException, ExecutionException, TimeoutException {
		return task.get(ms, TimeUnit.MILLISECONDS);
	}

	public boolean await(final CountDownLatch latch, final long ms) throws InterruptedException {
		return latch.await(ms, TimeUnit.MILLISECONDS);
	}

	/** Waits that long at most for the thread to end. */
	public void join(final Thread thread, final long ms) throws InterruptedException {
		thread.join(ms);
	}
}

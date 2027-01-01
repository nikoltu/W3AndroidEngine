package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

public class CrashHandlerTest {
	@Test
	public void theLogIsWrittenBeforeTheCrashIsHandedOn() {
		final List<Object> seen = new ArrayList<>();
		final Thread thread = new Thread("import");
		final Throwable error = new IllegalStateException("broken");
		new CrashHandler((t, e) -> seen.addAll(Arrays.asList("written", t, e)),
				(t, e) -> seen.addAll(Arrays.asList("handed on", t, e))).uncaughtException(thread, error);
		assertEquals(Arrays.asList("written", thread, error, "handed on", thread, error), seen);
	}

	@Test
	public void aLogThatCannotBeWrittenDoesNotKeepTheCrashFromTheSystem() {
		final List<Throwable> handed = new ArrayList<>();
		final Throwable error = new IllegalStateException("broken");
		final CrashHandler handler = new CrashHandler((t, e) -> {
			throw new OutOfMemoryError();
		}, (t, e) -> handed.add(e));
		assertThrows(OutOfMemoryError.class, () -> handler.uncaughtException(Thread.currentThread(), error));
		assertEquals(Collections.singletonList(error), handed);
	}

	@Test
	public void aSecondCrashWaitsUntilTheFirstIsWrittenAndHandedOn() throws Exception {
		final List<String> order = Collections.synchronizedList(new ArrayList<>());
		final CountDownLatch writing = new CountDownLatch(1);
		final CountDownLatch written = new CountDownLatch(1);
		final CrashHandler handler = new CrashHandler((t, e) -> {
			order.add("write " + e.getMessage());
			if ("first".equals(e.getMessage())) {
				writing.countDown();
				try {
					written.await(10, TimeUnit.SECONDS);
				}
				catch (final InterruptedException interrupted) {
					throw new AssertionError(interrupted);
				}
			}
		}, (t, e) -> order.add("end " + e.getMessage()));
		final Thread first = new Thread(() -> handler.uncaughtException(Thread.currentThread(), new Error("first")));
		final Thread second = new Thread(() -> handler.uncaughtException(Thread.currentThread(), new Error("second")));
		first.start();
		assertTrue(writing.await(10, TimeUnit.SECONDS));
		second.start();
		second.join(500);
		written.countDown();
		first.join(10_000);
		second.join(10_000);
		assertEquals(Arrays.asList("write first", "end first", "write second", "end second"), order);
	}
}

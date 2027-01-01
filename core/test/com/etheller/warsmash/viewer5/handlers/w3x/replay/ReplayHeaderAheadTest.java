package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** The checksums of a replay are made while its game loads, so a large map does not hold up the loading screen. */
class ReplayHeaderAheadTest {
	private static final String MAP = "Maps\\Test.w3x";

	private final CountDownLatch mayRead = new CountDownLatch(1);
	private final CReplayHeader started = new CReplayHeader("test", "abc1234", false, MAP, 0, 0, 0, 1L, 1337, 0, 1.0f,
			CMapDifficulty.NORMAL, 30, Collections.emptyList(), null).withKeyboardAndMouseSlots(5).withNetworkGame(true);
	private volatile boolean endless;

	private DataSource slow(final DataSource files) {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> {
					if ("graphicsIndependent".equals(method.getName())) {
						return proxy;
					}
					if ("has".equals(method.getName())) {
						return MAP.equals(args[0]);
					}
					if (!"getResourceAsStream".equals(method.getName())) {
						return method.invoke(files, args);
					}
					this.mayRead.await();
					return new InputStream() {
						private int left = 200_000;

						@Override
						public int read() {
							return ReplayHeaderAheadTest.this.endless || (this.left-- > 0) ? 7 : -1;
						}
					};
				});
	}

	@Test
	void theGameGoesOnLoadingWhileTheMapIsRead(@TempDir final Path folder) throws Exception {
		final DataSource data = slow(new FolderDataSource(folder));
		final ReplayHeaderAhead ahead = ReplayHeaderAhead.start(data, this.started);
		// here the loading goes on: the map has not been read yet
		this.mayRead.countDown();
		final CReplayHeader header = ahead.get();
		final long[] map = GameReplays.mapChecksum(data, MAP);
		assertEquals(200_000, header.getMapSize());
		assertEquals((int) map[0], header.getMapChecksum());
		assertEquals(GameReplays.dataChecksum(data), header.getDataChecksum());
		assertEquals(5, (int) TestObjects.<Integer>get(header, "keyboardAndMouseSlots"));
		assertTrue(header.isNetworkGame());
	}

	@Test
	void theReadingEndsWhenTheLoadingIsLeft(@TempDir final Path folder) throws Exception {
		this.endless = true;
		final ReplayHeaderAhead ahead = ReplayHeaderAhead.start(slow(new FolderDataSource(folder)), this.started);
		this.mayRead.countDown();
		ahead.stop();
		assertThrows(IOException.class, ahead::get);
		for (int i = 0; (i < 200) && isReading(); i++) {
			Thread.sleep(10);
		}
		assertFalse(isReading());
	}

	private static boolean isReading() {
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().equals("replay-header")) {
				return true;
			}
		}
		return false;
	}
}

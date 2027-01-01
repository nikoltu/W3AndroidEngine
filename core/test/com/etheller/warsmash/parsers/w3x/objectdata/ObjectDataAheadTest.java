package com.etheller.warsmash.parsers.w3x.objectdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.KeptBetweenGames;

/** The object data of a map is made on a helper thread while the terrain loads. */
class ObjectDataAheadTest {
	@TempDir
	Path folder;

	private static FutureTask<Warcraft3MapRuntimeObjectData> ahead(final DataSource data) {
		return Warcraft3MapRuntimeObjectData.loadInSteps(data, true, null, null, GraphicsSet.CLASSIC).startAhead();
	}

	private static String digest(final Warcraft3MapRuntimeObjectData data) {
		final StringBuilder digests = new StringBuilder();
		for (final ObjectData kind : data.getDatas()) {
			digests.append(BigObjectMapTest.digest(kind)).append('\n');
		}
		return digests.toString();
	}

	@Test
	void theLoadingGoesOnMeanwhileAndGetsTheSameData() throws Exception {
		new BigObjectMap().write(this.folder);
		final String expected = digest(Warcraft3MapRuntimeObjectData.load(new FolderDataSource(this.folder), true, null,
				null));
		final CountDownLatch goneOn = new CountDownLatch(1);
		final boolean[] waited = new boolean[1];
		final DataSource data = new CompoundDataSource(
				Collections.singletonList(new FolderDataSource(this.folder) {
					@Override
					public InputStream getResourceAsStream(final String filepath) throws IOException {
						if (filepath.equals("Units\\UnitData.slk")
								&& !Thread.currentThread().getName().equals("the loading")) {
							try {
								waited[0] = goneOn.await(10, TimeUnit.SECONDS);
							}
							catch (final InterruptedException e) {
								throw new IOException(e);
							}
						}
						return super.getResourceAsStream(filepath);
					}
				}));
		final String name = Thread.currentThread().getName();
		Thread.currentThread().setName("the loading");
		try {
			final FutureTask<Warcraft3MapRuntimeObjectData> ahead = ahead(data);
			goneOn.countDown();
			// the terrain reads its files from the same data at the same time
			for (int i = 0; (i < 200) || !ahead.isDone(); i++) {
				try (InputStream stream = data.getResourceAsStream("Units\\UnitData.slk")) {
					assertTrue(stream.read() >= 0);
				}
			}
			assertEquals(expected, digest(ahead.get(30, TimeUnit.SECONDS)));
			assertTrue(waited[0], "the loading waited for the object data");
		}
		finally {
			Thread.currentThread().setName(name);
		}
	}

	@Test
	void anyNumberOfThreadsMakesTheSameData() throws Exception {
		new BigObjectMap().write(this.folder);
		final DataSource data = new FolderDataSource(this.folder);
		final String expected = digest(Warcraft3MapRuntimeObjectData.load(data, true, null, null));
		for (final int threads : new int[] { 0, 1, 2, 3, 4, 8 }) {
			for (int turn = 0; turn < 3; turn++) {
				// what one of them read would be there for the next
				KeptBetweenGames.release();
				assertEquals(expected, digest(Warcraft3MapRuntimeObjectData
						.loadInSteps(data, true, null, null, GraphicsSet.CLASSIC).startAhead(threads)
						.get(60, TimeUnit.SECONDS)), threads + " threads");
			}
		}
	}

	/** The tables of units and of abilities are read at the same time: each waits here until the other is asked for. */
	@Test
	void whatDoesNotNeedEachOtherIsReadAtTheSameTime() throws Exception {
		new BigObjectMap().write(this.folder);
		final CountDownLatch asked = new CountDownLatch(2);
		final boolean[] together = { true };
		final DataSource data = new FolderDataSource(this.folder) {
			@Override
			public InputStream getResourceAsStream(final String filepath) throws IOException {
				if (filepath.equals("Units\\UnitData.slk") || filepath.equals("Units\\AbilityData.slk")) {
					asked.countDown();
					try {
						if (!asked.await(10, TimeUnit.SECONDS)) {
							together[0] = false;
						}
					}
					catch (final InterruptedException e) {
						throw new IOException(e);
					}
				}
				return super.getResourceAsStream(filepath);
			}
		};
		Warcraft3MapRuntimeObjectData.loadInSteps(data, true, null, null, GraphicsSet.CLASSIC).startAhead(2).get(60,
				TimeUnit.SECONDS);
		assertTrue(together[0], "one was read after the other");
	}

	/** Back while the game loads: the threads end with what they are at and read no more of the files. */
	@Test
	void aLoadingThatIsLeftReadsNoFurther() throws Exception {
		new BigObjectMap().write(this.folder);
		final CountDownLatch reading = new CountDownLatch(1);
		final CountDownLatch left = new CountDownLatch(1);
		final AtomicInteger after = new AtomicInteger();
		final DataSource data = new FolderDataSource(this.folder) {
			@Override
			public InputStream getResourceAsStream(final String filepath) throws IOException {
				reading.countDown();
				try {
					left.await(10, TimeUnit.SECONDS);
				}
				catch (final InterruptedException e) {
					throw new IOException(e);
				}
				after.incrementAndGet();
				return super.getResourceAsStream(filepath);
			}
		};
		final Warcraft3MapRuntimeObjectData.Loading loading = Warcraft3MapRuntimeObjectData.loadInSteps(data, true,
				null, null, GraphicsSet.CLASSIC);
		final FutureTask<Warcraft3MapRuntimeObjectData> ahead = loading.startAhead(1);
		assertTrue(reading.await(10, TimeUnit.SECONDS));
		loading.stop();
		left.countDown();
		assertThrows(ExecutionException.class, () -> ahead.get(10, TimeUnit.SECONDS));
		assertTrue(after.get() < 10, "it read " + after + " files more");
	}

	@Test
	void aFileTheGameMayNotStartWithoutStopsTheLoading() throws Exception {
		new BigObjectMap().write(this.folder);
		final IOException damage = new IOException("refused");
		final DataSource data = new FolderDataSource(this.folder) {
			@Override
			public InputStream getResourceAsStream(final String filepath) throws IOException {
				if (filepath.equals("war3map.w3a")) {
					throw damage;
				}
				return super.getResourceAsStream(filepath);
			}

			@Override
			public void leaveOut(final String filepath, final String without, final IOException failure)
					throws IOException {
				throw failure;
			}
		};
		final ExecutionException stopped = assertThrows(ExecutionException.class,
				() -> ahead(data).get(30, TimeUnit.SECONDS));
		assertSame(damage, stopped.getCause());
	}
}

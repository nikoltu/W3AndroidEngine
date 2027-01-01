package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;

/**
 * The header of the replay of a game that loads: what the game is started with is taken at once, the checksums, for
 * which the whole map file and the tables of the data are read, are made while the game loads.
 */
public final class ReplayHeaderAhead {
	private final CReplayHeader started;
	private final FutureTask<CReplayHeader> complete;
	private volatile boolean stopped;

	private ReplayHeaderAhead(final DataSource dataSource, final CReplayHeader started) {
		this.started = started;
		this.complete = new FutureTask<>(() -> {
			final long[] map = GameReplays.mapChecksum(dataSource, this.started.getMapPath(), () -> this.stopped);
			return this.started.withContents((int) map[0], map[1], GameReplays.dataChecksum(dataSource));
		});
	}

	/** @param started the header with everything but the checksums */
	public static ReplayHeaderAhead start(final DataSource dataSource, final CReplayHeader started) {
		final ReplayHeaderAhead ahead = new ReplayHeaderAhead(dataSource, started);
		final Thread thread = new Thread(ahead.complete, "replay-header");
		thread.setDaemon(true);
		thread.start();
		return ahead;
	}

	/** The game is not played: the thread ends with what it is reading. */
	public void stop() {
		this.stopped = true;
	}

	/** Waits for the checksums, where the game was loaded before them. */
	public CReplayHeader get() throws IOException {
		try {
			return this.complete.get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException(e);
		}
		catch (final ExecutionException e) {
			throw new IOException(e.getCause());
		}
	}
}

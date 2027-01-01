package com.etheller.warsmash;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.PerfIndicator;

/**
 * Asks the device, away from the game's threads, what may make the game slow (heat, the processor's speed, garbage
 * collections) and keeps the record of the game's slowness in a file, where the bug report finds it after any end.
 */
final class SlownessLog {
	private static final long SECOND = 1_000_000_000L;
	private static final long HEAT_NANOS = 10 * SECOND;
	private static final long WRITE_NANOS = 30 * SECOND;
	private static final File CPUS = new File("/sys/devices/system/cpu");

	private final File file;
	private final File cpus;
	private long heatAt;
	private long writtenAt;
	private long written;
	private boolean failed;

	SlownessLog(final File file) {
		this(file, CPUS);
	}

	SlownessLog(final File file, final File cpus) {
		this.file = file;
		this.cpus = cpus;
	}

	/** Called about once a second. */
	void look(final long now) {
		PerfStats.lookAtCollections(now);
		if ((this.heatAt == 0) || ((now - this.heatAt) >= HEAT_NANOS)) {
			this.heatAt = now;
			PerfStats.heat(now, PerfIndicator.temperatureC(), PerfIndicator.thermalStatus(), clockPercent(this.cpus));
		}
		if ((now - this.writtenAt) >= WRITE_NANOS) {
			this.writtenAt = now;
			write();
		}
	}

	synchronized void write() {
		final long pictures = PerfStats.recordedPictures();
		if (this.failed || (pictures == this.written)) {
			return;
		}
		final String text = PerfStats.slowness();
		if (text == null) {
			return;
		}
		try {
			AtomicFileWrite.write(this.file, text.getBytes(StandardCharsets.UTF_8));
			this.written = pictures;
		}
		catch (final IOException e) {
			this.failed = true;
			Log.warn("The record of the game's slowness cannot be kept: " + e);
		}
	}

	/** How fast the system lets the slowest held processor run, of its full speed; -1 when it does not tell. */
	static int clockPercent(final File cpus) {
		int least = -1;
		for (int i = 0; i < 32; i++) {
			final File folder = new File(cpus, "cpu" + i + "/cpufreq");
			final long most = number(new File(folder, "cpuinfo_max_freq"));
			final long allowed = number(new File(folder, "scaling_max_freq"));
			if ((most > 0) && (allowed > 0)) {
				final int percent = (int) Math.min(100, (allowed * 100) / most);
				least = least < 0 ? percent : Math.min(least, percent);
			}
		}
		return least;
	}

	private static long number(final File file) {
		if (!file.canRead()) {
			return -1;
		}
		try {
			return Long.parseLong(new String(Files.readAllBytes(file.toPath()), StandardCharsets.US_ASCII).trim());
		}
		catch (final IOException | NumberFormatException e) {
			return -1;
		}
	}
}

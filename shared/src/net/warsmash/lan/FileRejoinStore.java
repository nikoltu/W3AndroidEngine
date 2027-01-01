package net.warsmash.lan;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.warsmash.lan.transport.LanLog;
import net.warsmash.util.FileReplace;

/**
 * One small file per game in a folder, and one with the hosts games were seen at. Keys of games nobody came back to are dropped after a week, as is what an
 * interrupted write left of one.
 */
public final class FileRejoinStore implements RejoinStore {
	private static final long STALE_MS = 7L * 24 * 60 * 60 * 1000;
	/** The year 2020: a clock that shows less was not set. */
	private static final long CLOCK_SET = 1577836800000L;

	private static final String HOSTS = "hosts";

	private final File folder;

	public FileRejoinStore(final File folder) {
		this.folder = folder;
		final File[] old = folder.listFiles();
		if (old != null) {
			final long now = System.currentTimeMillis();
			for (final File f : old) {
				// written while the device's clock was not set, or was ahead: the week begins now
				if (f.getName().endsWith(".key") && (f.lastModified() < CLOCK_SET || f.lastModified() > now)) {
					f.setLastModified(now);
				}
				if (f.getName().endsWith(".key") && now - f.lastModified() > STALE_MS) {
					RejoinKey.delete(f);
				}
				else if (f.getName().endsWith(".tmp") && now - f.lastModified() > STALE_MS) {
					f.delete();
				}
			}
		}
	}

	private File fileOf(final long gameId) {
		return new File(this.folder, Long.toHexString(gameId) + ".key");
	}

	@Override
	public RejoinKey load(final long gameId) {
		final RejoinKey key = RejoinKey.load(fileOf(gameId));
		return key != null && key.gameId == gameId ? key : null;
	}

	@Override
	public void save(final RejoinKey key) {
		try {
			this.folder.mkdirs();
			key.save(fileOf(key.gameId));
		}
		catch (final IOException e) {
			LanLog.warn("cannot store the rejoin key", e);
		}
	}

	@Override
	public java.util.List<RejoinKey> all() {
		final java.util.List<RejoinKey> keys = new java.util.ArrayList<RejoinKey>();
		final File[] files = this.folder.listFiles();
		if (files != null) {
			for (final File f : files) {
				if (f.getName().endsWith(".key")) {
					final RejoinKey key = RejoinKey.load(f);
					if (key != null) {
						keys.add(key);
					}
				}
			}
		}
		return keys;
	}

	@Override
	public java.util.List<String> hosts() {
		final File file = new File(this.folder, HOSTS + ".txt");
		if (file.isFile()) {
			try {
				return Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
			}
			catch (final IOException e) {
				LanLog.warn("cannot read the hosts seen before", e);
			}
		}
		return new java.util.ArrayList<String>();
	}

	@Override
	public void saveHosts(final java.util.List<String> hosts) {
		// Two processes can store them at once, so the name is not shared.
		final File partial = new File(this.folder, HOSTS + "." + java.util.UUID.randomUUID() + ".tmp");
		try {
			this.folder.mkdirs();
			Files.write(partial.toPath(), hosts, StandardCharsets.UTF_8);
			FileReplace.replace(partial, new File(this.folder, HOSTS + ".txt"));
		}
		catch (final IOException e) {
			partial.delete();
			LanLog.warn("cannot store the hosts seen", e);
		}
	}

	@Override
	public void clear(final long gameId) {
		RejoinKey.delete(fileOf(gameId));
	}
}

package com.etheller.warsmash.lan;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanMessages.Desync;

/**
 * What this device's game is made of, value by value, kept in files when the games of the players differ. Two files of
 * one step tell which value is another one:
 * <ul>
 * <li>{@code dropped} is the game that is dropped here as it was last, and {@code again} the same step of the game that
 * is played instead, on the same device;</li>
 * <li>{@code later} is a step every device reaches after it heard of the difference.</li>
 * </ul>
 * One object for each session. The values are read between two steps of the game, the files are written on a thread of
 * their own.
 */
public final class LanStateDumps {
	/** In the application's own storage, as Gdx.files.local has it. */
	public static final String FOLDER = "Logs/lan-states";
	/** The files of that many differences are kept. */
	public static final int KEEP = 3;
	/** So many steps after the step that differs, by when every device has heard of it. */
	static final int LATER_STEPS = 2 * GameReplays.CHECKSUM_INTERVAL;
	/** A difference a returning player hears of so late has no step that others write down as well. */
	private static final int TOO_LATE_STEPS = 20 * GameReplays.CHECKSUM_INTERVAL;
	private static final int SLICES = 20;
	private static final int MOST_TOLD = 12;
	private static final int LONGEST_TOLD = 300;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
	private static final Pattern NAME = Pattern
			.compile("(state-\\d{8}-\\d{6}-[0-9a-f]{8}-\\d{8})-(dropped|again|later)-\\d+\\.txt\\.gz");

	private final File folder;
	/** What the files of the last difference begin with; null before the first. */
	private String name;
	private String about;
	private boolean mayBeDropped;
	private int againAt = -1;
	private int laterFrom = -1;
	private SimulationChecksum.Description later;
	private StringWriter laterText;
	private int laterStep;
	/** The file of the game that was dropped last, and the thread that writes one. */
	private File dropped;
	private Thread writer;

	public LanStateDumps(final File folder) {
		this.folder = folder;
	}

	/** The players' games differ. @param setup null when it is not known yet */
	public synchronized void onDesync(final Desync desync, final LanGameSetup setup, final int self) {
		final long gameId = setup == null ? 0 : setup.gameId;
		this.name = String.format(Locale.ROOT, "state-%s-%08x-%08d", TIME.format(Instant.now().atZone(ZoneId.systemDefault())),
				(int) gameId, desync.tick);
		this.about = LanDesyncReport.text(desync, setup, self);
		this.mayBeDropped = true;
		this.againAt = -1;
		this.laterFrom = desync.tick + LATER_STEPS;
		this.later = null;
	}

	/** The game is dropped to be played again from its first step. Between two steps. */
	public synchronized void onDropped(final CSimulation game) {
		if (!this.mayBeDropped || (game == null)) {
			return;
		}
		this.mayBeDropped = false;
		this.later = null;
		this.againAt = game.getGameTurnTick();
		this.dropped = whole("dropped", game, null);
	}

	/** After each step of the game. */
	public synchronized void afterStep(final CSimulation game) {
		if (((this.laterFrom < 0) && (this.againAt < 0)) || (game == null)) {
			return;
		}
		final int step = game.getGameTurnTick();
		if (step == this.againAt) {
			this.againAt = -1;
			whole("again", game, this.dropped);
		}
		if ((this.later == null) && (this.laterFrom >= 0) && (step >= this.laterFrom)) {
			if (step > (this.laterFrom + TOO_LATE_STEPS)) {
				this.laterFrom = -1;
				return;
			}
			this.laterText = new StringWriter();
			this.later = new SimulationChecksum.Description(this.laterText, SLICES);
			this.laterStep = step;
		}
		if ((this.later != null) && this.later.step(game)) {
			write("later", this.laterStep, this.laterText.toString(), null);
			this.later = null;
			this.laterText = null;
			this.laterFrom = -1;
		}
	}

	private File whole(final String what, final CSimulation game, final File other) {
		final StringWriter text = new StringWriter();
		new SimulationChecksum.Description(text, 1).step(game);
		return write(what, game.getGameTurnTick(), text.toString(), other);
	}

	/** @param other the file of the same step that the log is told the differences to, or null */
	private File write(final String what, final int step, final String text, final File other) {
		final String header = "# " + what + ", step " + step + "\n# " + this.about.replace("\n", "\n# ") + "\n";
		final File file = new File(this.folder, this.name + "-" + what + "-" + step + ".txt.gz");
		final Thread before = this.writer;
		this.writer = new Thread(() -> {
			if (before != null) {
				joined(before);
			}
			write(file, header, text);
			if ((other != null) && file.isFile() && other.isFile()) {
				tellDifferences(other, file, step);
			}
		}, "lan-state");
		this.writer.setDaemon(true);
		this.writer.setPriority(Thread.MIN_PRIORITY);
		this.writer.start();
		return file;
	}

	private static void joined(final Thread thread) {
		try {
			thread.join();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static void tellDifferences(final File dropped, final File again, final int step) {
		try {
			final List<String> differences = StateDumpDiff.compare(dropped, again);
			final StringBuilder text = new StringBuilder("LAN: the game that was dropped and the one played instead, at step ")
					.append(step).append(": ").append(differences.size()).append(" values differ");
			if (differences.isEmpty()) {
				text.append("; this device plays the same again, so the devices play differently");
			}
			for (int i = 0; (i < differences.size()) && (i < MOST_TOLD); i++) {
				final String difference = differences.get(i);
				text.append("\n  ").append(difference, 0, Math.min(difference.length(), LONGEST_TOLD));
			}
			Log.warn(text.toString());
		}
		catch (final IOException e) {
			Log.error("LAN: the states of the two games cannot be compared", e);
		}
	}

	private static void write(final File file, final String header, final String text) {
		final File folder = file.getParentFile();
		final File part = new File(folder, file.getName() + ".part");
		try {
			if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
				throw new IOException("cannot create " + folder);
			}
			try (Writer out = new OutputStreamWriter(new GZIPOutputStream(new FileOutputStream(part)),
					StandardCharsets.UTF_8)) {
				out.write(header);
				out.write(text);
			}
			if (!part.renameTo(file)) {
				throw new IOException("cannot name " + file);
			}
			deleteOld(folder);
			Log.info("LAN: the state of the game is kept in " + file.getName());
		}
		catch (final IOException | UncheckedIOException e) {
			part.delete();
			Log.error("LAN: the state of the game is not kept", e);
		}
	}

	private static void deleteOld(final File folder) {
		final TreeSet<String> differences = new TreeSet<String>(Collections.reverseOrder());
		for (final File file : kept(folder)) {
			differences.add(difference(file));
		}
		final List<String> newest = new ArrayList<String>(differences);
		for (final File file : kept(folder)) {
			if (newest.indexOf(difference(file)) >= KEEP) {
				file.delete();
			}
		}
	}

	private static String difference(final File file) {
		final Matcher name = NAME.matcher(file.getName());
		return name.matches() ? name.group(1) : "";
	}

	/** The files kept in the folder, of the newest difference first. */
	public static List<File> kept(final File folder) {
		final File[] files = folder.listFiles((dir, name) -> NAME.matcher(name).matches());
		if (files == null) {
			return Collections.emptyList();
		}
		Arrays.sort(files, Comparator.comparing(File::getName).reversed());
		return Arrays.asList(files);
	}
}

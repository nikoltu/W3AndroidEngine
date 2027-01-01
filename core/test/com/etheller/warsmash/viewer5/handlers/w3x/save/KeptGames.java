package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;

/**
 * Games of an earlier build in core/test-resources/kept-games, one of each {@link RandomWorld.Kind}: the commands given,
 * the checksum after each step, the state in words after a few, and a save of the middle of the game with what came after
 * it was loaded. A build that plays another game than the one that wrote them is seen here, and where it begins.
 */
final class KeptGames {
	static final Path FOLDER = Paths.get("test-resources", "kept-games");
	private static final int SEED = 4100;
	private static final int END = RandomGames.END;
	/** What is saved has spells, orders and timers in the middle. */
	private static final int SAVED_AFTER = 97;
	private static final int[] IN_WORDS = { 20, 60, 120, 180, END };

	/** The checksums of the steps and the rows of some of them, of a game or of what follows a save. */
	private static final class Course {
		private final int from;
		private final int[] checksums = new int[END + 1];
		private final byte[][] parts = new byte[END + 1][];
		private final List<List<String>> rows = new ArrayList<>();

		private Course(final int from) {
			this.from = from;
		}

		/** Plays the game to its end and writes down its course. */
		private static Course of(final ContinuedGame game) throws IOException {
			final Course course = new Course(game.game.getGameTurnTick());
			for (int step = course.from + 1; step <= END; step++) {
				game.playTo(step);
				course.checksums[step] = game.checksum();
				course.parts[step] = game.partSums();
				if (course.isInWords(step)) {
					course.rows.add(game.rows());
				}
			}
			return course;
		}

		private boolean isInWords(final int step) {
			return Arrays.binarySearch(IN_WORDS, step) >= 0;
		}

		private void write(final DataOutputStream out) throws IOException {
			out.writeInt(this.from);
			for (int step = this.from + 1; step <= END; step++) {
				out.writeInt(this.checksums[step]);
				out.writeByte(this.parts[step].length);
				out.write(this.parts[step]);
			}
			for (final List<String> rows : this.rows) {
				text(out, String.join("\n", rows));
			}
		}

		private static Course read(final DataInputStream in) throws IOException {
			final Course course = new Course(in.readInt());
			for (int step = course.from + 1; step <= END; step++) {
				course.checksums[step] = in.readInt();
				course.parts[step] = new byte[in.readByte()];
				in.readFully(course.parts[step]);
			}
			for (int step = course.from + 1; step <= END; step++) {
				if (course.isInWords(step)) {
					course.rows.add(Arrays.asList(text(in).split("\n")));
				}
			}
			return course;
		}

		/** Where the other goes another way, or nothing. */
		private String difference(final Course other) {
			int at = 0;
			for (int step = this.from + 1; step <= END; step++) {
				if (this.checksums[step] != other.checksums[step]) {
					at = step;
					break;
				}
			}
			if (at == 0) {
				return "";
			}
			final String first = " is another from step " + at + " on, first in" + parts(other, at);
			int kept = 0;
			for (int step = this.from + 1; step <= END; step++) {
				if (isInWords(step)) {
					final String rows = ContinuedGame.rowDifference(this.rows.get(kept), other.rows.get(kept));
					if ((step >= at) && !rows.isEmpty()) {
						return first + "; after step " + step + ":"
								+ rows.replace("\n  loaded: ", "\n  now:    ");
					}
					kept++;
				}
			}
			return first;
		}

		private String parts(final Course other, final int step) {
			final String[] names = SimulationChecksum.partNames();
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < Math.min(this.parts[step].length, other.parts[step].length); i++) {
				if (this.parts[step][i] != other.parts[step][i]) {
					text.append(' ').append(names[i]);
				}
			}
			return text.length() == 0 ? " what the players see" : text.toString();
		}
	}

	private List<CPlayerCommandLog.Entry> commands = new ArrayList<>();
	private Course course;
	private byte[] save;
	private Course afterSave;

	private KeptGames() {
	}

	private static void text(final DataOutputStream out, final String text) throws IOException {
		final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		out.writeInt(bytes.length);
		out.write(bytes);
	}

	private static String text(final DataInputStream in) throws IOException {
		final byte[] bytes = new byte[in.readInt()];
		in.readFully(bytes);
		return new String(bytes, StandardCharsets.UTF_8);
	}

	private static Path file(final RandomWorld.Kind kind) {
		return FOLDER.resolve(kind.name().toLowerCase(Locale.ROOT) + ".bin");
	}

	static KeptGames read(final RandomWorld.Kind kind) throws IOException {
		final KeptGames kept = new KeptGames();
		try (DataInputStream in = new DataInputStream(
				new InflaterInputStream(new ByteArrayInputStream(Files.readAllBytes(file(kind)))))) {
			for (int left = in.readInt(); left > 0; left--) {
				final int step = in.readInt();
				final int player = in.readInt();
				final byte[] command = new byte[in.readInt()];
				in.readFully(command);
				kept.commands.add(new CPlayerCommandLog.Entry(step, player, command));
			}
			kept.course = Course.read(in);
			kept.save = new byte[in.readInt()];
			in.readFully(kept.save);
			kept.afterSave = Course.read(in);
		}
		return kept;
	}

	private void write(final RandomWorld.Kind kind) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(
				new DeflaterOutputStream(bytes, new Deflater(Deflater.BEST_COMPRESSION)))) {
			out.writeInt(this.commands.size());
			for (final CPlayerCommandLog.Entry entry : this.commands) {
				out.writeInt(entry.getGameTurnTick());
				out.writeInt(entry.getPlayerIndex());
				final byte[] command = entry.getCommand();
				out.writeInt(command.length);
				out.write(command);
			}
			this.course.write(out);
			out.writeInt(this.save.length);
			out.write(this.save);
			this.afterSave.write(out);
		}
		Files.createDirectories(FOLDER);
		Files.write(file(kind), bytes.toByteArray());
	}

	private Course replayed(final RandomWorld.Kind kind) throws IOException {
		final ContinuedGame game = new ContinuedGame(new RandomWorld(kind, this.commands));
		try {
			return Course.of(game);
		}
		finally {
			game.close();
		}
	}

	private Course loaded(final RandomWorld.Kind kind) throws IOException {
		final ContinuedGame game = ContinuedGame.load(new RandomWorld(kind, this.commands), ContinuedGame.Saved
				.read(new DataInputStream(new ByteArrayInputStream(this.save))));
		try {
			return Course.of(game);
		}
		finally {
			game.close();
		}
	}

	/** What is no longer as it was kept, or nothing. */
	static String difference(final RandomWorld.Kind kind) throws IOException {
		final KeptGames kept = read(kind);
		final String replay = kept.course.difference(kept.replayed(kind));
		final String save = kept.afterSave.difference(kept.loaded(kind));
		return (replay.isEmpty() ? "" : "the replay" + replay + "\n") + (save.isEmpty() ? "" : "the save" + save);
	}

	/**
	 * Writes down how this build plays the same commands and goes on from the same save, which has to load still.
	 *
	 * @param anew whether the commands and the save are made anew too, for a kind of world that is another
	 */
	static void renew(final RandomWorld.Kind kind, final boolean anew) throws IOException {
		final KeptGames kept;
		if (anew || !Files.exists(file(kind))) {
			kept = new KeptGames();
			final RandomGames.Played played = RandomGames
					.play(new RandomWorld(kind, SEED + kind.ordinal(), RandomGames.LAST_PRESS));
			if (!played.fault.isEmpty()) {
				throw new IOException(kind + ": " + played.fault);
			}
			kept.commands = played.commands;
			final ContinuedGame game = new ContinuedGame(new RandomWorld(kind, kept.commands));
			game.playTo(SAVED_AFTER);
			final ByteArrayOutputStream save = new ByteArrayOutputStream();
			game.save().write(new DataOutputStream(save));
			kept.save = save.toByteArray();
			game.close();
		}
		else {
			kept = read(kind);
		}
		kept.course = kept.replayed(kind);
		kept.afterSave = kept.loaded(kind);
		kept.write(kind);
	}
}

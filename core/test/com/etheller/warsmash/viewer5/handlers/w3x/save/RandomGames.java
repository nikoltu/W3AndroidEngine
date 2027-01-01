package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Plays the games of {@link RandomWorld}: once with the books looked at after every step, and again from the commands
 * given, saved and loaded on the way, which has to be the same game. A game with a fault is cut down to the fewest
 * commands that still show it.
 */
final class RandomGames {
	/** The players press for that long; what they began then has time to end. */
	static final int LAST_PRESS = 180;
	static final int END = 240;
	/** Two games that are apart stay so, and a checksum costs more than a step. */
	static final int STEPS_TO_A_CHECKSUM = 4;
	private static final int SAVES = 3;
	private static final int MOST_TRIES = 250;
	/** Errors the game logs and survives come from one of these. */
	private static final String OURS = "com.etheller";

	/** One game: its commands, the state after each step, what the script saw, and the first fault or nothing. */
	static final class Played {
		List<CPlayerCommandLog.Entry> commands = new ArrayList<>();
		final int[] checksums = new int[END + 1];
		final List<List<String>> said = new ArrayList<>();
		int step;
		String fault = "";

		/** What the script heard in the last step. */
		String heard() {
			return this.said.isEmpty() ? "" : "\t\t" + this.said.get(this.said.size() - 1) + "\n";
		}

		/** What sort of fault it is, without the numbers of this one game. */
		String sort() {
			return this.fault.replaceAll(":(?s).*", "");
		}
	}

	private RandomGames() {
	}

	/** Hears the errors the game logs and goes on with. */
	private static final class Log extends PrintStream {
		private final List<String> errors;

		private Log(final List<String> errors) {
			super(new ByteArrayOutputStream(), true);
			this.errors = errors;
		}

		@Override
		public void println(final Object said) {
			if (said instanceof Throwable) {
				this.errors.add(describe((Throwable) said));
			}
		}

		@Override
		public void println(final String text) {
			if ((text != null) && (text.contains("failed") || text.startsWith("JASS "))) {
				this.errors.add("logged " + text.replaceAll(":(?s).*", ""));
			}
		}

		@Override
		public void write(final byte[] bytes, final int from, final int length) {
		}
	}

	private static String describe(final Throwable error) {
		final StringBuilder text = new StringBuilder("error " + error.getClass().getSimpleName());
		int shown = 0;
		for (final StackTraceElement at : error.getStackTrace()) {
			if (at.getClassName().startsWith(OURS) && (shown++ < 4)) {
				text.append(shown == 1 ? " " : " < ").append(at.getFileName()).append(' ').append(at.getLineNumber());
			}
		}
		return text.append(": ").append(error.getMessage()).toString();
	}

	interface Game {
		void play(List<String> errors) throws IOException;
	}

	static String listening(final Game game) {
		final PrintStream errorStream = System.err;
		final PrintStream scriptLog = JassLog.jassLogWriter;
		final List<String> errors = new ArrayList<>();
		System.setErr(new Log(errors));
		JassLog.jassLogWriter = System.err;
		try {
			game.play(errors);
		}
		catch (final Exception | StackOverflowError e) {
			errors.add(describe(e));
		}
		finally {
			System.setErr(errorStream);
			JassLog.jassLogWriter = scriptLog;
		}
		return errors.isEmpty() ? "" : errors.get(0);
	}

	static Played play(final RandomWorld world) {
		final Played played = new Played();
		final ContinuedGame[] made = new ContinuedGame[1];
		final String error = listening(errors -> {
			final ContinuedGame game = new ContinuedGame(world);
			made[0] = game;
			final GameBooks books = new GameBooks();
			for (int step = 1; (step <= END) && played.fault.isEmpty(); step++) {
				played.step = step;
				final int before = game.said.size();
				game.playTo(step);
				if ((step % STEPS_TO_A_CHECKSUM) == 0) {
					played.checksums[step] = game.checksum();
				}
				played.said.add(new ArrayList<>(game.said.subList(before, game.said.size())));
				played.fault = errors.isEmpty() ? books.faults(game) : errors.get(0);
			}
			if (played.fault.isEmpty()) {
				played.fault = books.leftOvers(game);
			}
		});
		if (played.fault.isEmpty()) {
			played.fault = error;
		}
		if (made[0] != null) {
			played.commands.addAll(made[0].game.getPlayerCommandLog().getEntries());
			listening(errors -> made[0].close());
		}
		return played;
	}

	/** The steps after which a game is saved and loaded; twice at once after a negative one. */
	static int[] saves(final int seed) {
		final Random random = new Random((seed + 77L) * 0x9E3779B97F4A7C15L);
		random.nextInt();
		final TreeSet<Integer> steps = new TreeSet<>();
		while (steps.size() < SAVES) {
			steps.add(2 + random.nextInt(LAST_PRESS));
		}
		final int[] saves = steps.stream().mapToInt(Integer::intValue).toArray();
		saves[random.nextInt(SAVES)] *= -1;
		return saves;
	}

	/** Plays the commands again, saved and loaded on the way, and says where it is another game than the first. */
	static String again(final RandomWorld.Kind kind, final Played first, final int... saves) {
		final String[] fault = { "" };
		final String error = listening(errors -> {
			final RandomWorld world = new RandomWorld(kind, first.commands);
			ContinuedGame game = new ContinuedGame(world);
			int next = 0;
			String saved = "never saved";
			for (int step = 1; (step < first.step) && fault[0].isEmpty(); step++) {
				final int before = game.said.size();
				game.playTo(step);
				final List<String> said = game.said.subList(before, game.said.size());
				if (((step % STEPS_TO_A_CHECKSUM) == 0) && (game.checksum() != first.checksums[step])) {
					fault[0] = (next == 0 ? "replay" : "loaded") + " another game: step " + step + ", " + saved
							+ otherRows(kind, first, step, game);
				}
				else if (!said.equals(first.said.get(step - 1))) {
					fault[0] = (next == 0 ? "replay" : "loaded") + " the script saw: step " + step + ", " + saved
							+ ContinuedGame.rowDifference(first.said.get(step - 1), said);
				}
				if ((next < saves.length) && (step == Math.abs(saves[next]))) {
					saved = "saved after step " + saves[next];
					ContinuedGame loaded = game.savedAndLoaded();
					game.close();
					if (saves[next] < 0) {
						game = loaded;
						loaded = game.savedAndLoaded();
						game.close();
					}
					game = loaded;
					next++;
				}
			}
			game.close();
		});
		return fault[0].isEmpty() && !error.isEmpty() ? "again " + error : fault[0];
	}

	private static String otherRows(final RandomWorld.Kind kind, final Played first, final int step,
			final ContinuedGame other) throws IOException {
		final List<String> rows = other.rows();
		final ContinuedGame whole = new ContinuedGame(new RandomWorld(kind, first.commands));
		whole.playTo(step);
		final String text = ContinuedGame.rowDifference(whole.rows(), rows);
		whole.close();
		return text.length() > 1500 ? text.substring(0, 1500) : text;
	}

	/** The fault of the game of these commands: of the first playing, or of the one that is saved. */
	static Played playBoth(final RandomWorld.Kind kind, final List<CPlayerCommandLog.Entry> commands,
			final int... saves) {
		final Played played = play(new RandomWorld(kind, commands));
		played.commands = commands;
		if (played.fault.isEmpty()) {
			played.fault = again(kind, played, saves);
		}
		return played;
	}

	/** Leaves out commands as long as the game still has what is asked for. */
	static List<CPlayerCommandLog.Entry> cutDown(final List<CPlayerCommandLog.Entry> commands,
			final Predicate<List<CPlayerCommandLog.Entry>> hasFault) {
		List<CPlayerCommandLog.Entry> left = new ArrayList<>(commands);
		int tries = 0;
		for (int size = Math.max(1, left.size() / 2); (size > 0) && (tries < MOST_TRIES); size = size == 1 ? 0 : size / 2) {
			boolean smaller = true;
			while (smaller && (tries < MOST_TRIES)) {
				smaller = false;
				for (int from = left.size() - size; (from > -size) && (tries < MOST_TRIES); from -= size) {
					final List<CPlayerCommandLog.Entry> fewer = new ArrayList<>(left);
					fewer.subList(Math.max(0, from), Math.min(fewer.size(), from + size)).clear();
					tries++;
					if ((fewer.size() < left.size()) && hasFault.test(fewer)) {
						left = fewer;
						smaller = size == 1;
						from = Math.min(from, left.size());
					}
				}
			}
		}
		return left;
	}

	/** The commands of a line that {@link #asLines} wrote. */
	static List<CPlayerCommandLog.Entry> commands(final int step, final int player,
			final Consumer<CPlayerUnitOrderListener> command) {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		command.accept(encoder);
		return List.of(new CPlayerCommandLog.Entry(step, player, encoder.take()));
	}

	/** A line of a test for each command. */
	static String asLines(final List<CPlayerCommandLog.Entry> commands) {
		final StringBuilder text = new StringBuilder();
		for (final CPlayerCommandLog.Entry entry : commands) {
			final CPlayerUnitOrderListener writer = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
					RandomGames.class.getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
					(proxy, method, args) -> {
						final StringJoiner values = new StringJoiner(", ");
						for (final Object value : args == null ? new Object[0] : args) {
							values.add(value instanceof String ? "\"" + value + "\""
									: value instanceof Float ? value + "f"
											: value instanceof int[] ? "ints" + Arrays.toString((int[]) value) : value.toString());
						}
						text.append("\t\tat(").append(entry.getGameTurnTick()).append(", ").append(entry.getPlayerIndex())
								.append(", to -> to.").append(method.getName()).append('(').append(values).append("));\n");
						return null;
					});
			CPlayerCommandCodec.decode(entry.getCommand(), writer);
		}
		return text.toString();
	}

	/** The kinds of worlds a search plays: all, or those the property names. */
	private static List<RandomWorld.Kind> searched() {
		final String names = System.getProperty("warsmash.randomGamesOf", "0");
		final List<RandomWorld.Kind> kinds = new ArrayList<>(Arrays.asList(RandomWorld.Kind.values()));
		if (!names.equals("0")) {
			kinds.removeIf(kind -> !Arrays.asList(names.split(",")).contains(kind.name()));
		}
		return kinds;
	}

	/** Plays games of new numbers, and reports each sort of fault once a world, cut down. Returns the report. */
	static String search(final int firstSeed, final int games, final PrintStream to) {
		final Map<String, Integer> found = new HashMap<>();
		final StringBuilder report = new StringBuilder();
		final List<RandomWorld.Kind> kinds = searched();
		final int[] played = new int[RandomWorld.Kind.values().length];
		final int[] faulty = new int[played.length];
		for (int i = 0; i < games; i++) {
			final int seed = firstSeed + i;
			final RandomWorld.Kind kind = kinds.get(i % kinds.size());
			played[kind.ordinal()]++;
			final Played first = play(new RandomWorld(kind, seed, LAST_PRESS));
			final int[] saves = saves(seed);
			final String fault;
			if (first.fault.isEmpty()) {
				first.step++;
				first.fault = again(kind, first, saves);
			}
			if (first.fault.isEmpty() && (kind == RandomWorld.Kind.LUA)) {
				first.fault = again(RandomWorld.Kind.LISTENER, first).replaceAll("^replay", "in JASS");
			}
			fault = first.fault;
			if (fault.isEmpty()) {
				continue;
			}
			faulty[kind.ordinal()]++;
			if (found.merge(kind + " " + first.sort(), 1, Integer::sum) > 1) {
				continue;
			}
			to.println("seed " + seed + " " + kind + ", step " + first.step + ", " + first.commands.size() + " commands: "
					+ fault);
			final String sort = first.sort();
			final Played[] last = { first };
			final List<CPlayerCommandLog.Entry> few = cutDown(first.commands, commands -> {
				final Played one = playBoth(kind, commands, saves);
				if (one.sort().equals(sort)) {
					last[0] = one;
					return true;
				}
				return false;
			});
			final String text = kind + " seed " + seed + ", saves " + Arrays.toString(saves) + ", step " + last[0].step + ": "
					+ last[0].fault + "\n" + asLines(few)
					+ last[0].heard();
			to.println(text);
			to.flush();
			report.append(text);
		}
		for (final RandomWorld.Kind kind : kinds) {
			to.println(kind + ": " + played[kind.ordinal()] + " games, " + faulty[kind.ordinal()] + " with a fault");
		}
		to.println(found);
		to.flush();
		return report.toString();
	}

	static PrintStream file(final String name) throws IOException {
		return new PrintStream(name, StandardCharsets.UTF_8);
	}
}

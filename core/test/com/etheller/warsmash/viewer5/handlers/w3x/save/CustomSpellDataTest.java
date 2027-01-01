package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Every ability the engine knows with the changes map makers make to its row, one unit for each: cast twice, with its
 * caster killed after ten seconds. Nothing throws or runs on without end, no step makes more missiles or units than the
 * data ask for, and ten seconds later no more is left on the units around it and in the game than of the unchanged one.
 * A few abilities are played; the environment variable BEHAVIOR_CASES=all plays them all, ODD_ONLY those that match it.
 */
class CustomSpellDataTest {
	private static final int LEARNED = 3;
	private static final int ORDERED = 5;
	private static final int ORDERED_AGAIN = 100;
	private static final int KILLED = 200;
	private static final int END = 400;
	private static final int SLOTS = 12;
	private static final String STRICT = "warsmash.abilityBuilderStrict";
	private static final long LONGEST_GAME = 120_000;
	private static final long LONGEST_STEP = 3_000_000_000L;
	/** The most a cast makes at once when no number of its data is a thousand, and when one is. */
	private static final int MOST = 100;
	private static final int MOST_OF_A_THOUSAND = 1100;

	private static final String UNCHANGED = "plain";
	private static final String LEFT = "left: ";
	/** Reach over the whole map, so that they are played alone. */
	private static final List<String> FAR = Arrays.asList("Area=99999", "all=0", "all=-1");
	private static final List<String> CHANGES = Arrays.asList("Dur,HeroDur=0", "Dur,HeroDur=0.01", "Dur,HeroDur=-1",
			"Dur,HeroDur=9999", "Dur=_", "HeroDur=_", "Area=0", "Rng=0", "Rng=99999", "Cool=0", "Cost=0", "Cost=5000",
			"BuffID=", "EfctID=", "Missileart,Missilespeed=", "UnitID=", "BuffID=zzzz", "EfctID=zzzz", "UnitID=zzzz",
			"targs=", "levels=20", "levels=100");
	/**
	 * What still goes on at the end as the changed number is a time or a count of waves. A buff of the behaviour files with
	 * a time of 0 has no end at all, see ABGenericTimedBuff.
	 */
	private static final List<String> GOES_ON = Arrays.asList("AHsw DataC=1000", "Atsp DataA=1000", "AHfs DataB=1000",
			"AOre DataA=1000", "Asta Dur,HeroDur=-1", "AUfu DataA=0", "AUfu DataA=1000", "Asta DataA=1000", "AImo DataB=1000", "AImo DataC=1000",
			"ANhs DataF=1000", "Aapl DataA=1000", "ANin DataC=1000", "AUim DataD=0", "AUim DataD=1000",
			"AEmb DataC=1000", "AHcl DataC=1000", "AHcl DataF=1000", "ACrn DataA=1000", "AUin DataC=1000", "AHpb DataC=1000",
			"ANvc DataC=1000", "AUfa DataA=0", "AUfa DataA=1000", "AUsl DataA=0", "AUsl DataA=1000", "Abof DataB=1000",
			"Alit DataA=1000", "AUfa up=0", "AUfa up=1", "AUfa up=4", "AUfa up=8", "AUfu up=0", "AUfu up=1", "AUfu up=4",
			"AUfu up=8");
	/** A script sets the level of the spell so many steps after each of its two orders: before its effect, in it and after it. */
	private static final List<String> LEVELS_IN_THE_MIDDLE = Arrays.asList("up=0", "up=1", "up=4", "up=8", "up=20", "up=45",
			"down=0", "down=1", "down=4", "down=8", "down=20", "down=45");
	private static final int TOP_LEVEL = 3;
	private static final String[] NUMBERS = { "0", "1", "-5", "1000" };

	/** The changes of the row, those of its numbers by what the row has. */
	private static List<List<String>> games(final String id) {
		final List<String> changes = new ArrayList<>(CHANGES);
		for (final String line : Told.row(id).split("\n")) {
			if (line.matches("Data[A-I]1=-?[0-9.]+")) {
				for (final String number : NUMBERS) {
					if (!line.endsWith("=" + number)) {
						changes.add(line.substring(0, 5) + "=" + number);
					}
				}
			}
		}
		final List<List<String>> games = new ArrayList<>();
		for (int i = 0; i < changes.size(); i += SLOTS - 1) {
			final List<String> game = new ArrayList<>(Arrays.asList(UNCHANGED));
			game.addAll(changes.subList(i, Math.min(changes.size(), i + SLOTS - 1)));
			games.add(game);
		}
		for (final String far : FAR) {
			games.add(new ArrayList<>(Arrays.asList(far)));
		}
		return games;
	}

	static class Told extends OddAbilityDataTest.Told {
		private final List<String> changes;

		Told(final String id, final List<String> changes) {
			super(id, "", changes);
			this.changes = changes;
		}

		static String row(final String id) {
			return OddAbilityDataTest.Told.row(id);
		}

		@Override
		void change(final Map<String, String> made, final String change) {
			if (change.equals(UNCHANGED)) {
				return;
			}
			if (LEVELS_IN_THE_MIDDLE.contains(change)) {
				made.put("levels", String.valueOf(TOP_LEVEL));
				for (final Map.Entry<String, String> field : new ArrayList<>(made.entrySet())) {
					if (field.getKey().matches("[A-Za-z]+1")) {
						final String name = field.getKey().substring(0, field.getKey().length() - 1);
						for (int level = 2; level <= TOP_LEVEL; level++) {
							final String value = field.getValue();
							made.put(name + level, name.matches("Data[A-I]|Dur|HeroDur|Area|Cool") && value.matches("[0-9.]+")
									? String.valueOf(Float.parseFloat(value) * level).replaceAll("\\.0$", "")
									: name.equals("BuffID") && !value.isEmpty() ? "B" + level + value.substring(2) : value);
						}
					}
				}
				return;
			}
			final String value = change.substring(change.indexOf('=') + 1);
			if (change.startsWith("levels=")) {
				// Values for the first three only; the last goes for the others, as CollapsedObjectData has it for a map's abilities.
				made.put("levels", value);
				for (final Map.Entry<String, String> field : new ArrayList<>(made.entrySet())) {
					if (field.getKey().matches("[A-Za-z]+1")) {
						final String name = field.getKey().substring(0, field.getKey().length() - 1);
						for (int level = 2; level <= Integer.parseInt(value); level++) {
							made.put(name + level, field.getValue());
						}
					}
				}
				return;
			}
			if (change.startsWith("all=")) {
				made.replaceAll((field, is) -> field.matches("(Data[A-I]|Dur|HeroDur|Area|Rng|Cool|Cost)1") && is.matches("-?[0-9.]+")
						? value : is);
				return;
			}
			for (final String field : change.substring(0, change.indexOf('=')).split(",")) {
				final String name = field.startsWith("Missile") ? field : field + "1";
				if (value.equals("_")) {
					made.remove(name);
				}
				else {
					made.put(name, value);
				}
			}
		}

		@Override
		String order(final ContinuedGame game, final CUnit carrier, final CAbility ability, final int order, final int i,
				final CWidget[] targets) {
			return BuiltInSpells.orderAt(game, carrier, ability, order, x(i) + 100, y(i), targets);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step <= LEARNED) {
				super.before(step, game);
			}
			for (int i = 0; i < this.changes.size(); i++) {
				final String change = this.changes.get(i);
				if (LEVELS_IN_THE_MIDDLE.contains(change)) {
					final int after = Integer.parseInt(change.substring(change.indexOf('=') + 1));
					final boolean middle = (step == (ORDERED + 1 + after)) || (step == (ORDERED_AGAIN + 1 + after));
					if (middle || (step == (LEARNED + 1)) || (step == (ORDERED_AGAIN - 1))) {
						final CUnit carrier = carrier(game, i);
						if ((carrier != null) && !carrier.isDead()) {
							call(game, "Level", carrier, alias(i), change.startsWith("up") == middle ? TOP_LEVEL : 1);
						}
					}
				}
			}
			for (int i = 0; i < this.changes.size(); i++) {
				if ((step != LEARNED + 1) && (step != ORDERED) && (step != ORDERED_AGAIN) && (step != KILLED)) {
					return;
				}
				final CUnit carrier = carrier(game, i);
				if ((carrier == null) || carrier.isDead()) {
					continue;
				}
				if ((step == (LEARNED + 1)) && this.changes.get(i).startsWith("levels=")) {
					call(game, "Level", carrier, alias(i), Integer.parseInt(this.changes.get(i).substring(7)));
				}
				if ((step == ORDERED) || (step == ORDERED_AGAIN)) {
					cast(game, carrier, i);
				}
				if (step == KILLED) {
					carrier.kill(game.game);
				}
			}
		}
	}

	static int size(final ContinuedGame game, final String list) {
		return ((Collection<?>) TestObjects.get(game.game, list)).size();
	}

	static Map<String, Integer> timers(final ContinuedGame game) {
		final Map<String, Integer> timers = new TreeMap<>();
		final Object queue = TestObjects.get(game.game, "timerQueue");
		for (final Object timer : (Object[]) TestObjects.get(queue, "heap")) {
			if (timer instanceof CTimer) {
				timers.merge(timer.getClass().getName().replaceFirst(".*\\.", ""), 1, Integer::sum);
			}
		}
		return timers;
	}

	/** What each change does wrong, by the change. */
	private static Map<String, String> playedHere(final String id, final List<String> changes, final Set<String> usual)
			throws IOException {
		final Map<String, String> wrong = new TreeMap<>();
		final ContinuedGame game = new ContinuedGame(new Told(id, changes));
		final String all = changes.toString();
		int step = 0;
		try {
			final Map<Integer, List<CUnit>> around = new HashMap<>();
			final Map<CUnit, Map<String, String>> before = new HashMap<>();
			Map<String, Integer> timersBefore = null;
			int units = 0;
			for (step = 1; step <= END; step++) {
				final long start = System.nanoTime();
				final int missiles = size(game, "projectiles");
				game.playTo(step);
				if ((System.nanoTime() - start) > LONGEST_STEP) {
					wrong.put(all, "a step takes " + ((System.nanoTime() - start) / 1_000_000_000L) + " s");
					return wrong;
				}
				final int now = game.game.getUnitsIncludingNew().size();
				final int made = Math.max(now - units, size(game, "projectiles") + size(game, "newProjectiles") - missiles);
				final int most = all.contains("=1000") ? MOST_OF_A_THOUSAND : MOST;
				if ((step > 1) && (made > most)) {
					wrong.put(all, made + " missiles or units in one step");
					return wrong;
				}
				units = now;
				if (step == 2) {
					timersBefore = timers(game);
					for (int i = 0; i < changes.size(); i++) {
						final List<CUnit> slot = new ArrayList<>(Arrays.asList(Told.unit(game, BehaviorSpells.PLAIN, 1, i),
								Told.unit(game, BehaviorSpells.PLAIN, 0, i)));
						around.put(i, slot);
						for (final CUnit unit : slot) {
							before.put(unit, BehaviorSpells.state(unit));
						}
					}
				}
			}
			for (int i = 0; i < changes.size(); i++) {
				final Set<String> left = new TreeSet<>();
				for (final CUnit unit : around.get(i)) {
					if (unit.isDead() || unit.isRemovedFromGame()) {
						continue;
					}
					final String whose = around.get(i).indexOf(unit) == 0 ? "enemy " : "friend ";
					for (final Map.Entry<String, String> entry : BehaviorSpells.state(unit).entrySet()) {
						final String was = before.get(unit).get(entry.getKey());
						if (!entry.getValue().equals(was)) {
							left.add(whose + entry.getKey());
							if (!usual.contains(whose + entry.getKey()) && !changes.get(i).equals(UNCHANGED)
			) {
								wrong.merge(changes.get(i), LEFT + whose + entry.getKey() + " " + was + " -> " + entry.getValue(),
										(one, other) -> one + "; " + other);
							}
						}
					}
				}
				if (changes.get(i).equals(UNCHANGED)) {
					usual.addAll(left);
				}
			}
			if ((size(game, "projectiles") > 0) && usual.add("missiles " + changes)) {
				wrong.merge(all, LEFT + size(game, "projectiles") + " missiles: "
						+ ((Collection<?>) TestObjects.get(game.game, "projectiles")).iterator().next().getClass().getSimpleName(),
						(one, other) -> one + "; " + other);
			}
			final Map<String, Integer> timers = timers(game);
			for (final Map.Entry<String, Integer> timer : timers.entrySet()) {
				if (timer.getValue() > timersBefore.getOrDefault(timer.getKey(), 0)) {
					wrong.merge(all, LEFT + "timer " + timer.getKey(), (one, other) -> one + "; " + other);
				}
			}
			return wrong;
		}
		catch (final RuntimeException | StackOverflowError | OutOfMemoryError exc) {
			wrong.put(all, "step " + step + " " + OddAbilityDataTest.stack(exc));
			return wrong;
		}
		finally {
			game.close();
		}
	}

	/** One without end is stopped where it is. */
	@SuppressWarnings({ "deprecation", "removal" })
	private static Map<String, String> played(final String id, final List<String> changes, final Set<String> usual) {
		final Map<String, String> wrong = new TreeMap<>();
		final Thread game = new Thread(null, () -> {
			try {
				wrong.putAll(playedHere(id, changes, usual));
			}
			catch (final IOException | RuntimeException exc) {
				wrong.put(changes.toString(), OddAbilityDataTest.stack(exc));
			}
			catch (final ThreadDeath stopped) {
				// told below
			}
		}, "game", 1 << 22);
		game.setDaemon(true);
		game.start();
		try {
			game.join(LONGEST_GAME);
			if (game.isAlive()) {
				final Throwable where = new Throwable("endless");
				where.setStackTrace(game.getStackTrace());
				game.stop();
				game.join(5000);
				wrong.put(changes.toString(), OddAbilityDataTest.stack(where));
			}
		}
		catch (final InterruptedException exc) {
			throw new IllegalStateException(exc);
		}
		return wrong;
	}

	private static boolean goesOn(final String id, final String change) {
		return change.equals(UNCHANGED) || change.equals("Dur,HeroDur=9999") || GOES_ON.contains(id + " " + change)
				|| (BehaviorSpells.KINDS.containsKey(id) && Arrays.asList("Dur,HeroDur=0", "Dur=_", "all=0").contains(change));
	}

	/** Every fault of the ability; of a game that breaks off or leaves something, the changes are played one by one. */
	private static Map<String, String> faults(final String id, final List<List<String>> games) {
		final Set<String> usual = new TreeSet<>();
		final Map<String, String> faults = new TreeMap<>();
		final Map<String, String> plain = played(id, new ArrayList<>(Arrays.asList(UNCHANGED)), usual);
		final String usualFault = plain.toString().replaceAll("\\d+", "#");
		if (!plain.isEmpty() && !plain.values().iterator().next().startsWith(LEFT)) {
			faults.put(UNCHANGED, plain.values().iterator().next());
		}
		for (final List<String> changes : games) {
			final Map<String, String> wrong = played(id, changes, usual);
			final boolean whole = wrong.containsKey(changes.toString());
			if (!wrong.isEmpty()) {
				for (final String change : changes) {
					if (!change.equals(UNCHANGED) && (whole || wrong.containsKey(change))) {
						final Map<String, String> alone = played(id, new ArrayList<>(Arrays.asList(change)), usual);
						alone.forEach((which, fault) -> {
							if (!(fault.startsWith(LEFT) && goesOn(id, change)) && !usualFault.contains(fault.replaceAll("\\d+", "#"))) {
								faults.put(change, fault);
							}
						});
					}
				}
			}
		}
		return faults;
	}

	static List<String> ids() throws IOException {
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.KINDS.keySet());
		return ids;
	}

	/** Those whose data once broke it and one or two of each family, or all of them. */
	private static final String USUAL = "Asta|ANvc|ANdp|AHhb|AHwe|AHbz|AHfs|AHtb|AOcl|AOeq|ANcs|ANhs|AEim|AUds|Ablo|Aply|AIrt|AIfs|AImo|AEsh";

	@Test
	void noChangeOfARowBreaksTheGameOrLeavesAnythingBehind() throws IOException {
		assertNoFaults(CustomSpellDataTest::games);
	}

	@Test
	void aLevelSetInTheMiddleOfASpellLeavesNothingBehind() throws IOException {
		assertNoFaults(id -> Arrays.asList(LEVELS_IN_THE_MIDDLE));
	}

	private static void assertNoFaults(final Function<String, List<List<String>>> games) throws IOException {
		final String before = System.setProperty(STRICT, "true");
		final StringBuilder text = new StringBuilder();
		try {
			final String only = System.getenv("ODD_ONLY");
			for (final String id : ids()) {
				if ("all".equals(System.getenv("BEHAVIOR_CASES")) || id.matches(only != null ? only : USUAL)) {
					faults(id, games.apply(id)).forEach((change, fault) -> text.append(id).append(' ').append(change).append(": ").append(fault).append('\n'));
				}
			}
		}
		finally {
			if (before == null) {
				System.clearProperty(STRICT);
			}
			else {
				System.setProperty(STRICT, before);
			}
		}
		assertEquals("", text.toString());
	}

	/** The part of the table with that remainder, each fault as it is found. */
	public static void main(final String[] args) throws IOException {
		System.setProperty(STRICT, "true");
		int turn = 0;
		for (final String id : ids()) {
			if (((turn++ % Integer.parseInt(args[0])) == Integer.parseInt(args[1])) && id.matches(args[2])) {
				faults(id, games(id)).forEach((change, fault) -> System.out.println("ODD\t" + id + "\t" + change + "\t" + fault.replace('\n', ' ')));
				System.out.println("DONE\t" + id);
			}
		}
		System.exit(0);
	}
}

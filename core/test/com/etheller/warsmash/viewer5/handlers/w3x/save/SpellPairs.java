package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.EveryAbilityWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Two spells on one target in one step, each a made-up row of a kind the engine knows; one that is no spell to cast is
 * carried by the target until step 100. When both have ended nothing may be left of them that neither leaves when it is alone.
 */
final class SpellPairs {
	private static final int ORDERED = 5;
	/** A prime: with it every number below the count of pairs comes once. */
	private static final long STRIDE = 1_000_003;
	private static final int TAKEN = 100;
	private static final int END = 170;
	/** What takes longer than that for the two together than alone does not end. */
	private static final int LATE_END = 700;
	private static final Set<String> UNIT_IN_DATA = Set.of("ANrc", "ANsy", "Acoa", "Acoh", "Acoi", "Adec", "Amil", "AEme",
			"ANcr", "ANrg", "Aave", "Abrf", "Abur", "Acpf", "Aetf", "Arav", "Astn");
	/** They belong to a mine or to a shop, which the units here are not. */
	private static final Set<String> LEFT_OUT = Set.of("Abgm", "Aegm", "Agld", "Aneu", "Asud", "Asid", "Apit", "Ane2",
			// what it takes apart stands still, for the rest of the game with these numbers
			"Auns");

	/** On what a spell is cast. */
	enum On {
		ENEMY, FRIEND, POINT, NOTHING, TREE, STRUCTURE, CORPSE, CARRIED
	}

	/** The two casters stand beside the target; one of them does nothing when its spell is missing. */
	static final class Meeting extends ContinuedGame.Story {
		private final String[] codes;
		private final On[] on;
		/** Two that are carried meet where those that carry them strike each other. */
		private final boolean fights;
		private final CUnit[] placed = new CUnit[PLACED.length];

		Meeting(final String first, final On firstOn, final String second, final On secondOn,
				final boolean fights) {
			this.fights = fights;
			this.codes = new String[] { first, second };
			this.on = new On[] { firstOn, secondOn };
		}

		private String carried(final int number) {
			return (this.codes[number] != null) && (this.on[number] != On.CARRIED) ? "\nabilList=" + this.codes[number] : "";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "\n" + (this.fights ? OldSaveWorld.FIGHTER : OldSaveWorld.FIGHTER.replace("weapsOn=1", "weapsOn=0"))
					+ "\nacquire=0\nHP=3000\nmanaN=500\nmana0=500\nregenMana=0\nregenHP=0\nfused=0\nMissileHoming=1\n";
			final StringBuilder carried = new StringBuilder();
			for (int i = 0; i < 2; i++) {
				if ((this.codes[i] != null) && (this.on[i] == On.CARRIED)) {
					carried.append(carried.length() == 0 ? "\nabilList=" : ",").append(this.codes[i]);
				}
			}
			return "[x001]" + unit + "[x002]" + unit + carried + "\n[x003]" + unit + carried(0) + "\n[x004]" + unit + carried(1)
					+ "\n[x0b1]" + unit + "isbldg=1\ncollision=72\ntargType=structure\npathTex=own4\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=500\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String abilities() {
			final String first = this.codes[0] == null ? "" : row(this.codes[0]);
			return first + ((this.codes[1] == null) || this.codes[1].equals(this.codes[0]) ? "" : row(this.codes[1]));
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1700, 1300, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < PLACED.length; i++) {
					this.placed[i] = game.place(PLACED[i], OWNERS[i], PLACES[i][0], PLACES[i][1]);
				}
				this.placed[CORPSE].kill(game.game);
			}
			if (this.fights && ((step == ORDERED) || (step == TAKEN))) {
				for (int i = 2; i <= 3; i++) {
					// Of the game played now, which may have come back from a save.
					final CUnit one = game.game.getUnit(this.placed[i].getHandleId());
					final CUnit other = game.game.getUnit(this.placed[5 - i].getHandleId());
					if ((one != null) && (other != null)) {
						one.order(game.game, step == ORDERED ? OrderIds.attack : OrderIds.stop, step == ORDERED ? other : null);
					}
				}
			}
			if (step == TAKEN) {
				for (final CUnit unit : game.game.getUnits()) {
					for (int i = 0; i < 2; i++) {
						if ((this.codes[i] != null) && (this.on[i] == On.CARRIED)) {
							take(game, unit, War3ID.fromString(this.codes[i]));
						}
					}
				}
			}
			if (step == ORDERED) {
				for (int i = 0; i < 2; i++) {
					if ((this.codes[i] != null) && (this.on[i] != On.CARRIED)) {
						order(game, i);
					}
				}
			}
		}

		private static void take(final ContinuedGame game, final CUnit unit, final War3ID code) {
			for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
				if (code.equals(ability.getAlias()) && !(ability instanceof CBuff)) {
					unit.remove(game.game, ability);
				}
			}
		}

		private void order(final ContinuedGame game, final int number) {
			final CUnit caster = this.placed[number];
			final CAbility ability = caster.getAbilityByRawcode(War3ID.fromString(this.codes[number]));
			if (!(ability instanceof SingleOrderAbility)) {
				return;
			}
			final int order = ((SingleOrderAbility) ability).getBaseOrderId();
			final CWidget target = target(game, this.on[number], this.placed);
			if (target != null) {
				game.command(0, to -> to.issueTargetOrder(caster.getHandleId(), ability.getHandleId(), order,
						target.getHandleId(), false));
			}
			else if (this.on[number] == On.POINT) {
				game.command(0,
						to -> to.issuePointOrder(caster.getHandleId(), ability.getHandleId(), order, 1650, 1500, false));
			}
			else {
				game.command(0, to -> to.issueImmediateOrder(caster.getHandleId(), ability.getHandleId(), order, false));
			}
		}
	}

	/** The two casters, the enemy and the friend that carry what is no spell to cast, a building and one that dies at once. */
	private static final String[] PLACED = { "x003", "x004", "x002", "x002", "x0b1", "x001" };
	private static final int[] OWNERS = { 0, 0, 1, 0, 1, 1 };
	private static final int[][] PLACES = { { 1400, 1450 }, { 1400, 1550 }, { 1650, 1500 }, { 1650, 1600 }, { 1700, 1800 },
			{ 1550, 1700 } };
	private static final int CORPSE = 5;

	/** What a game came to: what threw, the state after each step, and what the units and the game have at the end. */
	private static final class Outcome {
		private String error = "";
		private final int[] checksums = new int[LATE_END + 1];
		private final Map<String, Object> left = new TreeMap<>();
	}

	private final Map<String, Outcome> alone = new HashMap<>();
	private int firstHandle;
	private final Map<String, On[]> known = new HashMap<>();

	private static CWidget target(final ContinuedGame game, final On on, final CUnit[] placed) {
		switch (on) {
		case ENEMY:
			return placed[2];
		case FRIEND:
			return placed[3];
		case TREE:
			return game.game.getDestructables().get(0);
		case STRUCTURE:
			return placed[4];
		case CORPSE:
			return placed[CORPSE];
		default:
			return null;
		}
	}

	private static String row(final String code) {
		final StringBuilder row = new StringBuilder("[" + code + "]\ncode=" + code + "\nlevels=1\nRng1=600\nArea1=300\nDur1=1.5"
				+ "\nHeroDur1=1.5\nCost1=1\nCool1=1\ntargs1=\nBuffID1=B" + code.substring(1) + "\nEfctID1=X" + code.substring(1)
				+ "\nUnitID1=x001\nMissilespeed=600\nMissileHoming=1\n");
		for (char field = 'A'; field <= 'I'; field++) {
			row.append("Data").append(field).append("1=").append(UNIT_IN_DATA.contains(code) ? "x001" : "1").append('\n');
		}
		return row.toString();
	}

	/** The kinds of abilities the engine knows. */
	static List<String> codes() throws IOException {
		final TreeSet<String> codes = EveryAbilityWorld.codes();
		codes.removeAll(LEFT_OUT);
		return new ArrayList<>(codes);
	}

	/** On what the spell can be cast; nothing of it means that it is carried. */
	private On[] targets(final String code) {
		return this.known.computeIfAbsent(code, unknown -> {
			final List<On> can = new ArrayList<>();
			RandomGames.listening(errors -> {
				final Meeting meeting = new Meeting(code, On.NOTHING, null, null, false);
				final ContinuedGame game = new ContinuedGame(meeting);
				game.playTo(3);
				final CUnit caster = meeting.placed[0];
				final CAbility ability = caster.getAbilityByRawcode(War3ID.fromString(code));
				if (ability instanceof SingleOrderAbility) {
					final int order = ((SingleOrderAbility) ability).getBaseOrderId();
					for (final On on : On.values()) {
						if ((on != On.CARRIED) && canTarget(game, caster, ability, order, on, meeting.placed)) {
							can.add(on);
						}
					}
				}
				game.close();
			});
			return can.isEmpty() ? new On[] { On.CARRIED } : can.toArray(new On[0]);
		});
	}

	private static boolean canTarget(final ContinuedGame game, final CUnit caster, final CAbility ability, final int order,
			final On on, final CUnit[] placed) {
		if (on == On.NOTHING) {
			final BooleanAbilityTargetCheckReceiver<Void> nothing = new BooleanAbilityTargetCheckReceiver<>();
			ability.checkCanTargetNoTarget(game.game, caster, 0, order, false, nothing);
			return nothing.isTargetable();
		}
		if (on == On.POINT) {
			final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> point = new BooleanAbilityTargetCheckReceiver<>();
			ability.checkCanTarget(game.game, caster, 0, order, false, new AbilityPointTarget(1650, 1500), point);
			return point.isTargetable();
		}
		final BooleanAbilityTargetCheckReceiver<CWidget> widget = new BooleanAbilityTargetCheckReceiver<>();
		ability.checkCanTarget(game.game, caster, 0, order, false, target(game, on, placed), widget);
		return widget.isTargetable();
	}

	private Outcome play(final Meeting meeting, final int end, final int savedAfter) {
		final Outcome outcome = new Outcome();
		outcome.error = RandomGames.listening(errors -> {
			ContinuedGame game = new ContinuedGame(meeting);
			for (int step = 1; step <= end; step++) {
				game.playTo(step);
				if (((step % RandomGames.STEPS_TO_A_CHECKSUM) == 0) || (step == end)) {
					outcome.checksums[step] = game.checksum();
				}
				if (step == 2) {
					this.firstHandle = game.game.getUnitsIncludingNew().get(0).getHandleId();
				}
				if (step == savedAfter) {
					final ContinuedGame loaded = game.savedAndLoaded();
					game.close();
					game = loaded;
				}
			}
			look(game, outcome.left);
			game.close();
		});
		return outcome;
	}

	/** All flags, numbers and sizes of lists of the units placed at the start, and the sizes of the lists of the game. */
	private void look(final ContinuedGame game, final Map<String, Object> left) {
		for (final CUnit unit : game.game.getUnits()) {
			final int number = unit.getHandleId() - this.firstHandle;
			if (number > 4) {
				continue;
			}
			final String name = "unit " + number;
			fields(unit, CUnit.class, name, left, true);
			final TreeMap<String, Integer> abilities = new TreeMap<>();
			for (final CAbility ability : unit.getAbilities()) {
				abilities.merge(ability.getClass().getSimpleName() + " " + ability.getAlias(), 1, Integer::sum);
			}
			abilities.forEach((ability, count) -> left.put(name + " has " + ability, count));
		}
		for (final Field field : CSimulation.class.getDeclaredFields()) {
			final Object value = Modifier.isStatic(field.getModifiers()) ? null : TestObjects.get(game.game, field.getName());
			// Those are only looked through for healers, and may have lost their spell.
			if ((value instanceof Collection) && !field.getName().equals("autocasters")) {
				left.put("game " + field.getName(), ((Collection<?>) value).size());
			}
		}
	}

	private static void fields(final Object of, final Class<?> type, final String name, final Map<String, Object> left,
			final boolean deeper) {
		for (Class<?> at = type; (at != null) && (at != Object.class); at = at.getSuperclass()) {
			for (final Field field : at.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()) || CHANGING.matcher(field.getName()).find()) {
					continue;
				}
				final Object value;
				try {
					field.setAccessible(true);
					value = field.get(of);
				}
				catch (final IllegalAccessException e) {
					throw new IllegalStateException(e);
				}
				final String here = name + " " + field.getName();
				if ((value instanceof Number) || (value instanceof Boolean) || (value instanceof Enum)
						|| (value instanceof War3ID)) {
					left.put(here, value);
				}
				else if (value instanceof Collection) {
					left.put(here + " size", ((Collection<?>) value).size());
				}
				else if (deeper && (value != null) && value.getClass().getSimpleName().matches("CUnit\\w*State")) {
					fields(value, value.getClass(), here, left, false);
				}
			}
		}
	}

	private static final java.util.regex.Pattern CHANGING = java.util.regex.Pattern
			.compile("(?i)tick|serial|handle|facing|version|stamp|^life$|^mana$|afterRegen$|changes?$|^spellRangeAbilities$|^pendingAttackBack|^lifeRegenGiven$|^cooldownEndTime$|^timesLost|corpse$|^takesNoBuffs$|^collisionTrees$|^guard|^post|last|^x$|^y$|cell|place$|orderNumber|window|index$");

	private Outcome alone(final String code, final On on, final boolean first, final int end,
			final boolean fights) {
		return this.alone.computeIfAbsent(code + " " + on + " " + first + " " + end + " " + fights,
				key -> play(first ? new Meeting(code, on, null, null, fights) : new Meeting(null, null, code, on, fights), end, -1));
	}

	/** What is wrong with the two together, or nothing. */
	String fault(final String first, final String second, final Random random) {
		final On[] firstOn = targets(first);
		final On[] secondOn = targets(second);
		On one = firstOn[random.nextInt(firstOn.length)];
		On other = secondOn[random.nextInt(secondOn.length)];
		for (final On on : firstOn) {
			if (List.of(secondOn).contains(on) && ((on != other) || (random.nextInt(2) == 0))) {
				one = on;
				other = on;
			}
		}
		final String name = first + " on " + one + ", " + second + " on " + other + ": ";
		final String fault = fault(first, one, second, other, END, ORDERED + 1 + random.nextInt(30));
		return fault.isEmpty() ? "" : name + fault;
	}

	private String fault(final String first, final On one, final String second, final On other, final int end,
			final int savedAfter) {
		final boolean fights = (one == On.CARRIED) && (other == On.CARRIED);
		final Outcome base = alone(null, null, true, end, fights);
		final Outcome firstAlone = alone(first, one, true, end, fights);
		final Outcome secondAlone = alone(second, other, false, end, fights);
		if (!firstAlone.error.isEmpty() || !secondAlone.error.isEmpty()) {
			return "alone " + firstAlone.error + secondAlone.error;
		}
		final Outcome both = play(new Meeting(first, one, second, other, fights), end, -1);
		if (!both.error.isEmpty()) {
			return both.error;
		}
		final String left = left(base.left, firstAlone.left, secondAlone.left, both.left);
		if (!left.isEmpty()) {
			return end == LATE_END ? "left " + left : fault(first, one, second, other, LATE_END, savedAfter);
		}
		final Outcome loaded = play(new Meeting(first, one, second, other, fights), end, savedAfter);
		if (!loaded.error.isEmpty()) {
			return "saved after " + savedAfter + " " + loaded.error;
		}
		for (int step = 1; step <= end; step++) {
			if (loaded.checksums[step] != both.checksums[step]) {
				return "saved after " + savedAfter + " another game at " + step;
			}
		}
		return "";
	}

	private static String left(final Map<String, Object> base, final Map<String, Object> first,
			final Map<String, Object> second, final Map<String, Object> both) {
		final StringBuilder text = new StringBuilder();
		final TreeSet<String> names = new TreeSet<>(both.keySet());
		names.addAll(base.keySet());
		for (final String name : names) {
			final Object now = both.get(name);
			final Object before = base.get(name);
			final String unit = name.substring(0, Math.min(6, name.length())) + " abilities size";
			if (name.startsWith("unit ") && (!first.containsKey(unit) || !second.containsKey(unit))) {
				// One of the two alone was its end.
				continue;
			}
			if (same(now, before) || same(now, first.get(name)) || same(now, second.get(name))) {
				continue;
			}
			if (name.startsWith("game ") || (now instanceof Number)) {
				final double none = number(before);
				final double sum = (number(first.get(name)) + number(second.get(name))) - none;
				final double least = Math.min(Math.min(none, sum), Math.min(number(first.get(name)), number(second.get(name))));
				final double most = Math.max(Math.max(none, sum), Math.max(number(first.get(name)), number(second.get(name))));
				if ((number(now) >= (least - 0.01)) && (number(now) <= (most + 0.01))) {
					continue;
				}
			}
			text.append(name).append(" ").append(now).append(" (").append(before).append(", ").append(first.get(name)).append(", ")
					.append(second.get(name)).append("); ");
		}
		return text.toString();
	}

	private static double number(final Object value) {
		return value instanceof Number ? ((Number) value).doubleValue() : 0;
	}

	private static boolean same(final Object one, final Object other) {
		if ((one instanceof Number) && (other instanceof Number)) {
			return (Double.compare(number(one), number(other)) == 0) || (Math.abs(number(one) - number(other)) < 0.01);
		}
		return one == null ? (other == null) || (number(other) == 0) : one.equals(other);
	}

	/** Each pair has a number below the count of all, those of one spell far from each other; returns the faults. */
	static String search(final int from, final int pairs, final PrintStream to) throws IOException {
		final SpellPairs spells = new SpellPairs();
		final List<String> codes = codes();
		final StringBuilder faults = new StringBuilder();
		final int all = codes.size() * codes.size();
		int played = 0;
		for (int i = from; i < (from + pairs); i++) {
			final Random random = new Random(i * 0x9E3779B97F4A7C15L);
			random.nextInt();
			final int pair = (int) ((i * STRIDE) % all);
			final String first = codes.get(pair / codes.size());
			final String second = codes.get(pair % codes.size());
			if (pair / codes.size() > pair % codes.size()) {
				// The other way round it has another number.
				continue;
			}
			played++;
			final String fault = spells.fault(first, second, random);
			if (!fault.isEmpty()) {
				faults.append(i).append(" ").append(fault).append('\n');
				if (to != null) {
					to.println(i + " " + fault);
				}
			}
		}
		if (to != null) {
			int cast = 0;
			for (final String code : codes) {
				cast += spells.targets(code)[0] == On.CARRIED ? 0 : 1;
			}
			to.println("pairs: " + played + " of the numbers up to " + all + ", kinds " + codes.size() + ", cast " + cast);
		}
		return faults.toString();
	}
}

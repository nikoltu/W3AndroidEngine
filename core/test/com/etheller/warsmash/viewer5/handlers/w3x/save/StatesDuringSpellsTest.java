package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Every spell whose caster or target gets each state while its missile is under way or it works on the ground. When all is
 * over each of the two is what one is that had the state alone, or keeps what the spell does to it for good, and no picture
 * is left. One case in several is played; the environment variable BEHAVIOR_CASES=all plays them all, ODD_ONLY those whose
 * name matches it.
 */
class StatesDuringSpellsTest extends StatesWorld {
	private static final int CAST = 8;
	private static final int ENDS = 45;
	private static final int OVER = 150;
	private static final int LOOKED_AT = 200;
	private static final int SLOTS = 8;
	private static final String CASTER = "s0c1";
	private static final String TARGET = "s0t1";
	private static final int[] AFTER = { 3, 14 };
	private static final String STRICT = "warsmash.abilityBuilderStrict";

	private static final List<String> OTHER = Arrays.asList("KILLED", "REMOVED", "RAISED", "OWNER", "TYPE", "HIDDEN");

	private static List<String> happenings() {
		final List<String> all = new ArrayList<>();
		for (final State state : State.values()) {
			if (!state.isShared()) {
				all.add(state.name());
			}
		}
		all.addAll(OTHER);
		return all;
	}

	private static final class Case {
		final String id;
		final boolean onCaster;
		final String what;
		final int after;
		/** The caster and the target of the spell, and the two who get the state alone. */
		final CUnit[] units = new CUnit[4];
		final int[] ships = new int[2];
		boolean cast;
		final List<String> faults = new ArrayList<>();
		final List<Map<String, String>> looks = new ArrayList<>();

		Case(final String id, final boolean onCaster, final String what, final int after) {
			this.id = id;
			this.onCaster = onCaster;
			this.what = what;
			this.after = after;
		}

		@Override
		public String toString() {
			return this.id + " " + (this.onCaster ? "CASTER " : "TARGET ") + this.what + " " + this.after;
		}

		State state() {
			return (this.what == null) || OTHER.contains(this.what) ? null : State.valueOf(this.what);
		}
	}

	private static final class Told extends BehaviorSpells {
		private final List<String> spells;

		Told(final List<String> spells) {
			super(Stream.concat(Stream.of(DESCRIBED), spells.stream().sorted()).toArray(String[]::new));
			this.spells = spells;
		}

		private static String alias(final State state, final boolean onCaster) {
			return String.format("%s0%02d", onCaster ? "Y" : "Z", state.ordinal());
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units() + casterTypes());
			for (final String type : new String[] { CASTER, TARGET, own(State.INVULNERABLE, true), own(State.INVULNERABLE, false),
					own(State.BURROWED, true), own(State.BURROWED, false),
					own(State.CHANGED, true), own(State.CHANGED, false) }) {
				final boolean isCaster = type.charAt(2) == 'c';
				final State own = type.charAt(3) == '1' ? null : type.charAt(3) == 'b' ? State.BURROWED
						: type.charAt(3) == 'e' ? State.CHANGED : State.INVULNERABLE;
				final String list = "abilList=" + ((own == null) || (own == State.INVULNERABLE) ? "" : alias(own, isCaster));
				text.append(type(type, "castpt=0", "castbsw=0", "propWin=180", "acquire=0", list));
				text.append(type(form(type), "castpt=0", "castbsw=0", "propWin=180", "acquire=0", "spd=250", list));
			}
			return text.toString().replace("regenHP=0.25", "regenHP=0");
		}

		/** The type that has the state's own ability; the computer would use it whenever it is hurt. */
		private static String own(final State state, final boolean onCaster) {
			return (onCaster ? "s0c" : "s0t") + (state == State.BURROWED ? 'b' : state == State.CHANGED ? 'e' : 'i');
		}

		private static String form(final String type) {
			return "u" + type.substring(1);
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			for (final State state : State.values()) {
				if (state.code != null) {
					text.append(row(alias(state, true), state, 1.5f, own(state, true), form(own(state, true))));
					text.append(row(alias(state, false), state, 1.5f, own(state, false), form(own(state, false))));
				}
			}
			for (final String id : this.spells) {
				if (!KINDS.containsKey(id)) {
					// Whom Death and Decay hits first is left to chance: neither may die of it.
					text.append(id.equals("AUdd") ? BuiltInSpells.row(id).replaceFirst("DataA1=.*", "DataA1=0.05") : BuiltInSpells.row(id));
				}
			}
			// Slow enough to be under way at either of the times.
			return text.toString().replace("Missilespeed=900", "Missilespeed=150");
		}

		@Override
		String destructables() {
			return super.destructables() + "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}
	}

	/** By spell, what the two are after the spell alone. */
	private final Map<String, Case> alone = new HashMap<>();

	private static float x(final int i) {
		return 450 + ((i % 4) * 950);
	}

	private static float y(final int i) {
		return 400 + ((i / 4) * 1700);
	}

	private void happen(final Case one, final int which, final int i) {
		final CUnit unit = one.units[(which * 2) + (one.onCaster ? 0 : 1)];
		if (unit.isRemovedFromGame() || (one.what == null)) {
			return;
		}
		if (one.state() == State.INVULNERABLE) {
			// Only now, or the computer would use it whenever the unit is hurt.
			unit.add(this.world.game, this.world.game.getAbilityData().createAbility(War3ID.fromString(Told.alias(State.INVULNERABLE, one.onCaster)),
					this.world.game.getHandleIdAllocator().createId()));
		}
		if (one.state() != null) {
			give(one.state(), Told.alias(one.state(), one.onCaster), unit, one.onCaster ? 0 : 1, unit(one.ships[which]), 120);
			return;
		}
		if (unit.isDead()) {
			return;
		}
		switch (one.what) {
		case "KILLED":
		case "RAISED":
			unit.kill(this.world.game);
			break;
		case "REMOVED":
			this.world.game.removeUnit(unit);
			break;
		case "OWNER":
			unit.changeOwner(this.world.game, 2, true);
			break;
		case "TYPE":
			unit.setTypeId(this.world.game, War3ID.fromString(BehaviorSpells.OTHER_TYPE), true);
			break;
		default:
			unit.setHidden(true);
			break;
		}
	}

	/** Plays them all in one game and says how many pictures are left in it. */
	private int play(final List<Case> played) throws IOException {
		final List<String> ids = new ArrayList<>();
		played.forEach(one -> ids.add(one.id));
		this.casters.clear();
		this.tags.clear();
		newWorld(new Told(ids));
		int step = 0;
		try {
			for (step = 3; step <= LOOKED_AT; step++) {
				for (int i = 0; i < played.size(); i++) {
					final Case one = played.get(i);
					if (step == 3) {
						place(one, i);
					}
					if (step == CAST) {
						final CUnit caster = one.units[0];
						final CAbility ability = ability(caster, one.id);
						one.cast = (ability != null) && cast(caster, ability, one.units[1]);
					}
					if (step == (CAST + one.after)) {
						happen(one, 0, i);
						happen(one, 1, i);
					}
					if ((step == (CAST + one.after + 12)) && (one.state() != null)) {
						final CUnit twin = one.units[one.onCaster ? 2 : 3];
						if (buffs(twin).isEmpty() && !twin.isLoaded() && !twin.isPaused() && !twin.getTypeId().toString().startsWith("u")) {
							one.faults.add("the state did not come");
						}
					}
					if ((step == ENDS) || (step == (OVER - 20))) {
						for (int which = 0; which < 2; which++) {
							final CUnit unit = one.units[(which * 2) + (one.onCaster ? 0 : 1)];
							if (unit.isRemovedFromGame()) {
								continue;
							}
							if ((one.state() == State.INVULNERABLE) && (step == ENDS)) {
								unit.remove(this.world.game, ability(unit, Told.alias(State.INVULNERABLE, one.onCaster)));
							}
							else if (one.state() != null) {
								end(one.state(), Told.alias(one.state(), one.onCaster), unit, unit(one.ships[which]),
										Told.own(one.state(), one.onCaster), x(i), y(i) + (which * 850));
							}
							else if ("RAISED".equals(one.what) && (step == ENDS) && unit.isDead()) {
								unit.resurrect(this.world.game);
							}
							else if ("HIDDEN".equals(one.what)) {
								unit.setHidden(false);
							}
						}
					}
					if (step == OVER) {
						for (final CUnit unit : one.units) {
							if (!unit.isRemovedFromGame() && !unit.isDead()) {
								unit.order(this.world.game, OrderIds.stop, null);
							}
						}
					}
					if (step == LOOKED_AT) {
						for (final CUnit unit : one.units) {
							final Map<String, String> look = unit.isRemovedFromGame() ? new TreeMap<>() : look(unit.getHandleId(), true);
							look.computeIfPresent("abilities", (key, list) -> list.replaceAll(", [YZ]0\\d\\d", ""));
							look.keySet().removeIf(key -> key.matches("stats.mana|mana|life|death.boneCorpse"));
							if ("dead".equals(look.get("there"))) {
								// Its pause is not taken back here, and a body keeps the look it was changing to until it is raised.
								look.keySet().removeIf(key -> key.matches("tags|paused|scriptPaused|stateModBuffs"));
							}
							one.looks.add(look);
						}
					}
				}
				if (step == OVER) {
					// Those of an aura would be shown on them too.
					for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
						if (unit.getTypeId().toString().startsWith("s1") || unit.getTypeId().toString().equals(BehaviorSpells.TRANSPORT)) {
							this.world.game.removeUnit(unit);
						}
					}
				}
				if (step == (CAST + AFTER[0] + 10)) {
					takeFromCasters();
				}
				if (step == (CAST + AFTER[1] + 10)) {
					takeFromCasters();
				}
				steps(1);
			}
		}
		catch (final RuntimeException | StackOverflowError exc) {
			played.get(0).faults.add("step " + step + " " + OddAbilityDataTest.stack(exc));
		}
		// Those on a unit went with it.
		this.shown.removeIf(token -> ((List<?>) token).stream().anyMatch(part -> (part instanceof CUnit) && ((CUnit) part).isRemovedFromGame()));
		played.forEach(one -> Arrays.fill(one.units, null));
		return this.shown.size() + this.beams.size() + this.placed.size();
	}

	private void place(final Case one, final int i) {
		for (int which = 0; which < 2; which++) {
			final float y = y(i) + (which * 850);
			final boolean own = (one.state() == State.INVULNERABLE) || ((one.state() != null) && one.state().isForm());
			final CUnit caster = this.world.place(own && one.onCaster ? Told.own(one.state(), true) : CASTER, 0, x(i), y);
			final CUnit target = this.world.place(own && !one.onCaster ? Told.own(one.state(), false) : TARGET, 1, x(i) + 200, y);
			listen(caster);
			listen(target);
			target.setLife(this.world.game, 5000);
			caster.setLife(this.world.game, 5000);
			this.world.game.getPlayer(0).setUnitFoodUsed(caster, caster.getUnitType().getFoodUsed());
			this.world.game.getPlayer(1).setUnitFoodUsed(target, target.getUnitType().getFoodUsed());
			if (one.state() == State.LOADED) {
				final CUnit carried = one.onCaster ? caster : target;
				one.ships[which] = this.world.place(BehaviorSpells.TRANSPORT, carried.getPlayerIndex(), carried.getX(), y + 90).getHandleId();
			}
			final CAbility ability = this.world.game.getAbilityData().createAbility(War3ID.fromString(one.id),
					this.world.game.getHandleIdAllocator().createId());
			if (ability != null) {
				caster.add(this.world.game, ability);
			}
			one.units[which * 2] = caster;
			one.units[(which * 2) + 1] = target;
		}
	}

	private void judge(final Case one) {
		final Case spell = this.alone.get(one.id);
		for (int i = 0; i < 2; i++) {
			final Map<String, String> is = one.looks.isEmpty() ? new TreeMap<>() : one.looks.get(i);
			final Map<String, String> state = one.looks.isEmpty() ? new TreeMap<>() : one.looks.get(i + 2);
			if ("dead".equals(is.get("there")) && (one.state() != null) && one.state().isForm()) {
				// One that dies in a form stays in it.
				continue;
			}
			final TreeSet<String> keys = new TreeSet<>(is.keySet());
			keys.addAll(state.keySet());
			for (final String key : keys) {
				final String value = String.valueOf(is.get(key));
				if (!value.equals(String.valueOf(state.get(key))) && !value.equals(String.valueOf(spell.looks.get(i).get(key)))) {
					one.faults.add((i == 0 ? "caster " : "target ") + key + " " + state.get(key) + " -> " + value);
				}
			}
		}
	}

	private String faults(final List<Case> wanted) throws IOException {
		final StringBuilder text = new StringBuilder();
		final Map<String, Integer> left = new HashMap<>();
		for (int from = 0; from < wanted.size(); from += SLOTS) {
			final List<Case> game = wanted.subList(from, Math.min(from + SLOTS, wanted.size()));
			final int pictures = play(game);
			int expected = 0;
			for (final Case one : game) {
				expected += left.computeIfAbsent(one.id, id -> leftAlone(id));
			}
			if ((pictures > expected) || !game.get(0).faults.isEmpty()) {
				for (final Case one : game) {
					one.faults.clear();
					one.looks.clear();
					final int own = play(Arrays.asList(one));
					if (own > left.get(one.id)) {
						one.faults.add("pictures left " + left.get(one.id) + " -> " + own);
					}
				}
			}
			for (final Case one : game) {
				judge(one);
				// So many of them do not fit into the memory.
				one.looks.clear();
				one.faults.forEach(fault -> text.append(one).append(": ").append(fault).append('\n'));
			}
		}
		return text.toString();
	}

	/** Plays the spell without a state and counts the pictures it leaves for good. */
	private int leftAlone(final String id) {
		final Case spell = new Case(id, true, null, 0);
		this.alone.put(id, spell);
		try {
			return play(Arrays.asList(spell));
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private List<String> spells() throws IOException {
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		for (final String id : BehaviorSpells.KINDS.keySet()) {
			if (!BehaviorSpells.FORMS.contains(id)) {
				ids.add(id);
			}
		}
		// Unstable Concoction is for a flying target; on the ground its caster stands still for good.
		ids.remove("Auco");
		// Only those that can be cast here.
		final List<String> cast = new ArrayList<>();
		for (int from = 0; from < ids.size(); from += SLOTS) {
			final List<Case> game = new ArrayList<>();
			ids.subList(from, Math.min(from + SLOTS, ids.size())).forEach(id -> game.add(new Case(id, true, null, 0)));
			play(game);
			game.forEach(one -> {
				if (one.cast) {
					cast.add(one.id);
				}
			});
		}
		return cast;
	}

	@Test
	void aStateThatComesDuringASpellLeavesNothingBehind() throws IOException {
		final String only = System.getenv("ODD_ONLY");
		final boolean all = (only != null) || "all".equals(System.getenv("BEHAVIOR_CASES"));
		final String before = System.setProperty(STRICT, "true");
		try {
			final List<Case> wanted = new ArrayList<>();
			int number = 0;
			final List<String> spells = spells();
			// Those of one spell together: reading what the files say of others takes longer than to play them.
			for (final String id : spells) {
				for (final int after : AFTER) {
					for (final String what : happenings()) {
						for (final boolean onCaster : new boolean[] { true, false }) {
							final Case one = new Case(id, onCaster, what, after);
							if ((only == null) || one.toString().matches(only)) {
								if (all || ((number++ % 7) == 0)) {
									wanted.add(one);
								}
							}
						}
					}
				}
			}
			assertTrue((only != null) || (spells.size() > 200), "spells " + spells.size());
			assertEquals("", faults(wanted));
		}
		finally {
			if (before == null) {
				System.clearProperty(STRICT);
			}
			else {
				System.setProperty(STRICT, before);
			}
		}
	}
}

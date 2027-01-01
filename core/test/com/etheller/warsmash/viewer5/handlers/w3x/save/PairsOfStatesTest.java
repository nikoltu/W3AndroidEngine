package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Every two states a unit can be in, one coming on top of the other in both orders, and then either ends first or
 * something happens to the unit. When all is over it is what its neighbour is that had neither, and it walks and fights
 * like that one. The environment variable ODD_ONLY plays only the pairs whose name matches it.
 */
class PairsOfStatesTest extends StatesWorld {
	private static final int PLACED = 4;
	private static final int FIRST = 10;
	private static final int SECOND = 26;
	private static final int HAPPENS = 38;
	private static final int HAPPENS_ON = 54;
	/** The last buff has run out, and what lasts until it is ended is ended here at the latest. */
	private static final int OVER = 130;
	private static final int STILL = 150;
	private static final int LOOKED_AT = 160;
	private static final int WALKED = 190;
	private static final int ATTACKED = 205;
	private static final int FOUGHT = 250;
	private static final int SLOTS = 15;
	private static final String STRICT = "warsmash.abilityBuilderStrict";

	enum Happening {
		FIRST_ENDS, SECOND_ENDS, DISPEL, PURGE, OWNER, RAISED, TYPE, SAVED,
		/** It dies in the middle of the change to the second. */
		RAISED_CHANGING;

		boolean isRaised() {
			return (this == RAISED) || (this == RAISED_CHANGING);
		}
	}

	static final class Case {
		final State first;
		final State second;
		final Happening happening;
		private final boolean air;
		private int unit;
		private int plain;
		private int ship;
		private final List<String> faults = new ArrayList<>();

		Case(final State first, final State second, final Happening happening, final boolean air) {
			this.air = air;
			this.first = first;
			this.second = second;
			this.happening = happening;
		}

		boolean has(final State state) {
			return (this.first == state) || (this.second == state);
		}

		@Override
		public String toString() {
			return this.first + "+" + this.second + " " + this.happening + (this.air ? " AIR" : "");
		}

		boolean isHero() {
			return has(State.CHANGED);
		}

		String type(final int i) {
			return String.format(isHero() ? "T%03d" : "t%03d", i);
		}

		/** The seconds each lasts. */
		float seconds(final boolean second) {
			return this.happening == (second ? Happening.SECOND_ENDS : Happening.FIRST_ENDS) ? 1.2f : 2.5f;
		}
	}

	private static final class Told extends BehaviorSpells {
		private final List<Case> cases;

		Told(final List<Case> cases) {
			super(DESCRIBED);
			this.cases = cases;
		}

		private static String alias(final int i, final boolean second) {
			return String.format(second ? "Z%03d" : "Y%03d", i);
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			text.append(casterTypes());
			text.append(type("s0d1", "castpt=0", "castbsw=0", "propWin=180", "turnrate=3", "abilList=Xdis,Xprg"));
			for (int i = 0; i < this.cases.size(); i++) {
				final Case one = this.cases.get(i);
				final List<String> own = new ArrayList<>();
				if (one.first.by == -1) {
					own.add(alias(i, false));
				}
				if (one.second.by == -1) {
					own.add(alias(i, true));
				}
				if (one.has(State.REBORN)) {
					own.add("Xreb");
				}
				final String hero = one.isHero() ? "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1" : "";
				final String air = one.air ? "movetp=fly\nmoveHeight=200\ntargType=air" : "";
				final String abilities = "abilList=" + String.join(",", own);
				final String type = one.type(i);
				text.append(type(type, hero, abilities, "acquire=0", air));
				for (final String form : new String[] { form(one, i, false), form(one, i, true) }) {
					text.append(type(form, hero, abilities, "spd=250", "acquire=0", air, air));
				}
			}
			return text.toString().replace("abilList=\n", "").replace("regenHP=0.25", "regenHP=0");
		}

		private static String form(final Case one, final int i, final boolean second) {
			return (one.isHero() ? second ? "V" : "U" : second ? "v" : "u") + one.type(i).substring(1);
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			for (int i = 0; i < this.cases.size(); i++) {
				final Case one = this.cases.get(i);
				for (final boolean second : new boolean[] { false, true }) {
					final State state = second ? one.second : one.first;
					if (state.code == null) {
						continue;
					}
					text.append(row(alias(i, second), state, one.seconds(second), one.type(i), form(one, i, second)));
				}
			}
			return text + "[Xdis]\ncode=Adis\nlevels=1\nRng1=900\nArea1=100\nCast1=0\nCool1=0\nCost1=0\nDataA1=0\nDataB1=0\n" + ALL
					+ "[Xprg]\ncode=Aprg\nlevels=1\nRng1=900\nCast1=0\nCool1=0\nCost1=0\nDur1=1\nHeroDur1=1\nBuffID1=Bprg\nDataA1=2\nDataB1=2\nDataC1=0.5\nDataD1=0\nDataE1=0\n"
					+ ALL + "[Xreb]\ncode=AOre\nlevels=1\nCool1=60\nDataA1=0.5\nEfctID1=Xreb\n";
		}

		@Override
		String script() {
			return "native UnitApplyTimedLife takes unit u, integer id, real d returns nothing\n";
		}
	}

	private List<Case> cases;
	private Told told;
	private final List<CUnit> dispellers = new ArrayList<>();

	private static float x(final int i) {
		return 450 + ((i % 4) * 950);
	}

	private static float y(final int i) {
		return 400 + ((i / 4) * 900);
	}

	private void begin(final int i, final boolean second) {
		final Case one = this.cases.get(i);
		final State state = second ? one.second : one.first;
		final CUnit unit = unit(one.unit);
		if (state.isShared()) {
			one.unit = share(one, state, unit);
			one.plain = share(one, state, unit(one.plain));
			return;
		}
		give(state, Told.alias(i, second), unit, 0, unit(one.ship), second ? 120 : -120);
	}

	private int share(final Case one, final State state, final CUnit unit) {
		if ((unit == null) || unit.isDead()) {
			return 0;
		}
		switch (state) {
		case ILLUSION:
			final CUnit illusion = CIllusions.create(this.world.game, unit, 0, unit.getX(), unit.getY(), 270, 0, 1, 100, War3ID.fromString("BIil"));
			listen(illusion);
			this.world.game.removeUnit(unit);
			return illusion.getHandleId();
		case SUMMONED:
			this.world.call("UnitApplyTimedLife", unit, War3ID.fromString("BTLF").getValue(), 100f);
			break;
		case CHARMED:
			unit.changeOwner(this.world.game, 1 - unit.getPlayerIndex(), true);
			break;
		default:
			unit.kill(this.world.game);
			break;
		}
		return unit.getHandleId();
	}

	private void end(final int i, final boolean second) {
		final Case one = this.cases.get(i);
		final State state = second ? one.second : one.first;
		final CUnit unit = unit(one.unit);
		end(state, Told.alias(i, second), unit, unit(one.ship), one.type(i), x(i), y(i));
	}

	private void happen(final int i, final int handle) {
		final Case one = this.cases.get(i);
		final CUnit unit = unit(handle);
		if ((unit == null) || unit.isDead()) {
			return;
		}
		switch (one.happening) {
		case DISPEL:
		case PURGE:
			final CUnit dispeller = this.world.place("s0d1", 1 - unit.getPlayerIndex(), unit.getX() + 100, unit.getY() + 60);
			this.dispellers.add(dispeller);
			if (one.happening == Happening.PURGE) {
				cast(dispeller, ability(dispeller, "Xprg"), unit);
			}
			else {
				order(dispeller, "Xdis", OrderIds.dispel, unit.getX(), unit.getY());
			}
			break;
		case OWNER:
			unit.changeOwner(this.world.game, 1 - unit.getPlayerIndex(), true);
			break;
		case RAISED:
		case RAISED_CHANGING:
			unit.kill(this.world.game);
			break;
		case TYPE:
			unit.setTypeId(this.world.game, War3ID.fromString(BehaviorSpells.OTHER_TYPE), true);
			break;
		default:
			break;
		}
	}

	private static void compare(final Case one, final String when, final Map<String, String> is, final Map<String, String> plain) {
		final TreeSet<String> keys = new TreeSet<>(is.keySet());
		keys.addAll(plain.keySet());
		for (final String key : keys) {
			if (!String.valueOf(plain.get(key)).equals(is.get(key))) {
				one.faults.add(when + key + " " + plain.get(key) + " -> " + is.get(key));
			}
		}
	}

	private void play(final List<Case> played) throws IOException {
		this.cases = played;
		this.casters.clear();
		this.tags.clear();
		this.dispellers.clear();
		this.told = new Told(played);
		newWorld(this.told);
		int step = 0;
		final Map<Integer, float[]> stood = new HashMap<>();
		try {
			for (step = PLACED; step <= FOUGHT; step++) {
				for (int i = 0; i < played.size(); i++) {
					final Case one = played.get(i);
					if (step == PLACED) {
						for (final boolean plain : new boolean[] { false, true }) {
							final CUnit unit = this.world.place(one.type(i), 0, x(i) + (plain ? 400 : 0), y(i));
							unit.setLife(this.world.game, 5000);
							this.world.game.getPlayer(0).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
							listen(unit);
							if (plain) {
								one.plain = unit.getHandleId();
							}
							else {
								one.unit = unit.getHandleId();
							}
						}
						if (one.has(State.LOADED)) {
							one.ship = this.world.place(BehaviorSpells.TRANSPORT, 0, x(i) + 90, y(i)).getHandleId();
						}
					}
					if (step == FIRST) {
						begin(i, false);
					}
					if (step == (SECOND - 1)) {
						final Map<String, String> with = look(one.unit, one.happening != Happening.SAVED);
						if (!one.first.isShared() && with.equals(look(one.plain, one.happening != Happening.SAVED))) {
							one.faults.add("the first state did not come");
						}
					}
					if (step == SECOND) {
						begin(i, true);
					}
					if (step == (one.happening == Happening.RAISED_CHANGING ? SECOND + 5 : HAPPENS)) {
						happen(i, one.unit);
						happen(i, one.plain);
					}
					if ((step == HAPPENS_ON) && one.happening.isRaised()) {
						for (final int handle : new int[] { one.unit, one.plain }) {
							if ((unit(handle) != null) && unit(handle).isDead()) {
								unit(handle).resurrect(this.world.game);
							}
						}
					}
					if (step == (FIRST + (int) (one.seconds(false) * 20))) {
						end(i, false);
					}
					if (step == (SECOND + (int) (one.seconds(true) * 20))) {
						end(i, true);
					}
					if ((step == OVER) || (step == (OVER + 6))) {
						end(i, true);
						end(i, false);
					}
					if ((step == STILL) && (i == 0)) {
						for (final CUnit unit : new ArrayList<>(this.world.game.getUnits())) {
							if (unit.getTypeId().toString().startsWith("s1")) {
								this.world.game.removeUnit(unit);
							}
						}
					}
					if (step == STILL) {
						for (final int handle : new int[] { one.unit, one.plain }) {
							if ((unit(handle) != null) && !unit(handle).isDead()) {
								unit(handle).order(this.world.game, OrderIds.stop, null);
							}
						}
					}
					if (step == LOOKED_AT) {
						compare(one, "", look(one.unit, one.happening != Happening.SAVED), look(one.plain, one.happening != Happening.SAVED));
					}
					if ((step == LOOKED_AT) || (step == WALKED) || (step == ATTACKED) || (step == FOUGHT)) {
						tryOut(one, step, stood);
					}
				}
				if ((step == HAPPENS) && (played.get(0).happening == Happening.SAVED)) {
					final ContinuedGame.Saved saved = this.world.save();
					this.world.close();
					this.world = ContinuedGame.load(this.told, saved);
					for (final Case one : played) {
						for (final int handle : new int[] { one.unit, one.plain }) {
							if (unit(handle) != null) {
								listen(unit(handle));
							}
						}
					}
				}
				if ((step == (FIRST + 14)) || (step == (SECOND + 14))) {
					takeFromCasters();
				}
				if (step == (HAPPENS + 8)) {
					this.dispellers.forEach(dispeller -> this.world.game.removeUnit(dispeller));
					this.dispellers.clear();
				}
				steps(1);
			}
		}
		catch (final RuntimeException | StackOverflowError exc) {
			played.get(0).faults.add("step " + step + " " + OddAbilityDataTest.stack(exc));
		}
	}

	/** It walks as far as the other and hits as hard. */
	private void tryOut(final Case one, final int step, final Map<Integer, float[]> stood) {
		final List<String> did = new ArrayList<>();
		for (final int handle : new int[] { one.unit, one.plain }) {
			final CUnit unit = unit(handle);
			if ((unit == null) || unit.isDead()) {
				did.add("gone");
				continue;
			}
			final float[] before = stood.get(handle);
			if (step == LOOKED_AT) {
				did.add("");
				stood.put(handle, new float[] { unit.getX(), unit.getY(), 0 });
				unit.order(this.world.game, OrderIds.move, new AbilityPointTarget(unit.getX(), unit.getY() + 300));
			}
			else if (step == WALKED) {
				did.add("" + (Math.hypot(unit.getX() - before[0], unit.getY() - before[1]) > 100));
				final CUnit hit = this.world.place(BehaviorSpells.PLAIN, 1 - unit.getPlayerIndex(), unit.getX() + 50, unit.getY() + 50);
				hit.pauseByScript(true, this.world.game);
				hit.setLife(this.world.game, 8000);
				before[2] = hit.getHandleId();
			}
			else if (step == ATTACKED) {
				did.add("");
				order(unit, "Aatk", OrderIds.attack, unit((int) before[2]));
			}
			else {
				did.add("" + (unit((int) before[2]).getLife() < 8000));
			}
		}
		if (!did.get(0).equals(did.get(1))) {
			one.faults.add((step == WALKED ? "walks " : "hits ") + did.get(1) + " -> " + did.get(0));
		}
	}

	/**
	 * An illusion keeps the form it was made in and is not brought back. Not measured: whether what is Hexed has its
	 * Reincarnation, and what a form without an end does when the one below or above it ends.
	 */
	private static boolean isLeftOut(final Case one) {
		return ((one.second == State.ILLUSION) && one.first.isForm())
				|| (one.has(State.BURROWED) && one.first.isForm() && one.second.isForm())
				|| (one.has(State.ILLUSION) && one.happening.isRaised())
				|| ((one.happening == Happening.RAISED_CHANGING) && !one.second.isForm())
				|| ((one.second == State.REBORN) && ((one.first == State.HEXED) || (one.first == State.SHEEP)));
	}

	private static List<Case> all() {
		final List<Case> all = new ArrayList<>();
		for (final Happening happening : Happening.values()) {
			for (final boolean air : new boolean[] { false, true }) {
				for (final State first : State.values()) {
					for (final State second : State.values()) {
						final Case one = new Case(first, second, happening, air);
						if (!isLeftOut(one)) {
							all.add(one);
						}
					}
				}
			}
		}
		return all;
	}

	private String faults(final List<Case> wanted) throws IOException {
		final StringBuilder text = new StringBuilder();
		final String before = System.setProperty(STRICT, "true");
		try {
			for (int from = 0; from < wanted.size();) {
				final List<Case> game = new ArrayList<>();
				while ((from < wanted.size()) && (game.size() < SLOTS)
						&& (game.isEmpty() || (game.get(0).happening == wanted.get(from).happening))) {
					game.add(wanted.get(from++));
				}
				play(game);
				if ((game.size() > 1) && game.get(0).faults.stream().anyMatch(fault -> fault.startsWith("step "))) {
					for (final Case one : game) {
						final Case alone = new Case(one.first, one.second, one.happening, one.air);
						play(Arrays.asList(alone));
						one.faults.clear();
						one.faults.addAll(alone.faults);
					}
				}
				for (final Case one : game) {
					one.faults.forEach(fault -> text.append(one).append(": ").append(fault).append('\n'));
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
		return text.toString();
	}

	private static Case ground(final State first, final State second, final Happening happening) {
		return new Case(first, second, happening, false);
	}

	private static Case air(final State first, final State second, final Happening happening) {
		return new Case(first, second, happening, true);
	}

	@Test
	void aPassengerThatDiedAndIsBroughtBackIsSeen() throws IOException {
		assertEquals("", faults(Arrays.asList(ground(State.SLOWED, State.LOADED, Happening.RAISED))));
	}

	@Test
	void aHeroThatDiedInTwoFormsKeepsNothingOfEither() throws IOException {
		assertEquals("", faults(Arrays.asList(ground(State.CHANGED, State.CHANGED, Happening.RAISED))));
	}

	@Test
	void aFlyerLiftedOutOfANetFliesAgain() throws IOException {
		assertEquals("", faults(Arrays.asList(air(State.ENSNARED, State.CYCLONED, Happening.FIRST_ENDS),
				air(State.WEBBED, State.CYCLONED, Happening.OWNER), air(State.ENSNARED, State.CYCLONED, Happening.SAVED))));
	}

	@Test
	void aUnitThatHadTwoStatesIsAsOneThatHadNeither() throws IOException {
		final String only = System.getenv("ODD_ONLY");
		final List<Case> wanted = new ArrayList<>();
		for (final Case one : all()) {
			if ((only == null) || one.toString().matches(only)) {
				wanted.add(one);
			}
		}
		assertEquals("", faults(wanted));
	}
}

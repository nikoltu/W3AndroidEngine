package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Whatever changes the numbers of a unit - upgrades, abilities as items and auras give them, buffs, attributes, hero
 * levels, a handicap and scripts - put on and taken off in any order. Units with the same things on them have the same
 * numbers however they came by them, a unit without them is as one that never had any, and a saved game goes on the same.
 */
class ValuesThatAddUpTest {
	private static final String[] UPGRADES = { "ratd 1 1", "ratx 2 3", "ratr 50 25", "rats 0.25 0.1", "rhpx 100 50", "rhpo 0.2 0.1",
			"rmnx 50 25", "rman 0.2 0.1", "rmnr 0.5 0.25", "rhpr 1 0.5", "rmvx 20 10", "rmov 0.1 0.05", "rarm 0 0" };
	private static final String[] ABILITIES = { "AIat", "AIab", "AIde", "AIml", "Aste", "AHab", "AHad", "AOae", "AOre", "AUau",
			"Aakb", "AEar", "AIms", "AIas", "Arel", "AIrm", "AIrn", "AImb", "AIbm", "AIsx" };
	private static final int UNITS = 4;
	private static final int THINGS = 34;
	private static final int ALL_ON = 5 + (THINGS * 3);
	private static final int ALL_OFF = ALL_ON + 10 + (THINGS * 2);

	private static final class Told extends BehaviorSpells {
		private final long seed;
		private final boolean hero;
		private final int[] handles = new int[UNITS + 1];
		private final List<String> things;
		private final NonStackingStatBuff[][] given;

		Told(final long seed, final boolean hero) {
			super(Arrays.stream(ABILITIES).filter(KINDS::containsKey).sorted().toArray(String[]::new));
			this.seed = seed;
			this.hero = hero;
			final List<String> all = new ArrayList<>(Arrays.asList(ABILITIES));
			for (final NonStackingStatBuffType type : NonStackingStatBuffType.VALUES) {
				if (type.name().startsWith("ALLATK")) {
					// Only given out as one of melee and one of ranged attacks.
					continue;
				}
				for (final String key : new String[] { NonStackingStatBuff.ALLOW_STACKING_KEY, "one", "two" }) {
					all.add(type + " " + key);
				}
			}
			Collections.addAll(all, "script life", "script mana", "script armour", "script speed", "script damage", "script cooldown",
					"handicap");
			if (hero) {
				Collections.addAll(all, "script strength", "script agility", "script intelligence", "level");
			}
			Collections.shuffle(all, new Random(seed));
			this.things = new ArrayList<>(all.subList(0, THINGS));
			this.given = new NonStackingStatBuff[UNITS + 1][THINGS];
		}

		@Override
		String units() {
			final StringBuilder upgrades = new StringBuilder("upgrades=Rx00");
			for (int i = 1; i < UPGRADES.length; i++) {
				upgrades.append(String.format(",Rx%02d", i));
			}
			final String more = this.hero ? "STR=22\nAGI=13\nINT=17\nSTRplus=2.4\nAGIplus=1.7\nINTplus=1.5\nPrimary=STR\nPropernames=First\nnameCount=1" : "";
			return super.units() + type("Vv01", "HP=700", "spd=270", "defUp=2", "regenMana=1", upgrades.toString(), more)
					+ type("Vv02", "HP=700", "spd=270", "defUp=2", "regenMana=1", more);
		}

		@Override
		String upgrades() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < UPGRADES.length; i++) {
				final String[] parts = UPGRADES[i].split(" ");
				text.append(String.format("[Rx%02d]\nclass=melee\nmaxlevel=2\nrace=human\neffect1=%s\nbase1=%s\nmod1=%s\n", i, parts[0],
						parts[1], parts[2]));
			}
			return text.toString();
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			for (final String id : ABILITIES) {
				if (!KINDS.containsKey(id)) {
					text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nDataA1=3\nDataB1=4\nDataC1=5\nArea1=300\n");
				}
			}
			return text.toString();
		}

		@Override
		String script() {
			return String.join("\n", "native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"native UnitStripHeroLevel takes unit u, integer n returns boolean",
					"native UnitAddAbility takes unit u, integer id returns boolean",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native SetHeroStr takes unit u, integer n, boolean b returns nothing",
					"native SetHeroAgi takes unit u, integer n, boolean b returns nothing",
					"native SetHeroInt takes unit u, integer n, boolean b returns nothing",
					"native SetUnitMoveSpeed takes unit u, real x returns nothing",
					"native BlzSetUnitMaxHP takes unit u, integer n returns nothing",
					"native BlzSetUnitMaxMana takes unit u, integer n returns nothing",
					"native BlzSetUnitArmor takes unit u, real x returns nothing",
					"native BlzSetUnitBaseDamage takes unit u, integer n, integer i returns nothing",
					"native BlzSetUnitAttackCooldown takes unit u, real x, integer i returns nothing", "function main takes nothing returns nothing",
					"endfunction", "");
		}

		CUnit unit(final ContinuedGame game, final int index) {
			return game.game.getUnit(this.handles[index]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i <= UNITS; i++) {
					final CUnit unit = game.place(i == UNITS ? "Vv02" : "Vv01", 0, 500 + (1000 * (i % 3)), 500 + (1500 * (i / 3)));
					this.handles[i] = unit.getHandleId();
				}
			}
			if ((step >= 5) && (step < ALL_ON)) {
				final int act = step - 5;
				for (int i = 0; i < UNITS; i++) {
					// Each thing once for good; some come, go and come again.
					final List<Integer> order = order(i, 0);
					final int thing = order.get(act / 3);
					final int early = order.get((act / 3 + 7) % THINGS);
					switch (act % 3) {
					case 0:
						if (((act / 3) + 7) < THINGS) {
							change(game, i, early, true);
						}
						break;
					case 1:
						if (((act / 3) + 7) < THINGS) {
							change(game, i, early, false);
						}
						break;
					default:
						change(game, i, thing, true);
						break;
					}
				}
				if (act < (UPGRADES.length * 2)) {
					game.game.getPlayer(0).setTechResearchedByScript(game.game, War3ID.fromString(String.format("Rx%02d", act / 2)),
							1 + (act % 2));
				}
			}
			if ((step >= (ALL_ON + 10)) && (step < ALL_OFF)) {
				final int act = step - ALL_ON - 10;
				if (act < (UPGRADES.length * 2)) {
					game.game.getPlayer(0).setTechResearchedByScript(game.game,
							War3ID.fromString(String.format("Rx%02d", ((act / 2) * 5) % UPGRADES.length)), 1 - (act % 2));
				}
				if ((act % 2) == 0) {
					for (int i = 0; i < UNITS; i++) {
						change(game, i, order(i, 1).get(act / 2), false);
					}
				}
			}
		}

		private List<Integer> order(final int unit, final int part) {
			final List<Integer> order = new ArrayList<>();
			for (int i = 0; i < THINGS; i++) {
				order.add(i);
			}
			Collections.shuffle(order, new Random((this.seed * 100) + (unit * 2) + part));
			return order;
		}

		private void change(final ContinuedGame game, final int index, final int number, final boolean on) {
			final CUnit unit = unit(game, index);
			final String thing = this.things.get(number);
			final int sign = on ? 1 : -1;
			final CAbilityHero hero = unit.getHeroData();
			switch (thing) {
			case "script life":
				game.call("BlzSetUnitMaxHP", unit, unit.getBaseMaximumLife() + (sign * 130));
				break;
			case "script mana":
				game.call("BlzSetUnitMaxMana", unit, unit.getBaseMaximumMana() + (sign * 70));
				break;
			case "script armour":
				game.call("BlzSetUnitArmor", unit, (float) (unit.getDefense() + (sign * 4)));
				break;
			case "script speed":
				game.call("SetUnitMoveSpeed", unit, (float) ((Float) TestObjects.get(TestObjects.get(unit, "stats"), "baseSpeed") + (sign * 10)));
				break;
			case "script damage":
				game.call("BlzSetUnitBaseDamage", unit, unit.getUnitSpecificAttacks().get(0).getTotalBaseDamage() + (sign * 6), 0);
				break;
			case "script cooldown":
				game.call("BlzSetUnitAttackCooldown", unit, on ? 1.9f : 1.4f, 0);
				break;
			case "handicap":
				unit.setHandicap(on ? 0.7f : 1);
				break;
			case "level":
				if (on) {
					game.call("SetHeroLevel", unit, 6, false);
				}
				else {
					game.call("UnitStripHeroLevel", unit, 5);
				}
				break;
			case "script strength":
				game.call("SetHeroStr", unit, hero.getStrength().getCurrentBase() + (sign * 9), true);
				break;
			case "script agility":
				game.call("SetHeroAgi", unit, hero.getAgility().getCurrentBase() + (sign * 9), true);
				break;
			case "script intelligence":
				game.call("SetHeroInt", unit, hero.getIntelligence().getCurrentBase() + (sign * 9), true);
				break;
			default:
				if (thing.length() == 4) {
					game.call(on ? "UnitAddAbility" : "UnitRemoveAbility", unit, War3ID.fromString(thing).getValue());
					break;
				}
				final String[] parts = thing.split(" ");
				final NonStackingStatBuffType type = NonStackingStatBuffType.valueOf(parts[0]);
				if (on) {
					final NonStackingStatBuff buff = new NonStackingStatBuff(type, parts[1],
							parts[0].endsWith("PCT") || parts[0].equals("ATKSPD") || parts[0].equals("HPSTEAL")
									? parts[1].equals("two") ? -0.1f : 0.25f
									: parts[1].equals("two") ? -2 : 5);
					unit.addNonStackingStatBuff(game.game, buff);
				}
				else {
					unit.removeNonStackingStatBuffOrAlike(game.game, new NonStackingStatBuff(type, parts[1],
							parts[0].endsWith("PCT") || parts[0].equals("ATKSPD") || parts[0].equals("HPSTEAL")
									? parts[1].equals("two") ? -0.1f : 0.25f
									: parts[1].equals("two") ? -2 : 5));
				}
				break;
			}
		}
	}

	/** The numbers that a player and a script see and the game reckons with. */
	private static Map<String, String> numbers(final CUnit unit) {
		final Map<String, String> state = new TreeMap<>();
		BehaviorSpells.state(unit).forEach((key, value) -> {
			if (key.matches("(stats|defenseState)\\..*")) {
				state.put(key, value);
			}
		});
		for (int i = 0; i < unit.getUnitSpecificAttacks().size(); i++) {
			final CUnitAttack attack = unit.getUnitSpecificAttacks().get(i);
			BehaviorSpells.values(attack, "attack" + i + ".", state);
		}
		for (final String regen : new String[] { "baseLifeRegenPerTick", "currentLifeRegenPerTick", "currentManaRegenPerTick" }) {
			state.put(regen, TestObjects.get(TestObjects.get(unit, "stats"), regen) + "");
		}
		state.put("speed", unit.getSpeed() + "");
		state.put("life", unit.getMaximumLife() + "");
		state.put("mana", unit.getMaximumMana() + "");
		final CAbilityHero hero = unit.getHeroData();
		if (hero != null) {
			state.put("strength", hero.getStrength().getCurrentBase() + "+" + (hero.getStrength().getCurrent() - hero.getStrength().getCurrentBase()));
			state.put("agility", hero.getAgility().getCurrentBase() + "+" + (hero.getAgility().getCurrent() - hero.getAgility().getCurrentBase()));
			state.put("intelligence",
					hero.getIntelligence().getCurrentBase() + "+" + (hero.getIntelligence().getCurrent() - hero.getIntelligence().getCurrentBase()));
		}
		state.keySet().removeIf(key -> key.matches(".*([rR]egenTick|[fF]acing.*|RegenGiven|AfterRegen|RegenFrom|stats.mana|TurnVelocity|onStackingFlatBuffs|onStackingPctBuffs|scriptValues)"));
		return state;
	}

	private static boolean same(final String one, final String other) {
		if (one.equals(other)) {
			return true;
		}
		try {
			final float first = Float.parseFloat(one);
			return Math.abs(first - Float.parseFloat(other)) <= (Math.max(1, Math.abs(first)) * 1e-4f);
		}
		catch (final NumberFormatException exc) {
			return false;
		}
	}

	private static void compare(final Told told, final ContinuedGame game, final int expected, final String at, final StringBuilder found) {
		final Map<String, String> usual = numbers(told.unit(game, expected));
		for (int i = 0; i < UNITS; i++) {
			final StringBuilder line = new StringBuilder();
			numbers(told.unit(game, i)).forEach((key, value) -> {
				if (!same(String.valueOf(usual.get(key)), value)) {
					line.append(key).append(' ').append(usual.get(key)).append(" -> ").append(value).append("; ");
				}
			});
			if (line.length() > 0) {
				found.append(told.seed).append(told.hero ? " hero " : " unit ").append(i).append(at).append(": ").append(line).append(told.things)
						.append(told.order(i, expected == 0 ? 0 : 1)).append('\n');
			}
		}
	}

	@Test
	void theNumbersOfAUnitDependOnWhatItHasAndNotOnHowItCame() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final StringBuilder found = new StringBuilder();
		for (int seed = 0; seed < (all ? 150 : 6); seed++) {
			final Told told = new Told(seed, (seed % 2) == 0);
			final ContinuedGame game = new ContinuedGame(told);
			game.playTo(ALL_ON + 8);
			compare(told, game, 0, " with all", found);
			game.playTo(ALL_OFF + 10);
			compare(told, game, UNITS, " without", found);
			game.close();
			if (all || (seed < 3)) {
				final String differences = ContinuedGame.differencesSavedAt(told, ALL_OFF + 10, 30, 71, ALL_ON + 3, ALL_ON + 40);
				if (!differences.isEmpty()) {
					found.append(seed).append(" saved: ").append(differences).append('\n');
				}
			}
		}
		assertEquals("", found.toString());
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;

/**
 * Every value a script may set on one unit or item, on units of several types: no other one of the type has it, it reads
 * back, and what is left of it after what may happen to the unit later.
 */
class EveryUnitFieldTest {
	private static final String CLASS = "com.etheller.warsmash.parsers.jass.ObjectFieldNatives";
	/** The types with the kind of both their weapons. */
	private static final Map<String, String[]> WEAPONS = new TreeMap<>(Map.of("x001", new String[] { "normal", "missile" },
			"x002", new String[] { "msplash", "mbounce" }, "x003", new String[] { "mbounce", "msplash" }, "x004",
			new String[] { "mline", "instant" }, "Xh01", new String[] { "normal", "missile" }, "x0b1",
			new String[] { "missile", "msplash" }));
	/** A type no unit is of or becomes. */
	private static final String SKIN = "x005";
	private static final String KEPT = "kept";
	private static final String LOST = "lost";
	private static final String MOVED = "kept beside what the unit gained";
	private static final Set<String> OF_HEROES = Set.of("ulev", "ustc", "ustm", "uagc", "uagm", "uinc", "uinm", "upro",
			"BlzSetHeroProperName", "SetHeroStr", "SetHeroAgi", "SetHeroInt");
	/** The life and mana of the moment, which regenerate and follow their maximum. */
	private static final Set<String> FILLS_AND_EMPTIES = Set.of("uhpc", "umpc");
	/** Scripts read 0 there for an illusion. */
	private static final Set<String> UNREAD_ON_ILLUSIONS = Set.of("SetHeroStr", "SetHeroAgi", "SetHeroInt",
			"BlzSetHeroProperName");
	// What a form and an illusion keep is what they do here; of most it is not known what the original does.
	private static final Set<String> OF_THE_FORM_AND_THE_SCRIPT = Set.of("BlzSetUnitMaxHP", "BlzSetUnitMaxMana",
			"BlzSetUnitArmor", "udfc");
	private static final Set<String> THROUGH_A_FORM = Set.of("BlzSetUnitMovementType", "umvt", "BlzSetUnitName", "unam",
			"SetHeroStr", "SetHeroAgi", "SetHeroInt", "ustc", "ustm", "uagc", "uagm", "uinc", "uinm", "ulev",
			"SetUnitUserData", "UnitSetTemporaryDefenseBonus", "uclr", "uclg", "uclb", "SetUnitVertexColor", "uhhb", "uhhd",
			"uhhm", "uhom", "uble", "uhpr", "umpr", "uwal", "urun");
	/** A hero has them with its attributes, any other unit just as the script set them. */
	private static final Set<String> THROUGH_A_FORM_OF_A_HERO = Set.of("ustp", "uagp", "uinp");
	private static final Set<String> RAISED_BY_THE_UPGRADE = Set.of("BlzSetUnitMaxHP", "BlzSetUnitBaseDamage1",
			"BlzSetUnitBaseDamage2", "ua1b#0", "ua1b#1");
	private static final Set<String> RAISED_BY_THE_LEVEL = Set.of("BlzSetUnitMaxHP", "BlzSetUnitMaxMana", "BlzSetUnitArmor",
			"udfc", "BlzSetUnitBaseDamage1", "BlzSetUnitBaseDamage2", "ua1b#0", "ua1b#1", "SetHeroStr", "SetHeroAgi",
			"SetHeroInt", "ustc", "ustm", "uagc", "uagm", "uinc", "uinm");
	private static final Set<String> OF_AN_ILLUSION = Set.of("BlzSetUnitMaxHP", "BlzSetUnitMaxMana", "ustc", "ustm", "uagc",
			"uagm", "uinc", "uinm", "ulev", "upro");
	private static final String[] WEAPON_INTEGERS = { "ua1d", "ua1b", "ua1s", "utc1", "ua1t", "ucs1", "ua1p", "ua1g" };
	private static final String[] WEAPON_REALS = { "ubs1", "udp1", "ua1c", "ua1r", "udl1", "uhd1", "uqd1", "usd1", "usr1",
			"ua1z", "uma1", "ua1f", "ua1h", "ua1q" };
	private static final String[] WEAPON_BOOLEANS = { "uwu1", "umh1", "uaen" };
	private static final String[] WEAPON_STRINGS = { "ua1m" };
	/** Setter, kind of the value, getter, and what both have besides: the weapon, whether a hero's value is for good. */
	private static final String[][] FUNCTIONS = { { "BlzSetUnitMaxHP", "Integer", "BlzGetUnitMaxHP", "" },
			{ "BlzSetUnitMaxMana", "Integer", "BlzGetUnitMaxMana", "" },
			{ "BlzSetUnitArmor", "Real", "BlzGetUnitArmor", "" },
			{ "BlzSetUnitName", "String", "GetUnitName", "" },
			{ "BlzSetUnitSkin", "Skin", "BlzGetUnitSkin", "" },
			{ "BlzSetUnitMovementType", "Integer", "BlzGetUnitMovementType", "" },
			{ "BlzSetUnitBaseDamage", "Integer", "BlzGetUnitBaseDamage", "weapon" },
			{ "BlzSetUnitDiceNumber", "Integer", "BlzGetUnitDiceNumber", "weapon" },
			{ "BlzSetUnitDiceSides", "Integer", "BlzGetUnitDiceSides", "weapon" },
			{ "BlzSetUnitAttackCooldown", "Real", "BlzGetUnitAttackCooldown", "weapon" },
			{ "SetUnitMoveSpeed", "Real", "GetUnitMoveSpeed", "" }, { "SetUnitTurnSpeed", "Real", "GetUnitTurnSpeed", "" },
			{ "SetUnitPropWindow", "Real", "GetUnitPropWindow", "" },
			{ "SetUnitAcquireRange", "Real", "GetUnitAcquireRange", "" },
			{ "SetUnitUserData", "Integer", "GetUnitUserData", "" },
			{ "BlzSetHeroProperName", "String", "GetHeroProperName", "" },
			{ "UnitSetTemporaryDefenseBonus", "Real", "UnitGetTemporaryDefenseBonus", "" },
			{ "SetHeroStr", "Integer", "GetHeroStr", "hero" }, { "SetHeroAgi", "Integer", "GetHeroAgi", "hero" },
			{ "SetHeroInt", "Integer", "GetHeroInt", "hero" } };

	private enum Event {
		TIME, FORM, FORM_AND_BACK, REVIVED, UPGRADE, LEVEL, OWNER, ILLUSION, SAVED
	}

	private static class World extends ContinuedGame.Story {
		private static final String BOTH = "\nacquire=0\nweapsOn=3\nupgrades=Rx01\ncargoSize=1\nmanaN=200\nmana0=100\nregenMana=0.5\n"
				+ "targs2=air,structure\natkType2=pierce\ncool2=2\ndmgpt2=0.2\nbackSw2=0.3\ndmgplus2=21\ndice2=2\nsides2=4\n"
				+ "rangeN2=600\nMissilespeed=600,700\nMissilearc=0.1,0.2\nMissileHoming=1,1\nMissileart=a.mdx,b.mdx\nlaunchZ=60\n"
				+ "Farea1=20\nHarea1=40\nQarea1=60\nHfact1=0.5\nQfact1=0.25\nsplashTargs1=ground\ndamageLoss1=0.5\ntargCount1=2\n"
				+ "spillDist1=100\nspillRadius1=50\nFarea2=20\nHarea2=40\nQarea2=60\nHfact2=0.5\nQfact2=0.25\nsplashTargs2=ground\n"
				+ "damageLoss2=0.5\ntargCount2=2\nspillDist2=100\nspillRadius2=50\nmodelScale=1.1\nwalk=200\nrun=220\nName=One\n";

		private static String unit(final String id, final String form, final String first, final String second,
				final String more) {
			final String base = OldSaveWorld.FIGHTER.replace("weapsOn=1\n", "").replace("acquire=600\n", "")
					.replace("weapTp1=normal", "weapTp1=" + first).replace("rangeN1=90", "rangeN1=300") + BOTH
					+ "weapTp2=" + second + "\n" + more;
			return "[" + id + "]\n" + base + "[" + form + "]\n" + base
					+ "HP=700\nmanaN=300\ndef=4\nspd=300\nturnRate=0.4\npropWin=50\ndmgplus1=31\ncool1=1.8\nName=Two\nrace=orc\n";
		}

		@Override
		String units() {
			final String hero = "STR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1\nINTplus=1\nPrimary=STR\nPropernames=First\n"
					+ "nameCount=1\nabilList=AInv\n";
			return unit("x001", "x101", "normal", "missile", "") + unit("x002", "x102", "msplash", "mbounce", "")
					+ unit("x003", "x103", "mbounce", "msplash", "") + unit("x004", "x104", "mline", "instant", "")
					+ unit("Xh01", "Xh02", "normal", "missile", hero)
					+ unit("x0b1", "x0b2", "missile", "msplash", "isbldg=1\ncollision=72\n") + "[" + SKIN + "]\n"
					+ OldSaveWorld.FIGHTER + "\n";
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\npawnable=1\nLevel=1\nclass=Permanent\nabilList=AIab\nName=Ring\n"
					+ "[xi02]\nHP=75\ndroppable=1\npawnable=1\nLevel=1\nclass=Charged\nuses=2\nusable=1\nperishable=1\nName=Potion\n";
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIab]\ncode=AIab\nlevels=1\nDataA1=3\nDataB1=2\nDataC1=1\n";
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=3\ntimebase=1\nrace=human\neffect1=ratx\nbase1=2\nmod1=2\neffect2=rhpx\n"
					+ "base2=50\nmod2=50\neffect3=rarm\nbase3=2\nmod3=2\neffect4=rats\nbase4=0.1\nmod4=0.1\n";
		}

		@Override
		String script() {
			return "type ability extends handle\nfunction main takes nothing returns nothing\nendfunction\n";
		}
	}

	static War3ID id(final String text) {
		return War3ID.fromString(text);
	}

	private static JassValue value(final Object value) {
		return value instanceof Integer ? IntegerJassValue.of((Integer) value)
				: value instanceof Float ? RealJassValue.of((Float) value)
						: value instanceof Boolean ? BooleanJassValue.of((Boolean) value)
								: value instanceof String ? new StringJassValue((String) value)
										: new HandleJassValue(null, value);
	}

	static JassValue call(final ContinuedGame game, final String name, final List<Object> arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(value(argument));
		}
		return game.program.getJassNativeManager().getUndeclaredNative(name).call(values, game.game.getGlobalScope(),
				TriggerExecutionScope.EMPTY);
	}

	/** One value a script may set. */
	static final class Probe {
		final String name;
		private final String setter;
		private final String getter;
		private final String kind;
		private final Object field;
		private final List<Object> after;
		private final List<Object> afterRead;

		private Probe(final String name, final String setter, final String getter, final String kind, final Object field,
				final List<Object> after, final List<Object> afterRead) {
			this.name = name;
			this.setter = setter;
			this.getter = getter;
			this.kind = kind;
			this.field = field;
			this.after = after;
			this.afterRead = afterRead;
		}

		Object get(final ContinuedGame game, final Object target) {
			final List<Object> arguments = new ArrayList<>(Arrays.asList(target));
			if (this.field != null) {
				arguments.add(this.field);
			}
			arguments.addAll(this.afterRead);
			final JassValue read = call(game, this.getter, arguments);
			switch (this.kind) {
			case "Integer":
			case "Skin":
				return read.visit(IntegerJassValueVisitor.getInstance());
			case "Real":
				return read.visit(RealJassValueVisitor.getInstance()).floatValue();
			case "Boolean":
				return read.visit(BooleanJassValueVisitor.getInstance());
			default:
				return String.valueOf(read.visit(StringJassValueVisitor.getInstance()));
			}
		}

		Object other(final Object now) {
			switch (this.kind) {
			case "Integer":
				return ((Integer) now) == 3 ? 2 : 3;
			case "Skin":
				return id(SKIN).getValue();
			case "Real":
				return 61.5f;
			case "Boolean":
				return !((Boolean) now);
			default:
				return "abc";
			}
		}

		void set(final ContinuedGame game, final Object target, final Object value) {
			final List<Object> arguments = new ArrayList<>(Arrays.asList(target));
			if (this.field != null) {
				arguments.add(this.field);
			}
			// a weapon field has the weapon before the value
			final boolean weaponField = (this.field != null) && !this.after.isEmpty();
			arguments.addAll(weaponField ? this.after : List.of(value));
			arguments.addAll(weaponField ? List.of(value) : this.after);
			call(game, this.setter, arguments);
		}
	}

	static List<Probe> probes(final boolean items) {
		final List<Probe> probes = new ArrayList<>();
		final String object = items ? "Item" : "Unit";
		for (final String[] kind : new String[][] { { "Integer", "INT" }, { "Real", "REAL" }, { "Boolean", "BOOL" },
				{ "String", "STRING" } }) {
			final Map<?, ?> setters = (Map<?, ?>) staticField(object.toUpperCase(Locale.ROOT) + "_" + kind[1] + "_SET");
			for (final Object code : new TreeSet<Object>(setters.keySet())) {
				probes.add(new Probe(new War3ID((Integer) code).toString(), "BlzSet" + object + kind[0] + "Field",
						"BlzGet" + object + kind[0] + "Field", kind[0],
						new ConvertedConstant(object.toLowerCase(Locale.ROOT) + kind[0].toLowerCase(Locale.ROOT) + "field",
								(Integer) code),
						List.of(), List.of()));
			}
		}
		if (items) {
			return probes;
		}
		for (int weapon = 0; weapon < 2; weapon++) {
			weapons(probes, "Integer", WEAPON_INTEGERS, weapon);
			weapons(probes, "Real", WEAPON_REALS, weapon);
			weapons(probes, "Boolean", WEAPON_BOOLEANS, weapon);
			weapons(probes, "String", WEAPON_STRINGS, weapon);
		}
		for (final String[] function : FUNCTIONS) {
			if (function[3].equals("weapon")) {
				// they count the weapons from 1 in a map of this age
				for (int weapon = 1; weapon < 3; weapon++) {
					probes.add(new Probe(function[0] + weapon, function[0], function[2], function[1], null, List.of(weapon),
							List.of(weapon)));
				}
			}
			else if (function[3].equals("hero")) {
				probes.add(new Probe(function[0], function[0], function[2], function[1], null, List.of(true),
						List.of(false)));
			}
			else {
				probes.add(new Probe(function[0], function[0], function[2], function[1], null, List.of(), List.of()));
			}
		}
		probes.add(new Probe("SetUnitFlyHeight", "SetUnitFlyHeight", "GetUnitFlyHeight", "Real", null, List.of(0f), List.of()));
		probes.add(new Probe("SetUnitScale", "SetUnitScale", "BlzGetUnitRealField", "Real", null, List.of(1f, 1f),
				List.of(new ConvertedConstant("unitrealfield", id("usca").getValue()))));
		probes.add(new Probe("SetUnitVertexColor", "SetUnitVertexColor", "BlzGetUnitIntegerField", "Integer", null,
				List.of(255, 255, 255), List.of(new ConvertedConstant("unitintegerfield", id("uclr").getValue()))));
		return probes;
	}

	private static void weapons(final List<Probe> probes, final String kind, final String[] codes, final int weapon) {
		for (final String code : codes) {
			probes.add(new Probe(code + "#" + weapon, "BlzSetUnitWeapon" + kind + "Field", "BlzGetUnitWeapon" + kind + "Field",
					kind, new ConvertedConstant("unitweapon" + kind.toLowerCase(Locale.ROOT) + "field", id(code).getValue()),
					List.of(weapon), List.of(weapon)));
		}
	}

	private static Object staticField(final String name) {
		try {
			final java.lang.reflect.Field field = Class.forName(CLASS).getDeclaredField(name);
			field.setAccessible(true);
			return field.get(null);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static CUnit happens(final ContinuedGame game, final Event event, final CUnit unit) {
		switch (event) {
		case FORM:
			unit.setTypeId(game.game, form(unit), false);
			break;
		case FORM_AND_BACK:
			final War3ID before = unit.getTypeId();
			unit.setTypeId(game.game, form(unit), false);
			unit.setTypeId(game.game, before, false);
			break;
		case REVIVED:
			call(game, "KillUnit", List.of(unit));
			break;
		case LEVEL:
			call(game, "SetHeroLevel", List.of(unit, 3, false));
			break;
		case OWNER:
			call(game, "SetUnitOwner", List.of(unit, game.game.getPlayer(1), true));
			break;
		case ILLUSION:
			return CIllusions.create(game.game, unit, 0, 0, 0, 0, 1, 1, 60, id("BIil"));
		default:
			break;
		}
		return unit;
	}

	private static War3ID form(final CUnit unit) {
		final String type = unit.getTypeId().toString();
		return id(type.startsWith("X") ? "Xh02" : type.equals("x0b1") ? "x0b2" : type.replace("x0", "x1"));
	}

	static boolean same(final Object one, final Object other) {
		return one instanceof Float ? Math.abs((Float) one - (Float) other) < 0.01f : one.equals(other);
	}

	/** The values the unit has after the event beside those a unit has that was given none. */
	private static String answer(final Probe probe, final Object was, final Object set, final Object now, final Object plain) {
		if (same(now, set)) {
			return KEPT;
		}
		if (same(now, plain)) {
			return LOST;
		}
		if ((now instanceof Number) && !same(plain, was) && (Math.abs((((Number) now).floatValue() - ((Number) set).floatValue())
				- (((Number) plain).floatValue() - ((Number) was).floatValue())) < 0.01f)) {
			return MOVED;
		}
		return "was " + was + " set " + set + " now " + now + " without it " + plain;
	}

	private static String expected(final Probe probe, final Event event, final boolean hero) {
		switch (event) {
		case FORM:
		case FORM_AND_BACK:
			if (OF_THE_FORM_AND_THE_SCRIPT.contains(probe.name)) {
				return event == Event.FORM ? MOVED : KEPT;
			}
			return THROUGH_A_FORM.contains(probe.name) || (hero && THROUGH_A_FORM_OF_A_HERO.contains(probe.name)) ? KEPT
					: LOST;
		case UPGRADE:
			return RAISED_BY_THE_UPGRADE.contains(probe.name) ? MOVED : KEPT;
		case LEVEL:
			return RAISED_BY_THE_LEVEL.contains(probe.name) ? MOVED : KEPT;
		case ILLUSION:
			return OF_AN_ILLUSION.contains(probe.name) ? KEPT : LOST;
		default:
			return KEPT;
		}
	}

	/** Whether the unit, or a weapon of its kind, has no such value to set. */
	private static boolean refused(final String type, final Probe probe) {
		if (!type.startsWith("X") && OF_HEROES.contains(probe.name)) {
			return true;
		}
		final int mark = probe.name.indexOf('#');
		if (mark < 0) {
			return false;
		}
		final String weapon = WEAPONS.get(type)[probe.name.charAt(mark + 1) - '0'];
		switch (probe.name.substring(0, mark)) {
		case "ua1z":
		case "uma1":
		case "umh1":
			return !weapon.startsWith("m");
		case "ua1m":
			return !weapon.startsWith("m") && !weapon.equals("instant");
		case "ua1f":
		case "ua1h":
		case "ua1q":
		case "uhd1":
		case "uqd1":
			return !weapon.equals("msplash");
		case "udl1":
		case "utc1":
			return !weapon.equals("mbounce");
		case "usd1":
		case "usr1":
			return !weapon.equals("mline");
		case "ua1p":
			return !Set.of("msplash", "mbounce", "mline").contains(weapon);
		default:
			return false;
		}
	}

	/** One value: the unit that is given it and one that is not, the value before and the one set. */
	private static final class Case {
		private final Probe probe;
		private CUnit unit;
		private CUnit other;
		private Object was;
		private Object set;

		private Case(final Probe probe) {
			this.probe = probe;
		}
	}

	private static List<Case> cases(final ContinuedGame game, final String type) {
		final List<Case> cases = new ArrayList<>();
		int place = 0;
		for (final Probe probe : probes(false)) {
			if (refused(type, probe)) {
				continue;
			}
			final Case made = new Case(probe);
			made.unit = game.place(type, 0, -1500 + (100 * (place % 30)), -1500 + (100 * (place / 30)));
			place++;
			made.other = game.place(type, 0, -1500 + (100 * (place % 30)), -1500 + (100 * (place / 30)));
			place++;
			made.was = probe.get(game, made.unit);
			made.set = probe.other(made.was);
			probe.set(game, made.unit, made.set);
			cases.add(made);
		}
		return cases;
	}

	private static String played(final String type, final Event event) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		ContinuedGame game = new ContinuedGame(new World());
		game.playTo(1);
		final List<Case> cases = cases(game, type);
		final CUnit later = game.place(type, 0, 1700, 1700);
		for (final Case one : cases) {
			if (!same(one.probe.get(game, one.unit), one.set)) {
				wrong.append(type + " " + one.probe.name + " set " + one.set + " reads " + one.probe.get(game, one.unit) + "\n");
			}
			if (!same(one.probe.get(game, one.other), one.was) || !same(one.probe.get(game, later), one.was)) {
				wrong.append(type + " " + one.probe.name + " changes for other units\n");
			}
		}
		switch (event) {
		case TIME:
			game.playTo(40);
			break;
		case UPGRADE:
			call(game, "SetPlayerTechResearched", List.of(game.game.getPlayer(0), id("Rx01").getValue(), 1));
			break;
		case SAVED:
			final ContinuedGame loaded = game.savedAndLoaded();
			game.close();
			game = loaded;
			break;
		default:
			break;
		}
		for (final Case one : cases) {
			one.unit = happens(game, event, game.game.getUnit(one.unit.getHandleId()));
			one.other = happens(game, event, game.game.getUnit(one.other.getHandleId()));
		}
		if (event == Event.REVIVED) {
			game.playTo(100);
			for (final Case one : cases) {
				call(game, "ReviveHero", List.of(one.unit, 0f, 0f, false));
				call(game, "ReviveHero", List.of(one.other, 0f, 0f, false));
			}
		}
		for (final Case one : cases) {
			if (FILLS_AND_EMPTIES.contains(one.probe.name)
					|| ((event == Event.ILLUSION) && UNREAD_ON_ILLUSIONS.contains(one.probe.name))) {
				continue;
			}
			final String answer = answer(one.probe, one.was, one.set, one.probe.get(game, one.unit),
					one.probe.get(game, one.other));
			if (!answer.equals(expected(one.probe, event, type.startsWith("X")))) {
				wrong.append(type + " " + one.probe.name + " after " + event + ": " + answer + "\n");
			}
		}
		game.close();
		return wrong.toString();
	}

	@Test
	void aUnitLooksLikeItsSkinUntilItIsOfAnotherType() throws IOException {
		final List<String> shown = new ArrayList<>();
		final ContinuedGame game = new ContinuedGame(new World() {
			@Override
			void shown(final String method, final Object[] args) {
				if (method.equals("unitUpdatedType")) {
					shown.add(args[1].toString());
				}
			}
		});
		game.playTo(1);
		final CUnit unit = game.place("x001", 0, 0, 0);
		assertEquals("x001", unit.getShownTypeId(game.game).toString());
		call(game, "BlzSetUnitSkin", List.of(unit, id(SKIN).getValue()));
		assertEquals(List.of(SKIN), shown);
		call(game, "KillUnit", List.of(unit));
		game.playTo(4);
		unit.resurrect(game.game);
		assertEquals(List.of(SKIN, SKIN), shown);
		final ContinuedGame loaded = game.savedAndLoaded();
		game.close();
		final CUnit same = loaded.game.getUnit(unit.getHandleId());
		assertEquals(SKIN, same.getShownTypeId(loaded.game).toString());
		same.setTypeId(loaded.game, id("x101"), false);
		assertEquals("x101", same.getShownTypeId(loaded.game).toString());
		call(loaded, "BlzSetUnitSkin", List.of(same, id("none").getValue()));
		assertEquals("x101", same.getShownTypeId(loaded.game).toString());
		loaded.close();
	}

	@Test
	void aValueSetOnOneUnitIsItsOwnAndLastsAsLongAsItDoes() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final String type : WEAPONS.keySet()) {
			for (final Event event : Event.values()) {
				if (type.startsWith("X") || ((event != Event.REVIVED) && (event != Event.LEVEL))) {
					wrong.append(played(type, event));
				}
			}
		}
		assertEquals("", wrong.toString());
	}
}

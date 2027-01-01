package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.warsmash.units.ObjectEditorFieldsTest;

/**
 * A script of random calls of all natives: each with arguments of the types it takes but of any value, at any moment.
 * It is kept as single statements, so that those a finding does not need can be taken out again.
 */
final class OddScript {
	/** What its scripts are made of. */
	static final class Natives {
		private final Map<String, String> enums = new TreeMap<>();
		private final List<EveryNativeBothWaysTest.Signature> all;
		private final String declarations;
		private final Map<String, String> loaders = new HashMap<>();
		/** The natives that save a handle of a type in a table. */
		private final Map<String, EveryNativeBothWaysTest.Signature> savers = new HashMap<>();
		/** Those without an argument, as the answers about an event, by the type they return. */
		private final Map<String, List<String>> answers = new TreeMap<>();
		/** Those that change what the world is made of; the others mostly answer or draw. */
		private final List<EveryNativeBothWaysTest.Signature> moving = new ArrayList<>();
		/** Those that run a function of the script. */
		private final List<EveryNativeBothWaysTest.Signature> running = new ArrayList<>();

		Natives(final Set<String> without) throws IOException {
			this.all = new ArrayList<>(EveryNativeBothWaysTest.listedSignatures(this.enums));
			this.declarations = EveryNativeBothWaysTest.declarations(this.all, this.enums, this.loaders);
			for (final EveryNativeBothWaysTest.Signature signature : this.all) {
				if (signature.name.startsWith("Convert") && signature.name.endsWith("Field")) {
					this.enums.put(signature.name.substring("Convert".length()).toLowerCase(Locale.ROOT), signature.name);
				}
			}
			this.all.removeIf(signature -> without.contains(signature.name));
			for (final EveryNativeBothWaysTest.Signature signature : this.all) {
				if (signature.name.matches("Save\\w+Handle") && (signature.count() == 4)) {
					this.savers.putIfAbsent(signature.type(3), signature);
				}
				if (signature.count() == 0) {
					this.answers.computeIfAbsent(signature.returns, key -> new ArrayList<>()).add(signature.name);
				}
				if (MOVING.matcher(signature.name).find()) {
					this.moving.add(signature);
				}
				if (signature.types.containsValue("code") || signature.types.containsValue("boolexpr")) {
					this.running.add(signature);
				}
			}
		}

		/** The whole script around the functions told. */
		String script(final String told) {
			final String frame = EveryNativeBothWaysTest.holding(false) + String.join("\n", "globals", "integer count = 0",
					"integer ran = 0", "endglobals", "function Step takes nothing returns nothing", "set ran = 0", "endfunction",
					"function CountSteps takes nothing returns nothing",
					"call TimerStart(CreateTimer(), 0.05, true, function Step)", "endfunction",
					"function Truth takes boolean b returns string", "if b then", "return \"yes\"", "endif", "return \"no\"",
					"endfunction", "function Text takes string s returns string", "if s == null then", "return \"null\"", "endif",
					"return \"'\" + s + \"'\"", "endfunction", "");
			final String text = frame + told;
			final Set<String> used = new HashSet<>();
			final Matcher word = Pattern.compile("\\w+").matcher(text);
			while (word.find()) {
				used.add(word.group());
			}
			final StringBuilder script = new StringBuilder();
			for (final String line : this.declarations.split("\n")) {
				if (!line.startsWith("native ") || used.contains(line.split(" ")[1])) {
					script.append(line).append('\n');
				}
			}
			return script.append(text).toString();
		}
	}

	private static final Pattern MOVING = Pattern.compile("^(Create|Remove|Destroy|Kill|Issue|Group|Trigger|Unit|SetUnit"
			+ "|Timer|Region|Item|Save|Load|Flush|Execute|Pause|Show|Revive|SetHero|Force|Enum|BlzSetUnit|BlzSetAbility|Resume)");
	/** The kinds of handles a script has one of, in the order they are made in. */
	private static final List<String> KINDS = kinds();
	/**
	 * Ends a function that ran too often: Lua itself lets no more than 200 threads wait for one another, where JASS lets
	 * more.
	 */
	static final String LIMITED = "set count = count + 1\nset ran = ran + 1\nif count > 600 or ran > 50 then\n";
	private static final int FUNCTIONS = 6;
	private static final int CONDITIONS = 3;
	/** The function that runs when the map starts, and the one of the values the variables start with. */
	private static final int MAIN = FUNCTIONS + CONDITIONS;
	private static final int STARTS = MAIN + 1;
	/** What is changed in the data of the map, each as a type and the line it gets. */
	private static final int DATA = STARTS + 1;
	private static final String[] TYPES = { "'x001'", "'Xh01'", "'Xh02'", "'x00c'", "'x004'", "'x006'", "'x0b1'", "'x0h1'",
			"'x0s1'", "'x0b2'", "'x0t1'", "'x0u1'", "'x0m1'", "'x002'" };
	private static final String[] MORE_INTEGERS = { "'AHtb'", "'AHbz'", "'AOcl'", "'AHwe'", "'Aslo'", "'Abrf'", "'AInv'",
			"'AHad'", "'Rx01'", "'xi02'", "'xi03'", "'xi04'", "'BTLF'", "'AIhe'", "852095", "852089", "852008" };
	private static final String[] MORE_STRINGS = { "\"thunderbolt\"", "\"blizzard\"", "\"waterelemental\"", "\"slow\"",
			"\"repair\"", "\"load\"", "\"unload\"", "\"harvest\"", "\"berserk\"" };
	private static final String[] INTEGERS = { "0", "1", "1", "2", "3", "5", "-1", "-7", "12", "15", "16", "24", "27", "28", "100", "300",
			"2147483647", "-2147483647 - 1", "'x001'", "'x001'", "'xi01'", "'xt01'", "'none'", "851971", "851972", "851983",
			"851986", "851990", "count" };
	private static final String[] REALS = { "0", "0", "0.02", "0.3", "0.5", "1", "1.5", "-1", "3", "90", "250", "900", "1100",
			"1100", "1200", "-900", "9999999", "-100000000000000000000.0", "100000000000000000000.0", "0.00001" };
	/** Infinity, its negative and what is no number: what a script's own sums can come to. */
	private static final String[] ENDLESS_REALS = { "Pow(10, 50)", "-Pow(10, 50)", "(Pow(10, 50) - Pow(10, 50))" };
	private static final String[] STRINGS = { "\"\"", "null", "\"a\"", "\"smart\"", "\"attack\"", "\"move\"", "\"stop\"",
			"\"stand\"", "\"x.mdx\"", "\"CLPB\"", "\"7\"", "\"-3.5x\"", "\"origin\"", "\"%s \\\\\"", "I2S(count)" };

	/** Of the fields of units, items and abilities there are. */
	private static final String[] FIELDS = { "'ulev'", "'udef'", "'uhpm'", "'umpm'", "'uhpr'", "'usca'", "'unam'", "'uacq'",
			"'ubld'", "'ihtp'", "'iper'", "'iusa'", "'iclr'", "'aite'", "'alev'", "'anam'", "'acdn'", "'aran'", "'amcs'", "'ua1b'",
			"'ua1c'", "'uaen'", "0", "'none'" };

	private final Natives natives;
	private final Random random;
	/** Whether its map has heroes, casters, buildings, shops and items, some of them with odd values. */
	final boolean rich;
	/** The statements of each function, the conditions after the plain ones and main after them. */
	final List<List<String>> bodies = new ArrayList<>();

	OddScript(final Natives natives, final long seed, final boolean rich) {
		this.natives = natives;
		this.rich = rich;
		this.random = new Random(seed * 104729);
		for (int function = 0; function <= STARTS; function++) {
			this.bodies.add(new ArrayList<>());
			if (function == MAIN) {
				for (final String kind : new String[] { "hashtable", "group", "trigger", "unit", "unit", "item", "timer" }) {
					this.bodies.get(function).add(made(kind));
				}
			}
			final int length = function == MAIN ? 24 : function == STARTS ? 2 : 2 + this.random.nextInt(8);
			for (int i = 0; i < length; i++) {
				this.bodies.get(function).add(function == STARTS ? start(i) : statement(function == MAIN));
			}
		}
		this.bodies.add(new ArrayList<>());
		for (int i = rich ? this.random.nextInt(8) : 0; i > 0; i--) {
			this.bodies.get(DATA).add(change());
		}
	}

	private OddScript(final OddScript other, final List<List<String>> bodies) {
		this.natives = other.natives;
		this.random = null;
		this.rich = other.rich;
		this.bodies.addAll(bodies);
	}

	private static List<String> kinds() {
		final List<String> kinds = new ArrayList<>(EveryNativeBothWaysTest.MADE.keySet());
		kinds.remove("framehandle");
		return Collections.unmodifiableList(kinds);
	}

	private <T> T one(final List<T> of) {
		return of.get(this.random.nextInt(of.size()));
	}

	private String one(final String... of) {
		return of[this.random.nextInt(of.length)];
	}

	private String start(final int number) {
		final String kind = one(Arrays.asList("unit", "timer", "group", "trigger", "item", "rect"));
		return kind + " early" + number + " = " + EveryNativeBothWaysTest.MADE.get(kind);
	}

	private String change() {
		final String value = one(ObjectEditorFieldsTest.ODD_VALUES);
		switch (this.random.nextInt(4)) {
		case 0:
			return "xi0" + (1 + this.random.nextInt(4)) + " " + one(ObjectEditorFieldsTest.ITEM.split(" ")) + "=" + value;
		case 1:
			return one("AHtb", "AHbz", "AOcl", "AHwe", "Aslo", "Abrf", "AHad", "AInv", "AIhe") + " "
					+ one("DataA1", "DataB1", "DataC1", "Dur1", "HeroDur1", "Cost1", "Cool1", "Rng1", "Area1", "levels", "targs1",
							"BuffID1", "UnitID1", "Cast1", "reqLevel", "EfctID1") + "=" + value;
		default:
			return one(TYPES).replace("'", "") + " " + one(ObjectEditorFieldsTest.UNIT.split(" ")) + "=" + value;
		}
	}

	/** The data with what this script changes in them. */
	String changed(final String data) {
		String text = "\n" + data;
		for (final String change : this.bodies.get(DATA)) {
			final String head = "\n[" + change.substring(0, 4) + "]\n";
			final int type = text.indexOf(head);
			if (type >= 0) {
				final String line = change.substring(5);
				int end = text.indexOf("\n[", type + 1);
				end = end < 0 ? text.length() : end;
				final String field = "(?m)^" + Pattern.quote(line.substring(0, line.indexOf('=') + 1)) + ".*(\n|\\z)";
				text = text.substring(0, type) + head + line + "\n"
						+ text.substring(type + head.length(), end).replaceAll(field, "") + text.substring(end);
			}
		}
		return text;
	}

	private String made(final String kind) {
		if (kind.equals("unit") && this.rich) {
			return "set h_unit = CreateUnit(Player(" + one("0", "0", "1", "12") + "), " + one(TYPES) + ", " + one("900", "1100", "1300")
					+ ", " + one("900", "1100") + ", 90)";
		}
		return "call Make_" + kind + "()";
	}

	/** What maps do with handles: kept in tables, asked for again and compared, gone through in a group. */
	private String kept() {
		final String kind = one(KINDS);
		final EveryNativeBothWaysTest.Signature save = this.natives.savers.get(kind);
		final String load = this.natives.loaders.get(kind);
		if (this.random.nextInt(3) == 0) {
			return one("call Say(\"cached \" + I2S(GetStoredInteger(InitGameCache(\"c\"), \"m\", \"k\")))",
					"call StoreInteger(InitGameCache(\"c\"), \"m\", \"k\", " + one(INTEGERS) + ")",
					"call Say(\"cached \" + Truth(StoreUnit(InitGameCache(\"c\"), \"m\", \"k\", h_unit)))",
					"set h_unit = RestoreUnit(InitGameCache(\"c\"), \"m\", \"k\", Player(0), 1100, 900, 90)",
					"call FlushStoredMission(InitGameCache(\"c\"), \"m\")",
					"call SaveInteger(h_hashtable, 1, GetHandleId(h_" + kind + "), count)",
					"call Say(\"of " + kind + " \" + I2S(LoadInteger(h_hashtable, 1, GetHandleId(h_" + kind + "))))",
					"call RemoveSavedInteger(h_hashtable, 1, GetHandleId(h_" + kind + "))");
		}
		if ((save == null) || (load == null) || (this.random.nextInt(4) == 0)) {
			return "loop\nset ran = ran + 1\nexitwhen FirstOfGroup(h_group) == null or ran > 40\n" + statement(false)
					+ "\ncall GroupRemoveUnit(h_group, FirstOfGroup(h_group))\nendloop";
		}
		final String slot = "(h_hashtable, 0, " + one("0", "1", "2");
		switch (this.random.nextInt(3)) {
		case 0:
			return "call " + save.name + slot + ", h_" + kind + ")";
		case 1:
			return "set h_" + kind + " = " + load + slot + ")";
		default:
			return "call Say(\"" + kind + " \" + Truth(h_" + kind + " == " + load + slot + ")))";
		}
	}

	private String statement(final boolean atStart) {
		final int kind = this.random.nextInt(22);
		if (kind >= 20) {
			return kept();
		}
		if ((kind < 2) || (atStart && (kind < 7))) {
			return made(this.random.nextInt(3) == 0 ? "unit" : one(KINDS));
		}
		if (kind == 2) {
			final String destroyed = one(new ArrayList<>(EveryNativeBothWaysTest.DESTROYED.keySet()));
			return "call " + EveryNativeBothWaysTest.DESTROYED.get(destroyed);
		}
		if (kind == 3) {
			return "call TimerStart(" + argument("timer", 0) + ", " + one("0", "0.02", "0.1", "0.3", "0.5", "1") + ", "
					+ one("true", "false") + ", " + argument("code", 0) + ")";
		}
		if (kind == 4) {
			return one("call TriggerSleepAction(" + one("0", "0.1", "0.5", "-1") + ")", "call ForGroup(h_group, " + argument("code", 0) + ")",
					"call ExecuteFunc(\"" + argument("code", 0).replaceAll("function |null", "") + "\")");
		}
		if (kind == 5) {
			return "call TriggerRegister" + one("TimerEvent(h_trigger, 0.3, true)", "DeathEvent(h_trigger, h_unit)",
					"EnterRegion(h_trigger, h_region, " + argument("boolexpr", 0) + ")",
					"UnitEvent(h_trigger, h_unit, ConvertUnitEvent(" + (52 + this.random.nextInt(40)) + "))",
					"PlayerUnitEvent(h_trigger, Player(0), ConvertPlayerUnitEvent(" + (18 + this.random.nextInt(34)) + "), "
							+ argument("boolexpr", 0) + ")");
		}
		if (kind == 6) {
			return one("call GroupAddUnit(h_group, h_unit)", "call GroupEnumUnitsInRange(h_group, 1000, 1000, 900, "
					+ argument("boolexpr", 0) + ")", "call TriggerAddAction(h_trigger, " + argument("code", 0) + ")",
					"call TriggerAddCondition(h_trigger, " + argument("boolexpr", 0) + ")", "call TriggerExecute(h_trigger)",
					"call Say(Truth(TriggerEvaluate(h_trigger)))");
		}
		final EveryNativeBothWaysTest.Signature signature = one(
				kind < 12 ? this.natives.moving : kind < 14 ? this.natives.running : this.natives.all);
		final String call = call(signature, 0);
		if (KINDS.contains(signature.returns) && this.random.nextBoolean()) {
			return "set h_" + signature.returns + " = " + call;
		}
		if (signature.returns.equals("boolean") && (this.random.nextInt(3) == 0)) {
			return "if " + call + " then\n" + statement(false) + "\nendif";
		}
		final String said = EveryNativeBothWaysTest.said(signature.returns, call);
		if (said.isEmpty()) {
			return "call " + call + "\ncall Say(\"" + signature.name + "\")";
		}
		return "call Say(\"" + signature.name + " \" + " + said + ")";
	}

	private String call(final EveryNativeBothWaysTest.Signature signature, final int depth) {
		final List<String> arguments = new ArrayList<>();
		for (int i = 0; i < signature.count(); i++) {
			arguments.add(argument(signature.type(i), depth));
		}
		return signature.name + "(" + String.join(", ", arguments) + ")";
	}

	private String argument(final String type, final int depth) {
		final List<String> answers = this.natives.answers.get(type);
		if ((answers != null) && (this.random.nextInt(5) == 0)) {
			return one(answers) + "()";
		}
		switch (type) {
		case "integer":
			return this.rich && (this.random.nextInt(3) == 0) ? one(this.random.nextBoolean() ? TYPES : MORE_INTEGERS)
					: one(INTEGERS);
		case "real":
			return this.random.nextInt(10) == 0 ? one(ENDLESS_REALS) : one(REALS);
		case "string":
			return this.rich && (this.random.nextInt(3) == 0) ? one(MORE_STRINGS) : one(STRINGS);
		case "boolean":
			return one("true", "false");
		case "code":
			final int function = this.random.nextInt(FUNCTIONS + CONDITIONS + 1);
			return function < (FUNCTIONS + CONDITIONS) ? "function F" + function : "null";
		case "boolexpr":
		case "conditionfunc":
		case "filterfunc":
			if (this.random.nextInt(4) > 0) {
				return (type.equals("filterfunc") ? "Filter" : "Condition") + "(function F"
						+ (FUNCTIONS + this.random.nextInt(CONDITIONS)) + ")";
			}
			break;
		case "player":
			return "Player(" + one("0", "0", "1", "12", "15", "3") + ")";
		case "widget":
			return argument(one("unit", "item", "destructable"), depth);
		case "handle":
		case "agent":
			return argument(one(KINDS), depth);
		default:
		}
		if (this.random.nextInt(12) == 0) {
			return "null";
		}
		if (type.endsWith("field") && this.natives.enums.containsKey(type)) {
			return this.natives.enums.get(type) + "(" + one(FIELDS) + ")";
		}
		if (type.equals("camerasetup")) {
			return "CreateCameraSetup()";
		}
		if (type.equals("ability")) {
			return one("BlzGetUnitAbilityByIndex(h_unit, 0)", "BlzGetUnitAbility(h_unit, 'Amov')");
		}
		if (this.natives.enums.containsKey(type)) {
			return this.natives.enums.get(type) + "(" + (this.random.nextInt(8) == 0 ? one("-1", "9999", "2147483647")
					: this.random.nextInt(one("8", "60", "320").length() == 1 ? 8 : 320)) + ")";
		}
		if (this.natives.loaders.containsKey(type) && (this.random.nextInt(8) == 0)) {
			return this.natives.loaders.get(type) + "(h_hashtable, 0, " + one("0", "1", "2") + ")";
		}
		return KINDS.contains(type) ? "h_" + type : "null";
	}

	/** The smaller scripts a finding is looked for in, without the statements from first on. */
	OddScript without(final int first, final int count) {
		final List<List<String>> left = new ArrayList<>();
		int number = 0;
		for (final List<String> body : this.bodies) {
			final List<String> kept = new ArrayList<>();
			for (final String statement : body) {
				if ((number < first) || (number >= (first + count))) {
					kept.add(statement);
				}
				number++;
			}
			left.add(kept);
		}
		return new OddScript(this, left);
	}

	int size() {
		int size = 0;
		for (final List<String> body : this.bodies) {
			size += body.size();
		}
		return size;
	}

	/** The functions without what stands around them in every script. */
	String told() {
		final StringBuilder text = new StringBuilder();
		for (final String change : this.bodies.get(DATA)) {
			text.append("// ").append(change).append('\n');
		}
		text.append("globals\n");
		for (final String start : this.bodies.get(STARTS)) {
			text.append(start).append('\n');
		}
		text.append("endglobals\n");
		// a script can only name a function that stands before the place
		for (int function = 0; function < MAIN; function++) {
			final boolean condition = function >= FUNCTIONS;
			text.append("function R").append(function).append(" takes nothing returns ")
					.append(condition ? "boolean" : "nothing").append("\ncall ExecuteFunc(\"F").append(function).append("\")\n")
					.append(condition ? "return true\n" : "").append("endfunction\n");
		}
		for (int number = 0; number < STARTS; number++) {
			final int function = number == MAIN ? MAIN : (number + FUNCTIONS) % MAIN;
			final boolean condition = (function >= FUNCTIONS) && (function < MAIN);
			text.append("function ").append(function == MAIN ? "main" : "F" + function).append(" takes nothing returns ")
					.append(condition ? "boolean" : "nothing").append('\n');
			if (function == MAIN) {
				text.append("call CountSteps()\n");
			}
			else {
				text.append(LIMITED + "return").append(condition ? " false" : "")
						.append("\nendif\n");
			}
			for (final String statement : this.bodies.get(function)) {
				String told = statement;
				for (int later = number; later < MAIN; later++) {
					final int named = (later + FUNCTIONS) % MAIN;
					told = told.replace("function F" + named, "function R" + named);
				}
				text.append(told).append('\n');
			}
			text.append(condition ? "return " + ((function % 2) == 0) + "\n" : "").append("endfunction\n");
		}
		return text.toString();
	}

	String script() {
		return this.natives.script(told());
	}
}

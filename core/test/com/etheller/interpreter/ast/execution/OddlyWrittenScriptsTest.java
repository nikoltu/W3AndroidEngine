package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/**
 * Scripts as the tools of map makers and optimisers write them: names of one letter or like those of natives and
 * keywords, locals that hide globals, numbers in every form, brackets, comments and line ends anywhere. Each does, to
 * the value, the count of operations and the place, what the same script does written plainly, with joined instructions
 * and without.
 */
@NoSurvivedErrors.Expected("The made-up functions fail on purpose")
class OddlyWrittenScriptsTest {
	private static final Pattern TOKEN = Pattern
			.compile("\"[^\"]*\"|'[^']*'|\\d+\\.\\d+|\\d+|\\w+|[=!<>]=|\n|[^\\s\\w]");
	private static final Pattern FUNCTION = Pattern.compile("(?s)function (\\w+) takes (.*?) returns.*?endfunction\n");
	private static final Pattern GLOBAL = Pattern.compile("(?m)^ +(?:integer|real|boolean|agent|string) (?:array )?(\\w+)");
	private static final Pattern PARAMETER = Pattern.compile("(?:integer|real) (\\w+)");
	private static final Pattern LOCAL = Pattern.compile("local \\w+ (\\w+)");
	/** What may stand before a value. */
	private static final Set<String> BEFORE_VALUE = new HashSet<>(
			Arrays.asList("(", "[", ",", "+", "-", "*", "/", "=", "==", "!=", "<", ">=", "return", "and", "or"));
	private static final String[] LIKE_OTHERS = { "mark", "MARK", "give", "wait", "WAIT", "fail", "FAIL", "If", "IF", "Then",
			"Loop", "LOOP", "Set", "Call", "Return", "Function", "Local", "Takes", "Nothing", "Integer", "Real", "String",
			"Agent", "AGENT", "Null", "NULL", "True", "FALSE", "Globals", "Array", "Endif", "Exitwhen", "Code", "Handle",
			"Type", "Native", "And", "OR", "Not", "x1", "a_b", "O0", "l1I" };
	private static final String[] COMMENTS = { "//", "// endfunction", "//\"", "// 'x", "//! import \"a.j\"", "/// /* ",
			"//call Mark(1, 2)", "//\t\u00E4\u00DF" };

	private static final class Writer {
		private final Random random;
		private final Map<String, String> globals = new HashMap<>();
		private final Map<String, String> functions = new HashMap<>();
		private final StringBuilder out = new StringBuilder();
		private final String lineEnd;
		private int hiding;

		Writer(final long seed) {
			this.random = new Random(seed);
			this.lineEnd = one("\n", "\r\n", "\r", null);
		}

		private String one(final String... choices) {
			return choices[this.random.nextInt(choices.length)];
		}

		private List<String> names() {
			final List<String> names = new ArrayList<>(Arrays.asList(LIKE_OTHERS));
			for (char letter = 'a'; letter <= 'z'; letter++) {
				names.add(String.valueOf(letter));
				names.add(String.valueOf(Character.toUpperCase(letter)));
			}
			Collections.shuffle(names, this.random);
			return names;
		}

		private String integer(final long value) {
			switch (this.random.nextInt(value > 0 ? 7 : 3)) {
			case 0:
				return "0x" + Long.toHexString(value);
			case 1:
				return "$" + Long.toHexString(value).toUpperCase();
			case 2:
				return String.valueOf(value);
			case 3:
				return "0" + Long.toOctalString(value);
			case 4:
				return "0X" + Long.toHexString(value).toUpperCase();
			case 5:
				return (value > ' ') && (value < 127) && (value != '\'') && (value != '\\') ? "'" + (char) value + "'"
						: "000" + Long.toOctalString(value);
			default:
				return "0x00" + Long.toHexString(value);
			}
		}

		private String number(final String token) {
			if (token.charAt(0) == '\'') {
				long value = 0;
				for (int i = 1; i < (token.length() - 1); i++) {
					value = (value << 8) | token.charAt(i);
				}
				return this.random.nextBoolean() ? token : integer(value);
			}
			if (token.indexOf('.') < 0) {
				return integer(Long.parseLong(token));
			}
			final String shorter = token.replaceAll("^0(?=\\.\\d)", "").replaceAll("(?<=\\d)\\.0$", ".");
			return one(token, token + "0", token + "000", shorter);
		}

		private void write(final String text, final Map<String, String> locals) {
			String before = "\n";
			final Matcher token = TOKEN.matcher(text);
			while (token.find()) {
				final String plain = token.group();
				if (plain.equals("\n")) {
					endLine();
					before = plain;
					continue;
				}
				final char next = token.end() < text.length() ? text.charAt(token.end()) : '\n';
				final boolean isNumber = Character.isDigit(plain.charAt(0)) || (plain.charAt(0) == '\'');
				final boolean isVariable = locals.containsKey(plain) || this.globals.containsKey(plain);
				String odd = plain;
				if (isNumber) {
					odd = number(plain);
				}
				else if (locals.containsKey(plain)) {
					odd = locals.get(plain);
				}
				else if (this.functions.containsKey(plain)) {
					odd = this.functions.get(plain);
				}
				else if (isVariable) {
					odd = this.globals.get(plain);
				}
				if ((isNumber || (isVariable && (next != '['))) && BEFORE_VALUE.contains(before)) {
					for (int i = this.random.nextInt(4); i > 2; i--) {
						odd = "(" + space() + odd + space() + ")";
					}
				}
				final char last = this.out.length() == 0 ? '\n' : this.out.charAt(this.out.length() - 1);
				this.out.append(joins(last) && joins(odd.charAt(0)) ? one(" ", "\t", "  ") : space()).append(odd);
				before = plain;
			}
		}

		private static boolean joins(final char letter) {
			return Character.isLetterOrDigit(letter) || (letter == '_') || (letter == '$') || (letter == '.')
					|| (letter == '\'');
		}

		private String space() {
			return one("", "", "", " ", "\t ");
		}

		private void endLine() {
			do {
				if (this.random.nextInt(5) == 0) {
					this.out.append(space()).append(one(COMMENTS));
				}
				this.out.append(this.lineEnd == null ? one("\n", "\r\n", "\r") : this.lineEnd);
			}
			while (this.random.nextInt(6) == 0);
		}

		private String written(final String script) {
			final List<String> names = names();
			final Matcher global = GLOBAL.matcher(script.substring(0, script.indexOf("endglobals")));
			while (global.find()) {
				this.globals.put(global.group(1), names.remove(0));
			}
			final Matcher function = FUNCTION.matcher(script);
			while (function.find()) {
				this.functions.put(function.group(1),
						function.group(1).startsWith("Start") ? function.group(1) : names.remove(0));
			}
			function.reset();
			int end = 0;
			while (function.find()) {
				write(script.substring(end, function.start()), Collections.emptyMap());
				end = function.end();
				write(function.group(), locals(function));
			}
			return this.out.toString();
		}

		/** Names for the locals, those of globals and functions that this one does not use among them. */
		private Map<String, String> locals(final Matcher function) {
			final Set<String> used = new HashSet<>();
			final Matcher word = TOKEN.matcher(function.group());
			while (word.find()) {
				used.add(this.globals.getOrDefault(word.group(), ""));
				used.add(this.functions.getOrDefault(word.group(), ""));
			}
			final List<String> names = names();
			names.removeAll(used);
			final Map<String, String> locals = new HashMap<>();
			for (final Matcher declared : new Matcher[] { PARAMETER.matcher(function.group(2)),
					LOCAL.matcher(function.group()) }) {
				while (declared.find()) {
					final String name = names.remove(0);
					this.hiding += this.globals.containsValue(name) ? 1 : 0;
					locals.put(declared.group(1), name);
				}
			}
			return locals;
		}
	}

	private static String run(final String script, final String function, final boolean joined) throws Exception {
		final JoinedInstructionsTest.World world = new JoinedInstructionsTest.World(script, joined, false);
		return world.run(world.start(function));
	}

	@Test
	void theyDoWhatTheSameScriptDoesWrittenPlainly() throws Exception {
		int hiding = 0;
		for (int seed = 0; seed < 300; seed++) {
			final String plain = new JoinedInstructionsTest.Maker(seed).script();
			final Writer writer = new Writer(seed);
			final String odd = writer.written(plain);
			hiding += writer.hiding;
			for (final String function : new String[] { "StartI", "StartR", "StartH", "StartN" }) {
				final String expected = run(plain, function, false);
				assertEquals(expected, run(odd, function, false), () -> function + " of\n" + odd);
				assertEquals(expected, run(odd, function, true), () -> function + " joined, of\n" + odd);
			}
		}
		assertTrue(hiding > 1000, "hiding a global: " + hiding);
	}
}

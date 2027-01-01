package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.warsmash.testing.TestObjects;

/**
 * Lines of a script and what they answer. A line "call X()" or "set v = X()" is done, a line "X(v) = 5" is asked and
 * has to answer 5. The lines after "---" are asked by a timer from the first step on, the lines
 * after "===" once, half a second later. The lines are played as JASS and as Lua, on
 * two machines with another player each and in a game that was saved and loaded, and have to answer the same in each.
 * What the natives take and give back is read out of the lines themselves.
 */
final class ScriptAnswers {
	private static final String AGAIN = "---";
	private static final String IN_THE_END = "===";
	private static final int STEPS = 4;
	private static final int STEPS_TO_THE_END = 14;
	private static final Set<String> WORDS = new TreeSet<>(
			Arrays.asList("integer", "real", "string", "boolean", "code", "nothing"));
	private static final Pattern CALL = Pattern.compile("\\b([A-Z]\\w*)\\s*\\(");

	private final Map<String, String> variables = new LinkedHashMap<>();
	private final Map<String, String> returns = new HashMap<>();
	private final Map<String, String[]> takes = new LinkedHashMap<>();
	private final Map<String, String> known = new HashMap<>();
	private final Set<String> knownTypes = new LinkedHashSet<>();
	private final StringBuilder functions = new StringBuilder();
	private Supplier<String> units = () -> "[x001]\n" + OldSaveWorld.FIGHTER;
	private String items = "[xi01]\nHP=75\nclass=Permanent\n";
	private String abilities = OldSaveWorld.ABILITIES;
	private boolean savable = true;
	private boolean describedSpells;
	private int repeats;

	/** @param variables "unit u, item i": they hold nothing until a line sets them */
	ScriptAnswers(final String variables) {
		for (final String variable : variables.isEmpty() ? new String[0] : variables.split(", *")) {
			final String[] parts = variable.split(" ");
			this.variables.put(parts[1], parts[0]);
		}
		for (final String line : (ContinuedGame.SCRIPT + HandlesUsedAgainTest.declarations()).split("\n")) {
			final Matcher made = Pattern.compile("native (\\w+) takes (.*) returns (\\w+)").matcher(line);
			if (made.matches()) {
				this.known.put(made.group(1), made.group(3));
			}
			else if (line.startsWith("type ")) {
				this.knownTypes.add(line.split(" ")[1]);
			}
		}
	}

	/** The natives that give back a handle used at once: "player: GetOwningPlayer GetLocalPlayer". */
	ScriptAnswers giving(final String... lines) {
		for (final String line : lines) {
			for (final String name : line.substring(line.indexOf(':') + 1).trim().split(" ")) {
				this.returns.put(name, line.substring(0, line.indexOf(':')));
			}
		}
		return this;
	}

	ScriptAnswers units(final String more) {
		this.units = () -> "[x001]\n" + OldSaveWorld.FIGHTER + "\n" + more;
		return this;
	}

	ScriptAnswers items(final String more) {
		this.items = this.items + more;
		return this;
	}

	ScriptAnswers abilities(final String more) {
		this.abilities = this.abilities + "\n" + more;
		return this;
	}

	/** A function without arguments the lines name as code. */
	ScriptAnswers function(final String name, final String... lines) {
		this.functions.append("function ").append(name).append(" takes nothing returns nothing\n");
		for (final String line : lines) {
			this.functions.append(written(line, new ArrayList<>())).append('\n');
		}
		this.functions.append("endfunction\n");
		return this;
	}

	/** A function that is always true. */
	ScriptAnswers condition(final String name) {
		this.functions.append("function ").append(name).append(" takes nothing returns boolean\nreturn true\nendfunction\n");
		return this;
	}

	/** With the spells the engine describes in its assets. */
	ScriptAnswers describedSpells() {
		this.describedSpells = true;
		return this;
	}

	/** For what leaves handles the test world cannot save. */
	ScriptAnswers notSaved() {
		this.savable = false;
		return this;
	}

	private static List<String> arguments(final String text, final int start) {
		final List<String> arguments = new ArrayList<>();
		int depth = 0;
		boolean quoted = false;
		int from = start;
		for (int i = start; i < text.length(); i++) {
			final char letter = text.charAt(i);
			if (letter == '"') {
				quoted = !quoted;
			}
			else if (quoted) {
				continue;
			}
			else if (letter == '(') {
				depth++;
			}
			else if ((letter == ')') && (depth-- == 0)) {
				if (!text.substring(from, i).trim().isEmpty()) {
					arguments.add(text.substring(from, i).trim());
				}
				return arguments;
			}
			else if ((letter == ',') && (depth == 0)) {
				arguments.add(text.substring(from, i).trim());
				from = i + 1;
			}
		}
		throw new IllegalArgumentException(text);
	}

	private String typeOf(final String expression) {
		final Matcher call = CALL.matcher(expression);
		if (call.lookingAt()) {
			return returned(call.group(1));
		}
		if (expression.startsWith("function ")) {
			return "code";
		}
		if (expression.startsWith("\"")) {
			return "string";
		}
		if (expression.matches("(not )?(true|false)") || expression.contains("==")) {
			return "boolean";
		}
		if (expression.matches("-?[\\d.]+") || expression.contains("*")) {
			return expression.contains(".") ? "real" : "integer";
		}
		if (expression.startsWith("'")) {
			return "integer";
		}
		return this.variables.get(expression);
	}

	private String returned(final String name) {
		if (this.known.containsKey(name)) {
			return this.known.get(name);
		}
		return this.returns.computeIfAbsent(name,
				key -> name.equals("ConvertRacePref") ? "racepreference"
						: name.startsWith("Convert") ? name.substring("Convert".length()).toLowerCase() : null);
	}

	private void learn(final String text) {
		final Matcher call = CALL.matcher(text);
		while (call.find()) {
			final String name = call.group(1);
			if (this.known.containsKey(name) || this.functions.indexOf("function " + name + " ") >= 0) {
				continue;
			}
			final List<String> arguments = arguments(text, call.end());
			final String[] types = this.takes.computeIfAbsent(name, key -> new String[arguments.size()]);
			assertEquals(types.length, arguments.size(), "arguments of " + name);
			for (int i = 0; i < types.length; i++) {
				final String type = typeOf(arguments.get(i));
				if ((type != null) && ((types[i] == null) || (types[i].equals("integer") && type.equals("real"))
						|| type.equals("widget"))) {
					types[i] = type;
				}
				else if ((type != null) && !type.equals(types[i]) && !WORDS.contains(type) && !types[i].equals("widget")) {
					types[i] = "handle";
				}
			}
		}
	}

	private String written(final String line, final List<String> expected) {
		if (line.startsWith("call ") || line.startsWith("set ") || line.matches("(if|loop|exitwhen|endif|endloop|else).*")) {
			final Matcher made = Pattern.compile("set (\\w+) = ([A-Z]\\w*)\\(.*").matcher(line);
			if (made.matches() && !this.known.containsKey(made.group(2))) {
				this.returns.putIfAbsent(made.group(2), this.variables.get(made.group(1)));
			}
			else if (line.startsWith("call ")) {
				this.returns.putIfAbsent(line.substring(5, line.indexOf('(')).trim(), "nothing");
			}
			learn(line);
			return line;
		}
		final int middle = line.lastIndexOf(" = ");
		final String asked = line.substring(0, middle);
		final String answer = line.substring(middle + 3);
		final Matcher call = CALL.matcher(asked);
		final boolean alone = call.lookingAt() && !asked.contains("==");
		if (alone && !this.known.containsKey(call.group(1))) {
			this.returns.putIfAbsent(call.group(1), typeOf(answer));
		}
		learn(asked);
		expected.add(asked + ": " + (answer.startsWith("\"") ? answer.substring(1, answer.length() - 1) : answer));
		final String type = alone ? returned(call.group(1)) : "boolean";
		final String told = type.equals("integer") ? "I2S(" + asked + ")"
				: type.equals("real") ? "R2SW(" + asked + ", 1, 3)"
						: type.equals("boolean") ? "Yes(" + asked + ")" : asked;
		return "call Say(\"" + asked.replace("\\", "\\\\").replace("\"", "\\\"") + ": \" + " + told + ")";
	}

	/** Asks and does the lines in all the ways and compares what they answer with what they have to. */
	void assertAnswers(final String... lines) throws IOException {
		final List<String> first = new ArrayList<>();
		final List<String> again = new ArrayList<>();
		final StringBuilder once = new StringBuilder();
		final StringBuilder repeated = new StringBuilder();
		final List<String> last = new ArrayList<>();
		final StringBuilder ending = new StringBuilder();
		StringBuilder part = once;
		List<String> answers = first;
		for (final String line : lines) {
			if (line.equals(AGAIN)) {
				part = repeated;
				answers = again;
			}
			else if (line.equals(IN_THE_END)) {
				part = ending;
				answers = last;
			}
			else {
				part.append(written(line, answers)).append('\n');
			}
		}
		final String script = script(once, repeated, ending);
		final int steps = last.isEmpty() ? STEPS : STEPS_TO_THE_END;
		final SameScriptBothWays.Teller teller = () -> new SameScriptBothWays.Told(script) {
			@Override
			String units() {
				return ScriptAnswers.this.units.get();
			}

			@Override
			String items() {
				return ScriptAnswers.this.items;
			}

			@Override
			String abilities() {
				return ScriptAnswers.this.abilities;
			}

			@Override
			boolean needsDescribedSpells() {
				return ScriptAnswers.this.describedSpells;
			}
		};
		final ContinuedGame game = new ContinuedGame(teller.tell());
		final ContinuedGame other = new ContinuedGame(teller.tell());
		TestObjects.set(other.viewer, "localPlayerIndex", 1);
		final List<String> expected = new ArrayList<>(first);
		for (int step = 1; step <= steps; step++) {
			game.playTo(step);
			other.playTo(step);
			for (int times = game.said.size() - expected.size() - (step == steps ? last.size() : 0); !again.isEmpty() && (times > 0); times -= again.size()) {
				expected.addAll(again);
				this.repeats++;
			}
			if (step == steps) {
				expected.addAll(last);
			}
			assertEquals("", differing(expected, said(game)), "in step " + step);
			assertEquals(said(game), said(other), "the other machine in step " + step);
			assertEquals(String.join("\n", game.rows()), String.join("\n", other.rows()), "the other machine's game");
			expected.clear();
			game.said.clear();
			other.said.clear();
		}
		assertTrue(again.isEmpty() || (this.repeats >= steps), "asked again");
		game.close();
		other.close();
		SameScriptBothWays.assertAlike(teller, steps, this.savable ? new int[] { 2 } : new int[0]);
	}

	private static String differing(final List<String> expected, final String said) {
		final List<String> was = said.isEmpty() ? new ArrayList<>() : Arrays.asList(said.split("\n", -1));
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < Math.max(expected.size(), was.size()); i++) {
			final String left = i < expected.size() ? expected.get(i) : "nothing";
			final String right = i < was.size() ? was.get(i) : "nothing";
			if (!left.equals(right)) {
				text.append(left).append(", but was ").append(right.substring(right.indexOf(": ") + 1)).append('\n');
			}
		}
		return text.toString();
	}

	/** Without the numbers of the steps. */
	private static String said(final ContinuedGame game) {
		final List<String> said = new ArrayList<>();
		for (final String line : game.said) {
			said.add(line.substring(line.indexOf(": ") + 2));
		}
		said.removeIf(line -> line.startsWith("event "));
		return String.join("\n", said);
	}

	private String script(final StringBuilder once, final StringBuilder repeated, final StringBuilder ending) {
		this.known.put("R2SW", "string");
		final StringBuilder script = new StringBuilder();
		final Set<String> types = new LinkedHashSet<>(this.variables.values());
		for (final Map.Entry<String, String[]> native_ : this.takes.entrySet()) {
			for (int i = 0; i < native_.getValue().length; i++) {
				if (native_.getValue()[i] == null) {
					native_.getValue()[i] = "handle";
				}
				types.add(native_.getValue()[i]);
			}
			final String type = this.returns.get(native_.getKey());
			if (type == null) {
				throw new IllegalArgumentException("What does " + native_.getKey() + " give back?");
			}
			types.add(type);
		}
		types.removeAll(WORDS);
		types.removeAll(this.knownTypes);
		types.remove("handle");
		script.append(HandlesUsedAgainTest.declarations());
		for (final String type : types) {
			script.append("type ").append(type).append(" extends handle\n");
		}
		script.append("native R2SW takes real r, integer w, integer p returns string\n");
		for (final Map.Entry<String, String[]> native_ : this.takes.entrySet()) {
			script.append("native ").append(native_.getKey()).append(" takes ");
			for (int i = 0; i < native_.getValue().length; i++) {
				script.append(i == 0 ? "" : ", ").append(native_.getValue()[i]).append(" p").append(i);
			}
			script.append(native_.getValue().length == 0 ? "nothing" : "").append(" returns ")
					.append(this.returns.get(native_.getKey())).append('\n');
		}
		script.append("globals\n");
		for (final Map.Entry<String, String> variable : this.variables.entrySet()) {
			script.append(variable.getValue()).append(' ').append(variable.getKey())
					.append(variable.getValue().equals("integer") ? " = 0\n"
							: variable.getValue().equals("real") ? " = 0.0\n"
									: variable.getValue().equals("boolean") ? " = false\n" : " = null\n");
		}
		script.append("endglobals\nfunction Yes takes boolean b returns string\nif b then\nreturn \"true\"\nendif\n")
				.append("return \"false\"\nendfunction\n").append(this.functions)
				.append("function Again takes nothing returns nothing\n").append(repeated).append("endfunction\n")
				.append("function Ending takes nothing returns nothing\n").append(ending).append("endfunction\n")
				.append("function main takes nothing returns nothing\n").append(once)
				.append(repeated.length() == 0 ? "" : "call TimerStart(CreateTimer(), 0.01, true, function Again)\n")
				.append(ending.length() == 0 ? "" : "call TimerStart(CreateTimer(), 0.68, false, function Ending)\n")
				.append("endfunction\n");
		return script.toString();
	}
}

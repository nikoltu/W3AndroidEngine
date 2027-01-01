package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Reads the programs of a layer without running them, to tell in words what a value or an event comes from. */
final class PkbSources {
	/** A longer text gets a name, and is told after what it is part of. */
	private static final int LONGEST_TEXT = 160;
	private static final int MOST_NAMED = 40;
	private static final int MOST_GENERATIONS = 8;

	/** One lane of a value: how it is made, and what from outside of the programs goes into it. */
	private static final class Term {
		private final String text;
		private final Set<String> inputs = new LinkedHashSet<>();
		/** The texts behind the names in it, each after those it has names of. */
		private final Set<String> named = new LinkedHashSet<>();

		private Term(final String text, final Term... parts) {
			for (final Term part : parts) {
				this.inputs.addAll(part.inputs);
				this.named.addAll(part.named);
			}
			if ((text.length() <= LONGEST_TEXT) || (parts.length == 0)) {
				this.text = text;
				return;
			}
			// the same text has the same name wherever it is
			this.text = "part" + Integer.toString(text.hashCode() & Integer.MAX_VALUE, Character.MAX_RADIX);
			if (this.named.size() < MOST_NAMED) {
				this.named.add(this.text + " = " + text);
			}
		}

		private String describeText() {
			return this.named.isEmpty() ? this.text
					: this.text + (this.named.size() < MOST_NAMED ? "" : " (not all told)") + " where "
							+ String.join(", ", this.named);
		}

		private static Term input(final String name) {
			final Term term = new Term(name);
			term.inputs.add(name);
			return term;
		}

		private String describe() {
			final String from = this.inputs.isEmpty() ? "" : " from " + String.join(", ", this.inputs);
			return this.inputs.contains(this.text) && (this.inputs.size() == 1) ? this.text : describeText() + from;
		}
	}

	private final PkbLayer layer;
	private final int generation;
	private final Map<String, Term[]> externals = new HashMap<>();
	/** By event. */
	private final Map<String, Term> started = new HashMap<>();
	private final Map<String, Map<String, Term[]>> sent = new HashMap<>();
	private Term killed;
	private PkbSources parentSources;

	private PkbProgram program;
	private Term[][] cells;

	PkbSources(final PkbLayer layer) {
		this(layer, 0);
	}

	private PkbSources(final PkbLayer layer, final int generation) {
		this.layer = layer;
		this.generation = generation;
		for (final PkbProgram each : new PkbProgram[] { layer.initProgram, layer.fixedStepProgram,
				layer.physicsProgram, layer.varyingProgram }) {
			if (each != null) {
				read(each);
			}
		}
	}

	/** What a lane of an external comes from. */
	String ofExternal(final String name, final int lane) {
		return external(name)[lane].describe();
	}

	/** All lanes of it, each in words of its own. */
	String ofExternal(final String name) {
		return whole(external(name)).describe();
	}

	/** What decides how many particles start with an event, or null when no program sends it. */
	String ofEvent(final String event) {
		final Term term = this.started.get(event);
		return term == null ? null : term.describe();
	}

	/** What decides when the programs end a particle before its time, or null when none does. */
	String ofKill() {
		return this.killed == null ? null : this.killed.describe();
	}

	private void read(final PkbProgram read) {
		this.program = read;
		this.cells = new Term[read.cellCount][];
		final int[] code = read.code;
		int at = 0;
		while (at < read.codeLength) {
			final int op = code[at++];
			switch (op) {
			case PkbProgram.OP_LOAD: {
				final int target = code[at++];
				write(target, external(read.getExternalName(code[at++])));
				break;
			}
			case PkbProgram.OP_STORE: {
				final Term[] value = lanes(code[at++]);
				final String name = read.getExternalName(code[at++]);
				if (name != null) {
					this.externals.put(name, value);
				}
				break;
			}
			case PkbProgram.OP_CLEAR:
				this.externals.put(String.valueOf(read.getExternalName(code[at++])), constants(0, 0, 0, 0));
				break;
			case PkbProgram.OP_COPY:
			case PkbProgram.OP_CONVERT:
				write(code[at], lanes(code[at + 1]));
				at += 2;
				break;
			case PkbProgram.OP_BROADCAST:
				write(code[at], same(lanes(code[at + 1])[0]));
				at += 2;
				break;
			case PkbProgram.OP_BUILD: {
				final int count = code[at++];
				final Term[] built = constants(0, 0, 0, 0);
				int lane = 0;
				for (int i = 0; i < count; i++) {
					final int source = code[at + 1 + i];
					for (int j = 0; j < PkbValue.laneCount(source >>> 24); j++) {
						if (lane < built.length) {
							built[lane] = lanes(source)[j];
						}
						lane++;
					}
				}
				write(code[at], lane == 1 ? same(built[0]) : built);
				at += 1 + count;
				break;
			}
			case PkbProgram.OP_SWIZZLE: {
				final Term[] source = lanes(code[at + 2]);
				final Term[] picked = new Term[PkbValue.LANES];
				for (int i = 0; i < picked.length; i++) {
					final int lane = (code[at] >> (3 * i)) & 7;
					picked[i] = lane < source.length ? source[lane] : new Term(lane == 5 ? "1" : "0");
				}
				write(code[at + 1], picked);
				at += 3;
				break;
			}
			case PkbProgram.OP_MATH:
				write(code[at + 1], math(code[at], lanes(code[at + 2]), lanes(code[at + 3])));
				at += 4;
				break;
			case PkbProgram.OP_FUNCTION_1: {
				final int function = (code[at] >= 31) && (code[at] <= 48) ? code[at] - 31 : code[at];
				write(code[at + 1], functionOfOne(function, code[at + 2]));
				at += 3;
				break;
			}
			case PkbProgram.OP_FUNCTION_2:
				write(code[at + 1], functionOfTwo(code[at], code[at + 2], code[at + 3]));
				at += 4;
				break;
			case PkbProgram.OP_FUNCTION_3:
			case PkbProgram.OP_SELECT:
			case PkbProgram.OP_MULTIPLY_ADD: {
				final int function = op == PkbProgram.OP_FUNCTION_3 ? code[at++] : 0;
				write(code[at], ofThree(op, function, lanes(code[at + 1]), lanes(code[at + 2]), code[at + 3]));
				at += 4;
				break;
			}
			case PkbProgram.OP_CALL: {
				final int argCount = code[at + 2];
				if (code[at + 1] < read.calls.length) {
					call(read.calls[code[at + 1]], code[at], code[at + 3], Arrays.copyOfRange(code, at + 4, at + 4 + argCount));
				}
				at += 4 + argCount;
				break;
			}
			default:
				throw new IllegalStateException("Opcode " + op + " was decoded but cannot be read");
			}
		}
	}

	private static Term[] same(final Term term) {
		final Term[] lanes = new Term[PkbValue.LANES];
		Arrays.fill(lanes, term);
		return lanes;
	}

	private static Term[] constants(final float... values) {
		final Term[] lanes = new Term[PkbValue.LANES];
		for (int i = 0; i < lanes.length; i++) {
			lanes[i] = new Term(number(values[i]));
		}
		return lanes;
	}

	private static String number(final float number) {
		return number == (int) number ? Integer.toString((int) number) : Float.toString(number);
	}

	private Term[] lanes(final int operand) {
		final int cell = operand & PkbProgram.CELL_MASK;
		if (this.cells[cell] == null) {
			final Term[] lanes = new Term[PkbValue.LANES];
			for (int i = 0; i < lanes.length; i++) {
				final int bits = this.program.cells[(cell * PkbValue.LANES) + i];
				lanes[i] = new Term(PkbValue.holdsInts(operand >>> 24) ? Integer.toString(bits)
						: number(Float.intBitsToFloat(bits)));
			}
			return lanes;
		}
		return this.cells[cell];
	}

	private void write(final int target, final Term[] lanes) {
		final int cell = target & PkbProgram.CELL_MASK;
		if (cell != PkbProgram.VOID_CELL) {
			this.cells[cell] = lanes;
		}
	}

	private Term[] external(final String name) {
		final Term[] stored = this.externals.get(name);
		if (stored != null) {
			return stored;
		}
		final PkbValue attribute = this.layer.getAttribute(name);
		return same(Term.input(attribute == null ? String.valueOf(name) : "attribute " + name + " = " + number(attribute)));
	}

	/** The lanes of an attribute, of which the file always has four, up to the last that is not zero. */
	private static String number(final PkbValue attribute) {
		final StringBuilder text = new StringBuilder(number(attribute.getFloat(0)));
		int count = PkbValue.LANES;
		while ((count > 1) && (attribute.getFloat(count - 1) == 0)) {
			count--;
		}
		for (int i = 1; i < count; i++) {
			text.append(' ').append(number(attribute.getFloat(i)));
		}
		return text.toString();
	}

	/** All lanes in one. */
	private static Term whole(final Term[] lanes) {
		final Set<String> texts = new LinkedHashSet<>();
		for (final Term lane : lanes) {
			texts.add(String.valueOf(lane.text));
		}
		return texts.size() == 1 ? lanes[0] : new Term("{" + String.join("; ", texts) + "}", lanes);
	}

	/** The lanes a value of the operand's bank has, in one. */
	private Term whole(final int operand) {
		return whole(Arrays.copyOf(lanes(operand), PkbValue.laneCount(operand >>> 24)));
	}

	private static Term[] math(final int function, final Term[] a, final Term[] b) {
		final Term[] lanes = new Term[PkbValue.LANES];
		for (int i = 0; i < lanes.length; i++) {
			lanes[i] = function == 5 ? new Term("-" + a[i].text, a[i])
					: function == 11 ? new Term("not " + a[i].text, a[i])
							: (function == 2) && "1".equals(a[i].text) ? b[i]
									: (function == 2) && "1".equals(b[i].text) ? a[i]
											: new Term("(" + a[i].text + " " + sign(function) + " " + b[i].text + ")", a[i],
													b[i]);
		}
		return lanes;
	}

	private static String sign(final int function) {
		switch (function) {
		case 0:
			return "+";
		case 1:
			return "-";
		case 2:
			return "*";
		case 3:
			return "/";
		case 4:
			return "%";
		case 6:
			return "<<";
		case 7:
			return ">>";
		case 8:
			return "and";
		case 9:
			return "or";
		case 10:
			return "xor";
		case 12:
			return "<";
		case 13:
			return "<=";
		case 14:
			return ">";
		case 15:
			return ">=";
		case 16:
			return "==";
		default:
			return "!=";
		}
	}

	private Term[] functionOfOne(final int function, final int operand) {
		final Term[] source = lanes(operand);
		if ((function == 3) || (function == 4) || (function == 49) || (function == 50)) {
			final Term whole = whole(operand);
			return same(new Term((function == 3 ? "length" : function == 4 ? "direction" : function == 49 ? "all" : "any")
					+ "(" + whole.text + ")", whole));
		}
		final Term[] lanes = new Term[PkbValue.LANES];
		for (int i = 0; i < lanes.length; i++) {
			final Term from = function == 7 ? source[i / 2] : source[i];
			lanes[i] = new Term(nameOfOne(function) + "(" + from.text + ")", from);
		}
		return lanes;
	}

	private static String nameOfOne(final int function) {
		switch (function) {
		case 0:
			return "sqrt";
		case 5:
			return "sin";
		case 6:
			return "cos";
		case 7:
			return "sincos";
		case 18:
			return "abs";
		case 19:
			return "sign";
		case 20:
			return "ceil";
		case 21:
			return "floor";
		case 22:
		case 23:
			return "fraction";
		case 24:
			return "saturate";
		default:
			return "function " + function;
		}
	}

	private Term[] functionOfTwo(final int function, final int first, final int second) {
		if ((function == 29) || (function == 30)) {
			final Term a = whole(first);
			final Term b = whole(second);
			return same(new Term((function == 29 ? "dot(" : "cross(") + a.text + ", " + b.text + ")", a, b));
		}
		final Term[] a = lanes(first);
		final Term[] b = lanes(second);
		final String name = function == 12 ? "atan2" : function == 25 ? "step" : function == 26 ? "multiple"
				: function == 27 ? "min" : "max";
		final Term[] lanes = new Term[PkbValue.LANES];
		for (int i = 0; i < lanes.length; i++) {
			lanes[i] = new Term(name + "(" + a[i].text + ", " + b[i].text + ")", a[i], b[i]);
		}
		return lanes;
	}

	private Term[] ofThree(final int op, final int function, final Term[] a, final Term[] b, final int third) {
		final Term[] c = lanes(third);
		final boolean oneCondition = (op == PkbProgram.OP_SELECT) && (PkbValue.laneCount(third >>> 24) == 1);
		final Term[] lanes = new Term[PkbValue.LANES];
		for (int i = 0; i < lanes.length; i++) {
			final Term last = c[oneCondition ? 0 : i];
			final String text = op == PkbProgram.OP_SELECT ? "(" + last.text + " ? " + b[i].text + " : " + a[i].text + ")"
					: op == PkbProgram.OP_MULTIPLY_ADD ? "(" + a[i].text + " * " + b[i].text + " + " + last.text + ")"
							: (function == 0 ? "mix(" : function == 1 ? "clamp(" : "within(") + a[i].text + ", " + b[i].text
									+ ", " + last.text + ")";
			lanes[i] = new Term(text, a[i], b[i], last);
		}
		return lanes;
	}

	private void call(final PkbProgram.Call call, final int object, final int target, final int[] args) {
		final String name = call.symbolName;
		final String external = this.program
				.getExternalName(call.symbolSlot != PkbProgram.Call.NO_SLOT ? call.symbolSlot : object);
		final int[] values = Arrays.stream(args).filter(arg -> (arg >>> 24) != 0).toArray();
		final Term[] parts = new Term[values.length];
		final String[] texts = new String[values.length];
		for (int i = 0; i < values.length; i++) {
			parts[i] = whole(values[i]);
			texts[i] = parts[i].text;
		}
		final Term last = parts.length == 0 ? new Term("always") : parts[parts.length - 1];
		final Term[] lanes = lanesOf(target);
		if (name.startsWith("extractPayloadElement") && (values.length > 0)) {
			write(target, ofParent(values[0]));
			return;
		}
		switch (name) {
		case "trigger":
			write(target, same(parts.length == 0 ? last : new Term("one when " + texts[0], parts[0])));
			break;
		case "generate":
			write(target, same(new Term("those of " + (external == null ? "" : external + " ") + "generate("
					+ String.join(", ", texts) + ")", parts)));
			break;
		case "initPayload":
			this.started.merge(String.valueOf(external), last, (a, b) -> new Term(a.text + "; and " + b.text, a, b));
			break;
		case "kick":
			this.started.putIfAbsent(String.valueOf(external), new Term("none"));
			break;
		case "self.kill":
			this.killed = this.killed == null ? last : new Term(this.killed.text + "; or " + last.text, this.killed, last);
			break;
		case "buildPayloadElement":
			if (args.length >= 4) {
				final Term[] built = new Term[PkbValue.LANES];
				for (int i = 0; i < built.length; i++) {
					final Term chosen = lanes(args[3])[0];
					final Term a = lanes(args[1])[i];
					final Term b = lanes(args[2])[i];
					built[i] = args[1] == args[2] ? a
							: new Term("(" + chosen.text + " ? " + b.text + " : " + a.text + ")", chosen, a, b);
				}
				write(target, built);
			}
			break;
		case "appendPayload":
			append(external, values);
			write(target, values.length == 0 ? lanes : lanes(values[0]));
			break;
		case "sample":
			write(target, same(sampled("curve " + external, texts, parts)));
			break;
		default:
			if (parts.length == 0) {
				write(target, same(Term.input(name)));
			}
			else {
				final Term made = new Term(name + "(" + String.join(", ", texts) + ")", parts);
				if (name.contains("rand") || name.startsWith("effect.") || name.startsWith("view.")
						|| name.startsWith("scene.")) {
					made.inputs.add(name);
				}
				write(target, same(made));
			}
			break;
		}
	}

	private static Term sampled(final String curve, final String[] texts, final Term[] parts) {
		final Term term = new Term(curve + "(" + String.join(", ", texts) + ")", parts);
		term.inputs.add(curve);
		return term;
	}

	private Term[] lanesOf(final int target) {
		final Term[] lanes = this.cells[target & PkbProgram.CELL_MASK];
		return lanes == null ? constants(0, 0, 0, 0) : lanes;
	}

	private void append(final String event, final int[] values) {
		if (values.length < 3) {
			return;
		}
		final String name = this.layer.getPayloadName(event, constant(values[1]));
		if (name != null) {
			this.sent.computeIfAbsent(event, key -> new HashMap<>()).put(name, lanes(values[2]));
		}
	}

	/** The number of a constant, or -1. */
	private int constant(final int operand) {
		final int cell = operand & PkbProgram.CELL_MASK;
		return this.program.constant[cell] ? this.program.cells[cell * PkbValue.LANES] : -1;
	}

	/** A field that the parent sends, with what that makes of it. */
	private Term[] ofParent(final int index) {
		final String name = this.layer.getRootPayloadName(constant(index));
		final String field = "parent field " + name;
		final PkbLayer parent = this.layer.parent;
		if ((parent == null) || (this.generation >= MOST_GENERATIONS)) {
			return same(Term.input(field + (parent == null ? " without a parent" : "")));
		}
		if (this.parentSources == null) {
			this.parentSources = new PkbSources(parent, this.generation + 1);
		}
		final Map<String, Term[]> fields = this.parentSources.sent.get(this.layer.parentEvent);
		final Term[] made = fields == null ? null : fields.get(name);
		if (made == null) {
			return same(Term.input(field + " never sent"));
		}
		final Term[] lanes = new Term[PkbValue.LANES];
		for (int i = 0; i < lanes.length; i++) {
			lanes[i] = new Term(field);
			lanes[i].inputs.add(field + " = " + made[i].text);
			for (final String input : made[i].inputs) {
				lanes[i].inputs.add(input);
			}
			lanes[i].named.addAll(made[i].named);
		}
		return lanes;
	}
}

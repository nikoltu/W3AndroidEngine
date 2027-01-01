package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * A compiled program of an effect layer, decoded for {@link PkbMachine}. Every register and constant the bytecode names
 * has a cell of its own, numbered densely; a decoded operand is the bank in the upper 8 bits and the cell in the others.
 */
public final class PkbProgram {
	/** What the machine gives the program for a value; all but those of a few names are kept from run to run. */
	enum Meaning {
		KEPT, TIME_STEP, SCENE_TIME, LIFE_RATIO;

		private static Meaning of(final String name) {
			switch (name) {
			case "scene.dt":
				return TIME_STEP;
			case "scene.time":
			case "scene.age":
				return SCENE_TIME;
			case "self.lifeRatio":
				return LIFE_RATIO;
			default:
				return KEPT;
			}
		}
	}

	/** A named value the program loads and stores. */
	public static final class External {
		public final String name;
		public final String typeName;
		final Meaning meaning;

		public External(final String name, final String typeName) {
			this.name = name;
			this.typeName = typeName;
			this.meaning = Meaning.of(name);
		}
	}

	/** A function the program calls. */
	public static final class Call {
		public static final int NO_SLOT = 0xFFFFFFFF;

		public final String symbolName;
		public final int symbolSlot;

		public Call(final String symbolName, final int symbolSlot) {
			this.symbolName = symbolName;
			this.symbolSlot = symbolSlot;
		}
	}

	static final int OP_LOAD = 0x43;
	static final int OP_STORE = 0x44;
	static final int OP_COPY = 0x4A;
	static final int OP_CONVERT = 0x4B;
	static final int OP_BUILD = 0x4C;
	static final int OP_SWIZZLE = 0x4D;
	static final int OP_MATH = 0x4E;
	static final int OP_FUNCTION_1 = 0x4F;
	static final int OP_FUNCTION_2 = 0x50;
	static final int OP_FUNCTION_3 = 0x51;
	static final int OP_SELECT = 0x52;
	static final int OP_CALL = 0x53;
	static final int OP_CLEAR = 0x6B;
	static final int OP_BROADCAST = 0x6F;
	static final int OP_MULTIPLY_ADD = 0x75;

	/** The cell of the void operand: always zero, and what is written to it is lost. */
	static final int VOID_CELL = 0;
	static final int CELL_MASK = 0xFFFFFF;

	private static final int HEADER_LENGTH = 36;
	private static final int VOID_OPERAND = 0xFFFFFFFF;
	private static final int CONSTANT_STRIDE = 32;
	private static final int CONSTANT_LENGTH = 16;

	final External[] externals;
	final Call[] calls;
	/** The decoded instructions: the opcode, then what the machine reads for it. */
	int[] code = new int[64];
	int codeLength;
	/** What the cells hold when a run starts, four lanes each. */
	int[] cells = new int[8 * PkbValue.LANES];
	/** Per cell whether it is a constant. */
	boolean[] constant = new boolean[8];
	int cellCount = 1;
	int maxArgCount;
	/** Of a part of a program: whether what it is for depends on random numbers that each run draws anew. */
	boolean drawsRandom;
	/** Of a part of a program, by external; null for all. */
	private boolean[] used;
	private int[] usedSlots;

	private PkbProgram(final List<External> externals, final List<Call> calls) {
		this.externals = externals.toArray(new External[0]);
		this.calls = calls.toArray(new Call[0]);
	}

	/** Reads a program; null when it is damaged or has an instruction the machine does not know. */
	public static PkbProgram decode(final byte[] blob, final List<External> externals, final List<Call> calls) {
		if (blob.length < HEADER_LENGTH) {
			return null;
		}
		final ByteBuffer buffer = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN);
		final long poolLength = buffer.getInt(8) & 0xFFFFFFFFL;
		final long bytecodeLength = buffer.getInt(12) & 0xFFFFFFFFL;
		if ((HEADER_LENGTH + poolLength + bytecodeLength) > blob.length) {
			return null;
		}
		final PkbProgram program = new PkbProgram(externals, calls);
		return program.new Decoder(buffer, (int) poolLength, (int) bytecodeLength).decode() ? program : null;
	}

	/** The name of an external, or null when there is none of that number. */
	public String getExternalName(final int slot) {
		return (slot >= 0) && (slot < this.externals.length) ? this.externals[slot].name : null;
	}

	/**
	 * The program without what does nothing for some of the externals. Calls that draw random numbers stay, so that the
	 * others draw the same ones as before, and so do those that may end a run.
	 *
	 * @param wanted      tells by name the externals whose last value is needed
	 * @param countsEvents whether it is needed too how many particles start, and what ends one
	 */
	PkbProgram only(final Predicate<String> wanted, final boolean countsEvents) {
		return only(wanted, countsEvents, null);
	}

	/** @param sent the event of which it is needed too what it sends, or null */
	PkbProgram only(final Predicate<String> wanted, final boolean countsEvents, final String sent) {
		final int[] starts = new int[this.codeLength + 1];
		int count = 0;
		for (int at = 0; at < this.codeLength; at += lengthAt(at)) {
			starts[count++] = at;
		}
		starts[count] = this.codeLength;
		final boolean[] neededCells = new boolean[this.cellCount];
		final boolean[] neededExternals = new boolean[this.externals.length];
		for (int i = 0; i < neededExternals.length; i++) {
			neededExternals[i] = wanted.test(this.externals[i].name);
		}
		final boolean[] kept = new boolean[count];
		boolean drawsRandom = false;
		int length = 0;
		for (int i = count - 1; i >= 0; i--) {
			boolean onlyDraws = false;
			final int at = starts[i];
			final int op = this.code[at];
			final int slot = op == OP_CLEAR ? this.code[at + 1] : (op == OP_STORE) || (op == OP_LOAD) ? this.code[at + 2] : -1;
			if ((op == OP_STORE) || (op == OP_CLEAR)) {
				kept[i] = (slot >= neededExternals.length) || neededExternals[slot];
				if (kept[i] && (slot < neededExternals.length)) {
					neededExternals[slot] = false;
				}
			}
			else {
				final int target = this.code[at + targetPlace(op)] & CELL_MASK;
				kept[i] = neededCells[target] || this.constant[target] || ((op == OP_LOAD) && (slot >= neededExternals.length));
				if (op == OP_CALL) {
					final int call = this.code[at + 2];
					final String name = call < this.calls.length ? this.calls[call].symbolName : "";
					drawsRandom |= neededCells[target] && drawsRandom(name);
					onlyDraws = name.equals("rand") && !neededCells[target];
					kept[i] |= !isWithoutEffect(name) && (!isOfEvents(name) || (countsEvents && isOfCounts(name)) || isSending(name, at, sent));
				}
				if (kept[i] && (target != VOID_CELL)) {
					neededCells[target] = false;
				}
				if (kept[i] && (op == OP_LOAD) && (slot < neededExternals.length)) {
					neededExternals[slot] = true;
				}
			}
			if (kept[i]) {
				length += starts[i + 1] - at;
				if (onlyDraws) {
					// the next random number is the same one whatever the bounds
					continue;
				}
				for (int j = firstSource(op); j < sourceEnd(at, op); j++) {
					final int cell = this.code[at + j] & CELL_MASK;
					neededCells[cell] |= cell != VOID_CELL;
				}
			}
		}
		return new PkbProgram(this, starts, kept, length, drawsRandom);
	}

	private PkbProgram(final PkbProgram whole, final int[] starts, final boolean[] kept, final int length,
			final boolean drawsRandom) {
		this.externals = whole.externals;
		this.calls = whole.calls;
		this.maxArgCount = whole.maxArgCount;
		this.drawsRandom = drawsRandom;
		this.code = new int[length];
		for (int i = 0; i < kept.length; i++) {
			if (kept[i]) {
				System.arraycopy(whole.code, starts[i], this.code, this.codeLength, starts[i + 1] - starts[i]);
				this.codeLength += starts[i + 1] - starts[i];
			}
		}
		this.used = new boolean[this.externals.length];
		final int[] cellOf = new int[whole.cellCount];
		for (int at = 0; at < this.codeLength; at += lengthAt(at)) {
			final int op = this.code[at];
			if (op != OP_CLEAR) {
				final int target = at + targetPlace(op);
				for (int i = op == OP_STORE ? at + 1 : target; i < Math.max(at + sourceEnd(at, op), target + 1); i++) {
					this.code[i] = (this.code[i] & ~CELL_MASK) | takeCell(whole, this.code[i] & CELL_MASK, cellOf);
				}
			}
			final int slot = op == OP_CLEAR ? this.code[at + 1] : (op == OP_STORE) || (op == OP_LOAD) ? this.code[at + 2]
					: this.used.length;
			if (slot < this.used.length) {
				this.used[slot] = true;
			}
		}
	}

	/** The number here of a cell of the whole program, so that a run has few to prepare. */
	private int takeCell(final PkbProgram whole, final int cell, final int[] cellOf) {
		if ((cell != VOID_CELL) && (cellOf[cell] == 0)) {
			if (this.cellCount == this.constant.length) {
				this.constant = Arrays.copyOf(this.constant, this.cellCount * 2);
				this.cells = Arrays.copyOf(this.cells, this.cellCount * 2 * PkbValue.LANES);
			}
			this.constant[this.cellCount] = whole.constant[cell];
			System.arraycopy(whole.cells, cell * PkbValue.LANES, this.cells, this.cellCount * PkbValue.LANES,
					PkbValue.LANES);
			cellOf[cell] = this.cellCount++;
		}
		return cellOf[cell];
	}

	/** The externals that instructions read or write. */
	int[] getUsedSlots() {
		if (this.usedSlots == null) {
			final int[] slots = new int[this.externals.length];
			int count = 0;
			for (int i = 0; i < slots.length; i++) {
				if (isUsed(i)) {
					slots[count++] = i;
				}
			}
			this.usedSlots = Arrays.copyOf(slots, count);
		}
		return this.usedSlots;
	}

	/** Whether an instruction reads or writes the external. */
	boolean isUsed(final int slot) {
		return (this.used == null) || this.used[slot];
	}

	private int lengthAt(final int at) {
		final int op = this.code[at];
		return op == OP_CLEAR ? 2 : (op == OP_LOAD) || (op == OP_STORE) ? 3 : sourceEnd(at, op);
	}

	/** Where in an instruction the register is that it writes; the loads and stores have it first. */
	private static int targetPlace(final int op) {
		switch (op) {
		case OP_BUILD:
		case OP_SWIZZLE:
		case OP_MATH:
		case OP_FUNCTION_1:
		case OP_FUNCTION_2:
		case OP_FUNCTION_3:
			return 2;
		case OP_CALL:
			return 4;
		default:
			return 1;
		}
	}

	private static int firstSource(final int op) {
		return op == OP_STORE ? 1 : targetPlace(op) + 1;
	}

	private int sourceEnd(final int at, final int op) {
		switch (op) {
		case OP_CLEAR:
		case OP_LOAD:
			return 0;
		case OP_STORE:
			return 2;
		case OP_COPY:
		case OP_CONVERT:
		case OP_BROADCAST:
			return 3;
		case OP_BUILD:
			return 3 + this.code[at + 1];
		case OP_SWIZZLE:
		case OP_FUNCTION_1:
			return 4;
		case OP_CALL:
			return 5 + this.code[at + 3];
		case OP_FUNCTION_3:
			return 6;
		default:
			return 5;
		}
	}

	private static boolean drawsRandom(final String call) {
		return call.equals("rand") || call.equals("vrand") || call.equals("samplePosition")
				|| call.equals("samplePCoords");
	}

	/** Whether the function is known to change nothing besides, also where what it gives is not. */
	static boolean givesOnlyAValue(final String call) {
		// what is sent has a gap then, which the payload knows; what is inserted only others look for, by calls that are
		// not known either
		return call.startsWith("sample") || call.equals("appendPayload") || call.equals("insert") || looksForShape(call);
	}

	private static boolean looksForShape(final String call) {
		return call.startsWith("closest") || call.startsWith("project") || call.equals("contains")
				|| call.equals("intersect");
	}

	private static boolean isTransform(final String call) {
		return call.startsWith("xform_") && call.endsWith("_masked");
	}

	private static boolean isOfCounts(final String call) {
		return call.equals("trigger") || call.equals("generate") || call.equals("initPayload") || call.equals("kick")
				|| call.equals("self.kill");
	}

	private boolean isSending(final String call, final int at, final String event) {
		if ((event == null) || !(call.equals("appendPayload") || call.equals("initPayload") || call.equals("kick"))) {
			return false;
		}
		final int symbolSlot = this.calls[this.code[at + 2]].symbolSlot;
		return event.equals(getExternalName(symbolSlot != Call.NO_SLOT ? symbolSlot : this.code[at + 1]));
	}

	/** Whether it asks for the time of the effect or the scene, or whether the effect was stopped. */
	boolean asksForTime() {
		return asksFor(name -> name.equals("scene.dt") || name.equals("scene.time") || name.equals("scene.age")
				|| name.equals("effect.age") || name.equals("effect.isRunning"));
	}

	/** Whether it asks if the effect was stopped. */
	boolean asksForStop() {
		return asksFor(name -> name.equals("effect.isRunning"));
	}

	/** Whether it asks for something that is otherwise while the effect moves. */
	boolean asksForWay() {
		return asksFor(name -> name.equals("effect.position") || name.equals("effect.velocity") || isTransform(name));
	}

	/** Whether it asks for something that is otherwise when the effect is elsewhere or turned. */
	boolean asksForPlaceOfEffect() {
		return asksForWay() || asksFor(name -> name.startsWith("effect.axis"));
	}

	/** Whether it asks for what the parent sent. */
	boolean asksForPayload() {
		return asksFor(name -> name.startsWith("extractPayloadElement"));
	}

	/** @param asked tells by name the externals and the calls that count */
	private boolean asksFor(final Predicate<String> asked) {
		for (int at = 0; at < this.codeLength; at += lengthAt(at)) {
			final int op = this.code[at];
			if ((op == OP_LOAD) || (op == OP_CALL)) {
				final int index = this.code[at + 2];
				if (op == OP_LOAD ? (index < this.externals.length) && asked.test(this.externals[index].name)
						: (index < this.calls.length) && asked.test(this.calls[index].symbolName)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Adds the names of all externals it reads. */
	void addRead(final Set<String> names) {
		for (int at = 0; at < this.codeLength; at += lengthAt(at)) {
			if ((this.code[at] == OP_LOAD) && (this.code[at + 2] < this.externals.length)) {
				names.add(this.externals[this.code[at + 2]].name);
			}
		}
	}

	private static boolean isOfEvents(final String call) {
		switch (call) {
		case "trigger":
		case "generate":
		case "initPayload":
		case "kick":
		case "allocatePayload":
		case "buildPayloadElement":
		case "appendPayload":
		case "self.kill":
			return true;
		default:
			return false;
		}
	}

	/** Whether it is known to do nothing but give its result. */
	private static boolean isWithoutEffect(final String call) {
		switch (call) {
		case "sample":
		case "duration":
		case "rotate":
		case "radians.rotate":
		case "orientation_mult":
		case "orientation_axisSide":
		case "orientation_axisUp":
		case "orientation_axisForward":
		case "scene.orientation_f_norm":
		case "scene.orientation":
		case "rgb2hsv":
		case "hsv2rgb":
			return true;
		default:
			return looksForShape(call) || isTransform(call) || call.startsWith("effect.") || call.startsWith("view.") || call.startsWith("extractPayloadElement");
		}
	}

	private final class Decoder {
		private final ByteBuffer buffer;
		private final int poolLength;
		private final Map<Integer, Integer> cellOfRegister = new HashMap<>();

		private Decoder(final ByteBuffer buffer, final int poolLength, final int bytecodeLength) {
			this.buffer = buffer;
			this.poolLength = poolLength;
			buffer.limit(HEADER_LENGTH + poolLength + bytecodeLength);
			buffer.position(HEADER_LENGTH + poolLength);
		}

		private boolean decode() {
			while (this.buffer.hasRemaining()) {
				if (!decodeInstruction(withoutAlias(u8()))) {
					return false;
				}
			}
			return true;
		}

		private int withoutAlias(final int op) {
			switch (op) {
			case 0x69:
				return OP_LOAD;
			case 0x6A:
				return OP_STORE;
			case 0x6C:
				return OP_CONVERT;
			case 0x6D:
				return OP_BUILD;
			case 0x6E:
				return OP_SWIZZLE;
			case 0x70:
				return OP_MATH;
			case 0x77:
				return OP_FUNCTION_1;
			case 0x78:
				return OP_FUNCTION_2;
			case 0x79:
				return OP_FUNCTION_3;
			case 0x7A:
				return OP_SELECT;
			case 0x7B:
				return OP_CALL;
			default:
				return op;
			}
		}

		private boolean decodeInstruction(final int op) {
			switch (op) {
			case 0x42:
			case 0x7D:
				return true;
			case 0x7C:
				if (!has(1)) {
					return false;
				}
				u8();
				return true;
			case OP_LOAD:
			case OP_STORE:
				if (!has(6)) {
					return false;
				}
				emit(op);
				operands(1);
				emit(u16());
				return true;
			case OP_CLEAR:
				if (!has(2)) {
					return false;
				}
				emit(op);
				emit(u16());
				return true;
			case OP_COPY:
			case OP_CONVERT:
			case OP_BROADCAST:
				return plain(op, 2);
			case OP_BUILD: {
				if (!has(1)) {
					return false;
				}
				final int sourceCount = u8() + 1;
				if (!has(4 * (1 + sourceCount))) {
					return false;
				}
				emit(op);
				emit(sourceCount);
				operands(1 + sourceCount);
				return true;
			}
			case OP_SWIZZLE: {
				if (!has(11)) {
					return false;
				}
				u8();
				final int middle = u8();
				final int last = u8();
				emit(op);
				emit(((last & 0xF0) << 4) | middle);
				operands(2);
				return true;
			}
			case OP_MATH:
			case OP_FUNCTION_2:
				return withCode(op, 3);
			case OP_FUNCTION_1:
				return withCode(op, 2);
			case OP_FUNCTION_3:
				return withCode(op, 4);
			case 0x71:
			case 0x72:
			case 0x73:
			case 0x74:
				if (!has(12)) {
					return false;
				}
				emit(OP_MATH);
				emit(op - 0x71);
				operands(3);
				return true;
			case OP_SELECT:
			case OP_MULTIPLY_ADD:
				return plain(op, 4);
			case 0x76:
				if (!has(16)) {
					return false;
				}
				emit(OP_COPY);
				operands(2);
				u32();
				u32();
				return true;
			case OP_CALL: {
				if (!has(10)) {
					return false;
				}
				u8();
				final int object = u16();
				final int callIndex = u16();
				final int argCount = u8();
				if (!has(4 + (5 * argCount))) {
					return false;
				}
				emit(op);
				emit(object);
				emit(callIndex);
				emit(argCount);
				operands(1);
				for (int i = 0; i < argCount; i++) {
					u8();
					operands(1);
				}
				PkbProgram.this.maxArgCount = Math.max(PkbProgram.this.maxArgCount, argCount);
				return true;
			}
			default:
				return false;
			}
		}

		private boolean plain(final int op, final int operandCount) {
			if (!has(4 * operandCount)) {
				return false;
			}
			emit(op);
			operands(operandCount);
			return true;
		}

		private boolean withCode(final int op, final int operandCount) {
			if (!has(1 + (4 * operandCount))) {
				return false;
			}
			emit(op);
			emit(u8());
			operands(operandCount);
			return true;
		}

		private void operands(final int count) {
			for (int i = 0; i < count; i++) {
				emit(operand(u32()));
			}
		}

		private int operand(final int operand) {
			if (operand == VOID_OPERAND) {
				return (PkbValue.FLOAT << 24) | VOID_CELL;
			}
			final int writtenScope = (operand >>> 16) & 0xFF;
			final int scope = (writtenScope >= 0x20 ? writtenScope >> 5 : writtenScope) & 3;
			final int register = (scope << 16) | (operand & 0xFFFF);
			Integer cell = this.cellOfRegister.get(register);
			if (cell == null) {
				cell = newCell(register);
				this.cellOfRegister.put(register, cell);
			}
			return (operand & 0xFF000000) | cell;
		}

		private int newCell(final int register) {
			final PkbProgram program = PkbProgram.this;
			final int cell = program.cellCount++;
			if (cell == program.constant.length) {
				program.constant = Arrays.copyOf(program.constant, cell * 2);
				program.cells = Arrays.copyOf(program.cells, cell * 2 * PkbValue.LANES);
			}
			if ((register < 0x10000) && (((register * CONSTANT_STRIDE) + CONSTANT_LENGTH) <= this.poolLength)) {
				program.constant[cell] = true;
				for (int i = 0; i < PkbValue.LANES; i++) {
					program.cells[(cell * PkbValue.LANES) + i] = this.buffer
							.getInt(HEADER_LENGTH + (register * CONSTANT_STRIDE) + (i * 4));
				}
			}
			return cell;
		}

		private void emit(final int value) {
			final PkbProgram program = PkbProgram.this;
			if (program.codeLength == program.code.length) {
				program.code = Arrays.copyOf(program.code, program.codeLength * 2);
			}
			program.code[program.codeLength++] = value;
		}

		private boolean has(final int byteCount) {
			return this.buffer.remaining() >= byteCount;
		}

		private int u8() {
			return this.buffer.get() & 0xFF;
		}

		private int u16() {
			return this.buffer.getShort() & 0xFFFF;
		}

		private int u32() {
			return this.buffer.getInt();
		}
	}
}

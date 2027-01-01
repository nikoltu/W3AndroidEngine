package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Arrays;
import java.util.Map;

/**
 * Runs the programs of effect layers. The machine keeps its registers and the record of the last run between runs, so
 * that a run allocates nothing once they are large enough; one machine serves one thread.
 */
public final class PkbMachine {
	private int[] cells = new int[0];
	private boolean[] unknownCells = new boolean[0];
	private PkbValue[] externals = new PkbValue[0];
	private PkbValue[] args = new PkbValue[0];

	private String[] storedNames = new String[8];
	private PkbValue[] storedValues = newValues(new PkbValue[0], 8);
	private int storedCount;
	private float sceneTime;

	private final PkbValue x = new PkbValue();
	private final PkbValue y = new PkbValue();
	private final PkbValue z = new PkbValue();
	private final PkbValue out = new PkbValue();
	private String unsupportedCall;
	private boolean goesOn;

	/**
	 * Runs a program from its start.
	 *
	 * @param state the values of the externals by name, kept from run to run; a successful run writes all of them back,
	 *              into the value objects that are there already
	 * @return false when the run met something that is not supported; what was stored before stays recorded
	 */
	public boolean run(final PkbProgram program, final PkbCalls calls, final float dt, final float age,
			final float lifeRatio, final Map<String, PkbValue> state) {
		if (!look(program, calls, dt, age, lifeRatio, state)) {
			return false;
		}
		for (final int i : program.getUsedSlots()) {
			final String name = program.externals[i].name;
			final PkbValue kept = state.get(name);
			if (kept == null) {
				state.put(name, new PkbValue().set(this.externals[i]));
			}
			else {
				kept.set(this.externals[i]);
			}
		}
		return true;
	}

	/** Like {@link #run}, but leaves the state as it is. */
	boolean look(final PkbProgram program, final PkbCalls calls, final float dt, final float age,
			final float lifeRatio, final Map<String, PkbValue> state) {
		this.storedCount = 0;
		this.unsupportedCall = null;
		prepareCells(program);
		prepareExternals(program, dt, lifeRatio, state);
		this.args = newValues(this.args, program.maxArgCount);
		calls.begin(program, dt, age);
		return execute(program, calls);
	}

	/**
	 * Has the runs go on after a function that is not supported, where that does nothing but give a value: the value is
	 * unknown then, and so is all that is made of it.
	 */
	void setGoesOn() {
		this.goesOn = true;
	}

	/** What the programs take for the time of the scene. */
	void setSceneTime(final float sceneTime) {
		this.sceneTime = sceneTime;
	}

	/** What an external that the program uses had at the end of the last run; valid until the next one. */
	PkbValue getExternal(final int slot) {
		return this.externals[slot];
	}

	/** The function that is not supported at which the last run ended, or else the first one; null when there was none. */
	String getUnsupportedCall() {
		return this.unsupportedCall;
	}

	/** How many values the last run stored to externals. */
	public int getStoredCount() {
		return this.storedCount;
	}

	public String getStoredName(final int index) {
		return this.storedNames[index];
	}

	/** A stored value, in the order of the stores; valid until the next run. */
	public PkbValue getStoredValue(final int index) {
		return this.storedValues[index];
	}

	private static PkbValue[] newValues(final PkbValue[] values, final int count) {
		if (values.length >= count) {
			return values;
		}
		final PkbValue[] grown = Arrays.copyOf(values, count);
		for (int i = values.length; i < count; i++) {
			grown[i] = new PkbValue();
		}
		return grown;
	}

	private void prepareCells(final PkbProgram program) {
		final int laneCount = program.cellCount * PkbValue.LANES;
		if (this.cells.length < laneCount) {
			this.cells = new int[laneCount];
			this.unknownCells = new boolean[program.cellCount];
		}
		System.arraycopy(program.cells, 0, this.cells, 0, laneCount);
		Arrays.fill(this.unknownCells, 0, program.cellCount, false);
	}

	private void prepareExternals(final PkbProgram program, final float dt, final float lifeRatio,
			final Map<String, PkbValue> state) {
		this.externals = newValues(this.externals, program.externals.length);
		for (final int i : program.getUsedSlots()) {
			final PkbValue value = this.externals[i];
			switch (program.externals[i].meaning) {
			case TIME_STEP:
				value.reset(PkbValue.FLOAT).setFloat(0, dt);
				break;
			case SCENE_TIME:
				value.reset(PkbValue.FLOAT).setFloat(0, this.sceneTime);
				break;
			case LIFE_RATIO:
				value.reset(PkbValue.FLOAT).setFloat(0, lifeRatio);
				break;
			default:
				final PkbValue kept = state.get(program.externals[i].name);
				if (kept == null) {
					value.reset(PkbValue.bankOfType(program.externals[i].typeName));
				}
				else {
					value.set(kept);
				}
				break;
			}
		}
	}

	private void load(final PkbValue value, final int operand) {
		final int cell = operand & PkbProgram.CELL_MASK;
		value.load(operand >>> 24, this.cells, cell * PkbValue.LANES, this.unknownCells[cell]);
	}

	/** Writes the result register; false when the operand is a constant. */
	private boolean write(final PkbProgram program, final int operand) {
		final int cell = operand & PkbProgram.CELL_MASK;
		if (program.constant[cell]) {
			return false;
		}
		if (cell != PkbProgram.VOID_CELL) {
			this.out.save(this.cells, cell * PkbValue.LANES);
			this.unknownCells[cell] = this.out.isUnknown();
		}
		return true;
	}

	private void record(final String name, final PkbValue value) {
		if (this.storedCount == this.storedNames.length) {
			this.storedNames = Arrays.copyOf(this.storedNames, this.storedCount * 2);
			this.storedValues = newValues(this.storedValues, this.storedCount * 2);
		}
		this.storedNames[this.storedCount] = name;
		this.storedValues[this.storedCount].set(value);
		this.storedCount++;
	}

	private boolean execute(final PkbProgram program, final PkbCalls calls) {
		final int[] code = program.code;
		int at = 0;
		while (at < program.codeLength) {
			final int op = code[at++];
			final int target;
			switch (op) {
			case PkbProgram.OP_LOAD: {
				target = code[at++];
				final int slot = code[at++];
				if (slot >= program.externals.length) {
					return false;
				}
				this.out.reset(target >>> 24);
				copyExternal(this.externals[slot]);
				break;
			}
			case PkbProgram.OP_STORE: {
				load(this.x, code[at++]);
				final int slot = code[at++];
				if (slot >= program.externals.length) {
					return false;
				}
				this.externals[slot].set(this.x);
				record(program.externals[slot].name, this.x);
				continue;
			}
			case PkbProgram.OP_CLEAR: {
				final int slot = code[at++];
				if (slot >= program.externals.length) {
					return false;
				}
				this.externals[slot].reset(PkbValue.bankOfType(program.externals[slot].typeName));
				continue;
			}
			case PkbProgram.OP_COPY:
				target = code[at++];
				startUnary(target, code[at++]);
				copyLanes(this.x);
				break;
			case PkbProgram.OP_CONVERT:
				target = code[at++];
				startUnary(target, code[at++]);
				convert();
				break;
			case PkbProgram.OP_BROADCAST:
				target = code[at++];
				startUnary(target, code[at++]);
				fill(this.x.getBits(0));
				break;
			case PkbProgram.OP_BUILD: {
				final int sourceCount = code[at++];
				target = code[at++];
				build(target, code, at, sourceCount);
				at += sourceCount;
				break;
			}
			case PkbProgram.OP_SWIZZLE: {
				final int lanes = code[at++];
				target = code[at++];
				startUnary(target, code[at++]);
				if (!swizzle(lanes)) {
					return false;
				}
				break;
			}
			case PkbProgram.OP_MATH: {
				final int function = code[at++];
				target = code[at++];
				startBinary(target, code[at++], code[at++]);
				if (!math(function)) {
					return false;
				}
				break;
			}
			case PkbProgram.OP_FUNCTION_1: {
				final int function = code[at++];
				target = code[at++];
				startUnary(target, code[at++]);
				if (!functionOfOne(function)) {
					return false;
				}
				break;
			}
			case PkbProgram.OP_FUNCTION_2: {
				final int function = code[at++];
				target = code[at++];
				startBinary(target, code[at++], code[at++]);
				if (!functionOfTwo(function)) {
					return false;
				}
				break;
			}
			case PkbProgram.OP_FUNCTION_3: {
				final int function = code[at++];
				target = code[at++];
				startTernary(target, code[at++], code[at++], code[at++]);
				if (!functionOfThree(function)) {
					return false;
				}
				break;
			}
			case PkbProgram.OP_SELECT:
				target = code[at++];
				// the value for a condition that does not hold comes first
				startTernary(target, code[at++], code[at++], code[at++]);
				for (int i = 0; i < this.out.getLaneCount(); i++) {
					final boolean chosen = this.z.isNonZero(this.z.getLaneCount() == 1 ? 0 : i);
					this.out.setBits(i, chosen ? this.y.getBits(i) : this.x.getBits(i));
				}
				break;
			case PkbProgram.OP_MULTIPLY_ADD:
				target = code[at++];
				startTernary(target, code[at++], code[at++], code[at++]);
				for (int i = 0; i < this.out.getLaneCount(); i++) {
					this.out.setFloat(i, (this.x.getFloat(i) * this.y.getFloat(i)) + this.z.getFloat(i));
				}
				break;
			case PkbProgram.OP_CALL: {
				final int object = code[at++];
				final int callIndex = code[at++];
				final int argCount = code[at++];
				target = code[at++];
				if ((callIndex >= program.calls.length)
						|| !call(program.calls[callIndex], calls, object, target, code, at, argCount)) {
					return false;
				}
				at += argCount;
				break;
			}
			default:
				throw new IllegalStateException("Opcode " + op + " was decoded but cannot be run");
			}
			if (!write(program, target)) {
				return false;
			}
		}
		return true;
	}

	private void startUnary(final int target, final int source) {
		load(this.x, source);
		this.out.reset(target >>> 24);
		this.out.setUnknown(this.x.isUnknown());
	}

	private void startBinary(final int target, final int first, final int second) {
		startUnary(target, first);
		load(this.y, second);
		this.out.setUnknown(this.x.isUnknown() || this.y.isUnknown());
	}

	private void startTernary(final int target, final int first, final int second, final int third) {
		startBinary(target, first, second);
		load(this.z, third);
		this.out.setUnknown(this.out.isUnknown() || this.z.isUnknown());
	}

	private void copyExternal(final PkbValue external) {
		this.out.setUnknown(external.isUnknown());
		if ((this.out.getBank() == PkbValue.BOOL) || (this.out.getBank() == PkbValue.BOOL3)) {
			for (int i = 0; i < this.out.getLaneCount(); i++) {
				this.out.setBits(i, external.isNonZero(i) ? PkbValue.TRUE : 0);
			}
		}
		else {
			copyLanes(external);
		}
	}

	private void copyLanes(final PkbValue source) {
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			this.out.setBits(i, source.getBits(i));
		}
	}

	private void fill(final int bits) {
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			this.out.setBits(i, bits);
		}
	}

	private void convert() {
		final int from = this.x.getBank();
		final int to = this.out.getBank();
		if ((from == PkbValue.QUATERNION) || (to == PkbValue.QUATERNION)
				|| (PkbValue.isInteger(from) == PkbValue.isInteger(to))) {
			copyLanes(this.x);
			return;
		}
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			if (PkbValue.isInteger(to)) {
				this.out.setBits(i, (int) this.x.getFloat(i));
			}
			else {
				this.out.setFloat(i, this.x.getBits(i));
			}
		}
	}

	private void build(final int target, final int[] code, final int firstSource, final int sourceCount) {
		this.out.reset(target >>> 24);
		boolean unknown = false;
		int lane = 0;
		for (int i = 0; i < sourceCount; i++) {
			load(this.x, code[firstSource + i]);
			unknown |= this.x.isUnknown();
			for (int j = 0; j < this.x.getLaneCount(); j++) {
				if (lane < this.out.getLaneCount()) {
					this.out.setBits(lane, this.x.getBits(j));
				}
				lane++;
			}
		}
		if (lane == 1) {
			fill(this.out.getBits(0));
		}
		this.out.setUnknown(unknown);
	}

	private boolean swizzle(final int lanes) {
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			final int lane = (lanes >> (3 * i)) & 7;
			if (lane < PkbValue.LANES) {
				this.out.setBits(i, this.x.getBits(lane));
			}
			else if (lane == 5) {
				if (this.out.getBank() == PkbValue.BOOL) {
					this.out.setBits(i, PkbValue.TRUE);
				}
				else {
					this.out.setFloat(i, 1);
				}
			}
			else if (lane != 4) {
				return false;
			}
		}
		return true;
	}

	private boolean call(final PkbProgram.Call call, final PkbCalls calls, final int object, final int target,
			final int[] code, final int firstArg, final int argCount) {
		boolean unknown = false;
		for (int i = 0; i < argCount; i++) {
			load(this.args[i], code[firstArg + i]);
			unknown |= this.args[i].isUnknown();
		}
		final int bank = target >>> 24;
		this.out.reset(bank);
		final int slot = call.symbolSlot != PkbProgram.Call.NO_SLOT ? call.symbolSlot : object;
		if (!calls.call(call.symbolName, slot, this.args, argCount, this.out)) {
			final boolean ends = !this.goesOn || !PkbProgram.givesOnlyAValue(call.symbolName);
			if (ends || (this.unsupportedCall == null)) {
				this.unsupportedCall = call.symbolName;
			}
			if (ends) {
				return false;
			}
			this.out.reset(bank);
			unknown = true;
		}
		if (unknown) {
			this.out.setUnknown(true);
		}
		return true;
	}

	private boolean math(final int function) {
		if (function > 17) {
			return false;
		}
		final boolean ints = function >= 12
				? PkbValue.isInteger(this.x.getBank()) && PkbValue.isInteger(this.y.getBank())
				: PkbValue.isInteger(this.out.getBank());
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			if (function >= 12) {
				final boolean holds = ints ? compare(function, this.x.getBits(i), this.y.getBits(i))
						: compare(function, this.x.getFloat(i), this.y.getFloat(i));
				this.out.setBits(i, holds ? PkbValue.TRUE : 0);
			}
			else if (ints || (function >= 6)) {
				this.out.setBits(i, mathOfInts(function, this.x.getBits(i), this.y.getBits(i)));
			}
			else {
				this.out.setFloat(i, mathOfFloats(function, this.x.getFloat(i), this.y.getFloat(i)));
			}
		}
		return true;
	}

	private static boolean compare(final int function, final int a, final int b) {
		switch (function) {
		case 12:
			return a < b;
		case 13:
			return a <= b;
		case 14:
			return a > b;
		case 15:
			return a >= b;
		case 16:
			return a == b;
		default:
			return a != b;
		}
	}

	private static boolean compare(final int function, final float a, final float b) {
		switch (function) {
		case 12:
			return a < b;
		case 13:
			return a <= b;
		case 14:
			return a > b;
		case 15:
			return a >= b;
		case 16:
			return a == b;
		default:
			return a != b;
		}
	}

	private static int mathOfInts(final int function, final int a, final int b) {
		switch (function) {
		case 0:
			return a + b;
		case 1:
			return a - b;
		case 2:
			return a * b;
		case 3:
			return b == 0 ? 0 : a / b;
		case 4:
			return b == 0 ? 0 : a % b;
		case 5:
			return -a;
		case 6:
			return a << b;
		case 7:
			return a >> b;
		case 8:
			return a & b;
		case 9:
			return a | b;
		case 10:
			return a ^ b;
		default:
			return ~a;
		}
	}

	private static float mathOfFloats(final int function, final float a, final float b) {
		switch (function) {
		case 0:
			return a + b;
		case 1:
			return a - b;
		case 2:
			return a * b;
		case 3:
			return a / b;
		case 4:
			return a % b;
		default:
			return -a;
		}
	}

	private boolean functionOfOne(final int writtenFunction) {
		int function = writtenFunction;
		if ((function >= 31) && (function <= 48)) {
			function -= 31;
		}
		if ((function == 12) || ((function > 24) && (function < 49)) || (function > 52)) {
			return false;
		}
		final int sourceCount = this.x.getLaneCount();
		switch (function) {
		case 3:
			this.out.setFloat(0, length(this.x));
			return true;
		case 4: {
			final float length = length(this.x);
			for (int i = 0; i < this.out.getLaneCount(); i++) {
				this.out.setFloat(i, length == 0 ? 0 : this.x.getFloat(i) / length);
			}
			return true;
		}
		case 7:
			for (int i = 0; i < this.out.getLaneCount(); i++) {
				final float angle = this.x.getFloat(i / 2);
				this.out.setFloat(i, (float) ((i & 1) == 0 ? Math.sin(angle) : Math.cos(angle)));
			}
			return true;
		case 49:
		case 50: {
			int nonZeroCount = 0;
			for (int i = 0; i < sourceCount; i++) {
				if (this.x.isNonZero(i)) {
					nonZeroCount++;
				}
			}
			this.out.setFloat(0, (function == 49 ? nonZeroCount == sourceCount : nonZeroCount > 0) ? 1 : 0);
			return true;
		}
		default:
			for (int i = 0; i < this.out.getLaneCount(); i++) {
				this.out.setFloat(i, functionOfLane(function, this.x.getFloat(i)));
			}
			return true;
		}
	}

	static float length(final PkbValue value) {
		float squares = 0;
		for (int i = 0; i < value.getLaneCount(); i++) {
			squares += value.getFloat(i) * value.getFloat(i);
		}
		return (float) Math.sqrt(squares);
	}

	private static float functionOfLane(final int function, final float x) {
		switch (function) {
		case 0:
			return (float) Math.sqrt(x);
		case 1:
			return (float) (1 / Math.sqrt(x));
		case 2:
			return (float) Math.cbrt(x);
		case 5:
			return (float) Math.sin(x);
		case 6:
			return (float) Math.cos(x);
		case 8:
			return (float) Math.tan(x);
		case 9:
			return (float) Math.asin(clamp(x, -1, 1));
		case 10:
			return (float) Math.acos(clamp(x, -1, 1));
		case 11:
			return (float) Math.atan(x);
		case 13:
			return (float) Math.exp(x);
		case 14:
			return (float) Math.pow(2, x);
		case 15:
			return (float) Math.log(x);
		case 16:
			return (float) (Math.log(x) / Math.log(2));
		case 17:
			return 1 / x;
		case 18:
			return Math.abs(x);
		case 19:
			return Math.signum(x);
		case 20:
			return (float) Math.ceil(x);
		case 21:
			return (float) Math.floor(x);
		case 22:
			return x - (float) Math.floor(x);
		case 23:
			return x - truncate(x);
		case 24:
			return clamp(x, 0, 1);
		case 51:
			return Float.isNaN(x) || Float.isInfinite(x) ? 0 : 1;
		case 52:
			return Float.isInfinite(x) ? 1 : 0;
		default:
			throw new IllegalStateException("No function " + function);
		}
	}

	private static float clamp(final float x, final float min, final float max) {
		return Math.min(Math.max(x, min), max);
	}

	private static float truncate(final float x) {
		return (float) (x < 0 ? Math.ceil(x) : Math.floor(x));
	}

	private boolean functionOfTwo(final int function) {
		if (function == 29) {
			final int laneCount = Math.max(this.x.getLaneCount(), this.y.getLaneCount());
			float sum = 0;
			for (int i = 0; i < laneCount; i++) {
				sum += this.x.getFloat(i) * this.y.getFloat(i);
			}
			this.out.setFloat(0, sum);
			return true;
		}
		if (function == 30) {
			for (int i = 0; i < Math.min(3, this.out.getLaneCount()); i++) {
				final int next = (i + 1) % 3;
				final int last = (i + 2) % 3;
				this.out.setFloat(i, (this.x.getFloat(next) * this.y.getFloat(last))
						- (this.x.getFloat(last) * this.y.getFloat(next)));
			}
			return true;
		}
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			final float a = this.x.getFloat(i);
			final float b = this.y.getFloat(i);
			switch (function) {
			case 12:
				this.out.setFloat(i, (float) Math.atan2(a, b));
				break;
			case 25:
				this.out.setFloat(i, b >= a ? 1 : 0);
				break;
			case 26:
				this.out.setFloat(i, truncate(a / b) * b);
				break;
			case 27:
				this.out.setFloat(i, Math.min(a, b));
				break;
			case 28:
				this.out.setFloat(i, Math.max(a, b));
				break;
			default:
				return false;
			}
		}
		return true;
	}

	private boolean functionOfThree(final int function) {
		for (int i = 0; i < this.out.getLaneCount(); i++) {
			final float a = this.x.getFloat(i);
			final float b = this.y.getFloat(i);
			final float c = this.z.getFloat(i);
			switch (function) {
			case 0:
				this.out.setFloat(i, a + ((b - a) * c));
				break;
			case 1:
				this.out.setFloat(i, clamp(a, b, c));
				break;
			case 2:
				this.out.setBits(i, (b <= a) && (a <= c) ? PkbValue.TRUE : 0);
				break;
			default:
				return false;
			}
		}
		return true;
	}
}

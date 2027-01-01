package com.etheller.interpreter.ast.execution.instruction;

import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.expression.ArithmeticSign;
import com.etheller.interpreter.ast.expression.ArithmeticSigns;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;

/**
 * The instructions of a statement, or of a part of it up to a call, as one, so that the interpreter fetches, counts and
 * calls once and the values do not go over the stack. First the values are taken, which changes nothing; then comes the
 * one instruction that does something with them. The thread is after it where it would be with the single ones. Where a
 * value gives up, or the operation limit may be reached on the way, the first single instruction runs alone. Joined
 * instructions are only what runs; the program and saved games know the single ones, each at its place, and a thread
 * that goes on at any of them finds that there.
 */
public final class JoinedInstructions {
	/** Longer expressions are made in parts: the values of one nest as deep as it has operators. */
	private static final int MOST_INSTRUCTIONS = 48;

	private JoinedInstructions() {
	}

	/** @return what runs for the instruction at this place: itself, or it and the next ones in one */
	public static JassInstruction at(final List<JassInstruction> program, final int place) {
		final JassInstruction joined = new Maker(program, place).make();
		return joined == null ? program.get(place) : joined;
	}

	/** Follows the instructions from a place on, with the values they would put on the stack. */
	private static final class Maker {
		private final List<JassInstruction> program;
		private final int start;
		private final int end;
		private final ArrayList<JoinedValue> values = new ArrayList<>();
		/** How many values that were on the stack before are part of the new ones. */
		private int stacked;
		private int opCost;
		private int line = -1;

		Maker(final List<JassInstruction> program, final int place) {
			this.program = program;
			this.start = place;
			this.end = Math.min(program.size(), place + MOST_INSTRUCTIONS);
		}

		JassInstruction make() {
			int place = this.start;
			if (this.program.get(place) instanceof SetDebugLineNoInstruction) {
				this.line = ((SetDebugLineNoInstruction) this.program.get(place)).getLineNo();
				this.opCost = this.program.get(place).opCost();
				place++;
			}
			Joined single = null;
			while (place < this.end) {
				final JassInstruction instruction = this.program.get(place);
				final int next = addValue(place, 0);
				if (next < 0) {
					final Joined last = last(instruction, place);
					return last == null ? single : last;
				}
				if (this.values.size() == 1) {
					single = finish(new Push(this.values.get(0)), next);
				}
				place = next;
			}
			return single;
		}

		/**
		 * Takes the instructions of the value at this place, which may need values over the given number.
		 *
		 * @return the place after them, or -1 when they are of another kind or need more
		 */
		private int addValue(final int place, final int bottom) {
			final JassInstruction instruction = this.program.get(place);
			final JoinedValue value;
			if (instruction instanceof PushLiteralInstruction) {
				value = new JoinedValue.Literal(((PushLiteralInstruction) instruction).getValue());
			}
			else if (instruction instanceof LocalReferenceInstruction) {
				value = new JoinedValue.Local(((LocalReferenceInstruction) instruction).getLocalId());
			}
			else if (instruction instanceof GlobalReferenceInstruction) {
				value = new JoinedValue.Global(((GlobalReferenceInstruction) instruction).getGlobalId());
			}
			else if (instruction instanceof PeekInstruction) {
				return addAndOr(place, bottom);
			}
			else if (instruction instanceof NotInstruction) {
				if (!canTake(1, bottom)) {
					return -1;
				}
				value = new JoinedValue.Not(take());
			}
			else if (instruction instanceof NegateInstruction) {
				if (!canTake(1, bottom)) {
					return -1;
				}
				value = new JoinedValue.Negative(take());
			}
			else if (instruction instanceof ArrayReferenceInstruction) {
				if (!canTake(2, bottom)) {
					return -1;
				}
				final JoinedValue index = take();
				value = new JoinedValue.Element(take(), index);
			}
			else if (instruction instanceof ArithmeticInstruction) {
				final ArithmeticSign sign = ((ArithmeticInstruction) instruction).getSign();
				if (!(sign instanceof ArithmeticSigns) || (sign.getShortCircuitValue() != null) || !canTake(2, bottom)) {
					return -1;
				}
				value = calculated((ArithmeticSigns) sign);
			}
			else {
				return -1;
			}
			this.values.add(value);
			this.opCost += instruction.opCost();
			return place + 1;
		}

		private JoinedValue calculated(final ArithmeticSigns sign) {
			final JoinedValue right = take();
			final JoinedValue left = take();
			if ((sign != ArithmeticSigns.ADD) && (sign != ArithmeticSigns.SUBTRACT) && (sign != ArithmeticSigns.MULTIPLY)
					&& (sign != ArithmeticSigns.DIVIDE)) {
				return new JoinedValue.Compared(left, right, sign);
			}
			final JoinedValue value = new JoinedValue.Calculated(left, right, sign);
			if ((left instanceof JoinedValue.Literal) && (right instanceof JoinedValue.Literal)) {
				final JassValue constant = value.get(null);
				if (constant != JoinedValue.GIVEN_UP) {
					return new JoinedValue.Literal(constant);
				}
			}
			return value;
		}

		/** An "and" or "or" whose right side only reads: left value, peek, jump past the operator, right side, operator. */
		private int addAndOr(final int place, final int bottom) {
			if (((place + 1) >= this.end) || !canTake(1, bottom)) {
				return -1;
			}
			final JassInstruction jump = this.program.get(place + 1);
			final boolean or = jump instanceof ConditionalBranchInstruction;
			if (!or && !(jump instanceof InvertedConditionalBranchInstruction)) {
				return -1;
			}
			final int distance = or ? ((ConditionalBranchInstruction) jump).getJumpDistance()
					: ((InvertedConditionalBranchInstruction) jump).getJumpDistance();
			final int takenOpCost = or ? ((ConditionalBranchInstruction) jump).getTakenOpCost()
					: ((InvertedConditionalBranchInstruction) jump).getTakenOpCost();
			final int operator = place + 1 + distance;
			if ((distance < 2) || (operator >= this.end) || !(this.program.get(operator) instanceof ArithmeticInstruction)
					|| (((ArithmeticInstruction) this.program.get(operator)).getSign() != (or ? ArithmeticSigns.OR
							: ArithmeticSigns.AND))) {
				return -1;
			}
			final ArrayList<JoinedValue> valuesBefore = new ArrayList<>(this.values);
			final int stackedBefore = this.stacked;
			final int opCostBefore = this.opCost;
			this.opCost += this.program.get(place).opCost() + jump.opCost();
			final JoinedValue left = take();
			final int rightBottom = this.values.size();
			final int opCostOfLeft = this.opCost;
			int next = place + 2;
			while ((next >= 0) && (next < operator)) {
				next = addValue(next, rightBottom + 1);
			}
			if ((next != operator) || (this.values.size() != (rightBottom + 1))) {
				this.values.clear();
				this.values.addAll(valuesBefore);
				this.stacked = stackedBefore;
				this.opCost = opCostBefore;
				return -1;
			}
			this.opCost += this.program.get(operator).opCost();
			this.values.add(new JoinedValue.AndOr(left, take(), or, this.opCost - opCostOfLeft - takenOpCost));
			return operator + 1;
		}

		/** With a bottom, of a right side, only values over it can be taken. */
		private boolean canTake(final int count, final int bottom) {
			return (bottom == 0) || ((this.values.size() - count) >= (bottom - 1));
		}

		private JoinedValue take() {
			if (this.values.isEmpty()) {
				return new JoinedValue.Stacked(this.stacked++);
			}
			return this.values.remove(this.values.size() - 1);
		}

		/** The instruction that does something with the values, or null when it cannot be joined with them. */
		private Joined last(final JassInstruction instruction, final int place) {
			final int next = place + 1;
			final JassInstruction after = next < this.program.size() ? this.program.get(next) : null;
			final int count = this.values.size();
			if (instruction instanceof NewStackFrameInstruction) {
				return call((NewStackFrameInstruction) instruction, after, place);
			}
			if (instruction instanceof ArrayAssignmentInstruction) {
				if ((count == 0) || (count > 3)) {
					return null;
				}
				final JoinedValue value = take();
				final JoinedValue index = take();
				this.opCost += instruction.opCost();
				return finish(new SetElement(take(), index, value, (ArrayAssignmentInstruction) instruction, jump(after)),
						next);
			}
			if (count != 1) {
				return null;
			}
			this.opCost += instruction.opCost();
			if (instruction instanceof TypeCheckInstruction) {
				final TypeCheckInstruction check = (TypeCheckInstruction) instruction;
				if ((after instanceof LocalAssignmentInstruction) || (after instanceof GlobalAssignmentInstruction)) {
					this.opCost += after.opCost();
					return finish(new SetVariable(take(), check, after,
							jump((next + 1) < this.program.size() ? this.program.get(next + 1) : null)), next + 1);
				}
				return finish(new SetVariable(take(), check, null, null), next);
			}
			if (instruction instanceof ConditionalBranchInstruction) {
				final ConditionalBranchInstruction branch = (ConditionalBranchInstruction) instruction;
				return finish(new Branch(take(), true, false, branch.getJumpDistance(), branch.getTakenOpCost()), next);
			}
			if (instruction instanceof InvertedConditionalBranchInstruction) {
				final InvertedConditionalBranchInstruction branch = (InvertedConditionalBranchInstruction) instruction;
				return finish(new Branch(take(), false, false, branch.getJumpDistance(), branch.getTakenOpCost()), next);
			}
			if (instruction instanceof PeekInstruction) {
				return peekedBranch(after, next);
			}
			if (instruction instanceof ReturnInstruction) {
				return finish(new Return(take(), null), next);
			}
			if ((after instanceof ReturnInstruction) && ((instruction instanceof HandleIdAsIntegerInstruction)
					|| (instruction instanceof IntegerAsHandleInstruction)
					|| (instruction instanceof IntegerBitsAsRealInstruction))) {
				this.opCost += after.opCost();
				return finish(new Return(take(), instruction), next + 1);
			}
			return null;
		}

		/** The left side of an "and" or "or" whose right side calls something. */
		private Joined peekedBranch(final JassInstruction after, final int next) {
			if (after instanceof ConditionalBranchInstruction) {
				final ConditionalBranchInstruction branch = (ConditionalBranchInstruction) after;
				this.opCost += after.opCost();
				return finish(new Branch(take(), true, true, branch.getJumpDistance(), branch.getTakenOpCost()), next + 1);
			}
			if (after instanceof InvertedConditionalBranchInstruction) {
				final InvertedConditionalBranchInstruction branch = (InvertedConditionalBranchInstruction) after;
				this.opCost += after.opCost();
				return finish(new Branch(take(), false, true, branch.getJumpDistance(), branch.getTakenOpCost()), next + 1);
			}
			return null;
		}

		private Joined call(final NewStackFrameInstruction frame, final JassInstruction called, final int place) {
			final int argumentCount = frame.getArgumentCount();
			final int before = this.values.size() - argumentCount;
			if ((before < 0) || ((before > 0) && (this.stacked > 0))) {
				return null;
			}
			this.opCost += frame.opCost();
			BeginFunctionInstruction begin = null;
			boolean dropped = false;
			if (called instanceof BranchInstruction) {
				final int target = ((BranchInstruction) called).getNewInstructionPointer();
				if ((target >= this.program.size()) || !(this.program.get(target) instanceof BeginFunctionInstruction)) {
					return null;
				}
				begin = (BeginFunctionInstruction) this.program.get(target);
				this.opCost += begin.opCost();
			}
			else if (called instanceof NativeInstruction) {
				dropped = ((place + 2) < this.program.size()) && (this.program.get(place + 2) instanceof PopInstruction);
			}
			else {
				return null;
			}
			this.opCost += called.opCost();
			final JoinedValue[] left = this.values.subList(0, before).toArray(new JoinedValue[0]);
			final JoinedValue[] arguments = this.values.subList(before, this.values.size()).toArray(new JoinedValue[0]);
			return finish(new Call(left, arguments, called, begin, dropped), place + 2);
		}

		private static JumpInstruction jump(final JassInstruction after) {
			return after instanceof JumpInstruction ? (JumpInstruction) after : null;
		}

		private Joined finish(final Joined joined, final int next) {
			joined.first = this.program.get(this.start);
			joined.line = this.line;
			joined.stacked = this.stacked;
			joined.instructions = next - this.start;
			joined.opCost = this.opCost;
			return joined;
		}
	}

	private abstract static class Joined implements JassInstruction {
		/** The instruction at the place, for when the joined ones cannot run. */
		private JassInstruction first;
		private int line;
		/** How many values from the stack are in the new ones. */
		private int stacked;
		private int instructions;
		private int opCost;

		@Override
		public final void run(final JassThread thread) {
			final int opCountBefore = thread.opCount;
			final int opCount = (opCountBefore + this.opCost) - this.first.opCost();
			// one more for an integer that becomes a real
			if (((opCount + 1) >= JassSettings.OP_LIMIT) || (this.instructions == 1)) {
				this.first.run(thread);
				return;
			}
			thread.opCount = opCount;
			if (this.line >= 0) {
				thread.stackFrame.debugLineNo = this.line;
			}
			if (!take(thread)) {
				thread.opCount = opCountBefore;
				this.first.run(thread);
			}
		}

		/**
		 * Takes the values and goes on with them.
		 *
		 * @return false if one gave up and nothing was done
		 */
		abstract boolean take(JassThread thread);

		/** All values are there: the thread is now past the instructions, and the values they used are off the stack. */
		final void pass(final JassThread thread) {
			thread.instructionPtr += this.instructions - 1;
			for (int i = this.stacked; i > 0; i--) {
				thread.stackFrame.pop();
			}
		}

		@Override
		public final int opCost() {
			return this.first.opCost();
		}
	}

	private static final class Push extends Joined {
		private final JoinedValue value;

		Push(final JoinedValue value) {
			this.value = value;
		}

		@Override
		boolean take(final JassThread thread) {
			final JassValue taken = this.value.get(thread);
			if (taken == JoinedValue.GIVEN_UP) {
				return false;
			}
			pass(thread);
			thread.stackFrame.push(taken);
			return true;
		}
	}

	/** Into a local or a global, or onto the stack, where a new local is. */
	private static final class SetVariable extends Joined {
		private final JoinedValue value;
		private final JassType type;
		private final LocalAssignmentInstruction local;
		private final GlobalAssignmentInstruction global;
		private final JumpInstruction jump;

		SetVariable(final JoinedValue value, final TypeCheckInstruction check, final JassInstruction assignment,
				final JumpInstruction jump) {
			this.value = value;
			this.type = check.getType();
			this.local = assignment instanceof LocalAssignmentInstruction ? (LocalAssignmentInstruction) assignment : null;
			this.global = assignment instanceof GlobalAssignmentInstruction ? (GlobalAssignmentInstruction) assignment
					: null;
			this.jump = jump;
		}

		@Override
		boolean take(final JassThread thread) {
			final JassValue taken = ofType(this.value.get(thread));
			if ((taken == JoinedValue.GIVEN_UP) || ((taken == null) && !this.type.isNullable())) {
				return false;
			}
			pass(thread);
			if (this.local != null) {
				this.local.run(thread, taken);
			}
			else if (this.global != null) {
				this.global.run(thread, taken);
			}
			else {
				thread.stackFrame.push(taken);
			}
			goOn(this.jump, thread);
			return true;
		}

		private JassValue ofType(final JassValue taken) {
			if ((taken instanceof IntegerJassValue) ? (this.type == JassType.INTEGER)
					: (taken instanceof RealJassValue) ? (this.type == JassType.REAL)
							: (taken == null) || ((taken instanceof HandleJassValue)
									&& (((HandleJassValue) taken).getType() == this.type))) {
				return taken;
			}
			if ((taken == JoinedValue.GIVEN_UP)
					|| !this.type.isAssignableFrom(taken.visit(JassTypeGettingValueVisitor.getInstance()))
					|| ((this.type == JassType.REAL) && !(taken instanceof RealJassValue))) {
				// An integer stored into a real is converted, and counted, by the single instruction.
				return JoinedValue.GIVEN_UP;
			}
			return taken;
		}
	}

	private static final class SetElement extends Joined {
		private final JoinedValue array;
		private final JoinedValue index;
		private final JoinedValue value;
		private final ArrayAssignmentInstruction assignment;
		private final JumpInstruction jump;

		SetElement(final JoinedValue array, final JoinedValue index, final JoinedValue value,
				final ArrayAssignmentInstruction assignment, final JumpInstruction jump) {
			this.array = array;
			this.index = index;
			this.value = value;
			this.assignment = assignment;
			this.jump = jump;
		}

		@Override
		boolean take(final JassThread thread) {
			final JassValue takenArray = this.array.get(thread);
			final JassValue takenIndex = this.index.get(thread);
			final JassValue taken = this.value.get(thread);
			if ((takenArray == JoinedValue.GIVEN_UP) || (takenIndex == JoinedValue.GIVEN_UP)
					|| (taken == JoinedValue.GIVEN_UP)) {
				return false;
			}
			pass(thread);
			this.assignment.run(thread, takenArray, takenIndex, taken);
			goOn(this.jump, thread);
			return true;
		}
	}

	private static void goOn(final JumpInstruction jump, final JassThread thread) {
		if ((jump != null) && !thread.isSleeping() && thread.takeNext(jump.opCost())) {
			jump.run(thread);
		}
	}

	private static final class Branch extends Joined {
		private final JoinedValue condition;
		private final int jumpsOn;
		private final boolean keepsValue;
		private final int jumpDistance;
		private final int takenOpCost;

		Branch(final JoinedValue condition, final boolean jumpsOn, final boolean keepsValue, final int jumpDistance,
				final int takenOpCost) {
			this.condition = condition;
			this.jumpsOn = jumpsOn ? 1 : 0;
			this.keepsValue = keepsValue;
			this.jumpDistance = jumpDistance;
			this.takenOpCost = takenOpCost;
		}

		@Override
		boolean take(final JassThread thread) {
			final int flag = this.condition.test(thread);
			if (flag == JoinedValue.NO_TEST) {
				return false;
			}
			pass(thread);
			if (this.keepsValue) {
				thread.stackFrame.push(BooleanJassValue.of(flag == 1));
			}
			if (flag == this.jumpsOn) {
				thread.instructionPtr += this.jumpDistance;
				thread.opCount += this.takenOpCost;
			}
			return true;
		}
	}

	private static final class Return extends Joined {
		private final JoinedValue value;
		private final JassInstruction conversion;

		Return(final JoinedValue value, final JassInstruction conversion) {
			this.value = value;
			this.conversion = conversion;
		}

		@Override
		boolean take(final JassThread thread) {
			JassValue taken = this.value.get(thread);
			if (taken == JoinedValue.GIVEN_UP) {
				return false;
			}
			pass(thread);
			if ((this.conversion != null) && !isUnchanged(taken)) {
				thread.stackFrame.push(taken);
				this.conversion.run(thread);
				taken = thread.stackFrame.pop();
			}
			ReturnInstruction.finish(thread, taken);
			return true;
		}

		private boolean isUnchanged(final JassValue taken) {
			if (this.conversion instanceof HandleIdAsIntegerInstruction) {
				return taken instanceof IntegerJassValue;
			}
			if (this.conversion instanceof IntegerBitsAsRealInstruction) {
				return taken instanceof RealJassValue;
			}
			return (taken instanceof HandleJassValue) && (((HandleJassValue) taken)
					.getType() == ((IntegerAsHandleInstruction) this.conversion).getType());
		}
	}

	/** A call of a native, or of a function of the script up to its first statement. */
	private static final class Call extends Joined {
		/** What stays on the stack for after the call. */
		private final JoinedValue[] left;
		private final JoinedValue[] arguments;
		private final JassInstruction called;
		private final BeginFunctionInstruction begin;
		private final boolean dropped;

		Call(final JoinedValue[] left, final JoinedValue[] arguments, final JassInstruction called,
				final BeginFunctionInstruction begin, final boolean dropped) {
			this.left = left;
			this.arguments = arguments;
			this.called = called;
			this.begin = begin;
			this.dropped = dropped;
		}

		@Override
		boolean take(final JassThread thread) {
			final JassStackFrame caller = thread.stackFrame;
			final JassStackFrame frame = thread.globalScope.getCapturingThreads().takeFrame(this.arguments.length);
			final List<JassValue> values = frame.contents;
			for (final JoinedValue argument : this.arguments) {
				final JassValue taken = argument.get(thread);
				if (taken == JoinedValue.GIVEN_UP) {
					return false;
				}
				values.add(taken);
			}
			for (int i = 0; i < this.left.length; i++) {
				final JassValue taken = this.left[i].get(thread);
				if (taken == JoinedValue.GIVEN_UP) {
					for (; i > 0; i--) {
						caller.pop();
					}
					return false;
				}
				caller.push(taken);
			}
			pass(thread);
			frame.beginCall(caller, thread.instructionPtr);
			thread.stackFrame = frame;
			this.called.run(thread);
			if (this.begin != null) {
				thread.instructionPtr++;
				this.begin.run(thread);
			}
			else if (this.dropped && !thread.isSleeping() && thread.takeNext(0)) {
				thread.stackFrame.pop();
			}
			return true;
		}
	}
}

package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.expression.ArithmeticSigns;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;
import com.etheller.interpreter.ast.util.JassNumbers;
import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.DummyJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;

/**
 * A value that several instructions which only read make together, taken without going over the stack. Taking it
 * changes nothing but the count of operations, so where anything out of the ordinary turns up (a variable without a
 * value, a division by zero, types that do not go together) it gives up, and the single instructions do what there is
 * to be done.
 */
abstract class JoinedValue {
	/** In place of a value: left to the single instructions. */
	static final JassValue GIVEN_UP = new DummyJassValue();
	/** The same for a {@link #test}, which is else 0 or 1. */
	static final int NO_TEST = -1;

	/**
	 * A number without an object: the bits of a real, or an integer in the low half under this mark. The bits of a
	 * real never have it, as no real is a NaN.
	 */
	private static final long INTEGER = 0xFFFFL << 48;
	/** Not a number, or given up. */
	private static final long NO_NUMBER = 0xFFFEL << 48;

	abstract JassValue get(JassThread thread);

	/** The common kinds have this once more for themselves: shared by all, its call of get is a slow one. */
	long number(final JassThread thread) {
		return numberOf(get(thread));
	}

	int test(final JassThread thread) {
		final JassValue value = get(thread);
		return value instanceof BooleanJassValue ? (((BooleanJassValue) value).getValue() ? 1 : 0) : NO_TEST;
	}

	/** Whether this is never a number, as far as can be seen without running it. */
	boolean isOther() {
		return false;
	}

	static long numberOf(final JassValue value) {
		if (value instanceof IntegerJassValue) {
			return ofInteger(((IntegerJassValue) value).getValue());
		}
		if (value instanceof RealJassValue) {
			return Double.doubleToRawLongBits(((RealJassValue) value).getValue());
		}
		return NO_NUMBER;
	}

	private static long ofInteger(final int value) {
		return INTEGER | (value & 0xFFFFFFFFL);
	}

	private static boolean isInteger(final long number) {
		return (number >>> 48) == 0xFFFFL;
	}

	private static long ofReal(final double value) {
		return Double.doubleToRawLongBits(JassNumbers.round(value));
	}

	static JassValue valueOf(final long number) {
		if (isInteger(number)) {
			return IntegerJassValue.of((int) number);
		}
		return number == NO_NUMBER ? GIVEN_UP : new RealJassValue(Double.longBitsToDouble(number));
	}

	static final class Literal extends JoinedValue {
		private final JassValue value;
		private final long number;

		Literal(final JassValue value) {
			this.value = value;
			this.number = numberOf(value);
		}

		@Override
		JassValue get(final JassThread thread) {
			return this.value;
		}

		@Override
		long number(final JassThread thread) {
			return this.number;
		}

		@Override
		boolean isOther() {
			return this.number == NO_NUMBER;
		}
	}

	static final class Local extends JoinedValue {
		private final int localId;

		Local(final int localId) {
			this.localId = localId;
		}

		@Override
		JassValue get(final JassThread thread) {
			final JassStackFrame frame = thread.stackFrame;
			return frame.isUninitialized(this.localId) ? GIVEN_UP : frame.contents.get(this.localId);
		}

		@Override
		long number(final JassThread thread) {
			return numberOf(get(thread));
		}
	}

	static final class Global extends JoinedValue {
		private final int globalId;

		Global(final int globalId) {
			this.globalId = globalId;
		}

		@Override
		JassValue get(final JassThread thread) {
			final GlobalScopeAssignable global = thread.globalScope.getAssignableGlobalById(this.globalId);
			return global.isUninitialized() ? GIVEN_UP : global.getValue();
		}

		@Override
		long number(final JassThread thread) {
			return numberOf(get(thread));
		}
	}

	/** A value that was on the stack before; it stays there until the joined instructions are done. */
	static final class Stacked extends JoinedValue {
		private final int offset;

		Stacked(final int offset) {
			this.offset = offset;
		}

		@Override
		JassValue get(final JassThread thread) {
			return thread.stackFrame.getLast(this.offset);
		}
	}

	static final class Element extends JoinedValue {
		private final JoinedValue array;
		private final JoinedValue index;

		Element(final JoinedValue array, final JoinedValue index) {
			this.array = array;
			this.index = index;
		}

		@Override
		JassValue get(final JassThread thread) {
			final JassValue arrayValue = this.array.get(thread);
			final long place = this.index.number(thread);
			if (!(arrayValue instanceof ArrayJassValue) || !isInteger(place)) {
				return GIVEN_UP;
			}
			return ((ArrayJassValue) arrayValue).get((int) place);
		}

		@Override
		long number(final JassThread thread) {
			return numberOf(get(thread));
		}
	}

	static final class Not extends JoinedValue {
		private final JoinedValue value;

		Not(final JoinedValue value) {
			this.value = value;
		}

		@Override
		JassValue get(final JassThread thread) {
			return booleanOf(test(thread));
		}

		@Override
		int test(final JassThread thread) {
			final int flag = this.value.test(thread);
			return flag == NO_TEST ? NO_TEST : 1 - flag;
		}

		@Override
		boolean isOther() {
			return true;
		}
	}

	static final class Negative extends JoinedValue {
		private final JoinedValue value;

		Negative(final JoinedValue value) {
			this.value = value;
		}

		@Override
		JassValue get(final JassThread thread) {
			return valueOf(number(thread));
		}

		@Override
		long number(final JassThread thread) {
			final long number = this.value.number(thread);
			if (isInteger(number)) {
				return ofInteger(-(int) number);
			}
			return number == NO_NUMBER ? NO_NUMBER : ofReal(0.0 - Double.longBitsToDouble(number));
		}
	}

	/** The right side is taken, and its operations counted, only when the left one does not decide. */
	static final class AndOr extends JoinedValue {
		private final JoinedValue left;
		private final JoinedValue right;
		private final int deciding;
		private final int opCostLeftOut;

		AndOr(final JoinedValue left, final JoinedValue right, final boolean or, final int opCostLeftOut) {
			this.left = left;
			this.right = right;
			this.deciding = or ? 1 : 0;
			this.opCostLeftOut = opCostLeftOut;
		}

		@Override
		JassValue get(final JassThread thread) {
			return booleanOf(test(thread));
		}

		@Override
		int test(final JassThread thread) {
			final int flag = this.left.test(thread);
			if (flag == this.deciding) {
				thread.opCount -= this.opCostLeftOut;
				return flag;
			}
			return flag == NO_TEST ? NO_TEST : this.right.test(thread);
		}

		@Override
		boolean isOther() {
			return true;
		}
	}

	/** An addition, subtraction, multiplication or division. */
	static final class Calculated extends JoinedValue {
		private final JoinedValue left;
		private final JoinedValue right;
		private final ArithmeticSigns sign;
		private final boolean text;

		Calculated(final JoinedValue left, final JoinedValue right, final ArithmeticSigns sign) {
			this.left = left;
			this.right = right;
			this.sign = sign;
			this.text = left.isOther() || right.isOther();
		}

		@Override
		JassValue get(final JassThread thread) {
			if (!this.text) {
				final long number = number(thread);
				if (number != NO_NUMBER) {
					return valueOf(number);
				}
			}
			if (this.sign != ArithmeticSigns.ADD) {
				return GIVEN_UP;
			}
			if (this.text && (this.left instanceof Calculated) && (((Calculated) this.left).sign == ArithmeticSigns.ADD)) {
				// Numbers on the left would be given up with the text on the right.
				final Calculated first = (Calculated) this.left;
				return joinedText(first.left.get(thread), first.right.get(thread), this.right.get(thread));
			}
			return joinedText(this.left.get(thread), this.right.get(thread));
		}

		private static JassValue joinedText(final JassValue first, final JassValue second, final JassValue third) {
			if ((first instanceof StringJassValue) && (second instanceof StringJassValue)
					&& (third instanceof StringJassValue)) {
				final String firstText = ((StringJassValue) first).getValue();
				final String secondText = ((StringJassValue) second).getValue();
				final String thirdText = ((StringJassValue) third).getValue();
				if ((firstText != null) && (secondText != null) && (thirdText != null)) {
					return new StringJassValue(JassStrings.concat(firstText, secondText, thirdText));
				}
			}
			final JassValue left = joinedText(first, second);
			return left == GIVEN_UP ? GIVEN_UP : joinedText(left, third);
		}

		private static JassValue joinedText(final JassValue left, final JassValue right) {
			if (((left instanceof StringJassValue) && ((right == null) || (right instanceof StringJassValue)))
					|| ((left == null) && (right instanceof StringJassValue))) {
				return ArithmeticSigns.ADD.apply(left == null ? null : ((StringJassValue) left).getValue(),
						right == null ? null : ((StringJassValue) right).getValue());
			}
			return GIVEN_UP;
		}

		@Override
		long number(final JassThread thread) {
			final long leftNumber = this.text ? NO_NUMBER : this.left.number(thread);
			if (leftNumber == NO_NUMBER) {
				return NO_NUMBER;
			}
			final long rightNumber = this.right.number(thread);
			if (rightNumber == NO_NUMBER) {
				return NO_NUMBER;
			}
			if (isInteger(leftNumber) && isInteger(rightNumber)) {
				return ofIntegers((int) leftNumber, (int) rightNumber);
			}
			return ofReals(asReal(leftNumber), asReal(rightNumber));
		}

		@Override
		boolean isOther() {
			return this.text;
		}

		private long ofIntegers(final int leftValue, final int rightValue) {
			switch (this.sign) {
			case ADD:
				return ofInteger(leftValue + rightValue);
			case SUBTRACT:
				return ofInteger(leftValue - rightValue);
			case MULTIPLY:
				return ofInteger(leftValue * rightValue);
			default:
				return rightValue == 0 ? NO_NUMBER : ofInteger(leftValue / rightValue);
			}
		}

		private long ofReals(final double leftValue, final double rightValue) {
			switch (this.sign) {
			case ADD:
				return ofReal(JassNumbers.add(leftValue, rightValue));
			case SUBTRACT:
				return ofReal(JassNumbers.subtract(leftValue, rightValue));
			case MULTIPLY:
				return ofReal(JassNumbers.multiply(leftValue, rightValue));
			default:
				return rightValue == 0 ? NO_NUMBER : ofReal(JassNumbers.divide(leftValue, rightValue));
			}
		}

		private static double asReal(final long number) {
			return isInteger(number) ? JassNumbers.fromInt((int) number) : Double.longBitsToDouble(number);
		}
	}

	static final class Compared extends JoinedValue {
		private final JoinedValue left;
		private final JoinedValue right;
		private final ArithmeticSigns sign;
		private final boolean numbers;

		Compared(final JoinedValue left, final JoinedValue right, final ArithmeticSigns sign) {
			this.left = left;
			this.right = right;
			this.sign = sign;
			this.numbers = !left.isOther() && !right.isOther();
		}

		@Override
		JassValue get(final JassThread thread) {
			return booleanOf(test(thread));
		}

		@Override
		int test(final JassThread thread) {
			if (this.numbers) {
				final long leftNumber = this.left.number(thread);
				if (leftNumber != NO_NUMBER) {
					final long rightNumber = this.right.number(thread);
					return rightNumber == NO_NUMBER ? NO_TEST : testNumbers(leftNumber, rightNumber);
				}
			}
			if ((this.sign == ArithmeticSigns.EQUALS) || (this.sign == ArithmeticSigns.NOT_EQUALS)) {
				return testOthers(this.left.get(thread), this.right.get(thread));
			}
			return NO_TEST;
		}

		@Override
		boolean isOther() {
			return true;
		}

		private int testNumbers(final long leftNumber, final long rightNumber) {
			if (isInteger(leftNumber) && isInteger(rightNumber)) {
				return testIntegers((int) leftNumber, (int) rightNumber);
			}
			// The original's own way of converting an integer matters for == alone; the others compare its exact value.
			if (this.sign == ArithmeticSigns.EQUALS) {
				return flag(JassNumbers.equal(Calculated.asReal(leftNumber), Calculated.asReal(rightNumber)));
			}
			return testReals(isInteger(leftNumber) ? (int) leftNumber : Double.longBitsToDouble(leftNumber),
					isInteger(rightNumber) ? (int) rightNumber : Double.longBitsToDouble(rightNumber));
		}

		private int testIntegers(final int leftValue, final int rightValue) {
			switch (this.sign) {
			case EQUALS:
				return flag(leftValue == rightValue);
			case NOT_EQUALS:
				return flag(leftValue != rightValue);
			case LESS:
				return flag(leftValue < rightValue);
			case LESS_OR_EQUALS:
				return flag(leftValue <= rightValue);
			case GREATER:
				return flag(leftValue > rightValue);
			default:
				return flag(leftValue >= rightValue);
			}
		}

		private int testReals(final double leftValue, final double rightValue) {
			switch (this.sign) {
			case NOT_EQUALS:
				return flag(leftValue != rightValue);
			case LESS:
				return flag(leftValue < rightValue);
			case LESS_OR_EQUALS:
				return flag(leftValue <= rightValue);
			case GREATER:
				return flag(leftValue > rightValue);
			default:
				return flag(leftValue >= rightValue);
			}
		}

		private int testOthers(final JassValue leftValue, final JassValue rightValue) {
			final JassValue result;
			if ((leftValue instanceof HandleJassValue) && ((HandleJassValue) leftValue).getType().isNullable()
					&& ((rightValue == null) || (rightValue instanceof HandleJassValue))) {
				result = this.sign.apply((HandleJassValue) leftValue, rightValue == null
						? ((HandleJassValue) leftValue).getType().getNullValue() : (HandleJassValue) rightValue);
			}
			else if ((leftValue instanceof StringJassValue) && (rightValue instanceof StringJassValue)) {
				result = this.sign.apply(((StringJassValue) leftValue).getValue(),
						((StringJassValue) rightValue).getValue());
			}
			else if ((leftValue instanceof BooleanJassValue) && (rightValue instanceof BooleanJassValue)) {
				result = this.sign.apply((BooleanJassValue) leftValue, (BooleanJassValue) rightValue);
			}
			else if ((leftValue instanceof StringJassValue) && (rightValue == null)) {
				result = this.sign.apply(((StringJassValue) leftValue).getValue(), (String) null);
			}
			else {
				return NO_TEST;
			}
			return flag(((BooleanJassValue) result).getValue());
		}
	}

	private static int flag(final boolean value) {
		return value ? 1 : 0;
	}

	private static JassValue booleanOf(final int flag) {
		return flag == NO_TEST ? GIVEN_UP : BooleanJassValue.of(flag == 1);
	}
}

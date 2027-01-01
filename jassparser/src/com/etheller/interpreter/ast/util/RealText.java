package com.etheller.interpreter.ast.util;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * The shortest text that reads back as the number, in the form of Double.toString and Float.toString. Those two do not
 * give the same digits in every version of Java nor on every Android, and a script can read, hash and compare the text.
 */
public final class RealText {
	private static final int DIGITS_OF_DOUBLE = 17;
	private static final int DIGITS_OF_FLOAT = 9;
	private static final int PLAIN_LIMIT = 10_000_000;

	private RealText() {
	}

	public static String of(final double value) {
		return text(value, false);
	}

	public static String of(final float value) {
		return text(value, true);
	}

	private static String text(final double value, final boolean isFloat) {
		if (Double.isNaN(value)) {
			return "NaN";
		}
		if (Double.isInfinite(value)) {
			return value < 0 ? "-Infinity" : "Infinity";
		}
		final String sign = (value < 0) || ((value == 0) && ((1 / value) < 0)) ? "-" : "";
		final double size = Math.abs(value);
		if ((size < PLAIN_LIMIT) && (size == (int) size)) {
			return sign + (int) size + ".0";
		}
		return sign + written(shortest(size, isFloat));
	}

	/** At least two digits, as the texts always have; any number of digits that is enough makes each larger one enough. */
	private static BigDecimal shortest(final double size, final boolean isFloat) {
		final BigDecimal exact = new BigDecimal(size);
		int low = 2;
		int high = isFloat ? DIGITS_OF_FLOAT : DIGITS_OF_DOUBLE;
		while (low < high) {
			final int middle = (low + high) >>> 1;
			if (withDigits(exact, middle, size, isFloat) != null) {
				high = middle;
			}
			else {
				low = middle + 1;
			}
		}
		return withDigits(exact, low, size, isFloat);
	}

	private static BigDecimal withDigits(final BigDecimal exact, final int digits, final double size,
			final boolean isFloat) {
		final BigDecimal nearest = exact.round(new MathContext(digits, RoundingMode.HALF_EVEN));
		if (readsBack(nearest, size, isFloat)) {
			return nearest;
		}
		// The numbers below a power of two are twice as close as those above, so the farther text may still read back.
		final BigDecimal above = exact.round(new MathContext(digits, RoundingMode.CEILING));
		return readsBack(above, size, isFloat) ? above : null;
	}

	private static boolean readsBack(final BigDecimal text, final double size, final boolean isFloat) {
		final String digits = text.toString();
		return isFloat ? Float.parseFloat(digits) == (float) size : Double.parseDouble(digits) == size;
	}

	private static String written(final BigDecimal number) {
		final BigDecimal stripped = number.stripTrailingZeros();
		final String digits = stripped.unscaledValue().toString();
		final int exponent = digits.length() - 1 - stripped.scale();
		final StringBuilder text = new StringBuilder();
		if ((exponent >= 0) && (exponent < 7)) {
			text.append(digits);
			while (text.length() < (exponent + 2)) {
				text.append('0');
			}
			return text.insert(exponent + 1, '.').toString();
		}
		if ((exponent < 0) && (exponent >= -3)) {
			text.append("0.");
			for (int i = exponent + 1; i < 0; i++) {
				text.append('0');
			}
			return text.append(digits).toString();
		}
		text.append(digits.charAt(0)).append('.').append(digits.length() > 1 ? digits.substring(1) : "0");
		return text.append('E').append(exponent).toString();
	}
}

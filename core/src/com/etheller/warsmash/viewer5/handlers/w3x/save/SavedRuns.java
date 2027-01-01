package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.EOFException;
import java.io.IOException;
import java.lang.reflect.Array;
import java.util.Arrays;

/**
 * A large array of a save whose values stay the same over long ways, as those a map has for each of its cells: how often
 * a value comes, seven bits a byte, and the value.
 */
final class SavedRuns {
	/** Runs that take more than this part of the array are not worth reading them. */
	private static final int LEAST_GAIN = 4;
	private static final int LONGEST_RUN_BYTES = 5 + 4;

	private byte[] bytes = new byte[1 << 12];
	private int size;

	private SavedRuns() {
	}

	/** The bytes of a value, 0 for an array that is not kept in runs. */
	static int widthOf(final Class<?> component) {
		return component == byte.class ? 1 : component == short.class ? 2
				: (component == int.class) || (component == float.class) ? 4 : 0;
	}

	/** @return the runs of the array, or null when they are not much shorter than it */
	static byte[] of(final Object array) {
		final int width = widthOf(array.getClass().getComponentType());
		final int length = Array.getLength(array);
		if (width == 0) {
			return null;
		}
		final long most = ((long) length * width) / LEAST_GAIN;
		final SavedRuns runs = new SavedRuns();
		for (int from = 0; from < length;) {
			final int value = value(array, width, from);
			final int to = endOfRun(array, width, from + 1, length, value);
			runs.add(to - from, value, width);
			if (runs.size > most) {
				return null;
			}
			from = to;
		}
		return Arrays.copyOf(runs.bytes, runs.size);
	}

	private static int value(final Object array, final int width, final int at) {
		return width == 1 ? ((byte[]) array)[at] : width == 2 ? ((short[]) array)[at]
				: array instanceof int[] ? ((int[]) array)[at] : Float.floatToIntBits(((float[]) array)[at]);
	}

	private static int endOfRun(final Object array, final int width, final int from, final int length,
			final int value) {
		int at = from;
		if (width == 1) {
			final byte[] values = (byte[]) array;
			while ((at < length) && (values[at] == value)) {
				at++;
			}
		}
		else if (width == 2) {
			final short[] values = (short[]) array;
			while ((at < length) && (values[at] == value)) {
				at++;
			}
		}
		else {
			while ((at < length) && (value(array, width, at) == value)) {
				at++;
			}
		}
		return at;
	}

	private void add(final int count, final int value, final int width) {
		if ((this.size + LONGEST_RUN_BYTES) > this.bytes.length) {
			this.bytes = Arrays.copyOf(this.bytes, this.bytes.length << 1);
		}
		int left = count;
		while (left > 127) {
			this.bytes[this.size++] = (byte) (left | 128);
			left >>>= 7;
		}
		this.bytes[this.size++] = (byte) left;
		for (int shift = (width - 1) << 3; shift >= 0; shift -= 8) {
			this.bytes[this.size++] = (byte) (value >> shift);
		}
	}

	/** Fails for runs that are not those of an array of this length, before it is made. */
	static Object toArray(final byte[] runs, final Class<?> component, final int length) throws IOException {
		final int width = widthOf(component);
		if (width == 0) {
			throw new IOException("Damaged save: runs of " + component);
		}
		try {
			long values = 0;
			for (int at = 0; at < runs.length; at += width) {
				values += count(runs, at);
				at = afterCount(runs, at);
			}
			if (values != length) {
				throw new IOException("Damaged save: runs of " + values + " values for " + length);
			}
			final Object array = Array.newInstance(component, length);
			int to = 0;
			for (int at = 0; at < runs.length; at += width) {
				final int from = to;
				to += count(runs, at);
				at = afterCount(runs, at);
				int value = runs[at];
				for (int i = 1; i < width; i++) {
					value = (value << 8) | (runs[at + i] & 0xFF);
				}
				if (width == 1) {
					Arrays.fill((byte[]) array, from, to, (byte) value);
				}
				else if (width == 2) {
					Arrays.fill((short[]) array, from, to, (short) value);
				}
				else if (component == int.class) {
					Arrays.fill((int[]) array, from, to, value);
				}
				else {
					Arrays.fill((float[]) array, from, to, Float.intBitsToFloat(value));
				}
			}
			return array;
		}
		catch (final ArrayIndexOutOfBoundsException e) {
			throw new EOFException("Damaged save: runs that break off");
		}
	}

	private static int count(final byte[] runs, final int from) throws IOException {
		long count = 0;
		int at = from;
		int shift = 0;
		while (runs[at] < 0) {
			count |= (long) (runs[at++] & 127) << shift;
			shift += 7;
			if (shift > 28) {
				throw new IOException("Damaged save: a run without an end");
			}
		}
		count |= (long) runs[at] << shift;
		if ((count < 1) || (count > Integer.MAX_VALUE)) {
			throw new IOException("Damaged save: a run of " + count);
		}
		return (int) count;
	}

	private static int afterCount(final byte[] runs, final int from) {
		int at = from;
		while (runs[at] < 0) {
			at++;
		}
		return at + 1;
	}
}

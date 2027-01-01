package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** The large arrays of a save come back as they were, however their values lie. */
class SavedRunsTest {
	@Test
	void whatIsPutInRunsComesBack() throws IOException {
		final Random random = new Random(7);
		for (int i = 0; i < 200; i++) {
			final int length = 1 + random.nextInt(40000);
			final int longest = 100 + random.nextInt(5000);
			final byte[] bytes = new byte[length];
			final short[] shorts = new short[length];
			final int[] ints = new int[length];
			final float[] floats = new float[length];
			for (int from = 0; from < length;) {
				final int to = Math.min(length, from + 64 + random.nextInt(longest));
				final int value = random.nextInt();
				Arrays.fill(bytes, from, to, (byte) value);
				Arrays.fill(shorts, from, to, (short) value);
				Arrays.fill(ints, from, to, value);
				Arrays.fill(floats, from, to, random.nextInt(9) == 0 ? -0.0f : random.nextFloat() - 0.5f);
				from = to;
			}
			if (length > 200) {
				assertTrue(SavedRuns.of(bytes).length < (length / 4));
				assertArrayEquals(bytes, (byte[]) SavedRuns.toArray(SavedRuns.of(bytes), byte.class, length));
				assertArrayEquals(shorts, (short[]) SavedRuns.toArray(SavedRuns.of(shorts), short.class, length));
				assertArrayEquals(ints, (int[]) SavedRuns.toArray(SavedRuns.of(ints), int.class, length));
				assertArrayEquals(floats, (float[]) SavedRuns.toArray(SavedRuns.of(floats), float.class, length));
			}
		}
	}

	@Test
	void valuesThatChangeAllTheTimeAreNotPutInRuns() {
		final short[] values = new short[20000];
		for (int i = 0; i < values.length; i++) {
			values[i] = (short) (i / 3);
		}
		assertNull(SavedRuns.of(values));
		assertNull(SavedRuns.of(new long[20000]));
	}

	@Test
	void damagedRunsAreRefused() {
		final byte[] runs = SavedRuns.of(new int[20000]);
		assertThrows(IOException.class, () -> SavedRuns.toArray(runs, int.class, 20001));
		assertThrows(IOException.class, () -> SavedRuns.toArray(Arrays.copyOf(runs, runs.length - 1), int.class, 20000));
		assertThrows(IOException.class, () -> SavedRuns.toArray(new byte[] { -1, -1, -1, -1, -1, -1 }, byte.class, 1 << 26));
		assertThrows(IOException.class, () -> SavedRuns.toArray(new byte[] { 0, 1 }, byte.class, 0));
		assertThrows(IOException.class, () -> SavedRuns.toArray(runs, long.class, 20000));
	}
}

package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/** Timelines that play the same run of keys share one copy of it. */
class KeyStoreTest {
	@Test
	void aRunIsCopiedOnceAndRunsOfOneStartAreToldApart() {
		final KeyStore store = new KeyStore();
		final int frames = store.put(new int[] { 1, 2, 3, 4 });
		final int values = store.put(new float[] { 5, 6, 7 });
		store.seal();
		final int[][] runs = new int[5][];
		for (int count = 0; count <= 4; count++) {
			runs[count] = store.heapInts(frames, count);
		}
		assertArrayEquals(new int[] { 1, 2, 3 }, runs[3]);
		assertArrayEquals(new int[] { 1, 2, 3, 4 }, runs[4]);
		for (int count = 0; count <= 4; count++) {
			assertSame(runs[count], store.heapInts(frames, count));
		}
		final float[] floats = store.heapFloats(values, 3);
		assertArrayEquals(new float[] { 5, 6, 7 }, floats);
		assertSame(floats, store.heapFloats(values, 3));
	}
}

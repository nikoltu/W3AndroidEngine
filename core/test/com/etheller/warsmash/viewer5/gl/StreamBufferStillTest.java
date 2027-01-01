package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.NoDrawing;

/** Writes that say nothing new are left out, and what is drawn from a buffer is always what was written last. */
class StreamBufferStillTest {
	private final Map<Integer, byte[]> held = new HashMap<>();
	private final Map<Integer, Integer> usedIn = new HashMap<>();
	private int bound;
	private int names;
	private int frame;
	private int uploads;

	private final StreamBuffer stream = new StreamBuffer(new NoDrawing() {
		@Override
		public int glGenBuffer() {
			return ++StreamBufferStillTest.this.names;
		}

		@Override
		public void glBindBuffer(final int target, final int buffer) {
			StreamBufferStillTest.this.bound = buffer;
		}

		@Override
		public void glDeleteBuffer(final int buffer) {
			StreamBufferStillTest.this.held.remove(buffer);
		}

		@Override
		public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
			final Integer last = StreamBufferStillTest.this.usedIn.get(StreamBufferStillTest.this.bound);
			assertTrue((last == null) || ((StreamBufferStillTest.this.frame - last) >= 3),
					"written while a frame may still be drawn from it");
			final byte[] bytes = new byte[size];
			((ByteBuffer) data).duplicate().get(bytes);
			StreamBufferStillTest.this.held.put(StreamBufferStillTest.this.bound, bytes);
			StreamBufferStillTest.this.uploads++;
		}
	});

	private void write(final byte[] what) {
		final ByteBuffer data = ByteBuffer.allocateDirect(what.length + 8);
		data.put(what);
		final int buffer = this.stream.write(data, what.length, this.frame);
		assertEquals(buffer, this.bound);
		assertArrayEquals(what, this.held.get(buffer));
		this.usedIn.put(buffer, this.frame);
	}

	@Test
	void whatStandsStillIsSentOnce() {
		this.stream.setStill(true);
		for (this.frame = 1; this.frame <= 20; this.frame++) {
			write(new byte[] { 1, 2, 3 });
			write(new byte[] { 4, 5 });
		}
		assertEquals(2, this.uploads);
		this.stream.setStill(false);
		write(new byte[] { 1, 2, 3 });
		assertEquals(3, this.uploads);
	}

	@Test
	void everyDrawFindsItsOwnWriteWhateverChanges() {
		final Random random = new Random(5);
		final byte[][] now = new byte[6][];
		for (int i = 0; i < now.length; i++) {
			now[i] = new byte[1 + random.nextInt(300_000)];
		}
		for (this.frame = 1; this.frame <= 1500; this.frame += random.nextInt(30) == 0 ? 1 + random.nextInt(4) : 1) {
			if (random.nextInt(40) == 0) {
				this.stream.setStill(random.nextInt(4) != 0);
			}
			if (random.nextInt(3) == 0) {
				final int changed = random.nextInt(now.length);
				now[changed] = random.nextBoolean() ? now[changed].clone()
						: new byte[1 + random.nextInt(random.nextInt(5) == 0 ? 300_000 : 2000)];
				now[changed][random.nextInt(now[changed].length)]++;
			}
			for (int i = random.nextInt(8) == 0 ? random.nextInt(now.length) : 0; i < now.length; i++) {
				write(now[i]);
			}
		}
		assertTrue(this.uploads < 6000, this.uploads + " uploads");
	}
}

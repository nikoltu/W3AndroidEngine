package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/**
 * Vertex buffers written many times a frame, such as the particles of every model drawn. Each write gets its own
 * buffer, reused only some frames later when the GPU is done with it, so the driver neither gives it fresh storage
 * nor waits for draws still reading it. While the game stands still, a write equal to that of the frame before is left
 * out and its buffer used again.
 */
public final class StreamBuffer {
	private static final int FRAMES = 3;

	private final GL30 gl;
	private final int[][] buffers = new int[FRAMES][0];
	private final int[][] capacities = new int[FRAMES][0];
	private int frame = -1;
	private int slot;
	private int used;
	private int current;
	/** Less than this in the buffers of a frame is not worth letting go of. */
	private static final int SMALL = 1 << 17;
	private final RecentPeak recent = new RecentPeak();
	private int written;
	/** How many of the frames to come make their buffers anew. */
	private int renewed;
	private boolean still;
	/** While the game stands still: what the writes of the last frame held, and the slot their buffers are in. */
	private byte[][] sent = new byte[0][];
	private int[] sentBytes = new int[0];
	private int sentCount;
	private int sentSlot;
	private byte[] scratch = new byte[0];

	public StreamBuffer(final GL30 gl) {
		this.gl = gl;
	}

	/** Whether the frames to come are likely to be like the last. Otherwise the writes are not kept for a comparison. */
	public void setStill(final boolean still) {
		if (this.still != still) {
			this.still = still;
			this.sent = new byte[0][];
			this.sentBytes = new int[0];
			this.sentCount = 0;
			this.scratch = new byte[0];
		}
	}

	/**
	 * Writes the first bytes of the data into a buffer of its own and leaves it bound.
	 *
	 * @return the buffer
	 */
	public int write(final ByteBuffer data, final int bytes, final int frame) {
		final GL30 gl = this.gl;
		if (frame != this.frame) {
			this.frame = frame;
			this.sentCount = Math.min(this.used, this.sentBytes.length);
			this.sentSlot = this.slot;
			this.slot = Math.floorMod(frame, FRAMES);
			this.used = 0;
			letGoOfPeak();
		}
		int[] buffers = this.buffers[this.slot];
		int[] capacities = this.capacities[this.slot];
		if (this.used == buffers.length) {
			final int size = Math.max(16, buffers.length * 2);
			buffers = this.buffers[this.slot] = Arrays.copyOf(buffers, size);
			capacities = this.capacities[this.slot] = Arrays.copyOf(capacities, size);
			for (int i = this.used; i < size; i++) {
				buffers[i] = gl.glGenBuffer();
			}
		}
		final int index = this.used++;
		this.written += bytes;
		if (this.still && wasSentBefore(data, bytes, index)) {
			// the buffer goes along to this frame's, so that it is as long unused as the others when written again
			final int[] before = this.buffers[this.sentSlot];
			final int[] capacitiesBefore = this.capacities[this.sentSlot];
			final int buffer = before[index];
			before[index] = buffers[index];
			buffers[index] = buffer;
			final int capacity = capacitiesBefore[index];
			capacitiesBefore[index] = capacities[index];
			capacities[index] = capacity;
			this.current = buffer;
			DrawState.bindArrayBuffer(gl, buffer);
			return buffer;
		}
		this.current = buffers[index];
		DrawState.bindArrayBuffer(gl, this.current);
		data.position(0);
		data.limit(bytes);
		if (bytes > capacities[index]) {
			capacities[index] = Math.max(bytes, capacities[index] * 2);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, capacities[index], null, GL20.GL_DYNAMIC_DRAW);
		}
		gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, bytes, data);
		data.clear();
		return this.current;
	}

	/** Whether the same write of the last frame held the same; what this one holds is kept for the next. */
	private boolean wasSentBefore(final ByteBuffer data, final int bytes, final int index) {
		if (this.scratch.length < bytes) {
			this.scratch = new byte[bytes];
		}
		data.clear();
		data.get(this.scratch, 0, bytes);
		data.clear();
		if (index >= this.sent.length) {
			this.sent = Arrays.copyOf(this.sent, index + 1);
			this.sentBytes = Arrays.copyOf(this.sentBytes, index + 1);
		}
		final byte[] last = this.sent[index];
		boolean same = (index < this.sentCount) && (this.sentSlot != this.slot) && (last != null)
				&& (this.sentBytes[index] == bytes) && (index < this.buffers[this.sentSlot].length);
		for (int i = 0; same && (i < bytes); i++) {
			same = last[i] == this.scratch[i];
		}
		if (!same) {
			this.sent[index] = this.scratch;
			this.sentBytes[index] = bytes;
			this.scratch = last == null ? new byte[bytes] : last;
		}
		return same;
	}

	/** The buffers of a frame that is over: those of a peak are deleted, each frame's when its turn comes. */
	private void letGoOfPeak() {
		int held = 0;
		for (final int capacity : this.capacities[this.slot]) {
			held += capacity;
		}
		if (this.recent.frame(this.written, held) >= 0) {
			this.renewed = FRAMES;
		}
		this.written = 0;
		if (this.renewed == 0) {
			return;
		}
		this.renewed--;
		if (held > SMALL) {
			delete(this.buffers[this.slot]);
			this.buffers[this.slot] = new int[0];
			this.capacities[this.slot] = new int[0];
			// the name may be given to another buffer, which is not bound then
			DrawState.forgetGeometry();
		}
	}

	public void bind() {
		DrawState.bindArrayBuffer(this.gl, this.current);
	}

	public void dispose() {
		for (final int[] buffers : this.buffers) {
			delete(buffers);
		}
	}

	private void delete(final int[] buffers) {
		for (final int buffer : buffers) {
			this.gl.glDeleteBuffer(buffer);
		}
	}
}

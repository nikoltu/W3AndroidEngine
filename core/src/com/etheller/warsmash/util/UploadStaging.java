package com.etheller.warsmash.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The buffer that texture uploads copy pixels or blocks held in arrays into, since the GL calls take direct buffers.
 * One buffer is kept and reused; a buffer for each upload was garbage of the texture's size, and on Android direct
 * buffers are arrays in the Java heap, so loading a map collected its textures' sizes several times over. Only the GL
 * thread uses it.
 */
public final class UploadStaging {
	/** Uploads up to this size reuse the kept buffer; a bigger one gets a block of its own, freed after the upload. */
	private static final int KEPT_BYTES = 4 << 20;

	private static OffHeapBlock kept;
	private static OffHeapBlock oversized;
	private static boolean used;

	private UploadStaging() {
	}

	/**
	 * The bytes in a direct buffer from position 0, valid until {@link #done()}; keep calls of it and the upload
	 * together.
	 */
	public static ByteBuffer of(final byte[] data) {
		return of(data, 0, data.length);
	}

	/** The same for a part of an array. */
	public static ByteBuffer of(final byte[] data, final int offset, final int length) {
		final OffHeapBlock block;
		if (length > KEPT_BYTES) {
			done();
			oversized = OffHeapBlock.allocate(length);
			block = oversized;
		}
		else {
			if (kept == null) {
				kept = OffHeapBlock.allocate(KEPT_BYTES);
			}
			block = kept;
			used = true;
		}
		final ByteBuffer buffer = block.buffer();
		buffer.clear();
		buffer.put(data, offset, length);
		buffer.flip();
		return buffer.order(ByteOrder.nativeOrder());
	}

	/**
	 * To be called every few seconds between two frames: gives the kept buffer back once nothing was uploaded through
	 * it since the last call. A game uploads most of its textures while it loads and hardly any for long times after.
	 */
	public static void releaseIdle() {
		if (!used && (kept != null)) {
			kept.free();
			kept = null;
		}
		used = false;
	}

	/** Lets an upload bigger than the kept buffer give its memory back. */
	public static void done() {
		if (oversized != null) {
			oversized.free();
			oversized = null;
		}
	}
}

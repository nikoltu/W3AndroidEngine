package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Locale;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;

/**
 * What the graphics card spends on each part of a frame, asked with timer queries. Only one of them can run at a time,
 * so the parts follow one another and never overlap; a part drawn in several pieces is their sum. The results are taken
 * up frames later, once they are there, and never waited for.
 */
public final class GpuTimes {
	/** MIXED is models and particles that take turns too often to be told apart (see {@link #isTooMixed}). */
	public enum Part {
		SUN_SHADOWS, POINT_SHADOWS, SKY, GROUND, GRASS, WATER, MODELS, PARTICLES, MIXED, AMBIENT_OCCLUSION, DEPTH_OF_FIELD,
		EDGE_SMOOTHING, UPSCALING, INTERFACE
	}

	static final int TIME_ELAPSED = 0x88BF;
	static final int QUERY_COUNTER_BITS = 0x8864;
	static final int GPU_DISJOINT = 0x8FBB;
	/** The frames that may wait for their results; while so many do, a new one is not measured. */
	static final int FRAMES = 8;
	/** A frame of more pieces is not counted. */
	static final int MOST_PIECES = 1024;

	private static final class Frame {
		private int[] queries = new int[0];
		private Part[] parts = new Part[0];
		private int pieces;
		private boolean spoiled;
	}

	private final Part[] parts = Part.values();
	private int mostTurns = 64;
	private final Frame[] ring = new Frame[FRAMES];
	private int oldest;
	private int waiting;
	private Frame current;
	private Part open;
	private final IntBuffer answer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
	/** The GL the queries belong to; with another one they are gone. */
	private GL30 gl;
	private boolean available;
	private boolean disjointKnown;

	private final long[][] read = new long[FRAMES][this.parts.length];
	private final long[] totals = new long[this.parts.length];
	private final long[] greatest = new long[this.parts.length];
	private long total;
	private long greatestTotal;
	private int frames;
	private int measured;
	private int skipped;
	private int spoiled;

	public GpuTimes() {
		for (int i = 0; i < FRAMES; i++) {
			this.ring[i] = new Frame();
		}
	}

	/** Takes up the results that have arrived, and starts to measure a new frame. */
	public void beginFrame() {
		endFrame();
		if ((this.gl == null) || (this.gl != Gdx.gl30)) {
			start();
		}
		this.frames++;
		if (!this.available) {
			return;
		}
		takeUp();
		if (this.waiting == FRAMES) {
			this.skipped++;
			return;
		}
		this.current = this.ring[(this.oldest + this.waiting) % FRAMES];
		this.current.pieces = 0;
		this.current.spoiled = false;
	}

	/** What is drawn from here on belongs to this part. */
	public void part(final Part part) {
		if ((this.current == null) || (part == this.open)) {
			return;
		}
		close();
		final Frame frame = this.current;
		if (frame.pieces == MOST_PIECES) {
			frame.spoiled = true;
			return;
		}
		if (frame.pieces == frame.queries.length) {
			final int had = frame.queries.length;
			final int size = Math.max(32, had * 2);
			frame.queries = Arrays.copyOf(frame.queries, size);
			frame.parts = Arrays.copyOf(frame.parts, size);
			this.gl.glGenQueries(size - had, frame.queries, had);
		}
		frame.parts[frame.pieces] = part;
		this.gl.glBeginQuery(TIME_ELAPSED, frame.queries[frame.pieces++]);
		this.open = part;
	}

	/** Whether models and particles take so many turns that asking for each would itself cost what is measured. */
	public boolean isTooMixed(final int turns) {
		return turns > this.mostTurns;
	}

	public void endFrame() {
		if (this.current != null) {
			close();
			if (this.current.pieces > 0) {
				this.waiting++;
			}
			this.current = null;
		}
	}

	private void close() {
		if (this.open != null) {
			this.gl.glEndQuery(TIME_ELAPSED);
			this.open = null;
		}
	}

	private void start() {
		for (final Frame frame : this.ring) {
			frame.queries = new int[0];
			frame.parts = new Part[0];
		}
		this.waiting = 0;
		this.gl = Gdx.gl30;
		this.available = (this.gl != null) && supported();
		if (this.available && this.disjointKnown) {
			// what happened before is no concern of the first frame
			disjoint();
		}
	}

	private boolean supported() {
		final GLVersion version = Gdx.graphics.getGLVersion();
		this.disjointKnown = version.getType() == GLVersion.Type.GLES;
		if (!(this.disjointKnown ? Gdx.graphics.supportsExtension("GL_EXT_disjoint_timer_query")
				: version.isVersionEqualToOrHigher(3, 3) || Gdx.graphics.supportsExtension("GL_ARB_timer_query"))) {
			return false;
		}
		this.answer.put(0, 0);
		this.gl.glGetQueryiv(TIME_ELAPSED, QUERY_COUNTER_BITS, this.answer);
		return this.answer.get(0) > 0;
	}

	/** Whether the card's clock was disturbed since this was asked last, so that no time in between is right. */
	private boolean disjoint() {
		this.answer.put(0, 0);
		this.gl.glGetIntegerv(GPU_DISJOINT, this.answer);
		return this.answer.get(0) != 0;
	}

	private void takeUp() {
		int ready = 0;
		while ((ready < this.waiting) && isReady(this.ring[(this.oldest + ready) % FRAMES])) {
			final Frame frame = this.ring[(this.oldest + ready) % FRAMES];
			final long[] nanos = this.read[ready++];
			Arrays.fill(nanos, 0);
			for (int i = 0; i < frame.pieces; i++) {
				this.gl.glGetQueryObjectuiv(frame.queries[i], GL30.GL_QUERY_RESULT, this.answer);
				nanos[frame.parts[i].ordinal()] += this.answer.get(0) & 0xFFFFFFFFL;
			}
		}
		if (ready == 0) {
			return;
		}
		if (this.disjointKnown && disjoint()) {
			spoilWaiting();
		}
		for (int i = 0; i < ready; i++) {
			if (this.ring[(this.oldest + i) % FRAMES].spoiled) {
				this.spoiled++;
			}
			else {
				add(this.read[i]);
			}
		}
		this.oldest = (this.oldest + ready) % FRAMES;
		this.waiting -= ready;
	}

	/** The results come in the order the queries were made, so the last one's is the last. */
	private boolean isReady(final Frame frame) {
		this.answer.put(0, 0);
		this.gl.glGetQueryObjectuiv(frame.queries[frame.pieces - 1], GL30.GL_QUERY_RESULT_AVAILABLE, this.answer);
		return this.answer.get(0) != 0;
	}

	private void add(final long[] nanos) {
		long sum = 0;
		for (int i = 0; i < nanos.length; i++) {
			this.totals[i] += nanos[i];
			this.greatest[i] = Math.max(this.greatest[i], nanos[i]);
			sum += nanos[i];
		}
		this.total += sum;
		this.greatestTotal = Math.max(this.greatestTotal, sum);
		this.measured++;
	}

	private void spoilWaiting() {
		for (int i = 0; i < this.waiting; i++) {
			this.ring[(this.oldest + i) % FRAMES].spoiled = true;
		}
	}

	/** Starts to count anew. */
	public void restart() {
		Arrays.fill(this.totals, 0);
		Arrays.fill(this.greatest, 0);
		this.total = 0;
		this.greatestTotal = 0;
		this.frames = 0;
		this.measured = 0;
		this.skipped = 0;
		this.spoiled = 0;
	}

	/** The same, without the frames drawn so far whose results are still to come. */
	public void restartWithoutWaiting() {
		restart();
		spoilWaiting();
	}

	/** What the measured frames took together. */
	public long getTotalNanos() {
		return this.total;
	}

	public int getMeasured() {
		return this.measured;
	}

	public boolean isAvailable() {
		return this.available;
	}

	public int getFrames() {
		return this.frames;
	}

	/** Appends the counted frames, and the average and greatest milliseconds of each part, as key=value. */
	public void append(final StringBuilder line) {
		line.append("frames=").append(this.frames).append(" measured=").append(this.measured).append(" skipped=")
				.append(this.skipped).append(" spoiled=").append(this.spoiled);
		append(line, "total", this.total, this.greatestTotal);
		for (final Part part : this.parts) {
			append(line, part.name().toLowerCase(Locale.ROOT), this.totals[part.ordinal()],
					this.greatest[part.ordinal()]);
		}
	}

	private void append(final StringBuilder line, final String name, final long sum, final long most) {
		line.append(' ').append(name).append("_avg=");
		if (this.measured > 0) {
			line.append(String.format(Locale.ROOT, "%.3f %s_max=%.3f", sum / 1e6 / this.measured, name, most / 1e6));
		}
		else {
			final String none = this.available ? "none" : "not_available";
			line.append(none).append(' ').append(name).append("_max=").append(none);
		}
	}

	public void dispose() {
		endFrame();
		for (final Frame frame : this.ring) {
			if (frame.queries.length > 0) {
				this.gl.glDeleteQueries(frame.queries.length, frame.queries, 0);
				frame.queries = new int[0];
				frame.parts = new Part[0];
			}
		}
		this.waiting = 0;
		this.gl = null;
	}
}

package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.util.RenderMathUtils;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;

/**
 * The timelines that move the nodes of a model while one of its sequences plays, one after another in the order the
 * nodes are updated: each frame reads all of them for every instance, and gathering them from the objects of the
 * timelines costs more than working out the values. What is read is what {@link Sd#getValue} gives. Never changed once
 * made, so the scene's workers share it.
 */
final class NodeTracks {
	static final int TRANSLATION = 0;
	static final int ROTATION = 1;
	static final int SCALE = 2;
	private static final int KINDS = 3;

	/** A track: how it is read, its number of keys, where its floats are, its interval, and the frames of its keys. */
	private static final int COUNT = 1;
	private static final int FLOATS = 2;
	private static final int START = 3;
	private static final int END = 4;
	private static final int FRAMES = 5;

	private static final int INTERPOLATION = 3;
	private static final int TURNS = 4;
	private static final int GLOBAL = 8;
	private static final int SORTED = 16;
	/** With no more keys than this the first is where the search for the key begins. */
	private static final int FEW_KEYS = 4;
	private static final int SETUP = RenderMathUtils.SLERP_SETUP_SIZE;

	/** Where the track of each kind of each node begins; 0 for one that does not move or that is not kept here. */
	private final int[] tracks;
	private int[] numbers = new int[256];
	private int numberCount = 1;
	private float[] floats = new float[1024];
	private int floatCount;

	NodeTracks(final List<GenericObject> nodes, final int sequence) {
		this.tracks = new int[nodes.size() * KINDS];
		for (int i = 0; i < nodes.size(); i++) {
			final GenericObject node = nodes.get(i);
			add(i, TRANSLATION, node, AnimationMap.KGTR, sequence);
			add(i, ROTATION, node, AnimationMap.KGRT, sequence);
			add(i, SCALE, node, AnimationMap.KGSC, sequence);
		}
		this.numbers = Arrays.copyOf(this.numbers, this.numberCount);
		this.floats = Arrays.copyOf(this.floats, this.floatCount);
	}

	private void add(final int node, final int kind, final GenericObject object, final AnimationMap name,
			final int sequence) {
		final Sd<?> timeline = object.findTimeline(name.getWar3id());
		if ((timeline == null) || !timeline.isVariant(sequence)
				|| !((kind == ROTATION) ? (timeline instanceof QuaternionSd) : (timeline instanceof VectorSd))) {
			return;
		}
		final SdSequence.Run run = timeline.run(sequence, (kind == ROTATION) ? 4 : 3);
		if (run == null) {
			return;
		}
		final int type = timeline.interpolationType;
		final int count = run.frames.length;
		boolean sorted = true;
		for (int i = 1; i < count; i++) {
			sorted &= run.frames[i - 1] <= run.frames[i];
		}
		final int track = this.numberCount;
		this.numberCount += FRAMES + count;
		if (this.numberCount > this.numbers.length) {
			this.numbers = Arrays.copyOf(this.numbers, this.numberCount * 2);
		}
		this.numbers[track] = type | (kind == ROTATION ? TURNS : 0) | (timeline.isGlobal() ? GLOBAL : 0)
				| (sorted ? SORTED : 0);
		this.numbers[track + COUNT] = count;
		this.numbers[track + FLOATS] = this.floatCount;
		this.numbers[track + START] = run.start;
		this.numbers[track + END] = run.end;
		System.arraycopy(run.frames, 0, this.numbers, track + FRAMES, count);
		if (kind == ROTATION) {
			addTurns(run, type, count);
		}
		else {
			addVectors(run, type, count);
		}
		this.tracks[(node * KINDS) + kind] = track;
	}

	private int reserve(final int size) {
		final int at = this.floatCount;
		this.floatCount += size;
		if (this.floatCount > this.floats.length) {
			this.floats = Arrays.copyOf(this.floats, this.floatCount * 2);
		}
		return at;
	}

	/** Of each key the value, and with tangents the one out of it and the one into it. */
	private void addVectors(final SdSequence.Run run, final int type, final int count) {
		final int stride = vectorStride(type);
		int at = reserve(count * stride);
		for (int i = 0; i < count; i++, at += stride) {
			System.arraycopy(run.values, i * 3, this.floats, at, 3);
			if (type > 1) {
				System.arraycopy(run.outTans, i * 3, this.floats, at + 3, 3);
				System.arraycopy(run.inTans, i * 3, this.floats, at + 6, 3);
			}
		}
	}

	/** Of each key the value and the setup of the way to the next, and with tangents the same of these. */
	private void addTurns(final SdSequence.Run run, final int type, final int count) {
		final int stride = turnStride(type);
		int at = reserve(count * stride);
		for (int i = 0; i < count; i++, at += stride) {
			final int next = (i == (count - 1) ? 0 : i + 1) * 4;
			System.arraycopy(run.values, i * 4, this.floats, at, 4);
			if (type > 0) {
				RenderMathUtils.slerpSetup(run.values, i * 4, run.values, next, this.floats, at + 4);
			}
			if (type > 1) {
				System.arraycopy(run.outTans, i * 4, this.floats, at + 4 + (2 * SETUP), 4);
				System.arraycopy(run.inTans, i * 4, this.floats, at + 8 + (2 * SETUP), 4);
				RenderMathUtils.slerpSetup(run.outTans, i * 4, run.inTans, next, this.floats, at + 4 + SETUP);
			}
		}
	}

	private static int vectorStride(final int type) {
		return type > 1 ? 9 : 3;
	}

	private static int turnStride(final int type) {
		return type == 0 ? 4 : type == 1 ? 4 + SETUP : 12 + (2 * SETUP);
	}

	/**
	 * Puts the value of a node's timeline in out; false when it does not move in the sequence or is not kept here, and
	 * has to be asked itself.
	 */
	boolean read(final int node, final int kind, final int sequenceFrame, final int counter, final float[] out) {
		final int track = this.tracks[(node * KINDS) + kind];
		if (track == 0) {
			return false;
		}
		final int[] numbers = this.numbers;
		final float[] floats = this.floats;
		final int how = numbers[track];
		final int type = how & INTERPOLATION;
		final boolean turns = (how & TURNS) != 0;
		final int count = numbers[track + COUNT];
		final int first = numbers[track + FLOATS];
		final int start = numbers[track + START];
		final int end = numbers[track + END];
		final int frame = (how & GLOBAL) == 0 ? sequenceFrame : end == 0 ? 0 : counter % end;
		final int stride = turns ? turnStride(type) : vectorStride(type);
		if (frame < start) {
			copy(floats, first, out, turns);
			return true;
		}
		final int frames = track + FRAMES;
		final int firstFrame = numbers[frames];
		final int lastFrame = numbers[(frames + count) - 1];
		int from;
		int to;
		if ((frame < firstFrame) || (frame >= lastFrame)) {
			from = count - 1;
			to = 0;
		}
		else {
			to = 1;
			if ((count > FEW_KEYS) && ((how & SORTED) != 0)) {
				// keys mostly lie evenly, so the one looked for is near its share of the way
				to = Math.max(1, (int) (((float) (frame - firstFrame) / (lastFrame - firstFrame)) * (count - 1)));
				while ((to > 1) && (numbers[(frames + to) - 1] > frame)) {
					to--;
				}
			}
			while (numbers[frames + to] <= frame) {
				to++;
			}
			from = to - 1;
		}
		final int a = first + (from * stride);
		if (type == 0) {
			copy(floats, a, out, turns);
			return true;
		}
		final int d = first + (to * stride);
		int fromFrame = numbers[frames + from];
		final int toFrame = numbers[frames + to];
		int between = toFrame - fromFrame;
		if (between < 0) {
			between += end - start;
			if (frame < fromFrame) {
				fromFrame = toFrame;
			}
		}
		final float t = between == 0 ? 0 : (frame - fromFrame) / (float) between;
		if (turns) {
			if (type == 1) {
				RenderMathUtils.slerp(out, floats, a, floats, d, t, floats, a + 4);
			}
			else {
				RenderMathUtils.sqlerp(out, floats, a, floats, a + 4 + (2 * SETUP), floats, d + 8 + (2 * SETUP), floats, d,
						t, floats, a + 4);
			}
		}
		else if (type == 1) {
			out[0] = RenderMathUtils.lerp(floats[a], floats[d], t);
			out[1] = RenderMathUtils.lerp(floats[a + 1], floats[d + 1], t);
			out[2] = RenderMathUtils.lerp(floats[a + 2], floats[d + 2], t);
		}
		else if (type == 2) {
			for (int i = 0; i < 3; i++) {
				out[i] = RenderMathUtils.hermite(floats[a + i], floats[a + 3 + i], floats[d + 6 + i], floats[d + i], t);
			}
		}
		else {
			for (int i = 0; i < 3; i++) {
				out[i] = RenderMathUtils.bezier(floats[a + i], floats[a + 3 + i], floats[d + 6 + i], floats[d + i], t);
			}
		}
		return true;
	}

	private static void copy(final float[] floats, final int at, final float[] out, final boolean turns) {
		out[0] = floats[at];
		out[1] = floats[at + 1];
		out[2] = floats[at + 2];
		if (turns) {
			out[3] = floats[at + 3];
		}
	}
}

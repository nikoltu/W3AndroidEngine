package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.Bounds;

/**
 * Which of the models drawn before one may share a place in the world with it. Of two surfaces at the same depth the
 * one drawn last shows (an effect on a unit, ground pictures and platforms laid over each other), so a model is never
 * drawn before one it touches that came before it. Two models touch when the boxes their files give them do, as they
 * stand and are turned: the spheres around the boxes of units that stand side by side always would. The models come
 * sorted by their depth, the farthest first.
 */
final class TouchingModels {
	/** The side of the squares of the ground by which the models near one are found. */
	private static final float SQUARE = 128;
	/** Models that reach farther from their middle are not looked for by squares but all compared. */
	private static final float LARGE = 400;
	/** A model is compared with no more than this many large ones, and taken to touch all that came before those. */
	private static final int MOST_LARGE = 96;
	/** Where no more than this many are at the depth of a model, they are compared without looking for its square. */
	private static final int FEW = 32;
	/** Added to the numbers of the squares, so that they are cut off downwards. */
	private static final float SQUARES_BEFORE = 4096;
	/** The depth buffer tells no smaller distances apart; far away it needs this much. */
	private static final float APART = 1;
	/** A power of two. */
	private static final int LISTS = 1024;
	private static final int NONE = -1;
	private static final int BOX_FLOATS = 9;

	private int count;
	private float[] x = new float[64];
	private float[] y = new float[64];
	private float[] z = new float[64];
	private float[] radius = new float[64];
	private float[] depth = new float[64];
	/** For each model the three ways from the middle of its box to a side. */
	private float[] boxes = new float[64 * BOX_FLOATS];
	/** Half of the upright box around the turned one, and half of the distance kept. */
	private float[] halfX = new float[64];
	private float[] halfY = new float[64];
	private float[] halfZ = new float[64];
	private int[] run = new int[64];
	/** The last run of all models up to this one. */
	private int[] lastRun = new int[64];
	/** The model before it in the list of its square, or before it among the large ones. */
	private int[] before = new int[64];
	/** The last model in each list of squares. */
	private final int[] squares = new int[LISTS];
	private boolean squaresUsed = true;
	private int large;
	/** The farthest that a model found by its square reaches. */
	private float mostReach;
	/** The farthest that a model reaches from its own depth. */
	private float mostDepth;
	private float reach;
	/** The last run with a model that does not say how large it is. */
	private int unknownRun;

	void begin() {
		if (this.squaresUsed) {
			this.squaresUsed = false;
			Arrays.fill(this.squares, NONE);
		}
		this.count = 0;
		this.large = NONE;
		this.mostReach = 0;
		this.mostDepth = 0;
		this.unknownRun = NONE;
	}

	/** Takes up where the model is; {@link #put} must follow. */
	void look(final MdxComplexInstance instance) {
		if (this.count == this.x.length) {
			final int size = this.count * 2;
			this.x = Arrays.copyOf(this.x, size);
			this.y = Arrays.copyOf(this.y, size);
			this.z = Arrays.copyOf(this.z, size);
			this.radius = Arrays.copyOf(this.radius, size);
			this.depth = Arrays.copyOf(this.depth, size);
			this.boxes = Arrays.copyOf(this.boxes, size * BOX_FLOATS);
			this.halfX = Arrays.copyOf(this.halfX, size);
			this.halfY = Arrays.copyOf(this.halfY, size);
			this.halfZ = Arrays.copyOf(this.halfZ, size);
			this.run = Arrays.copyOf(this.run, size);
			this.lastRun = Arrays.copyOf(this.lastRun, size);
			this.before = Arrays.copyOf(this.before, size);
		}
		final int index = this.count;
		final Bounds bounds = instance.model.bounds;
		final float[] at = instance.worldMatrix.val;
		final float offsetX = (at[Matrix4.M00] * bounds.x) + (at[Matrix4.M01] * bounds.y) + (at[Matrix4.M02] * bounds.z);
		final float offsetY = (at[Matrix4.M10] * bounds.x) + (at[Matrix4.M11] * bounds.y) + (at[Matrix4.M12] * bounds.z);
		final float offsetZ = (at[Matrix4.M20] * bounds.x) + (at[Matrix4.M21] * bounds.y) + (at[Matrix4.M22] * bounds.z);
		this.x[index] = at[Matrix4.M03] + offsetX;
		this.y[index] = at[Matrix4.M13] + offsetY;
		this.z[index] = at[Matrix4.M23] + offsetZ;
		final Vector3 scale = instance.worldScale;
		final float size = Math.max(Math.abs(scale.x), Math.max(Math.abs(scale.y), Math.abs(scale.z)));
		this.radius[index] = bounds.around * size;
		this.depth[index] = instance.depth;
		this.reach = this.radius[index]
				+ Math.abs(offsetX) + Math.abs(offsetY) + Math.abs(offsetZ);
		this.mostDepth = Math.max(this.mostDepth, this.reach);
		final float[] boxes = this.boxes;
		final int way = index * BOX_FLOATS;
		final float x0 = boxes[way] = at[Matrix4.M00] * bounds.halfX;
		final float y0 = boxes[way + 1] = at[Matrix4.M10] * bounds.halfX;
		final float z0 = boxes[way + 2] = at[Matrix4.M20] * bounds.halfX;
		final float x1 = boxes[way + 3] = at[Matrix4.M01] * bounds.halfY;
		final float y1 = boxes[way + 4] = at[Matrix4.M11] * bounds.halfY;
		final float z1 = boxes[way + 5] = at[Matrix4.M21] * bounds.halfY;
		final float x2 = boxes[way + 6] = at[Matrix4.M02] * bounds.halfZ;
		final float y2 = boxes[way + 7] = at[Matrix4.M12] * bounds.halfZ;
		final float z2 = boxes[way + 8] = at[Matrix4.M22] * bounds.halfZ;
		this.halfX[index] = Math.abs(x0) + Math.abs(x1) + Math.abs(x2) + (APART / 2);
		this.halfY[index] = Math.abs(y0) + Math.abs(y1) + Math.abs(y2) + (APART / 2);
		this.halfZ[index] = Math.abs(z0) + Math.abs(z1) + Math.abs(z2) + (APART / 2);
	}

	/**
	 * The first run that the model may be put into without being drawn before one that it touches.
	 *
	 * @param earliest     the first run that it could be put into: what was put into those before it makes no difference
	 * @param last         the last run that it could be put into
	 * @param afterTouched whether it must not be in one run with one that it touches either
	 */
	int firstRun(final int earliest, final int last, final boolean afterTouched) {
		final int index = this.count;
		final int step = afterTouched ? 1 : 0;
		final float radius = this.radius[index];
		if (radius <= 0) {
			return index == 0 ? 0 : this.lastRun[index - 1] + step;
		}
		int first = Math.max(earliest, this.unknownRun + step);
		final float farthest = this.depth[index] + this.reach + this.mostDepth + APART;
		if ((radius > LARGE) || (index <= FEW) || (this.depth[index - FEW] > farthest)) {
			// it lies over many squares, or there are few to compare
			for (int i = index - 1; (i >= 0) && (first <= last) && (this.depth[i] <= farthest); i--) {
				if ((this.lastRun[i] + step) <= first) {
					break;
				}
				if (((this.run[i] + step) > first) && touches(i, index)) {
					first = this.run[i] + step;
				}
			}
			return first;
		}
		int looks = 0;
		for (int i = this.large; (i != NONE) && (first <= last) && (this.depth[i] <= farthest); i = this.before[i]) {
			if (++looks > MOST_LARGE) {
				return Math.max(first, this.lastRun[i] + step);
			}
			if (((this.run[i] + step) > first) && touches(i, index)) {
				first = this.run[i] + step;
			}
		}
		final float around = radius + this.mostReach + APART;
		final int toX = square(this.x[index] + around);
		final int toY = square(this.y[index] + around);
		for (int squareY = square(this.y[index] - around); squareY <= toY; squareY++) {
			for (int squareX = square(this.x[index] - around); squareX <= toX; squareX++) {
				for (int i = this.squares[list(squareX, squareY)]; (i != NONE) && (first <= last); i = this.before[i]) {
					if ((this.lastRun[i] + step) <= first) {
						// nor are those before it in a later run
						break;
					}
					if (((this.run[i] + step) > first) && touches(i, index)) {
						first = this.run[i] + step;
					}
				}
			}
		}
		return first;
	}

	private static int square(final float at) {
		return (int) ((at / SQUARE) + SQUARES_BEFORE);
	}

	private static int list(final int squareX, final int squareY) {
		return (squareX + (squareY * 37)) & (LISTS - 1);
	}

	private boolean touches(final int first, final int second) {
		// most are told apart by this already
		final float dx = this.x[first] - this.x[second];
		if (Math.abs(dx) > (this.halfX[first] + this.halfX[second])) {
			return false;
		}
		final float dy = this.y[first] - this.y[second];
		if (Math.abs(dy) > (this.halfY[first] + this.halfY[second])) {
			return false;
		}
		final float dz = this.z[first] - this.z[second];
		if (Math.abs(dz) > (this.halfZ[first] + this.halfZ[second])) {
			return false;
		}
		return !isApart(first, second, first, dx, dy, dz) && !isApart(first, second, second, dx, dy, dz);
	}

	/** Whether the boxes lie apart along one of the three ways of the box of one of them. */
	private boolean isApart(final int first, final int second, final int of, final float dx, final float dy,
			final float dz) {
		final float[] boxes = this.boxes;
		for (int way = of * BOX_FLOATS, end = way + BOX_FLOATS; way < end; way += 3) {
			final float wayX = boxes[way];
			final float wayY = boxes[way + 1];
			final float wayZ = boxes[way + 2];
			final float length = (float) Math.sqrt((wayX * wayX) + (wayY * wayY) + (wayZ * wayZ));
			if (Math.abs((dx * wayX) + (dy * wayY) + (dz * wayZ)) > (along(first, wayX, wayY, wayZ)
					+ along(second, wayX, wayY, wayZ) + (APART * length))) {
				return true;
			}
		}
		return false;
	}

	private float along(final int index, final float wayX, final float wayY, final float wayZ) {
		final float[] boxes = this.boxes;
		final int at = index * BOX_FLOATS;
		return Math.abs((boxes[at] * wayX) + (boxes[at + 1] * wayY) + (boxes[at + 2] * wayZ))
				+ Math.abs((boxes[at + 3] * wayX) + (boxes[at + 4] * wayY) + (boxes[at + 5] * wayZ))
				+ Math.abs((boxes[at + 6] * wayX) + (boxes[at + 7] * wayY) + (boxes[at + 8] * wayZ));
	}

	/** Keeps the run that the model was put into. */
	void put(final int run) {
		final int index = this.count++;
		this.run[index] = run;
		this.lastRun[index] = index == 0 ? run : Math.max(run, this.lastRun[index - 1]);
		final float radius = this.radius[index];
		if (radius <= 0) {
			this.unknownRun = Math.max(this.unknownRun, run);
		}
		else if (radius > LARGE) {
			this.before[index] = this.large;
			this.large = index;
		}
		else {
			this.squaresUsed = true;
			this.mostReach = Math.max(this.mostReach, radius);
			final int list = list(square(this.x[index]), square(this.y[index]));
			this.before[index] = this.squares[list];
			this.squares[list] = index;
		}
	}
}

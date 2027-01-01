package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.Texture;

/**
 * One ribbon of a Reforged effect: a band drawn through a row of points, as wide and in the colour at each of them that
 * the point has.
 * <p>
 * Whoever makes the values of the effect makes a band once with the most points its layer can have alive, gives it to
 * the instance with {@link MdxComplexInstance#addBand}, and before each frame that changes it calls {@link #clear} and
 * then for each living point, the oldest first, {@link #add} or {@link #addFacing}:
 * <ul>
 * <li>the place in the world, not in the space of the model,</li>
 * <li>the whole width there, in units of the world,</li>
 * <li>red, green, blue and alpha, 1 for the texture as it is; more than 1 is allowed,</li>
 * <li>the place in the texture along the band, where 1 is once the texture; it repeats if the texture does. Across the
 * band the texture always lies once,</li>
 * <li>for {@link #setPictures}, when the texture holds several pictures, which of them the band shows from this point to
 * the next; the band lies within that one then, and the texture does not repeat,</li>
 * <li>for {@link #addFacing} the direction that the flat of the band faces from this point to the next, of any length;
 * without it the band turns its flat to the viewer.</li>
 * </ul>
 * Nothing is made anew for this, except that the band grows up to its limit. A point more takes the place of the oldest.
 * One that lies on the point before it is left out, and so is one that is nowhere (not a number). Fewer than two points
 * draw nothing. {@link MdxComplexInstance#removeBand} takes the band away.
 */
public final class RibbonBand {
	public enum Blend {
		/** Adds its colour times its alpha. */
		ADDITIVE,
		/** Covers what is behind it by its alpha. */
		BLEND,
		/** Covers it where the alpha is 0.75 or more, as with the ribbons of model files, and is not there elsewhere. */
		ALPHA_KEY
	}

	/** The floats of a corner: its place, the place in the texture and the colour. */
	static final int CORNER_FLOATS = 9;
	private static final int FIRST_POINTS = 16;
	private static final int VALUES = 13;
	private static final int X = 0;
	private static final int WIDTH = 3;
	private static final int COLOR = 4;
	private static final int ALONG = 8;
	private static final int FACING = 9;
	private static final int PICTURE = 12;
	/** The square of how near two points have to be to be one. */
	private static final float SAME = 1e-6f;
	/** The square of the sine below which a direction counts as the same as another. */
	private static final float PARALLEL = 1e-8f;

	final Texture texture;
	final Blend blend;
	/** Whether the length of the band runs along the height of the texture, and not along its width. */
	final boolean alongHeight;
	final boolean unfogged;
	private final int limit;
	private int columns = 1;
	private int rows = 1;

	private float[] points;
	private int first;
	private int count;

	/** The points that are drawn, and the half width to the side of the band from each to the next. */
	private int[] kept;
	private float[] sides;
	private int keptCount;
	/** What {@link #lay} found: the corners of the triangles, and where the drawing has put them. */
	int corners;
	int firstFloat;

	/**
	 * @param limit       the most points
	 * @param alongHeight whether the length of the band runs along the height of the texture, and not along its width
	 */
	public RibbonBand(final int limit, final Texture texture, final Blend blend, final boolean alongHeight,
			final boolean unfogged) {
		this.limit = Math.max(2, limit);
		this.texture = texture;
		this.blend = blend;
		this.alongHeight = alongHeight;
		this.unfogged = unfogged;
		setRoom(Math.min(FIRST_POINTS, this.limit));
	}

	private void setRoom(final int size) {
		this.points = this.points == null ? new float[size * VALUES] : Arrays.copyOf(this.points, size * VALUES);
		this.kept = new int[size];
		this.sides = new float[size * 3];
	}

	/** Has the texture hold several pictures of the same size, numbered row by row from 0. */
	public void setPictures(final int columns, final int rows) {
		this.columns = Math.max(1, columns);
		this.rows = Math.max(1, rows);
	}

	/** Takes all points away. */
	public void clear() {
		this.first = 0;
		this.count = 0;
	}

	public int size() {
		return this.count;
	}

	/** Adds a point that is younger than those before; the band faces the viewer from here to the next one. */
	public void add(final float x, final float y, final float z, final float width, final float red, final float green,
			final float blue, final float alpha, final float along) {
		addFacing(x, y, z, width, red, green, blue, alpha, along, 0, 0, 0);
	}

	/** The same, with the direction that the band faces. */
	public void addFacing(final float x, final float y, final float z, final float width, final float red,
			final float green, final float blue, final float alpha, final float along, final float facingX,
			final float facingY, final float facingZ) {
		addFacing(x, y, z, width, red, green, blue, alpha, along, facingX, facingY, facingZ, 0);
	}

	/** The same, with the number of the picture from here to the next point, held within those there are. */
	public void addFacing(final float x, final float y, final float z, final float width, final float red,
			final float green, final float blue, final float alpha, final float along, final float facingX,
			final float facingY, final float facingZ, final int picture) {
		if (this.count == this.kept.length) {
			if (this.count < this.limit) {
				setRoom(Math.min(this.count * 2, this.limit));
			}
			else {
				this.first = (this.first + 1) % this.count;
				this.count--;
			}
		}
		final int at = ((this.first + this.count) % this.kept.length) * VALUES;
		this.count++;
		this.points[at + X] = x;
		this.points[at + X + 1] = y;
		this.points[at + X + 2] = z;
		this.points[at + WIDTH] = width;
		this.points[at + COLOR] = red;
		this.points[at + COLOR + 1] = green;
		this.points[at + COLOR + 2] = blue;
		this.points[at + COLOR + 3] = alpha;
		this.points[at + ALONG] = along;
		this.points[at + FACING] = facingX;
		this.points[at + FACING + 1] = facingY;
		this.points[at + FACING + 2] = facingZ;
		this.points[at + PICTURE] = Math.min(Math.max(picture, 0), (this.columns * this.rows) - 1);
	}

	/**
	 * Finds out how the band lies for this viewer.
	 *
	 * @return whether there is something to draw
	 */
	boolean lay(final Vector3 viewer) {
		final float[] points = this.points;
		this.keptCount = 0;
		this.corners = 0;
		int last = -1;
		for (int i = 0; i < this.count; i++) {
			final int at = ((this.first + i) % this.kept.length) * VALUES;
			final float place = points[at] + points[at + 1] + points[at + 2] + points[at + WIDTH];
			if (Float.isNaN(place) || Float.isInfinite(place) || ((last >= 0) && (distance2(last, at) < SAME))) {
				continue;
			}
			this.kept[this.keptCount++] = at;
			last = at;
		}
		if (this.keptCount < 2) {
			return false;
		}
		int unknown = 0;
		for (int i = 0; i < (this.keptCount - 1); i++) {
			if (!findSide(i, viewer)) {
				if ((unknown == i) && (i > 0)) {
					copySide(i - 1, i);
					unknown = i + 1;
				}
				continue;
			}
			// seen from its end the band has no side of its own there: it goes on with the next one
			for (; unknown < i; unknown++) {
				copySide(i, unknown);
			}
			unknown = i + 1;
		}
		if (unknown == 0) {
			return false;
		}
		this.corners = (this.keptCount - 1) * 6;
		for (int i = 1; i < (this.keptCount - 1); i++) {
			if (isSharp(i)) {
				this.corners += 3;
			}
		}
		return true;
	}

	private float distance2(final int a, final int b) {
		final float x = this.points[a] - this.points[b];
		final float y = this.points[a + 1] - this.points[b + 1];
		final float z = this.points[a + 2] - this.points[b + 2];
		return (x * x) + (y * y) + (z * z);
	}

	/** Finds the side of the band from the point to the next one: across its way, and flat to what it faces. */
	private boolean findSide(final int i, final Vector3 viewer) {
		final float[] points = this.points;
		final int from = this.kept[i];
		final int to = this.kept[i + 1];
		final float wayX = points[to] - points[from];
		final float wayY = points[to + 1] - points[from + 1];
		final float wayZ = points[to + 2] - points[from + 2];
		float faceX = points[from + FACING];
		float faceY = points[from + FACING + 1];
		float faceZ = points[from + FACING + 2];
		if ((faceX == 0) && (faceY == 0) && (faceZ == 0)) {
			faceX = viewer.x - points[from];
			faceY = viewer.y - points[from + 1];
			faceZ = viewer.z - points[from + 2];
		}
		final float x = (wayY * faceZ) - (wayZ * faceY);
		final float y = (wayZ * faceX) - (wayX * faceZ);
		final float z = (wayX * faceY) - (wayY * faceX);
		final float length2 = (x * x) + (y * y) + (z * z);
		final float most = ((wayX * wayX) + (wayY * wayY) + (wayZ * wayZ))
				* ((faceX * faceX) + (faceY * faceY) + (faceZ * faceZ));
		if (!(length2 > (most * PARALLEL))) {
			return false;
		}
		final float scale = 1f / (float) Math.sqrt(length2);
		this.sides[i * 3] = x * scale;
		this.sides[(i * 3) + 1] = y * scale;
		this.sides[(i * 3) + 2] = z * scale;
		return true;
	}

	private void copySide(final int from, final int to) {
		System.arraycopy(this.sides, from * 3, this.sides, to * 3, 3);
	}

	/** How far the side of the band turns at the point, as its cosine. */
	private float turn(final int i) {
		final int before = (i - 1) * 3;
		final int after = i * 3;
		return (this.sides[before] * this.sides[after]) + (this.sides[before + 1] * this.sides[after + 1])
				+ (this.sides[before + 2] * this.sides[after + 2]);
	}

	/** Whether both parts of the band end at the point, as a corner they shared would lie far off or nowhere. */
	private boolean isSharp(final int i) {
		return turn(i) < 0;
	}

	/** Writes the corners of the triangles. */
	void stage(final float[] into, final int start) {
		int at = start;
		for (int i = 0; i < (this.keptCount - 1); i++) {
			at = corner(into, at, i, i, 1);
			at = corner(into, at, i, i, -1);
			at = corner(into, at, i + 1, i, 1);
			at = corner(into, at, i + 1, i, 1);
			at = corner(into, at, i, i, -1);
			at = corner(into, at, i + 1, i, -1);
			if ((i > 0) && isSharp(i)) {
				// fills the gap at the outside of the bend
				final int outside = turnsToSide(i) ? -1 : 1;
				at = corner(into, at, i, i, 0);
				at = corner(into, at, i, i - 1, outside);
				at = corner(into, at, i, i, outside);
			}
		}
	}

	private boolean turnsToSide(final int i) {
		final float[] points = this.points;
		final int from = this.kept[i];
		final int to = this.kept[i + 1];
		final int side = (i - 1) * 3;
		return (((points[to] - points[from]) * this.sides[side])
				+ ((points[to + 1] - points[from + 1]) * this.sides[side + 1])
				+ ((points[to + 2] - points[from + 2]) * this.sides[side + 2])) > 0;
	}

	/**
	 * @param part the part of the band the corner belongs to, by its first point
	 * @param hand 1 or -1 for the two edges, 0 for the middle
	 */
	private int corner(final float[] into, final int start, final int point, final int part, final int hand) {
		final float[] points = this.points;
		final int from = this.kept[point];
		final int side = part * 3;
		float x = this.sides[side];
		float y = this.sides[side + 1];
		float z = this.sides[side + 2];
		final boolean bends = (point > 0) && (point < (this.keptCount - 1));
		if (bends && !isSharp(point)) {
			// where the edges of both parts meet
			final int other = (part == point ? point - 1 : point) * 3;
			final float scale = 1f / (1f + turn(point));
			x = (x + this.sides[other]) * scale;
			y = (y + this.sides[other + 1]) * scale;
			z = (z + this.sides[other + 2]) * scale;
		}
		final float half = points[from + WIDTH] * 0.5f * hand;
		int at = start;
		into[at++] = points[from] + (x * half);
		into[at++] = points[from + 1] + (y * half);
		into[at++] = points[from + 2] + (z * half);
		final float across = 0.5f - (0.5f * hand);
		final float along = (this.columns * this.rows) == 1 ? points[from + ALONG] : alongInPicture(from, part);
		float u = this.alongHeight ? across : along;
		float v = this.alongHeight ? along : across;
		if ((this.columns * this.rows) > 1) {
			final int picture = (int) points[this.kept[part] + PICTURE];
			u = ((picture % this.columns) + u) / this.columns;
			v = ((picture / this.columns) + v) / this.rows;
		}
		into[at++] = u;
		into[at++] = v;
		into[at++] = points[from + COLOR];
		into[at++] = points[from + COLOR + 1];
		into[at++] = points[from + COLOR + 2];
		into[at++] = points[from + COLOR + 3];
		return at;
	}

	/** The place along the band within one picture, which another one lies beside: a part goes on to its end at most. */
	private float alongInPicture(final int point, final int part) {
		final float begin = Math.min(this.points[this.kept[part] + ALONG], this.points[this.kept[part + 1] + ALONG]);
		return Math.min(Math.max(this.points[point + ALONG] - (float) Math.floor(begin), 0), 1);
	}
}

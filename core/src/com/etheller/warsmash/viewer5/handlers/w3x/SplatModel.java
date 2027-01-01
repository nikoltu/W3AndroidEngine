package com.etheller.warsmash.viewer5.handlers.w3x;

import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.ViewerTextureRenderable;

/**
 * TODO this is copied from RivSoft stuff.
 * https://github.com/d07RiV/wc3data/blob/3435e9728663825d892693318d0a0bb823dfad8c/src/mdx/viewer/handlers/w3x/splatmodel.js
 *
 * Shouldn't this just be a geomtry shader that takes X/Y/Texture as input and
 * renders a splat, so that we can simply change the X/Y attribute values and
 * move around the unit selection circles without memory allocations? For now I
 * plan to simply port the RivSoft stuff, and come back later.
 */
public class SplatModel implements Comparable<SplatModel> {
	private static final int MAX_VERTICES = 65000;
	/** Corners a batch has room for beyond an eighth of those it has, once marks are added to it. */
	private static final int SPARE_CORNERS = 128;
	/** Taken marks leave holes among the vertices; from this many on, and half of all, they are closed. */
	private static final int MANY_HOLES = 32;
	private static final float NO_ABS_HEIGHT = -257f;
	/** Farther than any ground; past the range of an int every tile is the same one, and counting them never ends. */
	private static final int FARTHEST_TILE = 1 << 24;
	private final ViewerTextureRenderable texture;
	private final List<Batch> batches;
	public final float[] color;
	private final List<float[]> locations;
	private final List<SplatMover> splatInstances;
	private final boolean unshaded;
	private final boolean noDepthTest;
	private final boolean highPriority;
	private final boolean aboveWater;
	private boolean released;
	/** How high above the ground its first mark was laid: batches are drawn from the lowest up, those without any last. */
	private float layer = Float.POSITIVE_INFINITY;
	private int blendSrc = GL20.GL_SRC_ALPHA;
	private int blendDst = GL20.GL_ONE_MINUS_SRC_ALPHA;
	/** The centre offset of splats added since the batches were last built; null when they are up to date. */
	private float[] pendingCenterOffset;
	/** Whether marks were changed since the buffers had them. */
	private boolean stale;
	/** Whether marks were moved whose place among the vertices has not been worked out since. */
	private boolean waiting;
	/** Whether marks come one by one, so that the last batch keeps room for more. */
	private boolean growing;
	private int holes;

	public SplatModel(final GL30 gl, final ViewerTextureRenderable texture, final List<float[]> locations,
			final float[] centerOffset, final List<Consumer<SplatMover>> unitMapping, final boolean unshaded,
			final boolean noDepthTest, final boolean highPriority, final boolean aboveWater) {
		this.texture = texture;
		this.unshaded = unshaded;
		this.noDepthTest = noDepthTest;
		this.highPriority = highPriority;
		this.aboveWater = aboveWater;
		this.batches = new ArrayList<>();
		this.color = new float[] { 1, 1, 1, 1 };

		this.locations = locations;
		if (!locations.isEmpty()) {
			this.layer = locations.get(0)[4];
		}
		if (unitMapping != null) {
			this.splatInstances = new ArrayList<>();
			for (int i = 0; i < unitMapping.size(); i++) {
				this.splatInstances.add(new SplatMover(this));
			}
		}
		else {
			this.splatInstances = null;
		}
		loadBatches(gl, centerOffset);
		if (unitMapping != null) {
			if (this.splatInstances.size() != unitMapping.size()) {
				throw new IllegalStateException();
			}
			for (int i = 0; i < this.splatInstances.size(); i++) {
				unitMapping.get(i).accept(this.splatInstances.get(i));
			}
		}
	}

	public void dispose(final GL30 gl) {
		for (int i = 0, n = this.batches.size(); i < n; i++) {
			final Batch b = this.batches.get(i);
			// Vertices
			gl.glDeleteBuffer(b.vertexBuffer);

			// Faces.
			gl.glDeleteBuffer(b.faceBuffer);
		}
		this.batches.clear();
	}

	/**
	 * Frees the buffers of a batch taken off the ground for good (a selection that ended). A unit can still hold one of
	 * its movers for a while; moving it then does nothing.
	 */
	public void release(final GL30 gl) {
		this.released = true;
		dispose(gl);
	}

	public void compact(final GL30 gl, final float[] centerOffset) {
		// delete all the batches
		dispose(gl);

		loadBatches(gl, centerOffset);
	}

	private void loadBatches(final GL30 gl, final float[] centerOffset) {
		this.stale = false;
		this.holes = 0;
		final FloatArray vertices = new FloatArray();
		final FloatArray uvs = new FloatArray();
		final FloatArray absoluteHeights = new FloatArray();
		final ShortArray indices = new ShortArray();
		final List<SplatMover> batchRenderUnits = new ArrayList<>();
		final int instances = this.locations.size();
		for (int idx = 0; idx < instances; ++idx) {
			final float[] locs = this.locations.get(idx);
			final float x0 = locs[0];
			final float y0 = locs[1];
			final float x1 = locs[2];
			final float y1 = locs[3];
			final float zoffs = locs[4];

			final float centerOffsetX = centerOffset[0];
			final float centerOffsetY = centerOffset[1];
			final int ix0 = (int) Math.floor((x0 - centerOffsetX) / 128.0);
			final int ix1 = (int) Math.ceil((x1 - centerOffsetX) / 128.0);
			final int iy0 = (int) Math.floor((y0 - centerOffsetY) / 128.0);
			final int iy1 = (int) Math.ceil((y1 - centerOffsetY) / 128.0);

			// In doubles, as a script's image can be so large that the counts do not fit an int or a long.
			final double newVerts = (((double) iy1 - iy0) + 1) * (((double) ix1 - ix0) + 1);
			final double maxPossibleVerts = (Math.ceil((y1 - y0) / 128.0) + 2) * (Math.ceil((x1 - x0) / 128.0) + 2);
			final double maxPossibleFaces = (Math.ceil((y1 - y0) / 128.0) + 1) * (Math.ceil((x1 - x0) / 128.0) + 1);

			final double numVertsToCrate = this.splatInstances == null ? newVerts : maxPossibleVerts;
			if ((numVertsToCrate <= MAX_VERTICES) && ((absoluteHeights.size + numVertsToCrate) > MAX_VERTICES)) {
				addBatch(gl, vertices, uvs, absoluteHeights, indices, batchRenderUnits, 0);
				vertices.clear();
				uvs.clear();
				absoluteHeights.clear();
				indices.clear();
				batchRenderUnits.clear();
			}

			final int start = absoluteHeights.size;
			final int firstIndex = indices.size;
			final SplatMover splatMover = (this.splatInstances == null) ? null
					: this.splatInstances.get(idx).reset(start, firstIndex, idx);
			// The movers only upload their height when it changes, so a rebuild keeps the height they have.
			final float absoluteHeight = ((splatMover != null) && splatMover.heightIsAbsolute)
					? splatMover.absoluteHeightValue
					: NO_ABS_HEIGHT;

			if ((numVertsToCrate > MAX_VERTICES) || !isCountable(ix0) || !isCountable(ix1) || !isCountable(iy0)
					|| !isCountable(iy1) || !hasArea(x0, y0, x1, y1)) {
				if (splatMover != null) {
					// it may come back to where it can be drawn
					splatMover.locs = locs;
				}
				continue;
			}

			final int step = (ix1 - ix0) + 1;
			final float uvXScale = x1 - x0;
			final float uvYScale = y1 - y0;
			for (int iy = iy0; iy <= iy1; ++iy) {
				final float y = (iy * 128.0f) + centerOffsetY;
				for (int ix = ix0; ix <= ix1; ++ix) {
					final float x = (ix * 128.0f) + centerOffsetX;
					vertices.add(x, y, zoffs);
					uvs.add((x - x0) / uvXScale, 1.0f - ((y - y0) / uvYScale));
					absoluteHeights.add(absoluteHeight);
				}
			}
			if (splatMover != null) {
				splatMover.uvXScale = uvXScale;
				splatMover.uvYScale = uvYScale;
				splatMover.locs = locs;
				splatMover.ix0 = ix0;
				splatMover.iy0 = iy0;
				splatMover.ix1 = ix1;
				splatMover.iy1 = iy1;

				final float y = (iy1 * 128.0f) + centerOffsetY;
				final float x = (ix1 * 128.0f) + centerOffsetX;
				while ((absoluteHeights.size - start) < maxPossibleVerts) {
					vertices.add(x, y, zoffs);
					uvs.add((x - x0) / uvXScale, 1.0f - ((y - y0) / uvYScale));
					absoluteHeights.add(absoluteHeight);
				}
			}
			for (int i = 0; i < (iy1 - iy0); ++i) {
				for (int j = 0; j < (ix1 - ix0); ++j) {
					final int i0 = start + (i * step) + j;
					addTriangle(indices, i0, i0 + 1, i0 + step);
					addTriangle(indices, i0 + 1, i0 + step + 1, i0 + step);
				}
			}
			if (this.splatInstances != null) {
				batchRenderUnits.add(splatMover);

				while (((indices.size - firstIndex) / 6) < maxPossibleFaces) {
					addTriangle(indices, start, start, start);
					addTriangle(indices, start, start, start);
				}
				splatMover.corners = absoluteHeights.size - start;
				splatMover.faces = indices.size - firstIndex;
			}

		}
		if (indices.size > 0) {
			addBatch(gl, vertices, uvs, absoluteHeights, indices, batchRenderUnits, this.growing
					? Math.min((absoluteHeights.size / 8) + SPARE_CORNERS, MAX_VERTICES - absoluteHeights.size) : 0);
		}
		if (this.splatInstances != null) {
			for (final SplatMover splatMover : this.splatInstances) {
				if (splatMover.hidden) {
					splatMover.hide();
				}
			}
		}
	}

	private static void addTriangle(final ShortArray indices, final int a, final int b, final int c) {
		indices.add(a);
		indices.add(b);
		indices.add(c);
	}

	private static boolean isCountable(final double tile) {
		return Math.abs(tile) <= FARTHEST_TILE;
	}

	/** Of one without, or turned inside out, the picture would be divided by nothing or by a size below it. */
	private static boolean hasArea(final float x0, final float y0, final float x1, final float y1) {
		return (x1 > x0) && (y1 > y0);
	}

	private void addBatch(final GL30 gl, final FloatArray vertices, final FloatArray uvs,
			final FloatArray absoluteHeights, final ShortArray indices, final List<SplatMover> batchRenderUnits,
			final int spareCorners) {
		final int firstUv = vertices.size + (spareCorners * 3);
		final int firstHeight = firstUv + uvs.size + (spareCorners * 2);
		final float[] corners = new float[firstHeight + absoluteHeights.size + spareCorners];
		System.arraycopy(vertices.items, 0, corners, 0, vertices.size);
		System.arraycopy(uvs.items, 0, corners, firstUv, uvs.size);
		System.arraycopy(absoluteHeights.items, 0, corners, firstHeight, absoluteHeights.size);
		// a mark has fewer tiles than corners
		final short[] faces = Arrays.copyOf(indices.items, indices.size + (spareCorners * 6));
		Arrays.fill(faces, indices.size, faces.length, (short) 0);

		final int vertexBuffer = gl.glGenBuffer();
		gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, vertexBuffer);
		gl.glBufferData(GL30.GL_ARRAY_BUFFER, corners.length * 4, RenderMathUtils.wrap(corners), GL30.GL_STATIC_DRAW);

		final int faceBuffer = gl.glGenBuffer();
		gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, faceBuffer);
		gl.glBufferData(GL30.GL_ELEMENT_ARRAY_BUFFER, faces.length * 2, RenderMathUtils.wrapFaces(faces),
				GL30.GL_STATIC_DRAW);

		final boolean moves = !batchRenderUnits.isEmpty();
		final Batch batch = new Batch(firstUv, vertexBuffer, faceBuffer, indices.size, firstHeight,
				new ArrayList<>(batchRenderUnits), moves ? corners : null, moves ? faces : null, absoluteHeights.size);
		this.batches.add(batch);
		for (final SplatMover mover : batchRenderUnits) {
			mover.batch = batch;
		}
	}

	/**
	 * Builds the batches for the splats added since. A hundred splats added in one frame (a script making that many
	 * units) built them a hundred times over, every one a rebuild of all of the splats there are.
	 */
	private boolean rebuildPending() {
		return (this.pendingCenterOffset != null) && !this.released;
	}

	private void flushAdded() {
		final float[] centerOffset = this.pendingCenterOffset;
		if (centerOffset != null) {
			this.pendingCenterOffset = null;
			if (!this.released) {
				compact(Gdx.gl30, centerOffset);
			}
		}
	}

	public boolean prepare(final GL30 gl) {
		return prepare(gl, null);
	}

	/**
	 * Whether the splat has anything to draw; one that is only empty still leaves its depth test, as when drawn.
	 *
	 * @param view what is in view: marks that moved, and neither are in it nor were, wait until they are; null brings
	 *             all of them up to date
	 */
	public boolean prepare(final GL30 gl, final MarkView view) {
		flushAdded();
		if (this.color[3] <= 0) {
			return false;
		}

		if (this.noDepthTest) {
			gl.glDisable(GL20.GL_DEPTH_TEST);
		}
		else {
			gl.glEnable(GL20.GL_DEPTH_TEST);
		}
		if (this.waiting) {
			this.waiting = false;
			for (int i = 0, n = this.batches.size(); i < n; i++) {
				final List<SplatMover> movers = this.batches.get(i).movers;
				for (int j = 0, m = movers.size(); j < m; j++) {
					this.waiting |= movers.get(j).waits(view);
				}
			}
		}
		if (this.stale) {
			this.stale = false;
			for (int i = 0, n = this.batches.size(); i < n; i++) {
				uploadStale(gl, this.batches.get(i));
			}
		}
		return !this.batches.isEmpty() && ((this.texture == null) || !this.texture.isPending());
	}

	/**
	 * The units of a battle move their marks all in one frame. What of them changed goes to the driver as one new
	 * content of the buffer: the draws of the frame before may still read the old one, and a phone waits for them, or
	 * copies all of the buffer, before it changes a part of it.
	 */
	private static void uploadStale(final GL30 gl, final Batch batch) {
		if (batch.cornersStale) {
			batch.cornersStale = false;
			final float[] corners = batch.corners;
			if (scratchFloatBuffer.capacity() < corners.length) {
				scratchFloatBuffer = BufferUtils.newFloatBuffer(corners.length);
			}
			scratchFloatBuffer.clear();
			scratchFloatBuffer.put(corners).flip();
			gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, batch.vertexBuffer);
			gl.glBufferData(GL30.GL_ARRAY_BUFFER, corners.length * 4, scratchFloatBuffer, GL30.GL_STREAM_DRAW);
		}
		if (batch.facesStale) {
			batch.facesStale = false;
			final short[] faces = batch.faces;
			if (scratchShortBuffer.capacity() < faces.length) {
				scratchShortBuffer = BufferUtils.newShortBuffer(faces.length);
			}
			scratchShortBuffer.clear();
			scratchShortBuffer.put(faces).flip();
			gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, batch.faceBuffer);
			gl.glBufferData(GL30.GL_ELEMENT_ARRAY_BUFFER, faces.length * 2, scratchShortBuffer, GL30.GL_STREAM_DRAW);
		}
	}

	/** To be called when {@link #prepare} said that there is something to draw. */
	public void render(final GL30 gl, final ShaderProgram shader) {
		gl.glActiveTexture(GL30.GL_TEXTURE1);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.texture.getGlHandle());
		shader.setUniformi("u_show_lighting", this.unshaded ? 0 : 1);
		shader.setUniformi("u_aboveWater", this.aboveWater ? 1 : 0);
		shader.setUniform4fv("u_color", this.color, 0, 4);
		final boolean ownBlend = (this.blendSrc != GL20.GL_SRC_ALPHA) || (this.blendDst != GL20.GL_ONE_MINUS_SRC_ALPHA);
		shader.setUniformi("u_alphaBlend", ownBlend ? 0 : 1);
		if (ownBlend) {
			gl.glBlendFunc(this.blendSrc, this.blendDst);
		}

		for (int i = 0, n = this.batches.size(); i < n; i++) {
			final Batch b = this.batches.get(i);
			// Vertices
			gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, b.vertexBuffer);
			shader.setVertexAttribute("a_position", 3, GL30.GL_FLOAT, false, 12, 0);
			shader.setVertexAttribute("a_uv", 2, GL30.GL_FLOAT, false, 8, b.firstUv * 4);
			shader.setVertexAttribute("a_absoluteHeight", 1, GL30.GL_FLOAT, false, 4, b.firstHeight * 4);

			// Faces.
			gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, b.faceBuffer);

			// Draw
			PerfStats.draw();
			gl.glDrawElements(GL30.GL_TRIANGLES, b.elements, GL30.GL_UNSIGNED_SHORT, 0);
		}
		if (ownBlend) {
			gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		}
	}

	/** Blends the splat other than by its alpha, as an ubersplat of a model event may (additive glows). */
	public void setBlend(final int src, final int dst) {
		this.blendSrc = src;
		this.blendDst = dst;
	}

	public boolean isNoDepthTest() {
		return this.noDepthTest;
	}

	public boolean isHighPriority() {
		return this.highPriority;
	}

	public SplatMover add(final float x, final float y, final float x2, final float y2, final float zDepthUpward,
			final float[] centerOffset) {
		final float[] location = new float[] { x, y, x2, y2, zDepthUpward };
		this.locations.add(location);
		if (this.layer == Float.POSITIVE_INFINITY) {
			this.layer = zDepthUpward;
		}
		final SplatMover splatMover;
		if (this.splatInstances != null) {
			splatMover = new SplatMover(this);
			splatMover.locs = location;
			splatMover.index = this.locations.size() - 1;
			this.splatInstances.add(splatMover);
		}
		else {
			splatMover = null;
		}
		if ((splatMover == null) || this.released || rebuildPending() || !append(splatMover, centerOffset)) {
			this.growing = splatMover != null;
			this.pendingCenterOffset = centerOffset;
		}
		return splatMover;
	}

	/**
	 * Puts a new mark behind the others of the last batch, where a rebuild would put it: one of all marks for each unit
	 * that is made holds up the picture it comes in.
	 *
	 * @return false when there is no room for it, or it is one that is not drawn
	 */
	private boolean append(final SplatMover mover, final float[] centerOffset) {
		final Batch batch = this.batches.isEmpty() ? null : this.batches.get(this.batches.size() - 1);
		if ((batch == null) || (batch.corners == null)) {
			return false;
		}
		final float[] locs = mover.locs;
		final double columns = Math.ceil((locs[2] - locs[0]) / 128.0) + 1;
		final double rows = Math.ceil((locs[3] - locs[1]) / 128.0) + 1;
		if (!hasArea(locs[0], locs[1], locs[2], locs[3])
				|| (((columns + 1) * (rows + 1)) > (MAX_VERTICES - batch.usedCorners))
				|| !isCountable(Math.floor((locs[0] - centerOffset[0]) / 128.0))
				|| !isCountable(Math.ceil((locs[2] - centerOffset[0]) / 128.0))
				|| !isCountable(Math.floor((locs[1] - centerOffset[1]) / 128.0))
				|| !isCountable(Math.ceil((locs[3] - centerOffset[1]) / 128.0))) {
			return false;
		}
		mover.batch = batch;
		mover.start = batch.usedCorners;
		mover.corners = (int) ((columns + 1) * (rows + 1));
		mover.firstFace = batch.elements;
		mover.faces = (int) (columns * rows * 6);
		batch.makeRoom(mover.corners, mover.faces);
		mover.uvXScale = locs[2] - locs[0];
		mover.uvYScale = locs[3] - locs[1];
		batch.usedCorners += mover.corners;
		batch.elements += mover.faces;
		batch.movers.add(mover);
		mover.show(centerOffset);
		mover.updateAbsoluteHeightParams();
		return true;
	}

	private static final class Batch {
		private final int vertexBuffer;
		private final int faceBuffer;
		private int elements;
		/** Where the texture coordinates and the heights begin among the numbers of the corners. */
		private int firstUv;
		private int firstHeight;
		/** The marks of it that can move. */
		private final List<SplatMover> movers;
		/** What the buffers are to hold, null when nothing of it can move. */
		private float[] corners;
		private short[] faces;
		/** Whether the buffers do not have it yet. */
		private boolean cornersStale;
		private boolean facesStale;
		private int usedCorners;

		public Batch(final int firstUv, final int vertexBuffer, final int faceBuffer, final int elements,
				final int firstHeight, final List<SplatMover> movers, final float[] corners, final short[] faces,
				final int usedCorners) {
			this.firstUv = firstUv;
			this.vertexBuffer = vertexBuffer;
			this.faceBuffer = faceBuffer;
			this.elements = elements;
			this.firstHeight = firstHeight;
			this.movers = movers;
			this.corners = corners;
			this.faces = faces;
			this.usedCorners = usedCorners;
		}

		/** The marks there are keep their numbers: a wave of units would else have all of them worked out again. */
		private void makeRoom(final int moreCorners, final int moreFaces) {
			final int neededCorners = this.usedCorners + moreCorners;
			if (neededCorners > (this.corners.length - this.firstHeight)) {
				final int larger = Math.min(neededCorners + (neededCorners / 8) + SPARE_CORNERS, MAX_VERTICES);
				final float[] grown = new float[larger * 6];
				System.arraycopy(this.corners, 0, grown, 0, this.usedCorners * 3);
				System.arraycopy(this.corners, this.firstUv, grown, larger * 3, this.usedCorners * 2);
				System.arraycopy(this.corners, this.firstHeight, grown, larger * 5, this.usedCorners);
				this.corners = grown;
				this.firstUv = larger * 3;
				this.firstHeight = larger * 5;
				this.cornersStale = true;
			}
			final int neededFaces = this.elements + moreFaces;
			if (neededFaces > this.faces.length) {
				this.faces = Arrays.copyOf(this.faces, neededFaces + (neededFaces / 8) + (SPARE_CORNERS * 6));
				this.facesStale = true;
			}
		}
	}

	// Splats move with their units every frame; the moved geometry goes through these shared buffers (GL copies
	// it right away) instead of a new direct buffer for each upload.
	private static FloatBuffer scratchFloatBuffer = BufferUtils.newFloatBuffer(256);
	private static ShortBuffer scratchShortBuffer = BufferUtils.newShortBuffer(256);

	public static final class SplatMover {
		/** Where it lies in the buffers; null while it is left out of them. */
		private Batch batch;
		public int iy1;
		public int ix1;
		public int iy0;
		public int ix0;
		public float[] locs;
		public float uvYScale;
		public float uvXScale;
		/** Its first corner among those of the batch and how many it has room for, and the same of the indices. */
		private int start;
		private int corners;
		private int firstFace;
		private int faces;
		private int index;
		private final SplatModel splatModel;
		private boolean hidden = false;
		private boolean heightIsAbsolute = false;
		private float absoluteHeightValue = 0.0f;
		/** Whether the vertices, and what is in the buffers, are still those of where it was, or of its height then. */
		private boolean placeWaits;
		private boolean heightWaits;
		/**
		 * While it waits, a box round what is still drawn of it and all places it was asked for at since: one test for
		 * both, that needs none of the vertices.
		 */
		private boolean boxed;
		/** Whether its place or height changed after the box was made. */
		private boolean moved;
		private boolean boxOnGround;
		private float boxX0;
		private float boxY0;
		private float boxX1;
		private float boxY1;
		private float boxLow;
		private float boxHigh;
		private float boxAbove;
		private int hidingPlane = -1;
		private float[] centerOffset;

		private SplatMover(final SplatModel splatModel) {
			this.splatModel = splatModel;
		}

		private void cornersChanged() {
			this.batch.cornersStale = true;
			this.splatModel.stale = true;
		}

		private void facesChanged() {
			this.batch.facesStale = true;
			this.splatModel.stale = true;
		}

		private SplatMover reset(final int start, final int firstFace, final int index) {
			this.start = start;
			this.firstFace = firstFace;
			this.batch = null;
			this.corners = 0;
			this.faces = 0;
			this.placeWaits = false;
			this.heightWaits = false;
			this.boxed = false;
			this.index = index;
			return this;
		}

		public void move(final float deltaX, final float deltaY, final float[] centerOffset) {
			if (((deltaX == 0) && (deltaY == 0)) || this.splatModel.released) {
				// Units and items move their splats every frame; one standing still would upload the same data again.
				return;
			}
			this.locs[0] += deltaX;
			this.locs[2] += deltaX;
			this.locs[1] += deltaY;
			this.locs[3] += deltaY;
			// A rebuild that is waiting for the next draw takes the places from the locations; uploading to the
			// batches it is about to replace would do the work twice.
			if (!this.hidden && !this.splatModel.rebuildPending()) {
				this.placeWaits = true;
				this.moved = true;
				this.centerOffset = centerOffset;
				this.splatModel.waiting = true;
			}
		}

		/** Brings the vertices up to date if the mark, or what is still drawn of it where it was, may be in view. */
		private boolean waits(final MarkView view) {
			if (!this.placeWaits && !this.heightWaits) {
				return false;
			}
			if ((view != null) && !isIn(view)) {
				return true;
			}
			if (this.placeWaits) {
				updateAfterMove(this.centerOffset);
			}
			if (this.heightWaits) {
				updateAbsoluteHeightParams();
			}
			return false;
		}

		private boolean isIn(final MarkView view) {
			if (!this.boxed) {
				this.boxed = true;
				this.moved = true;
				final float[] numbers = this.batch.corners;
				final int first = this.start * 3;
				final int last = ((this.start + this.corners) - 1) * 3;
				this.boxX0 = numbers[first];
				this.boxY0 = numbers[first + 1];
				this.boxX1 = numbers[last];
				this.boxY1 = numbers[last + 1];
				this.boxLow = Float.POSITIVE_INFINITY;
				this.boxHigh = Float.NEGATIVE_INFINITY;
				this.boxOnGround = false;
				boxReaches(numbers[this.batch.firstHeight + this.start]);
			}
			if (this.moved) {
				this.moved = false;
				// the vertices lie on the corners of the ground around it
				this.boxX0 = Math.min(this.boxX0, this.locs[0] - 128);
				this.boxY0 = Math.min(this.boxY0, this.locs[1] - 128);
				this.boxX1 = Math.max(this.boxX1, this.locs[2] + 128);
				this.boxY1 = Math.max(this.boxY1, this.locs[3] + 128);
				boxReaches(this.heightIsAbsolute ? this.absoluteHeightValue : NO_ABS_HEIGHT);
			}
			final float low = this.boxOnGround ? Math.min(this.boxLow, view.getLowest()) : this.boxLow;
			final float high = this.boxOnGround ? Math.max(this.boxHigh, view.getHighest()) : this.boxHigh;
			this.hidingPlane = view.hidingPlane(this.boxX0, this.boxY0, this.boxX1, this.boxY1, low + this.boxAbove,
					high + this.boxAbove, this.hidingPlane);
			return this.hidingPlane < 0;
		}

		private void boxReaches(final float height) {
			this.boxAbove = this.locs[4];
			// as the shader tells them apart
			if (height < -256) {
				this.boxOnGround = true;
			}
			else {
				this.boxLow = Math.min(this.boxLow, height);
				this.boxHigh = Math.max(this.boxHigh, height);
			}
		}

		public void setLocation(final float x, final float y, final float[] centerOffset) {
			if (this.splatModel.released) {
				return;
			}
			final float width = this.locs[2] - this.locs[0];
			final float height = this.locs[3] - this.locs[1];
			this.locs[0] = x - (width / 2);
			this.locs[2] = x + (width / 2);
			this.locs[1] = y - (height / 2);
			this.locs[3] = y + (height / 2);
			if (!this.splatModel.rebuildPending()) {
				updateAfterMove(centerOffset);
			}
		}

		/** Lays it on another place, where it stays between the same other splats. */
		public void place(final float x, final float y, final float x2, final float y2, final float[] centerOffset) {
			this.locs[0] = x;
			this.locs[1] = y;
			this.locs[2] = x2;
			this.locs[3] = y2;
			if (this.splatModel.released || this.splatModel.rebuildPending()) {
				return;
			}
			final double column = Math.floor((x - centerOffset[0]) / 128.0);
			final double row = Math.floor((y - centerOffset[1]) / 128.0);
			final double columns = Math.ceil((x2 - centerOffset[0]) / 128.0) - column;
			final double rows = Math.ceil((y2 - centerOffset[1]) / 128.0) - row;
			if ((((columns + 1) * (rows + 1)) > this.corners) || ((columns * rows) > (this.faces / 6))
					|| !isCountable(column) || !isCountable(row) || !hasArea(x, y, x2, y2)) {
				// One far too large or far away was left out, and far away the size of any is rounded.
				this.splatModel.pendingCenterOffset = centerOffset;
				return;
			}
			this.uvXScale = x2 - x;
			this.uvYScale = y2 - y;
			updateAfterMove(centerOffset);
		}

		private void updateAfterMove(final float[] centerOffset) {
			this.placeWaits = false;
			this.boxed = false;
			final float x0 = this.locs[0];
			final float y0 = this.locs[1];
			final float x1 = this.locs[2];
			final float y1 = this.locs[3];

			final float centerOffsetX = centerOffset[0];
			final float centerOffsetY = centerOffset[1];
			final int ix0 = (int) Math.floor((x0 - centerOffsetX) / 128.0);
			final int ix1 = (int) Math.ceil((x1 - centerOffsetX) / 128.0);
			final int iy0 = (int) Math.floor((y0 - centerOffsetY) / 128.0);
			final int iy1 = (int) Math.ceil((y1 - centerOffsetY) / 128.0);

			if ((this.batch == null)
					|| ((((double) iy1 - iy0) + 1) * (((double) ix1 - ix0) + 1)) > this.corners) {
				// one far too large was left out
				return;
			}
			if ((ix0 != this.ix0) || (iy0 != this.iy0) || (ix1 != this.ix1) || (iy1 != this.iy1)) {
				// splat geometry has moved, difficult case
				int vertexIndex = 0;
				float y = 0;
				float x = 0;
				for (int iy = iy0; iy <= iy1; ++iy) {
					y = (iy * 128.0f) + centerOffsetY;
					for (int ix = ix0; ix <= ix1; ++ix) {
						x = (ix * 128.0f) + centerOffsetX;
						setVertex(vertexIndex, x, y);
						setUv(vertexIndex, x - x0, y - y0);
						vertexIndex++;
					}
				}

				for (; vertexIndex < this.corners; vertexIndex++) {
					setVertex(vertexIndex, x, y);
					setUv(vertexIndex, x - x0, y - y0);
				}

				final int step = (ix1 - ix0) + 1;
				final short[] indices = this.batch.faces;
				int at = this.firstFace;
				for (int i = 0; i < (iy1 - iy0); ++i) {
					for (int j = 0; j < (ix1 - ix0); ++j) {
						final int i0 = this.start + (i * step) + j;
						indices[at++] = (short) i0;
						indices[at++] = (short) (i0 + 1);
						indices[at++] = (short) (i0 + step);
						indices[at++] = (short) (i0 + 1);
						indices[at++] = (short) (i0 + step + 1);
						indices[at++] = (short) (i0 + step);
					}
				}

				Arrays.fill(indices, at, this.firstFace + this.faces, (short) this.start);
				facesChanged();
				this.ix0 = ix0;
				this.iy0 = iy0;
				this.ix1 = ix1;
				this.iy1 = iy1;
			}
			else {
				// splat will use same geometry, easy case, just update the UVs

				int index = 0;
				for (int iy = iy0; iy <= iy1; ++iy) {
					final float y = (iy * 128.0f) + centerOffsetY;
					for (int ix = ix0; ix <= ix1; ++ix) {
						final float x = (ix * 128.0f) + centerOffsetX;
						setUv(index++, x - x0, y - y0);
					}
				}
			}
			cornersChanged();
		}

		private void setVertex(final int vertex, final float x, final float y) {
			final float[] numbers = this.batch.corners;
			final int at = (this.start + vertex) * 3;
			numbers[at] = x;
			numbers[at + 1] = y;
			// hiding cleared the height above the ground as well
			numbers[at + 2] = this.locs[4];
		}

		private void setUv(final int vertex, final float x, final float y) {
			final float[] numbers = this.batch.corners;
			final int at = this.batch.firstUv + ((this.start + vertex) * 2);
			numbers[at] = x / this.uvXScale;
			numbers[at + 1] = 1.0f - (y / this.uvYScale);
		}

		public void destroy(final GL30 gl, final float[] centerOffset) {
			if (this.splatModel.released) {
				return;
			}
			// Only its own triangles are emptied: a rebuild of all the others for each unit that dies holds up the
			// picture. The places of the others are not moved by this, only their numbers.
			final SplatModel model = this.splatModel;
			int at = this.index;
			if ((at >= model.locations.size()) || (model.locations.get(at) != this.locs)) {
				at = indexOfLocation(model.locations, this.locs);
			}
			if (at < 0) {
				return;
			}
			model.locations.remove(at);
			model.splatInstances.remove(at);
			if (model.rebuildPending()) {
				return;
			}
			if (this.batch != null) {
				Arrays.fill(this.batch.faces, this.firstFace, this.firstFace + this.faces, (short) 0);
				facesChanged();
				this.batch.movers.remove(this);
				this.batch = null;
				this.corners = 0;
				this.faces = 0;
				this.placeWaits = false;
				this.heightWaits = false;
				model.holes++;
			}
			if (model.locations.isEmpty() || ((model.holes >= MANY_HOLES) && (model.holes > model.locations.size()))) {
				model.pendingCenterOffset = centerOffset;
			}
		}

		public boolean isHidden() {
			return this.hidden;
		}

		public void hide() {
			// does not remove the shadow, just makes it not show, so it would still be
			// using GPU resources
			if (this.splatModel.released || this.splatModel.rebuildPending()) {
				// The rebuild hides it once its batches are made.
				this.hidden = true;
				return;
			}
			if (this.batch != null) {
				final int end = this.start + this.corners;
				final int firstUv = this.batch.firstUv;
				Arrays.fill(this.batch.corners, this.start * 3, end * 3, 0);
				Arrays.fill(this.batch.corners, firstUv + (this.start * 2), firstUv + (end * 2), 0);
				Arrays.fill(this.batch.faces, this.firstFace, this.firstFace + this.faces, (short) 0);
				cornersChanged();
				facesChanged();
			}
			this.placeWaits = false;
			this.boxed = false;
			this.hidden = true;
		}

		public void show(final float[] centerOffset) {
			// It tries to only update if it is located at a new position... but here we are
			// forcing it visible again by putting the position outside the map
			this.ix0 = this.ix1 = this.iy0 = this.iy1 = Integer.MIN_VALUE;
			this.hidden = false;
			if (!this.splatModel.released && !this.splatModel.rebuildPending()) {
				updateAfterMove(centerOffset);
			}
		}

		public void setHeightAbsolute(final boolean absolute, final float absoluteHeightValue) {
			final boolean changed = (absolute != this.heightIsAbsolute)
					|| (absolute && (absoluteHeightValue != this.absoluteHeightValue));
			this.absoluteHeightValue = absoluteHeightValue;
			if (changed) {
				this.heightIsAbsolute = absolute;
				if (!this.splatModel.released && !this.splatModel.rebuildPending()) {
					this.heightWaits = true;
					this.moved = true;
					this.splatModel.waiting = true;
				}
			}
		}

		private void updateAbsoluteHeightParams() {
			this.heightWaits = false;
			this.boxed = false;
			final int first = this.batch.firstHeight + this.start;
			Arrays.fill(this.batch.corners, first, first + this.corners,
					this.heightIsAbsolute ? this.absoluteHeightValue : NO_ABS_HEIGHT);
			cornersChanged();
		}
	}

	private static int indexOfLocation(final List<float[]> locations, final float[] location) {
		for (int i = 0, n = locations.size(); i < n; i++) {
			if (locations.get(i) == location) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public int compareTo(final SplatModel other) {
		return Float.compare(this.layer, other.layer);
	}
}

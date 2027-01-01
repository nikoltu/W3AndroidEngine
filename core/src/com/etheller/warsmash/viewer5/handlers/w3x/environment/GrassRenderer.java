package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.List;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.SteadyClock;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.MarkView;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xSceneLightManager;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;

/**
 * Draws the tufts of a {@link GrassField} that are near the camera, a chunk of the field in one instanced draw. There is
 * none of it while the setting is off.
 */
final class GrassRenderer implements GrassField.Footprints {
	/** From the camera over the ground; over the last part of it the tufts shrink to nothing. */
	static final float DISTANCE = 4000f;
	static final float FADE = 800f;
	static final float WIDTH = 24f;
	static final float HEIGHT = 20f;
	/** The noise of the gusts repeats after this many world units. */
	static final float GUST_SPAN = 2048f;

	static final int VERTICES = 12;
	static final int INDICES = 18;
	private static final int TUFT_BYTES = 16;
	private static final float CHUNK_SIZE = GrassField.CHUNK_CELLS * Terrain.CELL_SIZE;
	/**
	 * More chunks in a row than the distance reaches over. Each place in that square has its own buffer, taken by the
	 * chunks that fall on it in turn as the camera moves.
	 */
	private static final int SPAN = (int) Math.ceil((2 * DISTANCE) / CHUNK_SIZE) + 1;
	private static final int ROWS_LOOKED_AT_A_FRAME = 8;
	private static final int PATHING_CELLS = GrassField.CHUNK_CELLS * 4;

	private static final long WAVE_MILLIS = 5000;
	private static final long GUST_X_MILLIS = 40000;
	private static final long GUST_Y_MILLIS = 56000;

	private static final class Slot {
		private final VertexArrays arrays;
		private int buffer;
		private int chunk = -1;
		private float[] tufts;

		private Slot(final GL30 gl) {
			this.arrays = new VertexArrays(gl);
		}
	}

	private final Terrain terrain;
	private final War3MapViewer viewer;
	private final WebGL webGL;
	private final GL30 gl;
	private final GroundBanks banks;
	private final List<Integer> tileIds;
	private final GrassField field;
	private final ShaderProgram shader;
	private final int picture;
	private final int corners;
	private final int indices;
	private final Slot[] slots = new Slot[SPAN * SPAN];
	private final int[] shown = new int[SPAN * SPAN];
	private final float[][] tints = new float[GroundBanks.MAX_SLOTS][];
	private final ByteBuffer upload = ByteBuffer
			.allocateDirect(GrassField.CHUNK_CELLS * GrassField.CHUNK_CELLS * 16 * TUFT_BYTES)
			.order(ByteOrder.nativeOrder());
	/** The pathing cells of each chunk with a building or a tree when the viewer last saw them, a row in each number. */
	private final long[][] built;
	private int lookAt;
	/** The slopes to the right and then those upwards at the corners of one cell. */
	private final float[] slopes = new float[8];

	GrassRenderer(final Terrain terrain, final War3MapViewer viewer, final WebGL webGL, final GL30 gl,
			final GroundBanks banks, final List<Integer> tileIds) {
		this.terrain = terrain;
		this.viewer = viewer;
		this.webGL = webGL;
		this.gl = gl;
		this.banks = banks;
		this.tileIds = tileIds;
		this.field = new GrassField(terrain.corners, terrain.columns, terrain.rows, tileIds, terrain::isBlightShown,
				terrain.pathingGrid, terrain.centerOffset, terrain.getPlayableMapArea(), this);
		this.built = new long[this.field.getChunkColumns() * this.field.getChunkRows()][];
		this.shader = webGL.createShaderProgram(GrassShaders.vert(), GrassShaders.frag());
		this.picture = GrassPicture.upload(gl);
		this.corners = gl.glGenBuffer();
		this.indices = gl.glGenBuffer();
		uploadTuft();
		for (int i = 0; i < this.slots.length; i++) {
			this.slots[i] = new Slot(gl);
		}
	}

	/** Three upright squares through one middle line. */
	private void uploadTuft() {
		final FloatBuffer vertices = ByteBuffer.allocateDirect(VERTICES * 16).order(ByteOrder.nativeOrder())
				.asFloatBuffer();
		final ShortBuffer triangles = ByteBuffer.allocateDirect(INDICES * 2).order(ByteOrder.nativeOrder())
				.asShortBuffer();
		for (int quad = 0; quad < 3; quad++) {
			final float x = (float) Math.cos((quad * Math.PI) / 3);
			final float y = (float) Math.sin((quad * Math.PI) / 3);
			for (int corner = 0; corner < 4; corner++) {
				final int right = corner & 1;
				vertices.put(x * (right - 0.5f)).put(y * (right - 0.5f)).put(right).put(corner >> 1);
			}
			final int first = quad * 4;
			triangles.put((short) first).put((short) (first + 1)).put((short) (first + 2));
			triangles.put((short) (first + 2)).put((short) (first + 1)).put((short) (first + 3));
		}
		vertices.flip();
		triangles.flip();
		this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.corners);
		this.gl.glBufferData(GL20.GL_ARRAY_BUFFER, VERTICES * 16, vertices, GL20.GL_STATIC_DRAW);
		this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.indices);
		this.gl.glBufferData(GL20.GL_ARRAY_BUFFER, INDICES * 2, triangles, GL20.GL_STATIC_DRAW);
	}

	/** The ground type or the blight changed at these corners, the last ones included. */
	void cornersChanged(final int minColumn, final int minRow, final int maxColumn, final int maxRow) {
		this.field.cornersChanged(minColumn, minRow, maxColumn, maxRow);
	}

	@Override
	public boolean isBuiltOn(final float x, final float y) {
		final int cellX = this.terrain.pathingGrid.getCellX(x);
		final int cellY = this.terrain.pathingGrid.getCellY(y);
		final long[] rows = this.built[((cellY / PATHING_CELLS) * this.field.getChunkColumns())
				+ (cellX / PATHING_CELLS)];
		return (rows != null) && ((rows[cellY % PATHING_CELLS] & (1L << (cellX % PATHING_CELLS))) != 0);
	}

	/**
	 * Notes what is built on some rows of a chunk's ground, where the viewer sees it: a gap in the grass must not tell of
	 * a building in the fog.
	 */
	private void lookAtRows(final int chunk, final int firstRow, final int rowCount) {
		long[] rows = this.built[chunk];
		if (rows == null) {
			rows = new long[PATHING_CELLS];
			this.built[chunk] = rows;
		}
		final PathingGrid pathing = this.terrain.pathingGrid;
		final int chunkColumn = chunk % this.field.getChunkColumns();
		final int chunkRow = chunk / this.field.getChunkColumns();
		final float left = this.terrain.centerOffset[0] + (chunkColumn * CHUNK_SIZE);
		final float bottom = this.terrain.centerOffset[1] + (chunkRow * CHUNK_SIZE);
		boolean changed = false;
		for (int row = firstRow; row < (firstRow + rowCount); row++) {
			long seen = 0;
			for (int column = 0; column < GrassField.CHUNK_CELLS; column++) {
				if (this.terrain.isDrawnInSight(left + ((column + 0.5f) * Terrain.CELL_SIZE),
						bottom + ((row + 0.5f) * Terrain.CELL_SIZE))) {
					seen |= 15L << (column * 4);
				}
			}
			if (seen == 0) {
				continue;
			}
			for (int line = row * 4; line < ((row * 4) + 4); line++) {
				long now = rows[line] & ~seen;
				for (int cell = 0; cell < PATHING_CELLS; cell++) {
					if (((seen & (1L << cell)) != 0) && PathingFlags.isPathingFlag(
							pathing.getCellPathing((chunkColumn * PATHING_CELLS) + cell, (chunkRow * PATHING_CELLS) + line),
							PathingFlags.UNBUILDABLE)) {
						now |= 1L << cell;
					}
				}
				changed |= now != rows[line];
				rows[line] = now;
			}
		}
		if (changed) {
			this.field.footprintChanged(left + 1, bottom + 1, left + 1, bottom + 1);
		}
	}

	/**
	 * @param view    what the camera has in view of the ground
	 * @param lowest  the height nothing of the ground lies below
	 * @param highest the height nothing of the ground lies above
	 */
	void render(final Camera camera, final MarkView view, final float lowest, final float highest, final int heights) {
		final int count = findShown(camera, view, lowest, highest);
		if (count == 0) {
			return;
		}
		// One chunk after the other is looked at again, a few rows a frame.
		final int steps = GrassField.CHUNK_CELLS / ROWS_LOOKED_AT_A_FRAME;
		this.lookAt = (this.lookAt + 1) % (count * steps);
		lookAtRows(this.shown[this.lookAt / steps], (this.lookAt % steps) * ROWS_LOOKED_AT_A_FRAME,
				ROWS_LOOKED_AT_A_FRAME);
		// A chunk nobody looked at yet takes up to some milliseconds to grow: one a frame, also when the camera jumps.
		boolean grown = false;
		for (int i = 0; i < count; i++) {
			grown |= fill(this.shown[i], !grown);
		}
		draw(camera, heights, count);
	}

	/** Fills {@link #shown} with the chunks in view and near enough. */
	private int findShown(final Camera camera, final MarkView view, final float lowest, final float highest) {
		final float left = this.terrain.centerOffset[0];
		final float bottom = this.terrain.centerOffset[1];
		final float cameraX = camera.location.x - left;
		final float cameraY = camera.location.y - bottom;
		final int firstColumn = Math.max(0, (int) Math.floor((cameraX - DISTANCE) / CHUNK_SIZE));
		final int firstRow = Math.max(0, (int) Math.floor((cameraY - DISTANCE) / CHUNK_SIZE));
		final int lastColumn = Math.min(this.field.getChunkColumns() - 1,
				(int) Math.floor((cameraX + DISTANCE) / CHUNK_SIZE));
		final int lastRow = Math.min(this.field.getChunkRows() - 1, (int) Math.floor((cameraY + DISTANCE) / CHUNK_SIZE));
		int count = 0;
		for (int row = firstRow; row <= lastRow; row++) {
			for (int column = firstColumn; column <= lastColumn; column++) {
				final float x = column * CHUNK_SIZE;
				final float y = row * CHUNK_SIZE;
				final float awayX = Math.max(0, Math.max(x - cameraX, cameraX - (x + CHUNK_SIZE)));
				final float awayY = Math.max(0, Math.max(y - cameraY, cameraY - (y + CHUNK_SIZE)));
				if ((((awayX * awayX) + (awayY * awayY)) < (DISTANCE * DISTANCE)) && view.mayShow(left + x, bottom + y,
						left + x + CHUNK_SIZE, bottom + y + CHUNK_SIZE, lowest, highest + (HEIGHT * 2))) {
					this.shown[count++] = (row * this.field.getChunkColumns()) + column;
				}
			}
		}
		return count;
	}

	private Slot slotOf(final int chunk) {
		final int columns = this.field.getChunkColumns();
		return this.slots[(((chunk / columns) % SPAN) * SPAN) + ((chunk % columns) % SPAN)];
	}

	/** Brings the buffer of the chunk up to date; whether that took any work. */
	private boolean fill(final int chunk, final boolean mayGrow) {
		final Slot slot = slotOf(chunk);
		final int columns = this.field.getChunkColumns();
		if (slot.chunk != chunk) {
			if (!mayGrow) {
				return false;
			}
			lookAtRows(chunk, 0, GrassField.CHUNK_CELLS);
		}
		final float[] tufts = this.field.getChunk(chunk % columns, chunk / columns);
		if ((slot.chunk == chunk) && (slot.tufts == tufts)) {
			return false;
		}
		slot.chunk = chunk;
		slot.tufts = tufts;
		if (tufts.length > 0) {
			if (slot.buffer == 0) {
				slot.buffer = this.gl.glGenBuffer();
			}
			write(tufts);
			this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, slot.buffer);
			this.gl.glBufferData(GL20.GL_ARRAY_BUFFER, this.upload.limit(), this.upload, GL20.GL_STATIC_DRAW);
		}
		return true;
	}

	private void write(final float[] tufts) {
		final ByteBuffer out = this.upload;
		out.clear();
		// The tufts come cell by cell.
		int slopesOf = -1;
		for (int at = 0; at < tufts.length; at += GrassField.TUFT_VALUES) {
			final float x = tufts[at + GrassField.X];
			final float y = tufts[at + GrassField.Y];
			final float placeX = (x - this.terrain.centerOffset[0]) / Terrain.CELL_SIZE;
			final float placeY = (y - this.terrain.centerOffset[1]) / Terrain.CELL_SIZE;
			final int column = Math.min((int) placeX, this.terrain.columns - 2);
			final int row = Math.min((int) placeY, this.terrain.rows - 2);
			final float partX = placeX - column;
			final float partY = placeY - row;
			final float[] slopes = this.slopes;
			if (slopesOf != ((row * this.terrain.columns) + column)) {
				slopesOf = (row * this.terrain.columns) + column;
				for (int corner = 0; corner < 4; corner++) {
					slopes[corner] = slope(column + (corner & 1), row + (corner >> 1), 1, 0);
					slopes[corner + 4] = slope(column + (corner & 1), row + (corner >> 1), 0, 1);
				}
			}
			final float slopeX = between(slopes[0], slopes[1], slopes[2], slopes[3], partX, partY);
			final float slopeY = between(slopes[4], slopes[5], slopes[6], slopes[7], partX, partY);
			final float length = (float) Math.sqrt((slopeX * slopeX) + (slopeY * slopeY) + 4);
			final float[] tint = tint(tileUnder(column, row, partX, partY));
			out.putFloat(x).putFloat(y);
			out.put(part((tufts[at + GrassField.SIZE] - 0.8f) / 0.4f));
			out.put(part(tufts[at + GrassField.TURN] / (float) (Math.PI * 2)));
			out.put(part(tufts[at + GrassField.VARIANT]));
			out.put(part(((slopeX / length) * 0.5f) + 0.5f));
			// No two tufts of quite the same brightness.
			final float bright = 0.9f + (0.2f * tufts[at + GrassField.VARIANT]);
			out.put(part(tint[0] * bright)).put(part(tint[1] * bright)).put(part(tint[2] * bright));
			out.put(part(((slopeY / length) * 0.5f) + 0.5f));
		}
		out.flip();
	}

	private static byte part(final float value) {
		return (byte) Math.round(Math.max(0, Math.min(1, value)) * 255);
	}

	private static float between(final float bottomLeft, final float bottomRight, final float topLeft,
			final float topRight, final float x, final float y) {
		final float bottom = bottomLeft + ((bottomRight - bottomLeft) * x);
		final float top = topLeft + ((topRight - topLeft) * x);
		return bottom + ((top - bottom) * y);
	}

	/** As the ground's shader reads its normals. */
	private float slope(final int column, final int row, final int stepX, final int stepY) {
		final RenderCorners ground = this.terrain.corners;
		return ground.getGroundHeight(Math.max(0, column - stepX), Math.max(0, row - stepY)) - ground.getGroundHeight(
				Math.min(this.terrain.columns - 1, column + stepX), Math.min(this.terrain.rows - 1, row + stepY));
	}

	/** The ground texture of the nearest corner, or of the grassiest one when none grows there. */
	private int tileUnder(final int column, final int row, final float partX, final float partY) {
		final int near = this.terrain.corners.getGroundTexture(column + (partX < 0.5f ? 0 : 1),
				row + (partY < 0.5f ? 0 : 1));
		if (density(near) > 0) {
			return near;
		}
		int best = near;
		for (int i = 0; i < 4; i++) {
			final int texture = this.terrain.corners.getGroundTexture(column + (i & 1), row + (i >> 1));
			if (density(texture) > density(best)) {
				best = texture;
			}
		}
		return best;
	}

	private float density(final int texture) {
		return texture < this.tileIds.size() ? GrassField.tileDensity(this.tileIds.get(texture)) : 0;
	}

	private float[] tint(final int texture) {
		float[] tint = this.tints[texture];
		if (tint == null) {
			tint = this.banks.averageColor(this.gl, this.terrain.groundTextures.get(texture).slot);
			this.tints[texture] = tint;
		}
		return tint;
	}

	private void draw(final Camera camera, final int heights, final int count) {
		final GL30 gl = this.gl;
		final ShaderProgram shader = this.shader;
		this.webGL.useProgramWithOwnArrays(shader);
		gl.glDisable(GL20.GL_BLEND);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(true);

		shader.setUniformMatrix4fv("u_mvp", camera.viewProjectionMatrix.val, 0, 16);
		shader.setUniformf("u_camera", camera.location.x, camera.location.y);
		final long now = SteadyClock.millis();
		shader.setUniformf("u_wind", cycle(now, WAVE_MILLIS), cycle(now, GUST_X_MILLIS), cycle(now, GUST_Y_MILLIS));
		shader.setUniformf("u_grade", this.viewer.isHdGraphics() ? 1f : 0f);
		shader.setUniformi("u_lighting", this.viewer.renderLighting);
		final W3xSceneLightManager lights = (W3xSceneLightManager) this.viewer.worldScene.getLightManager();
		final DataTexture lightsTexture = lights.getTerrainLightsTexture();
		this.terrain.bindGroundShading(shader, 2, 3);
		lightsTexture.bind(4);
		shader.setUniformi("u_lightTexture", 4);
		shader.setUniformf("u_lightCount", lights.getTerrainLightCount());
		shader.setUniformf("u_lightTextureHeight", lightsTexture.getHeight());
		this.viewer.worldScene.fogSettings.uploadUniforms(shader);
		shader.setUniformi("u_heights", 1);
		gl.glActiveTexture(GL20.GL_TEXTURE1);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, heights);
		shader.setUniformi("u_picture", 0);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.picture);

		final int screenVertexArray = this.viewer.screenVertexArray();
		for (int i = 0; i < count; i++) {
			final Slot slot = slotOf(this.shown[i]);
			if ((slot.chunk != this.shown[i]) || (slot.tufts.length == 0)) {
				continue;
			}
			if (slot.arrays.bind(shader)) {
				setUpArrays(slot.buffer);
			}
			PerfStats.draw();
			gl.glDrawElementsInstanced(GL20.GL_TRIANGLES, INDICES, GL20.GL_UNSIGNED_SHORT, 0,
					slot.tufts.length / GrassField.TUFT_VALUES);
		}
		gl.glBindVertexArray(screenVertexArray);
		// As the ground splats leave it.
		gl.glDepthMask(false);
		gl.glEnable(GL20.GL_CULL_FACE);
		gl.glEnable(GL20.GL_BLEND);
	}

	private static float cycle(final long now, final long millis) {
		return (now % millis) / (float) millis;
	}

	private void setUpArrays(final int buffer) {
		array("a_corner", this.corners, 4, GL20.GL_FLOAT, 16, 0, 0);
		array("a_place", buffer, 2, GL20.GL_FLOAT, TUFT_BYTES, 0, 1);
		array("a_shape", buffer, 4, GL20.GL_UNSIGNED_BYTE, TUFT_BYTES, 8, 1);
		array("a_tint", buffer, 4, GL20.GL_UNSIGNED_BYTE, TUFT_BYTES, 12, 1);
		this.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, this.indices);
	}

	private void array(final String name, final int buffer, final int size, final int type, final int stride,
			final int offset, final int divisor) {
		final int location = this.shader.getAttributeLocation(name);
		this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, buffer);
		this.gl.glEnableVertexAttribArray(location);
		this.gl.glVertexAttribPointer(location, size, type, type == GL20.GL_UNSIGNED_BYTE, stride, offset);
		this.gl.glVertexAttribDivisor(location, divisor);
	}

	void dispose() {
		for (final Slot slot : this.slots) {
			slot.arrays.dispose();
			if (slot.buffer != 0) {
				this.gl.glDeleteBuffer(slot.buffer);
			}
		}
		this.gl.glDeleteBuffer(this.corners);
		this.gl.glDeleteBuffer(this.indices);
		this.gl.glDeleteTexture(this.picture);
	}
}

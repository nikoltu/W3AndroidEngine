package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.handlers.w3x.MarkView;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

public class CliffMesh {
	public int vertexBuffer;
	public int uvBuffer;
	public int normalBuffer;
	public int indexBuffer;
	public int instanceBuffer;
	public int indices;

	// The cliffs of the whole map stay as they are, so the instance buffer is only sent when some were queued; sending
	// it every frame was most of the cliff cost on phones.
	private float[] renderJobs = new float[16 * 16];
	private int renderJobCount;
	/** Cliffs that are looked for in the picture together, as they were queued one after the other. */
	private static final int GROUP = 8;
	/** The least and the greatest column and row of the cliffs of each group. */
	private float[] groups = new float[4 * 4];
	/** How far the model reaches from its place, and how high a cliff may lie over or under the corners beside it. */
	private float reach = 256;
	/** Whether the buffer does not have all of them yet. */
	private boolean queued;
	/** The program whose arrays were last made to begin at the cliff {@link #placedFirst}. */
	private ShaderProgram placed;
	private int placedFirst;
	private final GL30 gl;
	private final VertexArrays arrays;
	private final String path;
	/** The files of a model not read yet, null once it is. */
	private DataSource dataSource;
	private boolean unreadable;

	public void dispose() {
		if (this.dataSource != null) {
			return;
		}
		this.arrays.dispose();
		this.gl.glDeleteBuffer(this.vertexBuffer);
		this.gl.glDeleteBuffer(this.uvBuffer);
		this.gl.glDeleteBuffer(this.normalBuffer);
		this.gl.glDeleteBuffer(this.indexBuffer);
		this.gl.glDeleteBuffer(this.instanceBuffer);
	}

	/** The model is read when the first cliff of the map takes it: a map has few of the hundreds there are. */
	public CliffMesh(final String path, final DataSource dataSource, final GL30 gl) {
		this.path = path;
		this.dataSource = dataSource;
		this.gl = gl;
		this.arrays = new VertexArrays(gl);
	}

	void load() throws IOException {
		if (this.dataSource == null) {
			return;
		}
		final DataSource dataSource = this.dataSource;
		final String path = this.path;
		if (path.endsWith(".mdx") || path.endsWith(".MDX")) {
			final java.nio.ByteBuffer bytes = dataSource.read(path);
			if (bytes == null) {
				throw new java.io.FileNotFoundException(path + " (not in the game data)");
			}
			final MdlxModel model = new MdlxModel(bytes);
			if (model.getGeosets().isEmpty()) {
				throw new IOException(path + " is a cliff model without geometry");
			}
			final MdlxGeoset geoset = model.getGeosets().get(0);
			if (!isWhole(geoset)) {
				throw new IOException(path + " is a cliff model with parts missing");
			}

			this.vertexBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.vertexBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getVertices().length * 4,
					RenderMathUtils.wrap(geoset.getVertices()), GL20.GL_STATIC_DRAW);

			this.uvBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.uvBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getUvSets()[0].length * 4,
					RenderMathUtils.wrap(geoset.getUvSets()[0]), GL20.GL_STATIC_DRAW);

			this.normalBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.normalBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getNormals().length * 4,
					RenderMathUtils.wrap(geoset.getNormals()), GL20.GL_STATIC_DRAW);

			this.instanceBuffer = gl.glGenBuffer();

			for (final float way : geoset.getVertices()) {
				this.reach = Math.max(this.reach, Math.abs(way));
			}
			this.indices = geoset.getFaces().length;
			this.indexBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.indexBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getFaces().length * 2,
					RenderMathUtils.wrapFaces(geoset.getFaces()), GL20.GL_STATIC_DRAW);
		}
		this.dataSource = null;
	}

	/** Whether every corner a face names has all the buffers are read for. */
	private static boolean isWhole(final MdlxGeoset geoset) {
		final int points = geoset.getVertices().length / 3;
		if ((geoset.getNormals().length < (points * 3)) || (geoset.getUvSets().length == 0)
				|| (geoset.getUvSets()[0].length < (points * 2))) {
			return false;
		}
		for (final short point : geoset.getFaces()) {
			if ((point & 0xFFFF) >= points) {
				return false;
			}
		}
		return true;
	}

	/** @return false, and says why once, for a model that is missing or damaged: its cliffs are not drawn */
	boolean loadIfWhole() {
		if (this.unreadable) {
			return false;
		}
		try {
			load();
		}
		catch (final IOException | RuntimeException e) {
			this.unreadable = true;
			DataErrors.report(DataErrors.BAD_ENTRY, "cliff model " + this.path,
					"The cliff model " + this.path + " is not drawn: " + e);
		}
		return !this.unreadable;
	}

	public void renderQueue(final float[] position) {
		if ((this.renderJobCount + 4) > this.renderJobs.length) {
			this.renderJobs = Arrays.copyOf(this.renderJobs, this.renderJobs.length * 2);
		}
		System.arraycopy(position, 0, this.renderJobs, this.renderJobCount, 4);
		addToGroup(this.renderJobCount / 4, position[0], position[1]);
		this.renderJobCount += 4;
		this.queued = true;
	}

	private void addToGroup(final int cliff, final float column, final float row) {
		final int group = (cliff / GROUP) * 4;
		if (group == this.groups.length) {
			this.groups = Arrays.copyOf(this.groups, this.groups.length * 2);
		}
		final boolean first = (cliff % GROUP) == 0;
		this.groups[group] = first ? column : Math.min(this.groups[group], column);
		this.groups[group + 1] = first ? row : Math.min(this.groups[group + 1], row);
		this.groups[group + 2] = first ? column : Math.max(this.groups[group + 2], column);
		this.groups[group + 3] = first ? row : Math.max(this.groups[group + 3], row);
	}

	private boolean isGroupInView(final int cliff, final MarkView view, final float originX, final float originY) {
		final int group = (cliff / GROUP) * 4;
		return view.mayShow((originX + (this.groups[group] * 128)) - this.reach,
				(originY + (this.groups[group + 1] * 128)) - this.reach,
				originX + (this.groups[group + 2] * 128) + this.reach,
				originY + (this.groups[group + 3] * 128) + this.reach, view.getLowest() - (2 * this.reach),
				view.getHighest() + this.reach);
	}

	/** Takes the cliffs back that are drawn of the model. */
	void clearQueue() {
		this.renderJobCount = 0;
		this.queued = false;
	}

	/** Draws the cliffs from the first to the last in view, in the order they were queued in; see {@link #render}. */
	void renderInView(final ShaderProgram cliffShader, final MarkView view, final float originX, final float originY) {
		int end = this.renderJobCount / 4;
		int first = 0;
		while ((first < end) && !isGroupInView(first, view, originX, originY)) {
			first += GROUP;
		}
		if (first >= end) {
			return;
		}
		int last = ((end - 1) / GROUP) * GROUP;
		while ((last > first) && !isGroupInView(last, view, originX, originY)) {
			end = last;
			last -= GROUP;
		}
		render(cliffShader, first, end - first);
	}

	/**
	 * Draws the cliffs queued so far, the same ones each time. Leaves its own vertex array object bound; the caller
	 * goes back to the one everything else is drawn with.
	 */
	public void render(final ShaderProgram cliffShader) {
		if (this.renderJobCount > 0) {
			render(cliffShader, 0, this.renderJobCount / 4);
		}
	}

	private void render(final ShaderProgram cliffShader, final int first, final int count) {
		final int jobCount = this.renderJobCount;
		if (this.queued) {
			this.queued = false;
			final FloatBuffer upload = ByteBuffer.allocateDirect(jobCount * 4).order(ByteOrder.nativeOrder())
					.asFloatBuffer();
			upload.put(this.renderJobs, 0, jobCount);
			upload.flip();
			this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.instanceBuffer);
			this.gl.glBufferData(GL20.GL_ARRAY_BUFFER, jobCount * 4, upload, GL20.GL_STATIC_DRAW);
		}

		if (this.arrays.bind(cliffShader)) {
			setUpArrays(cliffShader);
			this.placed = null;
		}
		if ((this.placed != cliffShader) || (this.placedFirst != first)) {
			this.placed = cliffShader;
			this.placedFirst = first;
			this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.instanceBuffer);
			this.gl.glVertexAttribPointer(cliffShader.getAttributeLocation("vOffset"), 4, GL20.GL_FLOAT, false, 0,
					first * 16);
		}
		PerfStats.draw();
		this.gl.glDrawElementsInstanced(GL20.GL_TRIANGLES, this.indices, GL30.GL_UNSIGNED_SHORT, 0, count);
	}

	private void setUpArrays(final ShaderProgram cliffShader) {
		array(cliffShader, "vPosition", this.vertexBuffer, 3);
		array(cliffShader, "vUV", this.uvBuffer, 2);
		array(cliffShader, "vNormal", this.normalBuffer, 3);
		array(cliffShader, "vOffset", this.instanceBuffer, 4);
		this.gl.glVertexAttribDivisor(cliffShader.getAttributeLocation("vOffset"), 1);
		this.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, this.indexBuffer);
	}

	private void array(final ShaderProgram cliffShader, final String name, final int buffer, final int floats) {
		final int location = cliffShader.getAttributeLocation(name);
		this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, buffer);
		this.gl.glEnableVertexAttribArray(location);
		this.gl.glVertexAttribPointer(location, floats, GL20.GL_FLOAT, false, 0, 0);
	}
}

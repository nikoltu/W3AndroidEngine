package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;

/** Draws the {@link RibbonBand}s that {@link SeeThroughRuns} put into the buffer of the see-through things. */
final class RibbonBandDrawer {
	/** Below this alpha a ribbon of a model file with an alpha key is not drawn either. */
	private static final float KEY = 0.75f;

	static final String VERTEX = "\r\n" + //
			"    uniform mat4 u_mvp;\r\n" + //
			"    attribute vec3 a_position;\r\n" + //
			"    attribute vec2 a_uv;\r\n" + //
			"    attribute vec4 a_color;\r\n" + //
			"    varying vec2 v_texcoord;\r\n" + //
			"    varying vec4 v_color;\r\n" + //
			"    varying vec3 v_fogPos;\r\n" + //
			"    void main() {\r\n" + //
			"      v_texcoord = a_uv;\r\n" + //
			"      v_color = a_color;\r\n" + //
			"      v_fogPos = a_position;\r\n" + //
			"      gl_Position = u_mvp * vec4(a_position, 1.0);\r\n" + //
			"    }";
	static final String FRAGMENT = "\r\n" + //
			"    uniform sampler2D u_texture;\r\n" + //
			"    uniform float u_leastAlpha;\r\n" + //
			"    uniform bool u_adds;\r\n" + //
			"    uniform bool u_unfogged;\r\n" + //
			"    uniform vec4 u_fogColor;\r\n" + //
			"    uniform vec4 u_fogParams;\r\n" + //
			"    uniform vec4 u_fogHeight;\r\n" + //
			"    uniform vec3 u_fogOrigin;\r\n" + //
			"    varying vec2 v_texcoord;\r\n" + //
			"    varying vec4 v_color;\r\n" + //
			"    varying vec3 v_fogPos;\r\n" + //
			"    void main() {\r\n" + //
			"      vec4 color = texture2D(u_texture, v_texcoord) * v_color;\r\n" + //
			"      if (color.a < u_leastAlpha) {\r\n" + //
			"        discard;\r\n" + //
			"      }\r\n" + //
			Shaders.fogSystem(true, "!u_adds") + //
			"      gl_FragColor = color;\r\n" + //
			"    }";

	/** Where the program has its values, found once each time it is linked. */
	private static final class Locations {
		private final int links;
		private final int mvp;
		private final int texture;
		private final int leastAlpha;
		private final int adds;
		private final int unfogged;
		private final int fogColor;
		private final int fogParams;
		private final int fogHeight;
		private final int fogOrigin;
		private final int position;
		private final int uv;
		private final int color;

		private Locations(final CachedShaderProgram program) {
			this.links = program.getLinks();
			this.mvp = program.fetchUniformLocation("u_mvp", false);
			this.texture = program.fetchUniformLocation("u_texture", false);
			this.leastAlpha = program.fetchUniformLocation("u_leastAlpha", false);
			this.adds = program.fetchUniformLocation("u_adds", false);
			this.unfogged = program.fetchUniformLocation("u_unfogged", false);
			this.fogColor = program.fetchUniformLocation("u_fogColor", false);
			this.fogParams = program.fetchUniformLocation("u_fogParams", false);
			this.fogHeight = program.fetchUniformLocation("u_fogHeight", false);
			this.fogOrigin = program.fetchUniformLocation("u_fogOrigin", false);
			this.position = program.getAttributeLocation("a_position");
			this.uv = program.getAttributeLocation("a_uv");
			this.color = program.getAttributeLocation("a_color");
		}
	}

	private ShaderProgram program;
	private boolean refused;
	private Locations locations;
	private VertexArrays arrays;

	/** Whether bands can be drawn; the first time their program is compiled. */
	boolean isReady(final WebGL webGL) {
		if ((this.program == null) && !this.refused) {
			this.refused = !webGL.compileOptional("The ribbons of Reforged effects",
					() -> this.program = webGL.createShaderProgram(VERTEX, FRAGMENT));
		}
		return this.program != null;
	}

	/** Draws a band whose corners are in the buffer; the vertex array object of the screen is bound before and after. */
	void draw(final ModelViewer viewer, final Matrix4 mvp, final FogSettings fog, final RibbonBand band) {
		final GL20 gl = viewer.gl;
		DrawState.depthMask(gl, false);
		DrawState.blend(gl, true);
		DrawState.cullFace(gl, false);
		DrawState.depthTest(gl, true);
		final boolean adds = band.blend == RibbonBand.Blend.ADDITIVE;
		final int[] factors = adds ? FilterMode.ADDITIVE_ALPHA : FilterMode.BLEND;
		DrawState.blendFunc(gl, factors[0], factors[1]);

		final ShaderProgram program = this.program;
		viewer.webGL.useProgramWithOwnArrays(program);
		final CachedShaderProgram cached = (CachedShaderProgram) program;
		if ((this.locations == null) || (this.locations.links != cached.getLinks())) {
			this.locations = new Locations(cached);
		}
		final Locations at = this.locations;
		viewer.webGL.bindTexture(band.texture, 0);
		program.setUniformMatrix(at.mvp, mvp);
		program.setUniformi(at.texture, 0);
		program.setUniformf(at.leastAlpha, band.blend == RibbonBand.Blend.ALPHA_KEY ? KEY : 0f);
		program.setUniformi(at.adds, adds ? 1 : 0);
		program.setUniformi(at.unfogged, band.unfogged ? 1 : 0);
		fog.uploadUniforms(program, at.fogColor, at.fogParams, at.fogHeight, at.fogOrigin);

		final int screenArrays = viewer.screenVertexArray();
		if (this.arrays == null) {
			this.arrays = new VertexArrays(Gdx.gl30);
		}
		if (this.arrays.bind(at)) {
			gl.glEnableVertexAttribArray(at.position);
			gl.glEnableVertexAttribArray(at.uv);
			gl.glEnableVertexAttribArray(at.color);
		}
		viewer.emitterStream.bind();
		final int stride = RibbonBand.CORNER_FLOATS * 4;
		final int from = band.firstFloat * 4;
		gl.glVertexAttribPointer(at.position, 3, GL20.GL_FLOAT, false, stride, from);
		gl.glVertexAttribPointer(at.uv, 2, GL20.GL_FLOAT, false, stride, from + (3 * 4));
		gl.glVertexAttribPointer(at.color, 4, GL20.GL_FLOAT, false, stride, from + (5 * 4));
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLES, 0, band.corners);
		Gdx.gl30.glBindVertexArray(screenArrays);
	}

	void dispose() {
		if (this.arrays != null) {
			this.arrays.dispose();
		}
	}
}

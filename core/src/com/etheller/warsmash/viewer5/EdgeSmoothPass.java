package com.etheller.warsmash.viewer5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Smooths the edges of the finished picture of the world, before the interface is drawn over it. The picture is taken
 * from the screen, so it does not matter whether it was drawn there, stretched from a smaller size or made from half
 * floats. Where the brightness of a pixel's neighbours differs, it takes the mean of a few places along the edge that
 * runs through it; every other pixel stays as it is.
 */
final class EdgeSmoothPass {
	private static final String VERTEX = "    attribute vec2 a_position;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    void main() {\r\n" + //
			"      v_uv = a_position * 0.5 + 0.5;\r\n" + //
			"      gl_Position = vec4(a_position, 0.0, 1.0);\r\n" + //
			"    }";

	private static final String FRAGMENT = "    uniform sampler2D u_scene;\r\n" + //
			"    uniform vec2 u_texel;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    const vec3 LUMA = vec3(0.30, 0.59, 0.11);\r\n" + //
			"    vec3 at(vec2 offset) {\r\n" + //
			"      return texture2D(u_scene, v_uv + offset * u_texel).rgb;\r\n" + //
			"    }\r\n" + //
			"    void main() {\r\n" + //
			"      vec3 here = at(vec2(0.0));\r\n" + //
			"      float middle = dot(here, LUMA);\r\n" + //
			"      float n = dot(at(vec2(0.0, 1.0)), LUMA);\r\n" + //
			"      float s = dot(at(vec2(0.0, -1.0)), LUMA);\r\n" + //
			"      float w = dot(at(vec2(-1.0, 0.0)), LUMA);\r\n" + //
			"      float e = dot(at(vec2(1.0, 0.0)), LUMA);\r\n" + //
			"      float low = min(middle, min(min(n, s), min(w, e)));\r\n" + //
			"      float high = max(middle, max(max(n, s), max(w, e)));\r\n" + //
			"      if (high - low < max(0.0312, high * 0.125)) {\r\n" + //
			"        gl_FragColor = vec4(here, 1.0);\r\n" + //
			"        return;\r\n" + //
			"      }\r\n" + //
			"      float nw = dot(at(vec2(-1.0, 1.0)), LUMA);\r\n" + //
			"      float ne = dot(at(vec2(1.0, 1.0)), LUMA);\r\n" + //
			"      float sw = dot(at(vec2(-1.0, -1.0)), LUMA);\r\n" + //
			"      float se = dot(at(vec2(1.0, -1.0)), LUMA);\r\n" + //
			"      vec2 along = vec2((sw + se) - (nw + ne), (ne + se) - (nw + sw));\r\n" + //
			"      float damp = max((nw + ne + sw + se) * 0.03125, 0.0078125);\r\n" + //
			"      along = clamp(along / (min(abs(along.x), abs(along.y)) + damp), -8.0, 8.0);\r\n" + //
			"      vec3 inner = 0.5 * (at(along * -0.1666667) + at(along * 0.1666667));\r\n" + //
			"      vec3 outer = 0.5 * inner + 0.25 * (at(along * -0.5) + at(along * 0.5));\r\n" + //
			"      low = min(low, min(min(nw, ne), min(sw, se)));\r\n" + //
			"      high = max(high, max(max(nw, ne), max(sw, se)));\r\n" + //
			"      float reached = dot(outer, LUMA);\r\n" + //
			"      gl_FragColor = vec4((reached < low) || (reached > high) ? inner : outer, 1.0);\r\n" + //
			"    }";

	private ShaderProgram shader;
	private int quadBuffer;
	private int picture;
	private int width;
	private int height;
	/** Changes with every picture made, as a new one can get the name of one that is gone. */
	private int made;
	/** Pictures of so many pixels or more are not tried again: the memory did not do for one of this size. */
	private long failedFrom = Long.MAX_VALUE;
	/** The GL these were made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;

	/** @param world the world camera's rectangle on the screen, which is bound */
	void draw(final WebGL webGL, final Rectangle world) {
		final GL30 gl = Gdx.gl30;
		prepare(webGL);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		if (!takePicture(gl, (int) world.x, (int) world.y, (int) world.width, (int) world.height)) {
			return;
		}
		final boolean scissor = gl.glIsEnabled(GL20.GL_SCISSOR_TEST);
		final boolean depth = gl.glIsEnabled(GL20.GL_DEPTH_TEST);
		final boolean blend = gl.glIsEnabled(GL20.GL_BLEND);
		final boolean cull = gl.glIsEnabled(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glDisable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(false);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_BLEND);
		gl.glColorMask(true, true, true, true);
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
		gl.glViewport((int) world.x, (int) world.y, this.width, this.height);
		webGL.useShaderProgram(this.shader);
		this.shader.setUniformi("u_scene", 0);
		this.shader.setUniformf("u_texel", 1f / this.width, 1f / this.height);
		this.shader.setVertexAttribute("a_position", 2, GL20.GL_FLOAT, false, 0, 0);
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);

		gl.glDepthMask(true);
		if (scissor) {
			gl.glEnable(GL20.GL_SCISSOR_TEST);
		}
		if (depth) {
			gl.glEnable(GL20.GL_DEPTH_TEST);
		}
		if (blend) {
			gl.glEnable(GL20.GL_BLEND);
		}
		if (cull) {
			gl.glEnable(GL20.GL_CULL_FACE);
		}
	}

	/** Copies the part of the screen into the texture, which is left bound; false when the memory does not do for it. */
	private boolean takePicture(final GL30 gl, final int x, final int y, final int wantedWidth, final int wantedHeight) {
		final long pixels = (long) wantedWidth * wantedHeight;
		if ((pixels <= 0) || (pixels >= this.failedFrom)) {
			release();
			return false;
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
		if ((this.picture != 0) && (this.width == wantedWidth) && (this.height == wantedHeight)) {
			gl.glBindTexture(GL20.GL_TEXTURE_2D, this.picture);
			gl.glCopyTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, x, y, wantedWidth, wantedHeight);
			return true;
		}
		release();
		TargetMemory.begin(gl);
		this.picture = gl.glGenTexture();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.picture);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		// The driver takes the screen's own colour format; a phone's screen has no alpha and cannot be copied to a
		// format that has.
		gl.glCopyTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGB, x, y, wantedWidth, wantedHeight, 0);
		if (TargetMemory.ranOut(gl)) {
			Log.error("No memory for the smoothing of edges; drawing without it");
			this.failedFrom = pixels;
			release();
			return false;
		}
		this.width = wantedWidth;
		this.height = wantedHeight;
		this.made++;
		return true;
	}

	/** The copy of the screen, which is only needed from the end of the world on; 0 without one of at least this size. */
	int getPicture(final int leastWidth, final int leastHeight) {
		return (leastWidth <= this.width) && (leastHeight <= this.height) ? this.picture : 0;
	}

	int getMade() {
		return this.made;
	}

	/** Compiles the program; before the first picture the loading screen does it. */
	void prepare(final WebGL webGL) {
		if (this.shader == null) {
			this.shader = webGL.createShaderProgram(VERTEX, FRAGMENT);
		}
		if (this.quadBuffer == 0) {
			final GL30 gl = Gdx.gl30;
			this.gl = gl;
			this.quadBuffer = gl.glGenBuffer();
			final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
			quad.put(new float[] { -1, -1, 1, -1, -1, 1, 1, 1 }).flip();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, 32, quad, GL20.GL_STATIC_DRAW);
		}
	}

	boolean isPrepared() {
		return this.quadBuffer != 0;
	}

	private void release() {
		if (this.picture != 0) {
			this.gl.glDeleteTexture(this.picture);
			this.picture = 0;
		}
	}

	void dispose() {
		release();
		if (this.quadBuffer != 0) {
			this.gl.glDeleteBuffer(this.quadBuffer);
			this.quadBuffer = 0;
		}
	}
}

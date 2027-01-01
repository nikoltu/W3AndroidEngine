package com.etheller.warsmash.viewer5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Blurs what of the finished world lies nearer or farther than the distance a script set the camera's focus to. Each
 * pixel is averaged with those around it on a spiral, as far out as it is out of focus itself.
 */
final class DepthOfFieldPass {
	/** The widest blur, as a part of the picture's height; the unit of the script's scale is not known, so tune here. */
	static final float MAX_RADIUS = 0.015f;
	static final int MAX_SAMPLES = 64;
	/** The distance the sky counts as, in units of the world. */
	static final float SKY_DISTANCE = 10000f;

	private static final String FRAGMENT = AmbientOcclusionPass.HEAD + //
			"uniform sampler2D u_picture;\r\n" + //
			"uniform ivec2 u_size;\r\n" + //
			"uniform vec2 u_focus;\r\n" + //
			"uniform float u_maxRadius;\r\n" + //
			"const float MAX_SAMPLES = " + MAX_SAMPLES + ".0;\r\n" + //
			"const float SKY = 1.0 / " + SKY_DISTANCE + ";\r\n" + //
			"const float TURN = 2.399963;\r\n" + //
			"// one over the distance, and the blur in pixels; what the interface covers has none\r\n" + //
			"vec2 blurAt(ivec2 pixel) {\r\n" + //
			"  float raw = rawAt(pixel);\r\n" + //
			"  float near = raw >= 1.0 ? SKY : u_linear.x + u_linear.y * (raw - 1.0);\r\n" + //
			"  float blur = raw <= 0.0 ? 0.0 : abs(clamp((u_focus.x - near) * u_focus.y, -1.0, 1.0));\r\n" + //
			"  return vec2(near, blur * u_maxRadius);\r\n" + //
			"}\r\n" + //
			"void main() {\r\n" + //
			"  ivec2 pixel = ivec2(gl_FragCoord.xy) - u_origin;\r\n" + //
			"  vec2 centre = blurAt(pixel);\r\n" + //
			"  vec4 colour = texelFetch(u_picture, pixel, 0);\r\n" + //
			"  float count = 1.0;\r\n" + //
			"  // a pixel, or as much more as the samples need to reach the limit\r\n" + //
			"  float pace = max(1.0, sqrt(MAX_SAMPLES * MAX_SAMPLES + centre.y * centre.y) - MAX_SAMPLES);\r\n" + //
			"  float radius = pace;\r\n" + //
			"  float angle = 0.0;\r\n" + //
			"  while ((radius <= centre.y) && (count <= MAX_SAMPLES)) {\r\n" + //
			"    vec2 offset = vec2(cos(angle), sin(angle)) * radius;\r\n" + //
			"    ivec2 place = clamp(pixel + ivec2(floor(offset + 0.5)), ivec2(0), u_size - 1);\r\n" + //
			"    vec2 one = blurAt(place);\r\n" + //
			"    float blur = one.x > centre.x ? min(one.y, centre.y) : one.y;\r\n" + //
			"    float weight = smoothstep(0.0, 1.0, blur - (radius - 0.5));\r\n" + //
			"    colour += mix(colour / count, texelFetch(u_picture, place, 0), weight);\r\n" + //
			"    count += 1.0;\r\n" + //
			"    angle += TURN;\r\n" + //
			"    radius += pace / radius;\r\n" + //
			"  }\r\n" + //
			"  FragColor = colour / count;\r\n" + //
			"}";

	private ShaderProgram shader;
	private int quadBuffer;
	/** The picture as it was before the blur, which is drawn over it. */
	private int framebuffer;
	private int texture;
	private int width;
	private int height;
	private boolean halfFloats;
	/** Whose picture is used in place of an own one, or null, and which of its pictures that was. */
	private EdgeSmoothPass lender;
	private int lentPicture;
	private boolean lentUnfit;
	/** The GL these were made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;

	/** How far out of focus something so far away is: from -1 for the nearest over 0 to 1. */
	static float circleOfConfusion(final float focus, final float distance, final float scale) {
		return Math.max(-1f, Math.min(1f, ((1f / focus) - (1f / distance)) * scale));
	}

	/**
	 * @param colour      a framebuffer with the picture without its depth, as that is read meanwhile; left bound
	 * @param depth       the texture with the depth
	 * @param halfFloats  what the picture holds
	 * @param sceneHeight the height of the whole picture
	 * @param renderScale the scale the scenes drew with, see {@link Scene#scaled}
	 * @param edges       the smoothing of the edges, whose picture is free until the end of the world, or null
	 * @return false when the device cannot make the copy of the picture
	 */
	boolean draw(final WebGL webGL, final Camera camera, final float renderScale, final int colour, final int depth,
			final boolean halfFloats, final int sceneHeight, final float focus, final float scale,
			final EdgeSmoothPass edges) {
		final GL30 gl = Gdx.gl30;
		final Rectangle world = camera.rect;
		final int x = Scene.scaled(world.x, renderScale);
		final int y = Scene.scaled(world.y, renderScale);
		final int wantedWidth = Math.max(1, Scene.scaled(world.width, renderScale));
		final int wantedHeight = Math.max(1, Scene.scaled(world.height, renderScale));
		prepare(webGL);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		// a screen's picture has no room for half floats
		if (!makeTarget(gl, wantedWidth, wantedHeight, halfFloats, halfFloats || this.lentUnfit ? null : edges)) {
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, colour);
			return false;
		}
		final boolean blend = gl.glIsEnabled(GL20.GL_BLEND);
		final boolean cull = gl.glIsEnabled(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glDisable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(false);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_BLEND);
		gl.glColorMask(true, true, true, true);
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, colour);
		gl.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.framebuffer);
		// a phone's chip would fetch what is copied over from the memory
		gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
		gl.glBlitFramebuffer(x, y, x + this.width, y + this.height, 0, 0, this.width, this.height,
				GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);

		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, colour);
		gl.glViewport(x, y, this.width, this.height);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, depth);
		gl.glActiveTexture(GL20.GL_TEXTURE0 + 1);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);
		AmbientOcclusionPass.begin(webGL, this.shader, camera.projection().val, x, y);
		this.shader.setUniformi("u_picture", 1);
		this.shader.setUniformi("u_size", this.width, this.height);
		this.shader.setUniformf("u_focus", 1f / focus, scale);
		this.shader.setUniformf("u_maxRadius", MAX_RADIUS * sceneHeight);
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);

		gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
		gl.glEnable(GL20.GL_SCISSOR_TEST);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(true);
		if (blend) {
			gl.glEnable(GL20.GL_BLEND);
		}
		if (cull) {
			gl.glEnable(GL20.GL_CULL_FACE);
		}
		return true;
	}

	private boolean makeTarget(final GL30 gl, final int wantedWidth, final int wantedHeight,
			final boolean wantHalfFloats, final EdgeSmoothPass edges) {
		final int lent = edges == null ? 0 : edges.getPicture(wantedWidth, wantedHeight);
		final EdgeSmoothPass from = lent == 0 ? null : edges;
		if ((this.framebuffer != 0) && (this.width == wantedWidth) && (this.height == wantedHeight)
				&& (this.halfFloats == wantHalfFloats) && (this.lender == from)
				&& ((from == null) || (this.lentPicture == from.getMade()))) {
			return true;
		}
		release();
		TargetMemory.begin(gl);
		this.framebuffer = gl.glGenFramebuffer();
		this.lender = from;
		if (from != null) {
			this.lentPicture = from.getMade();
			this.texture = lent;
		}
		else {
			this.texture = gl.glGenTexture();
			gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
			gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, wantHalfFloats ? GL30.GL_RGBA16F : GL30.GL_RGBA8, wantedWidth,
					wantedHeight, 0, GL20.GL_RGBA, wantHalfFloats ? GL30.GL_HALF_FLOAT : GL20.GL_UNSIGNED_BYTE, null);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
		gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, this.texture, 0);
		final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
		if (TargetMemory.ranOut(gl) || (status != GL20.GL_FRAMEBUFFER_COMPLETE)) {
			release();
			if (from != null) {
				this.lentUnfit = true;
				return makeTarget(gl, wantedWidth, wantedHeight, wantHalfFloats, null);
			}
			return false;
		}
		this.width = wantedWidth;
		this.height = wantedHeight;
		this.halfFloats = wantHalfFloats;
		return true;
	}

	/** Compiles the program; before the first picture the loading screen does it. */
	void prepare(final WebGL webGL) {
		if (this.shader == null) {
			this.shader = webGL.createShaderProgram(AmbientOcclusionPass.VERTEX, FRAGMENT);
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
		if (this.framebuffer != 0) {
			this.gl.glDeleteFramebuffer(this.framebuffer);
			if (this.lender == null) {
				this.gl.glDeleteTexture(this.texture);
			}
			this.lender = null;
			this.framebuffer = 0;
			this.texture = 0;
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

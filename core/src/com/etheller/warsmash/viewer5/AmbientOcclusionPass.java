package com.etheller.warsmash.viewer5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Darkens the places of the solid world that its own surroundings keep the light from: the foot of a wall, the corner
 * between a unit and the ground. How much is hidden is found from the depth of the picture at half its size, and
 * smoothed among the pixels of one surface while the picture is multiplied with it.
 */
final class AmbientOcclusionPass {
	/** How much of the light the hidden part takes away. */
	static final float STRENGTH = 1.2f;
	/** How far away something hides a place, in units of the world. */
	static final float RADIUS = 96f;
	/** What rises so little above the surface hides nothing: the depth is too coarse for it. */
	static final float BIAS = 0.05f;
	static final int SAMPLES = 12;
	/** The most the samples go from their pixel, as a part of the picture's height. */
	static final float MAX_REACH = 0.05f;

	static final String VERTEX = "#version 330 core\r\n" + //
			"in vec2 a_position;\r\n" + //
			"void main() {\r\n" + //
			"  gl_Position = vec4(a_position, 0.0, 1.0);\r\n" + //
			"}";

	static final String HEAD = "#version 330 core\r\n" + //
			"uniform sampler2D u_depth;\r\n" + //
			"uniform ivec2 u_origin;\r\n" + //
			"uniform vec2 u_linear;\r\n" + //
			"out vec4 FragColor;\r\n" + //
			"float rawAt(ivec2 pixel) {\r\n" + //
			"  return texelFetch(u_depth, u_origin + pixel, 0).r;\r\n" + //
			"}\r\n" + //
			"float distanceOf(float raw) {\r\n" + //
			"  return 1.0 / (u_linear.x + u_linear.y * (raw - 1.0));\r\n" + //
			"}\r\n";

	private static final String OCCLUSION_FRAGMENT = HEAD + //
			"uniform ivec2 u_size;\r\n" + //
			"uniform vec2 u_shift;\r\n" + //
			"uniform vec2 u_unproject;\r\n" + //
			"uniform float u_reach;\r\n" + //
			"const int SAMPLES = " + SAMPLES + ";\r\n" + //
			"const float RADIUS = " + RADIUS + ";\r\n" + //
			"const float BIAS = " + BIAS + ";\r\n" + //
			"const float STRENGTH = " + STRENGTH + ";\r\n" + //
			"const float MAX_REACH = " + MAX_REACH + ";\r\n" + //
			"// the angle from one sample to the next, which leaves no spoke\r\n" + //
			"const mat2 TURN = mat2(-0.7373689, 0.6754903, -0.6754903, -0.7373689);\r\n" + //
			"vec3 positionAt(ivec2 pixel) {\r\n" + //
			"  float away = distanceOf(rawAt(pixel));\r\n" + //
			"  vec2 seen = (vec2(pixel) + 0.5) / vec2(u_size) * 2.0 - 1.0;\r\n" + //
			"  return vec3((seen + u_shift) * u_unproject * away, -away);\r\n" + //
			"}\r\n" + //
			"vec3 slope(ivec2 pixel, vec3 centre, ivec2 beside, bool first, bool last) {\r\n" + //
			"  vec3 before = first ? vec3(0.0) : centre - positionAt(pixel - beside);\r\n" + //
			"  vec3 after = last ? vec3(0.0) : positionAt(pixel + beside) - centre;\r\n" + //
			"  return last || (!first && (abs(before.z) < abs(after.z))) ? before : after;\r\n" + //
			"}\r\n" + //
			"void main() {\r\n" + //
			"  ivec2 pixel = min(ivec2(gl_FragCoord.xy) * 2, u_size - 1);\r\n" + //
			"  float raw = rawAt(pixel);\r\n" + //
			"  // the sky, and what the interface covers, where nothing is drawn\r\n" + //
			"  if ((raw <= 0.0) || (raw >= 1.0)) {\r\n" + //
			"    FragColor = vec4(1.0);\r\n" + //
			"    return;\r\n" + //
			"  }\r\n" + //
			"  vec3 centre = positionAt(pixel);\r\n" + //
			"  vec3 normal = normalize(cross(\r\n" + //
			"      slope(pixel, centre, ivec2(1, 0), pixel.x == 0, pixel.x == u_size.x - 1),\r\n" + //
			"      slope(pixel, centre, ivec2(0, 1), pixel.y == 0, pixel.y == u_size.y - 1)));\r\n" + //
			"  float reach = min(u_reach / -centre.z, MAX_REACH * float(u_size.y));\r\n" + //
			"  ivec2 cell = ivec2(gl_FragCoord.xy) & 3;\r\n" + //
			"  float turn = float((cell.x * 4 + cell.y * 9) & 15) * 0.3926991;\r\n" + //
			"  vec2 along = vec2(cos(turn), sin(turn));\r\n" + //
			"  float sum = 0.0;\r\n" + //
			"  for (int i = 0; i < SAMPLES; i++) {\r\n" + //
			"    vec2 offset = along * (reach * (float(i) + 0.5) / float(SAMPLES));\r\n" + //
			"    vec3 v = positionAt(clamp(pixel + ivec2(floor(offset + 0.5)), ivec2(0), u_size - 1)) - centre;\r\n" + //
			"    float far = max(length(v), 0.0001);\r\n" + //
			"    sum += max(0.0, dot(normal, v) / far - BIAS) * clamp(1.0 - far / RADIUS, 0.0, 1.0);\r\n" + //
			"    along = TURN * along;\r\n" + //
			"  }\r\n" + //
			"  float share = min(-centre.z * u_linear.x, 0.999) * 255.0;\r\n" + //
			"  FragColor = vec4(clamp(1.0 - STRENGTH * sum / float(SAMPLES), 0.0, 1.0), floor(share) / 255.0, fract(share), 1.0);\r\n" + //
			"}";

	private static final String APPLY_FRAGMENT = HEAD + //
			Shaders.FOG_UNIFORMS + //
			"uniform vec2 u_size;\r\n" + //
			"uniform vec2 u_shift;\r\n" + //
			"uniform vec2 u_unproject;\r\n" + //
			"uniform mat4 u_view;\r\n" + //
			"uniform sampler2D u_occlusion;\r\n" + //
			"const float SAME_SURFACE = " + (RADIUS / 2) + ";\r\n" + //
			"void main() {\r\n" + //
			"  ivec2 pixel = ivec2(gl_FragCoord.xy) - u_origin;\r\n" + //
			"  float raw = rawAt(pixel);\r\n" + //
			"  if ((raw <= 0.0) || (raw >= 1.0)) {\r\n" + //
			"    FragColor = vec4(1.0);\r\n" + //
			"    return;\r\n" + //
			"  }\r\n" + //
			"  float away = distanceOf(raw);\r\n" + //
			"  ivec2 first = (pixel >> 1) - 1;\r\n" + //
			"  ivec2 last = textureSize(u_occlusion, 0) - 1;\r\n" + //
			"  float sum = 0.0;\r\n" + //
			"  float weights = 0.0;\r\n" + //
			"  for (int y = 0; y < 4; y++) {\r\n" + //
			"    for (int x = 0; x < 4; x++) {\r\n" + //
			"      vec3 one = texelFetch(u_occlusion, clamp(first + ivec2(x, y), ivec2(0), last), 0).rgb;\r\n" + //
			"      float weight = max(0.0, 1.0 - abs((one.g + one.b / 255.0) / u_linear.x - away) / SAME_SURFACE);\r\n" + //
			"      sum += weight * one.r;\r\n" + //
			"      weights += weight;\r\n" + //
			"    }\r\n" + //
			"  }\r\n" + //
			"  vec4 color = vec4(vec3(weights > 0.001 ? sum / weights : 1.0), 1.0);\r\n" + //
			"  // the fog lies before the corners\r\n" + //
			"  vec2 seen = ((vec2(pixel) + 0.5) / u_size * 2.0 - 1.0 + u_shift) * u_unproject * away;\r\n" + //
			"  vec3 v_fogPos = u_fogOrigin + vec3(vec4(seen, -away, 0.0) * u_view);\r\n" + //
			Shaders.fogSystem(null, null).replace("1.0 / gl_FragCoord.w", "away") + //
			"  FragColor = color;\r\n" + //
			"}";

	private ShaderProgram occlusionShader;
	private ShaderProgram applyShader;
	private int quadBuffer;
	private int framebuffer;
	private int texture;
	private int width;
	private int height;
	/** The GL these were made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;

	/**
	 * Multiplies the solid world drawn so far with the light that reaches it.
	 *
	 * @param fog    the fog the world was drawn in
	 * @param scene  the framebuffer with the picture and its depth, which is bound again at the end
	 * @param colour a framebuffer with the same picture without its depth, as that is read meanwhile
	 * @param depth  the texture with the depth
	 * @param scale  the scale the scenes drew with, see {@link Scene#scaled}
	 * @return false when the device cannot make the target for it
	 */
	boolean draw(final WebGL webGL, final Camera camera, final FogSettings fog, final float scale, final int scene, final int colour,
			final int depth) {
		final GL30 gl = Gdx.gl30;
		final Rectangle world = camera.rect;
		final int x = Scene.scaled(world.x, scale);
		final int y = Scene.scaled(world.y, scale);
		final int sceneWidth = Math.max(1, Scene.scaled(world.width, scale));
		final int sceneHeight = Math.max(1, Scene.scaled(world.height, scale));
		prepare(webGL);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		if (!makeTarget(gl, (sceneWidth + 1) / 2, (sceneHeight + 1) / 2)) {
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, scene);
			return false;
		}
		final boolean cull = gl.glIsEnabled(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glDisable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(false);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_BLEND);
		gl.glColorMask(true, true, true, true);
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.quadBuffer);

		final float[] projection = camera.projection().val;
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
		// a phone's chip would fetch what is drawn over from the memory
		gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
		gl.glViewport(0, 0, this.width, this.height);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, depth);
		begin(webGL, this.occlusionShader, projection, x, y);
		this.occlusionShader.setUniformi("u_size", sceneWidth, sceneHeight);
		this.occlusionShader.setUniformf("u_shift", projection[Matrix4.M02], projection[Matrix4.M12]);
		this.occlusionShader.setUniformf("u_unproject", 1f / projection[Matrix4.M00], 1f / projection[Matrix4.M11]);
		this.occlusionShader.setUniformf("u_reach", RADIUS * projection[Matrix4.M11] * 0.5f * sceneHeight);
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);

		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, colour);
		gl.glViewport(x, y, sceneWidth, sceneHeight);
		gl.glEnable(GL20.GL_SCISSOR_TEST);
		gl.glEnable(GL20.GL_BLEND);
		gl.glBlendFunc(GL20.GL_ZERO, GL20.GL_SRC_COLOR);
		gl.glActiveTexture(GL20.GL_TEXTURE0 + 1);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		begin(webGL, this.applyShader, projection, x, y);
		this.applyShader.setUniformi("u_occlusion", 1);
		this.applyShader.setUniformf("u_size", sceneWidth, sceneHeight);
		this.applyShader.setUniformf("u_shift", projection[Matrix4.M02], projection[Matrix4.M12]);
		this.applyShader.setUniformf("u_unproject", 1f / projection[Matrix4.M00], 1f / projection[Matrix4.M11]);
		this.applyShader.setUniformMatrix("u_view", camera.viewMatrix);
		fog.uploadShare(this.applyShader);
		PerfStats.draw();
		gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, 4);

		gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		// the world goes on being drawn with this depth
		gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, scene);
		gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		gl.glDepthMask(true);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		if (cull) {
			gl.glEnable(GL20.GL_CULL_FACE);
		}
		return true;
	}

	/** Sets what {@link #VERTEX} and {@link #HEAD} read. */
	static void begin(final WebGL webGL, final ShaderProgram shader, final float[] projection, final int x,
			final int y) {
		webGL.useShaderProgram(shader);
		shader.setUniformi("u_depth", 0);
		shader.setUniformi("u_origin", x, y);
		// one over the distance: linear in the depth, and exact for what is far away when counted from the far plane
		shader.setUniformf("u_linear", (1f + projection[Matrix4.M22]) / projection[Matrix4.M23],
				2f / projection[Matrix4.M23]);
		shader.setVertexAttribute("a_position", 2, GL20.GL_FLOAT, false, 0, 0);
	}

	private boolean makeTarget(final GL30 gl, final int wantedWidth, final int wantedHeight) {
		if ((this.framebuffer != 0) && (this.width == wantedWidth) && (this.height == wantedHeight)) {
			return true;
		}
		release();
		TargetMemory.begin(gl);
		this.framebuffer = gl.glGenFramebuffer();
		this.texture = gl.glGenTexture();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, wantedWidth, wantedHeight, 0, GL20.GL_RGBA,
				GL20.GL_UNSIGNED_BYTE, null);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
		gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, this.texture, 0);
		final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
		if (TargetMemory.ranOut(gl) || (status != GL20.GL_FRAMEBUFFER_COMPLETE)) {
			release();
			return false;
		}
		this.width = wantedWidth;
		this.height = wantedHeight;
		return true;
	}

	/** Compiles the programs; before the first picture the loading screen does it. */
	void prepare(final WebGL webGL) {
		if (this.occlusionShader == null) {
			this.occlusionShader = webGL.createShaderProgram(VERTEX, OCCLUSION_FRAGMENT);
			this.applyShader = webGL.createShaderProgram(VERTEX, APPLY_FRAGMENT);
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
			this.gl.glDeleteTexture(this.texture);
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

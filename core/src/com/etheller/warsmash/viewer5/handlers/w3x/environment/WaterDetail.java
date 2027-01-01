package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.HdEnvironmentMaps;

/**
 * The moving waves of the water of the graphics packages, with the surroundings and the sun mirrored in them, and its soft
 * edge with the foam at the shore. The shader is written with the numbers of this class, whose methods work out the same.
 */
final class WaterDetail {
	/** World units of one step of the coordinates of the waves: a terrain cell. */
	static final float CELL = 128f;
	static final float WIDE_SCALE = 0.014f;
	static final float WIDE_SPEED = 0.0035f;
	static final float NARROW_SCALE = 0.12f;
	static final float NARROW_SPEED = 0.03f;
	static final float LEAST_STRENGTH = 0.4f;
	static final float GLINT_EXPONENT = 64f;
	/** World units of depth from which the water is as opaque as it gets, and from which it mirrors all it can. */
	static final float FULL_DEPTH = 72f;
	static final float MIRROR_DEPTH = 45f;
	/** The foam: the depth it ends at in world units, how fast it comes with less depth, and how much it covers. */
	static final float FOAM_DEPTH = 0.6f * MIRROR_DEPTH;
	static final float FOAM_SHARPNESS = 12.5f / 100f;
	static final float FOAM_COVER = 0.6f;
	/** An edge without softness still needs a depth to divide by. */
	private static final float LEAST_EDGE = 0.001f;
	/** A little blurred: the sharpest level flickers in the waves. */
	private static final float MIRROR_LEVEL = 1f;
	/** How far over the horizon the lowest mirrored direction is: at it, the picture blends into the ground. */
	static final float LEAST_RISE = 0.02f;

	private static final int ENVIRONMENT_UNIT = 7;
	private static final int WAVES_UNIT = 8;
	static final int WAVES_SIZE = 256;
	private static final int WAVES = 14;
	/** How steep the sum of the waves is on the whole. */
	private static final double STEEPNESS = 0.35;

	static final String VERTEX_DECLARATIONS = "uniform float u_waterDetail;\r\n" + //
			"out vec3 v_sunDirection;\r\n" + //
			"out vec3 v_sunColor;\r\n";
	/** The light of the day is the first of the lights. */
	static final String VERTEX_MAIN = "	v_sunDirection = vec3(0.0, 0.0, 1.0);\r\n" + //
			"	v_sunColor = vec3(0.0);\r\n" + //
			"	if (u_waterDetail > 0.5 && lightCount > 0.5) {\r\n" + //
			"		float sunRow = 0.5 / lightTextureHeight;\r\n" + //
			"		float sunKind = texture2D(lightTexture, vec2(0.375, sunRow)).x;\r\n" + //
			"		if (sunKind > 0.5 && sunKind < 1.5) {\r\n" + //
			"			vec4 sunColor = texture2D(lightTexture, vec2(0.625, sunRow));\r\n" + //
			"			v_sunDirection = texture2D(lightTexture, vec2(0.125, sunRow)).xyz;\r\n" + //
			"			v_sunColor = min(sunColor.rgb * sunColor.a, 1.0);\r\n" + //
			"		}\r\n" + //
			"	}\r\n";

	static final String PIXEL_DECLARATIONS = "uniform float u_waterDetail;\r\n" + //
			"uniform float u_waterMirror;\r\n" + //
			"uniform float u_waterReflection;\r\n" + //
			"uniform float u_waterGlint;\r\n" + //
			"uniform float u_waveStrength;\r\n" + //
			"uniform vec2 u_waveMoved;\r\n" + //
			"uniform float u_waterEdge;\r\n" + //
			"uniform vec3 u_waterEye;\r\n" + //
			"uniform mat3 u_waterSkyFrame;\r\n" + //
			"uniform sampler2D u_waves;\r\n" + //
			"uniform sampler2D u_waterSky;\r\n" + //
			"in vec3 v_sunDirection;\r\n" + //
			"in vec3 v_sunColor;\r\n" + //
			"vec3 waveNormal(vec2 p, float opacity) {\r\n" + //
			"  vec3 n = texture(u_waves, p * " + WIDE_SCALE + " + u_waveMoved.x).xyz\r\n" + //
			"    + texture(u_waves, (p - 0.5) * " + WIDE_SCALE + " - u_waveMoved.x).xyz\r\n" + //
			"    + texture(u_waves, p * " + NARROW_SCALE + " + u_waveMoved.y).xyz\r\n" + //
			"    + texture(u_waves, (p - 0.5) * " + NARROW_SCALE + " - u_waveMoved.y).xyz;\r\n" + //
			"  n = normalize(n * 2.0 - 4.0);\r\n" + //
			"  float strength = min(opacity * opacity + " + LEAST_STRENGTH + ", 1.0) * u_waveStrength;\r\n" + //
			"  return normalize(mix(vec3(0.0, 0.0, 1.0), n, strength));\r\n" + //
			"}\r\n" + //
			// By the depth in cells.
			"float shoreEdge(float depth) {\r\n" + //
			"  return clamp(depth / u_waterEdge, 0.0, 1.0);\r\n" + //
			"}\r\n" + //
			"float shoreMirror(float depth) {\r\n" + //
			"  return clamp(depth * " + (CELL / MIRROR_DEPTH) + ", 0.0, 1.0);\r\n" + //
			"}\r\n" + //
			"const vec3 FOAM = vec3(0.85, 0.9, 0.95);\r\n" + //
			"float shoreFoam(vec2 p, float depth) {\r\n" + //
			"  float foam = clamp((" + FOAM_DEPTH + " - depth * " + CELL + ") * " + FOAM_SHARPNESS + ", 0.0, 1.0);\r\n" + //
			"  foam *= foam * (3.0 - 2.0 * foam);\r\n" + //
			"  return foam * texture(u_waves, (p - 0.5) * " + NARROW_SCALE + " - u_waveMoved.y).x * " + FOAM_COVER + ";\r\n" + //
			"}\r\n" + //
			// The picture is laid out as the HD models read it, see their sampleEnvironmentMap and skyDirection.
			"vec3 mirroredSky(vec3 direction) {\r\n" + //
			"  vec3 d = u_waterSkyFrame * normalize(vec3(direction.xy, max(direction.z, " + LEAST_RISE + ")));\r\n" + //
			"  vec2 uv = vec2(atan(d.x, -d.z), -asin(clamp(d.y, -1.0, 1.0))) * vec2(0.1591, 0.3183) + 0.5;\r\n" + //
			"  return textureLod(u_waterSky, uv, " + MIRROR_LEVEL + ").rgb;\r\n" + //
			"}\r\n";

	private int waves;
	/** The picture of the waves while it is being worked out, which takes too long for one frame. */
	private WaveNormals making;
	private float wideMoved;
	private float narrowMoved;

	void update(final float deltaTime) {
		this.wideMoved = moved(this.wideMoved, deltaTime, WIDE_SPEED);
		this.narrowMoved = moved(this.narrowMoved, deltaTime, NARROW_SPEED);
	}

	/** The pictures of the waves repeat, so whole steps are left out: a long game would run out of digits. */
	static float moved(final float before, final float seconds, final float speed) {
		return (before + (seconds * speed)) % 1f;
	}

	/** Where the first or the second look at a layer of waves falls in its picture. */
	static float coordinate(final float cells, final float scale, final float moved, final boolean second) {
		return second ? ((cells - 0.5f) * scale) - moved : (cells * scale) + moved;
	}

	static float strength(final float opacity, final float waveStrength) {
		return Math.min((opacity * opacity) + LEAST_STRENGTH, 1f) * waveStrength;
	}

	/** The settings of a map that gives none; its water has a softer edge than the editor's own values make. */
	static int[] settingsOfNoMap() {
		final int[] water = HdWater.defaults();
		water[HdWater.EDGE_SOFTNESS] = 100;
		return water;
	}

	/** The depth in cells within which the water thins out towards the shore. */
	static float edgeDepth(final float softness) {
		return Math.max(LEAST_EDGE, softness * 0.5f);
	}

	/** @param depth in cells, as for the methods below */
	static float opacity(final float depth, final float least, final float most, final float softness) {
		final float share = clamp((depth * CELL) / FULL_DEPTH);
		return (least + ((most - least) * share)) * clamp(depth / edgeDepth(softness));
	}

	static float mirrorShare(final float depth) {
		return clamp((depth * CELL) / MIRROR_DEPTH);
	}

	/** How much foam lies there, before its pattern. */
	static float foam(final float depth) {
		final float foam = clamp((FOAM_DEPTH - (depth * CELL)) * FOAM_SHARPNESS);
		return foam * foam * (3 - (2 * foam));
	}

	/** The direction the shader looks into the surroundings by. */
	static Vector3 mirrored(final Vector3 toEye, final Vector3 normal, final Vector3 out) {
		out.set(normal).scl(2 * normal.dot(toEye)).sub(toEye);
		out.z = Math.max(out.z, LEAST_RISE);
		return out.nor();
	}

	/** The surroundings have no sun at night, and its glint would outshine them. */
	static float glint(final float reflection, final float night) {
		return reflection * (1 - night);
	}

	private static float clamp(final float value) {
		return Math.min(1, Math.max(0, value));
	}

	/**
	 * @param water       the settings of the map
	 * @param environment the picture of the surroundings, or null when the graphics have none
	 * @param night       1 at night, 0 by day
	 */
	void upload(final ShaderProgram shader, final int[] water, final Vector3 eye, final Texture environment,
			final HdEnvironmentMaps sky, final float night) {
		final GL30 gl = Gdx.gl30;
		shader.setUniformf("u_waterReflection", HdWater.reflection(water));
		shader.setUniformf("u_waterGlint", glint(HdWater.reflection(water), night));
		shader.setUniformf("u_waveStrength", HdWater.waveStrength(water));
		shader.setUniformf("u_waterEdge", edgeDepth(HdWater.edgeSoftness(water)));
		shader.setUniformf("u_waveMoved", this.wideMoved, this.narrowMoved);
		shader.setUniformf("u_waterEye", eye.x, eye.y, eye.z);
		shader.setUniformi("u_waves", WAVES_UNIT);
		shader.setUniformi("u_waterSky", ENVIRONMENT_UNIT);
		final boolean mirror = (environment != null) && (sky != null);
		shader.setUniformf("u_waterMirror", mirror ? 1f : 0f);
		if (mirror) {
			gl.glUniformMatrix3fv(shader.fetchUniformLocation("u_waterSkyFrame", false), 1, false, sky.getUprightFrame(),
					0);
			environment.bind(ENVIRONMENT_UNIT);
		}
		gl.glActiveTexture(GL30.GL_TEXTURE0 + WAVES_UNIT);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.waves);
	}

	/** Works a little on what the waves are drawn with; whether all of it is there. */
	boolean goOnPreparing(final GL30 gl) {
		if (this.waves == 0) {
			if (this.making == null) {
				this.making = new WaveNormals(WAVES_SIZE);
			}
			if (!this.making.step()) {
				return false;
			}
			gl.glActiveTexture(GL30.GL_TEXTURE0 + WAVES_UNIT);
			this.waves = createWaves(gl, this.making.normals);
			this.making = null;
		}
		return true;
	}

	private static int createWaves(final GL30 gl, final byte[] normals) {
		final int texture = gl.glGenTexture();
		gl.glBindTexture(GL30.GL_TEXTURE_2D, texture);
		gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, WAVES_SIZE, WAVES_SIZE, 0, GL30.GL_RGBA,
				GL30.GL_UNSIGNED_BYTE, RenderMathUtils.wrap(normals));
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR_MIPMAP_LINEAR);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_LINEAR);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_REPEAT);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_REPEAT);
		gl.glGenerateMipmap(GL30.GL_TEXTURE_2D);
		return texture;
	}

	static byte[] waveNormals(final int size) {
		final WaveNormals making = new WaveNormals(size);
		while (!making.step()) {
			// one wave or some rows after the other
		}
		return making.normals;
	}

	/** Normals of a sum of sine waves that each fit the picture a whole number of times, so that it has no seams. */
	private static final class WaveNormals {
		private static final int ROWS_A_STEP = 32;

		private final int size;
		private final double[] slopeX;
		private final double[] slopeY;
		private final byte[] normals;
		private int wave;
		private int row;

		private WaveNormals(final int size) {
			this.size = size;
			this.slopeX = new double[size * size];
			this.slopeY = new double[size * size];
			this.normals = new byte[size * size * 4];
		}

		/** Goes on for a while; whether the normals are done. */
		private boolean step() {
			if (this.wave < WAVES) {
				addWave(this.wave++);
				return false;
			}
			final int end = Math.min(this.size, this.row + ROWS_A_STEP);
			pack(this.row * this.size, end * this.size);
			this.row = end;
			return end == this.size;
		}

		private void addWave(final int wave) {
			final int size = this.size;
			// Ever shorter waves, each turned from the last by the golden angle.
			final double count = 3 * Math.pow(1.2, wave);
			final double direction = wave * 2.39996;
			final long countX = Math.round(count * Math.cos(direction));
			final long countY = Math.round(count * Math.sin(direction));
			final double length = Math.sqrt((countX * countX) + (countY * countY));
			final double steep = STEEPNESS * Math.sqrt(2.0 / WAVES);
			final double[] cosX = new double[size];
			final double[] sinX = new double[size];
			for (int x = 0; x < size; x++) {
				final double angle = ((2 * Math.PI * countX * x) / size) + (wave * 1.7);
				cosX[x] = Math.cos(angle);
				sinX[x] = Math.sin(angle);
			}
			for (int y = 0; y < size; y++) {
				final double angle = (2 * Math.PI * countY * y) / size;
				final double cosY = Math.cos(angle);
				final double sinY = Math.sin(angle);
				for (int x = 0; x < size; x++) {
					final double slope = steep * ((cosX[x] * cosY) - (sinX[x] * sinY));
					this.slopeX[(y * size) + x] += (slope * countX) / length;
					this.slopeY[(y * size) + x] += (slope * countY) / length;
				}
			}
		}

		private void pack(final int from, final int to) {
			for (int i = from; i < to; i++) {
				final double x = this.slopeX[i];
				final double y = this.slopeY[i];
				final double length = Math.sqrt((x * x) + (y * y) + 1);
				this.normals[i * 4] = packed(-x / length);
				this.normals[(i * 4) + 1] = packed(-y / length);
				this.normals[(i * 4) + 2] = packed(1 / length);
				this.normals[(i * 4) + 3] = (byte) 255;
			}
		}
	}

	private static byte packed(final double value) {
		return (byte) Math.round(((value * 0.5) + 0.5) * 255);
	}

	void dispose(final GL30 gl) {
		this.making = null;
		if (this.waves != 0) {
			gl.glDeleteTexture(this.waves);
			this.waves = 0;
		}
	}
}

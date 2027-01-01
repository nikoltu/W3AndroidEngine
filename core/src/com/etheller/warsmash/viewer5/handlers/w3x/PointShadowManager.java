package com.etheller.warsmash.viewer5.handlers.w3x;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.LightInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShadowCaster;
import com.etheller.warsmash.viewer5.handlers.mdx.ShadowPicture;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * The shadows of the point lights of the Reforged graphics: the lights nearest to where the camera looks each get a cube
 * of depth maps with the models that cast the sun's shadows, which the shaders of the models, the ground, the cliffs and
 * the water read. A frame without such a light is drawn with the shaders that know nothing of them.
 */
public final class PointShadowManager {
	static final int MAX_LIGHTS = 4;
	private static final int FACES = 6;
	static final int CHOSEN_LIGHTS = 2;
	/** The texture units of the cubes, which nothing else of the world uses. */
	public static final int FIRST_UNIT = 24;
	private static final int CUBE_SIZE = 512;
	/** How much nearer to the light than it is a surface is taken to be, in world units. */
	private static final float DEPTH_BIAS = Float.parseFloat(System.getProperty("warsmash.pointShadowBias", "6"));
	/** An animation can reach out of the box of its model. */
	private static final float CASTER_REACH = 1.5f;
	private static final float DIAGONAL = (float) Math.sqrt(2);

	private int option;
	private final LightInstance[] chosen = new LightInstance[MAX_LIGHTS];
	private final float[] distances = new float[MAX_LIGHTS];
	private int chosenCount;
	/** The lights the shaders have room for. */
	private int shaderLights;
	private int stamp;
	private boolean unsupported;
	private int freeUnits = -1;
	private final float[] places = new float[MAX_LIGHTS * 4];
	private final float[] ranges = new float[MAX_LIGHTS * 4];
	private final String[] samplers = new String[MAX_LIGHTS];
	private final int[] cubes = new int[MAX_LIGHTS];
	/** The faces that nothing was drawn on since they were cleared. */
	private final boolean[] emptyFaces = new boolean[MAX_LIGHTS * FACES];
	private final ShadowPicture[] pictures = new ShadowPicture[MAX_LIGHTS * FACES];
	private boolean drawing;
	private int framebuffer;
	/** The GL of the context the cubes were made in, which leaves deletes alone once that context is lost. */
	private GL30 gl;
	private final MdxShadowCaster caster = new MdxShadowCaster();
	private final Matrix4 faceClip = new Matrix4();
	private final Vector3 straightDown = new Vector3(0f, 0f, 1f);

	/** @param option how many lights cast shadows in a map whose script asks for no more */
	PointShadowManager(final int option) {
		this.option = option;
		for (int i = 0; i < MAX_LIGHTS; i++) {
			this.samplers[i] = "u_pointShadow" + i;
		}
		for (int i = 0; i < this.pictures.length; i++) {
			this.pictures[i] = new ShadowPicture();
		}
	}

	static int defaultOption() {
		return Integer.getInteger("warsmash.pointShadows", GameOptions.get().isPointShadows() ? CHOSEN_LIGHTS : 0);
	}

	void setOption(final int option) {
		this.option = option;
	}

	int getOption() {
		return this.option;
	}

	/** How many lights cast shadows: what the player chose or the script asks for, whichever is more. */
	static int lightCount(final int option, final int scriptCount) {
		return Math.max(0, Math.min(MAX_LIGHTS, Math.max(option, scriptCount)));
	}

	/** The lights that may cast shadows now, no more than the GPU has room for in the shader that reads the most. */
	int lightCount(final int scriptCount) {
		final int count = this.unsupported ? 0 : lightCount(this.option, scriptCount);
		if (count == 0) {
			return 0;
		}
		if (this.freeUnits < 0) {
			final IntBuffer units = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
			Gdx.gl30.glGetIntegerv(GL20.GL_MAX_TEXTURE_IMAGE_UNITS, units);
			final int free = units.get(0) - TerrainShaders.GROUND_PIXEL_TEXTURES;
			Gdx.gl30.glGetIntegerv(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS, units);
			this.freeUnits = Math.max(0, Math.min(free, units.get(0) - FIRST_UNIT));
			if (this.freeUnits == 0) {
				Log.error("Too few texture units for the shadows of the point lights; drawing without them");
			}
		}
		return Math.min(count, this.freeUnits);
	}

	/** Compiles what the cubes are drawn with. */
	void prepare(final WebGL webGL) {
		this.caster.prepare(webGL);
		this.caster.prepareDepth(webGL);
	}

	/** The GPU could not make what the shadows need: the lights shine without them from now on. */
	void unsupported() {
		this.unsupported = true;
		GameOptions.get().noteRefused(GameOptions.Feature.POINT_SHADOWS);
		clear();
	}

	/** No light casts a shadow in this frame. */
	void clear() {
		for (int i = 0; i < this.chosenCount; i++) {
			this.chosen[i].setShadowSlot(0);
			this.chosen[i] = null;
		}
		this.chosenCount = 0;
	}

	/**
	 * Gives the lights nearest to a place their slots, the nearest the first, and takes them from those of the last frame.
	 *
	 * @return whether there is any
	 */
	boolean choose(final List<LightInstance> lights, final float x, final float y, final float z, final int count) {
		clear();
		if (count == 0) {
			return false;
		}
		for (int i = 0, n = lights.size(); i < n; i++) {
			final LightInstance light = lights.get(i);
			if (!light.isCastingPointShadow()) {
				continue;
			}
			final float dx = light.getX() - x;
			final float dy = light.getY() - y;
			final float dz = light.getZ() - z;
			final float distance = (dx * dx) + (dy * dy) + (dz * dz);
			int at = this.chosenCount;
			while ((at > 0) && (distance < this.distances[at - 1])) {
				at--;
			}
			if (at == count) {
				continue;
			}
			if (this.chosenCount < count) {
				this.chosenCount++;
			}
			for (int j = this.chosenCount - 1; j > at; j--) {
				this.chosen[j] = this.chosen[j - 1];
				this.distances[j] = this.distances[j - 1];
			}
			this.chosen[at] = light;
			this.distances[at] = distance;
		}
		for (int i = 0; i < this.chosenCount; i++) {
			this.chosen[i].setShadowSlot(i + 1);
		}
		return this.chosenCount > 0;
	}

	/** Whether a light casts shadows in this frame. */
	boolean isActive() {
		return this.chosenCount > 0;
	}

	/** How many cubes the shaders of this frame have room for. */
	public int getShaderLights() {
		return this.shaderLights;
	}

	/** Changes with every frame that has shadows, so that a program takes them once. */
	public int getStamp() {
		return this.stamp;
	}

	/**
	 * Draws the cubes of the chosen lights and binds them for the frame. Like the mask of the sun's shadows this is done
	 * before the world, so that its render target is not left in the middle of the frame.
	 */
	void render(final WebGL webGL, final int shaderLights, final List<MdxComplexInstance> casters,
			final List<MdxComplexInstance> scenery) {
		final GL30 gl = Gdx.gl30;
		this.shaderLights = shaderLights;
		this.stamp++;
		for (int i = 0; i < this.chosenCount; i++) {
			if ((this.cubes[i] == 0) && !createCube(gl, i)) {
				Log.error("The shadow maps of the point lights cannot be made; drawing without them");
				unsupported();
				disposeCubes(0);
				return;
			}
		}
		this.drawing = false;
		for (int i = 0; i < this.chosenCount; i++) {
			renderCube(webGL, gl, i, casters, scenery);
		}
		if (this.drawing) {
			gl.glColorMask(true, true, true, true);
			gl.glDepthFunc(GL20.GL_LEQUAL);
			MdxShadowCaster.prepareState(gl);
		}
		for (int i = 0; i < this.chosenCount; i++) {
			gl.glActiveTexture(GL20.GL_TEXTURE0 + FIRST_UNIT + i);
			gl.glBindTexture(GL20.GL_TEXTURE_CUBE_MAP, this.cubes[i]);
		}
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, RenderScaler.currentTarget());
		gl.glEnable(GL20.GL_SCISSOR_TEST);
	}

	/** Before the first face that is drawn in a frame. */
	private void beginDrawing(final GL30 gl) {
		if (!this.drawing) {
			this.drawing = true;
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
			gl.glViewport(0, 0, CUBE_SIZE, CUBE_SIZE);
			gl.glDisable(GL20.GL_SCISSOR_TEST);
			MdxShadowCaster.prepareDepthState(gl);
		}
	}

	private void renderCube(final WebGL webGL, final GL30 gl, final int index, final List<MdxComplexInstance> casters,
			final List<MdxComplexInstance> scenery) {
		final LightInstance light = this.chosen[index];
		final float x = light.getX();
		final float y = light.getY();
		final float z = light.getZ();
		final float near = light.getShadowNear();
		// A light that reaches no farther than its cube starts lights nothing that could be in a shadow.
		final float far = Math.max(light.getShadowFar(), near + 1f);
		final int at = index * 4;
		this.places[at] = x;
		this.places[at + 1] = y;
		this.places[at + 2] = z;
		this.places[at + 3] = light.getShadowIntensity();
		this.ranges[at] = near;
		this.ranges[at + 1] = far;
		this.ranges[at + 2] = DEPTH_BIAS;
		for (int face = 0; face < FACES; face++) {
			setFace(this.faceClip, face, x, y, z, near, far);
			final int slot = (index * FACES) + face;
			this.caster.beginFrame(this.pictures[slot], this.faceClip, this.straightDown, 0);
			addCasters(casters, false, x, y, z, far);
			addCasters(scenery, true, x, y, z, far);
			final boolean empty = !this.caster.hasAdded();
			if (this.caster.isAsDrawn() || (empty && this.emptyFaces[slot])) {
				continue;
			}
			this.emptyFaces[slot] = empty;
			beginDrawing(gl);
			gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT,
					GL20.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, this.cubes[index], 0);
			gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
			if (empty) {
				continue;
			}
			DrawState.begin();
			try {
				this.caster.drawAdded(webGL, this.faceClip, this.straightDown);
			}
			finally {
				DrawState.end();
			}
			this.pictures[slot].drawn();
		}
	}

	private void addCasters(final List<MdxComplexInstance> casters, final boolean scenery, final float x, final float y,
			final float z, final float far) {
		for (int i = 0, n = casters.size(); i < n; i++) {
			final MdxComplexInstance instance = casters.get(i);
			final Vector3 location = instance.worldLocation;
			if (reachesFace(this.faceClip, location.x, location.y, location.z, far, reach(instance))) {
				this.caster.addDepth(instance, scenery);
			}
		}
	}

	/** How far from its place a model reaches; one that does not say how large it is may reach anywhere. */
	private static float reach(final MdxComplexInstance instance) {
		final Bounds bounds = instance.model.bounds;
		if ((bounds == null) || (bounds.around <= 0)) {
			return Float.POSITIVE_INFINITY;
		}
		final Vector3 scale = instance.worldScale;
		final float middle = (float) Math
				.sqrt((bounds.x * bounds.x) + (bounds.y * bounds.y) + (bounds.z * bounds.z));
		return (middle + bounds.around) * CASTER_REACH
				* Math.max(Math.abs(scale.x), Math.max(Math.abs(scale.y), Math.abs(scale.z)));
	}

	/** Whether anything of a sphere can be seen from the light through a face of its cube. */
	static boolean reachesFace(final Matrix4 clip, final float x, final float y, final float z, final float far,
			final float radius) {
		final float[] m = clip.val;
		final float along = (m[Matrix4.M30] * x) + (m[Matrix4.M31] * y) + (m[Matrix4.M32] * z) + m[Matrix4.M33];
		if ((along < -radius) || (along > (far + radius))) {
			return false;
		}
		final float side = Math.abs((m[Matrix4.M00] * x) + (m[Matrix4.M01] * y) + (m[Matrix4.M02] * z) + m[Matrix4.M03]);
		final float up = Math.abs((m[Matrix4.M10] * x) + (m[Matrix4.M11] * y) + (m[Matrix4.M12] * z) + m[Matrix4.M13]);
		return (Math.max(side, up) - along) <= (radius * DIAGONAL);
	}

	/**
	 * The matrix from the world to the clip space of a face, in the order and with the axes OpenGL gives the faces of a
	 * cube, so that a direction from the light reads what was drawn there.
	 */
	static void setFace(final Matrix4 clip, final int face, final float x, final float y, final float z, final float near,
			final float far) {
		switch (face) {
		case 0:
			setAxes(clip, 0, 0, -1, 0, -1, 0, 1, 0, 0);
			break;
		case 1:
			setAxes(clip, 0, 0, 1, 0, -1, 0, -1, 0, 0);
			break;
		case 2:
			setAxes(clip, 1, 0, 0, 0, 0, 1, 0, 1, 0);
			break;
		case 3:
			setAxes(clip, 1, 0, 0, 0, 0, -1, 0, -1, 0);
			break;
		case 4:
			setAxes(clip, 1, 0, 0, 0, -1, 0, 0, 0, 1);
			break;
		default:
			setAxes(clip, -1, 0, 0, 0, -1, 0, 0, 0, -1);
			break;
		}
		final float[] m = clip.val;
		m[Matrix4.M03] = -((m[Matrix4.M00] * x) + (m[Matrix4.M01] * y) + (m[Matrix4.M02] * z));
		m[Matrix4.M13] = -((m[Matrix4.M10] * x) + (m[Matrix4.M11] * y) + (m[Matrix4.M12] * z));
		m[Matrix4.M33] = -((m[Matrix4.M30] * x) + (m[Matrix4.M31] * y) + (m[Matrix4.M32] * z));
		final float scale = (far + near) / (far - near);
		m[Matrix4.M20] = m[Matrix4.M30] * scale;
		m[Matrix4.M21] = m[Matrix4.M31] * scale;
		m[Matrix4.M22] = m[Matrix4.M32] * scale;
		m[Matrix4.M23] = (m[Matrix4.M33] * scale) - ((2f * far * near) / (far - near));
	}

	private static void setAxes(final Matrix4 clip, final float sideX, final float sideY, final float sideZ,
			final float upX, final float upY, final float upZ, final float alongX, final float alongY,
			final float alongZ) {
		final float[] m = clip.val;
		m[Matrix4.M00] = sideX;
		m[Matrix4.M01] = sideY;
		m[Matrix4.M02] = sideZ;
		m[Matrix4.M10] = upX;
		m[Matrix4.M11] = upY;
		m[Matrix4.M12] = upZ;
		m[Matrix4.M30] = alongX;
		m[Matrix4.M31] = alongY;
		m[Matrix4.M32] = alongZ;
	}

	/** Gives a program that reads the cubes, and is the current one, those of this frame. */
	public void upload(final ShaderProgram shader) {
		for (int i = 0; i < this.shaderLights; i++) {
			shader.setUniformi(this.samplers[i], FIRST_UNIT + i);
		}
		shader.setUniform4fv("u_pointShadowAt", this.places, 0, this.shaderLights * 4);
		shader.setUniform4fv("u_pointShadowRange", this.ranges, 0, this.shaderLights * 4);
	}

	private boolean createCube(final GL30 gl, final int index) {
		this.gl = gl;
		Arrays.fill(this.emptyFaces, index * FACES, (index + 1) * FACES, false);
		forgetPictures(index);
		TargetMemory.begin(gl);
		gl.glActiveTexture(GL20.GL_TEXTURE0 + FIRST_UNIT + index);
		this.cubes[index] = gl.glGenTexture();
		gl.glBindTexture(GL20.GL_TEXTURE_CUBE_MAP, this.cubes[index]);
		for (int face = 0; face < FACES; face++) {
			gl.glTexImage2D(GL20.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL20.GL_DEPTH_COMPONENT16, CUBE_SIZE,
					CUBE_SIZE, 0, GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_SHORT, null);
		}
		gl.glTexParameteri(GL20.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		final boolean first = this.framebuffer == 0;
		if (first) {
			this.framebuffer = gl.glGenFramebuffer();
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
		gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_CUBE_MAP_POSITIVE_X,
				this.cubes[index], 0);
		if (first) {
			final IntBuffer none = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asIntBuffer();
			none.put(GL20.GL_NONE).flip();
			gl.glDrawBuffers(1, none);
			gl.glReadBuffer(GL20.GL_NONE);
		}
		final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, RenderScaler.currentTarget());
		return !TargetMemory.ranOut(gl) && (status == GL20.GL_FRAMEBUFFER_COMPLETE);
	}

	private void forgetPictures(final int index) {
		for (int face = 0; face < FACES; face++) {
			this.pictures[(index * FACES) + face].forget();
		}
	}

	/** Lets go of the cubes that so many lights leave over; one stays while its light is only out of reach. */
	void disposeCubes(final int lights) {
		if (this.framebuffer == 0) {
			return;
		}
		if (lights == 0) {
			this.gl.glDeleteFramebuffer(this.framebuffer);
			this.framebuffer = 0;
		}
		for (int i = lights; i < MAX_LIGHTS; i++) {
			if (this.cubes[i] != 0) {
				this.gl.glDeleteTexture(this.cubes[i]);
				this.cubes[i] = 0;
				forgetPictures(i);
			}
		}
	}

	void dispose() {
		this.caster.dispose();
		disposeCubes(0);
	}
}

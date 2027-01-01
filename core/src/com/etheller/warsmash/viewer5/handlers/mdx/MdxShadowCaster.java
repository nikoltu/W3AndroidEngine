package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Draws the shape of a model flattened onto the ground along the light, for the ground shadow mask: every skinned
 * vertex is slid along the light's direction until it meets the terrain's height map, so the shadow bends over slopes
 * and steps and is cut short by a rise, as it would be in a shadow map.
 */
public final class MdxShadowCaster {
	/** How far below the foot of a unit the terrain is looked for along the light, and in how many steps. */
	private static final int SHADOW_DEPTH = 256;
	private static final int MARCH_STEPS = 6;
	/** In place of the steps: the ground is level, the shadow lands on the plane of the ground under the caster. */
	private static final int FLAT = -1;
	/** In place of the steps: the shape is drawn as it is, from the light, into the depth map the models read. */
	private static final int DEPTH = -2;
	/** What of a shape is below the ground by more than this is under it, and casts no shadow. */
	private static final int BURIED = 4;
	private static final int HEIGHT_UNIT = 5;
	private static final int BONE_UNIT = 15;

	private static final String VERTEX_COMMON = "    uniform mat4 u_vp;\r\n" + //
			"    uniform vec3 u_light;\r\n" + //
			// where the bones of an instance start, and the height of the ground under it
			"    attribute vec2 a_instance;\r\n" + //
			"#define u_boneBase a_instance.x\r\n" + //
			"#define u_groundZ a_instance.y\r\n" + //
			"    uniform sampler2D u_heights;\r\n" + //
			"    uniform vec2 u_heightPixel;\r\n" + //
			"    uniform vec2 u_heightOrigin;\r\n" + //
			"    attribute vec3 a_position;\r\n" + //
			"    attribute vec2 a_uv;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    varying float v_height;\r\n" + //
			"    varying vec3 v_fogPos;\r\n" + //
			"    float groundAt(vec2 xy) {\r\n" + //
			"      return texture2D(u_heights, (xy - u_heightOrigin) * (u_heightPixel / 128.0) + u_heightPixel * 0.5).r * 128.0;\r\n"
			+ //
			"    }\r\n" + //
			Shaders.bonesFrom("") + "\r\n";

	private static String flatten(final int steps) {
		if (steps == DEPTH) {
			return "      v_height = 0.0;\r\n" + //
					"      v_uv = a_uv;\r\n" + //
					"      gl_Position = u_vp * vec4(position, 1.0);\r\n" + //
					"    }";
		}
		if (steps == FLAT) {
			return "      v_height = position.z - u_groundZ;\r\n" + //
					"      position.xy -= u_light.xy * (max(position.z - u_groundZ, 0.0) / u_light.z);\r\n" + //
					"      position.z = u_groundZ;\r\n" + //
					"      v_uv = a_uv;\r\n" + //
					"      v_fogPos = position;\r\n" + //
					"      gl_Position = u_vp * vec4(position, 1.0);\r\n" + //
					"    }";
		}
		return ("      float span = (position.z - u_groundZ + " + SHADOW_DEPTH + ".0) / u_light.z;\r\n" + //
				"      float stride = span / STEPS.0;\r\n" + //
				"      float previous = position.z - groundAt(position.xy);\r\n" + //
				"      v_height = previous;\r\n" + //
				"      float hit = previous <= 0.0 ? 0.0 : span;\r\n" + //
				"      if (previous > 0.0) {\r\n" + //
				"        for (int i = 1; i <= STEPS; i++) {\r\n" + //
				"          vec3 q = position - u_light * (stride * float(i));\r\n" + //
				"          float above = q.z - groundAt(q.xy);\r\n" + //
				"          if (above <= 0.0) {\r\n" + //
				"            hit = stride * (float(i) - 1.0 + previous / (previous - above));\r\n" + //
				"            break;\r\n" + //
				"          }\r\n" + //
				"          previous = above;\r\n" + //
				"        }\r\n" + //
				"      }\r\n" + //
				"      position.xy -= u_light.xy * hit;\r\n" + //
				"      position.z = groundAt(position.xy);\r\n" + //
				"      v_uv = a_uv;\r\n" + //
				"      v_fogPos = position;\r\n" + //
				"      gl_Position = u_vp * vec4(position, 1.0);\r\n" + //
				"    }").replace("STEPS", Integer.toString(steps));
	}

	private static String vertexGroups(final int steps) {
		return VERTEX_COMMON + //
				"    attribute vec4 a_bones;\r\n" + //
				"    #ifdef EXTENDED_BONES\r\n" + //
				"    attribute vec4 a_extendedBones;\r\n" + //
				"    #endif\r\n" + //
				"    attribute float a_boneNumber;\r\n" + //
				"    void main() {\r\n" + //
				"      vec3 position = vec3(0.0);\r\n" + //
				"      if (a_boneNumber > 0.0) {\r\n" + //
				"        vec4 position4 = vec4(a_position, 1.0);\r\n" + //
				"        vec4 p = vec4(0.0);\r\n" + //
				"        for (int i = 0; i < 4; i++) {\r\n" + //
				"          if (a_bones[i] > 0.0) {\r\n" + //
				"            p += fetchMatrix(a_bones[i] - 1.0, 0.0) * position4;\r\n" + //
				"          }\r\n" + //
				"        }\r\n" + //
				"        #ifdef EXTENDED_BONES\r\n" + //
				"        for (int i = 0; i < 4; i++) {\r\n" + //
				"          if (a_extendedBones[i] > 0.0) {\r\n" + //
				"            p += fetchMatrix(a_extendedBones[i] - 1.0, 0.0) * position4;\r\n" + //
				"          }\r\n" + //
				"        }\r\n" + //
				"        #endif\r\n" + //
				"        position = p.xyz / a_boneNumber;\r\n" + //
				"      }\r\n" + //
				flatten(steps);
	}

	/** The skin of the HD models of the game: four bones, each with a weight. */
	private static String vertexSkin(final int steps) {
		return VERTEX_COMMON + //
				"    attribute vec4 a_bones;\r\n" + //
				"    attribute vec4 a_weights;\r\n" + //
				"    void main() {\r\n" + //
				"      mat4 bone = mat4(0.0);\r\n" + //
				"      bone += fetchMatrix(a_bones[0], 0.0) * a_weights[0];\r\n" + //
				"      bone += fetchMatrix(a_bones[1], 0.0) * a_weights[1];\r\n" + //
				"      bone += fetchMatrix(a_bones[2], 0.0) * a_weights[2];\r\n" + //
				"      bone += fetchMatrix(a_bones[3], 0.0) * a_weights[3];\r\n" + //
				"      vec3 position = vec3(bone * vec4(a_position, 1.0));\r\n" + //
				flatten(steps);
	}

	/** The coarse geometry of {@link ShadowMesh}, every vertex of which follows one bone. */
	private static String vertexRigid(final int steps) {
		return VERTEX_COMMON + //
				"    attribute vec4 a_bones;\r\n" + //
				"    void main() {\r\n" + //
				"      vec3 position = vec3(fetchMatrix(a_bones[0], 0.0) * vec4(a_position, 1.0));\r\n" + //
				flatten(steps);
	}

	private static final String FRAGMENT = "    uniform sampler2D u_texture;\r\n" + //
			"    uniform bool u_cutout;\r\n" + //
			"    varying vec2 v_uv;\r\n" + //
			"    varying float v_height;\r\n" + //
			"    void main() {\r\n" + //
			"      if (v_height < -" + BURIED + ".0) {\r\n" + //
			"        discard;\r\n" + //
			"      }\r\n" + //
			"      if (u_cutout && (texture2D(u_texture, v_uv).a < 0.6)) {\r\n" + //
			"        discard;\r\n" + //
			"      }\r\n" + //
			"      gl_FragColor = vec4(1.0);\r\n" + //
			"    }";

	/** The shadow on the ground is laid over a picture with the fog in it, which lies before the shadow. */
	private static final String GROUND_FRAGMENT = Shaders.FOG_UNIFORMS + //
			"    varying vec3 v_fogPos;\r\n" + //
			FRAGMENT.replace("      gl_FragColor = vec4(1.0);\r\n", "      vec4 color = vec4(0.0);\r\n" + //
					Shaders.fogSystem(null, null) + //
					"      gl_FragColor = vec4(1.0 - color.r);\r\n");

	/** What is known to be set in one of the programs, and what its attributes are read from. */
	static final class ProgramState {
		private ShaderProgram program;
		private VertexArrays arrays;
		private int frame = -1;
		private Vector3 light;
		private int cutout = -1;
		private DataTexture boneTexture;
		/** The mesh its attributes and indices are read from. */
		private ShadowMesh mesh;

		void setCutout(final ShaderProgram shader, final boolean value) {
			final int next = value ? 1 : 0;
			if (this.cutout != next) {
				this.cutout = next;
				shader.setUniformi("u_cutout", next);
			}
		}
	}

	private final ProgramState groups = new ProgramState();
	private final ProgramState extended = new ProgramState();
	private final ProgramState skin = new ProgramState();
	private final ProgramState skinMesh = new ProgramState();
	private final ProgramState flatGroups = new ProgramState();
	private final ProgramState flatExtended = new ProgramState();
	private final ProgramState flatSkin = new ProgramState();
	private final ProgramState flatSkinMesh = new ProgramState();
	private final ProgramState depthGroups = new ProgramState();
	private final ProgramState depthExtended = new ProgramState();
	private final ProgramState depthSkin = new ProgramState();
	private final ProgramState depthSkinMesh = new ProgramState();
	private final ProgramState[] states = { this.groups, this.extended, this.skin, this.skinMesh, this.flatGroups,
			this.flatExtended, this.flatSkin, this.flatSkinMesh, this.depthGroups, this.depthExtended, this.depthSkin,
			this.depthSkinMesh };
	private static final int ON_FLAT = 1;
	private static final int IN_THE_AIR = 2;
	private static final int SCENERY = 4;
	private static final int TO_DEPTH = 8;
	private final Vector3 straightDown = new Vector3(0f, 0f, 1f);
	private final InstanceRuns runs = new InstanceRuns(false);
	private FogSettings fog = new FogSettings();
	private final InstanceRuns.Look look = MdxShadowCaster::sameShadow;
	private int frame;
	/** What the casters of the pass are compared with, or null. */
	private ShadowPicture picture;
	/** The program whose vertex array object is bound. */
	private ProgramState bound;
	private int boundRun;
	private DataTexture boundBoneTexture;
	private final float[] heightRow = new float[4];

	/**
	 * Takes the layout of the terrain's height texture, a corner per texel, that the shadows land on; the texture is
	 * bound to {@link #heightUnit()} by the caller.
	 *
	 * @param columns the width of the height texture
	 * @param rows    its height
	 * @param originX the world x of its first corner
	 * @param originY the world y of its first corner
	 */
	public void setTerrain(final int columns, final int rows, final float originX, final float originY) {
		this.heightRow[0] = 1f / columns;
		this.heightRow[1] = 1f / rows;
		this.heightRow[2] = originX;
		this.heightRow[3] = originY;
	}

	/** Forgets what the programs were left with and takes the casters of the next pass. */
	public void beginFrame() {
		this.frame++;
		this.runs.begin();
		this.picture = null;
	}

	/**
	 * The same for a picture that is kept while nothing in it changes, see {@link #isAsDrawn}; the matrix and the light
	 * are those of {@link #drawAdded}.
	 *
	 * @param ground another number for each shape of the ground the shadows are laid on
	 */
	public void beginFrame(final ShadowPicture picture, final Matrix4 viewProjection, final Vector3 light,
			final int ground) {
		beginFrame();
		this.picture = picture;
		picture.begin(viewProjection, light, ground);
	}

	/** The fog that the shadows on the ground lie in, for the picture begun. */
	public void setFog(final FogSettings fog) {
		this.fog = fog;
		this.picture.setFog(fog);
	}

	/** Whether the picture holds what was added just as it is, so that it need not be cleared and drawn. */
	public boolean isAsDrawn() {
		if (!this.picture.isAsDrawn()) {
			return false;
		}
		this.runs.clear();
		return true;
	}

	public static int heightUnit() {
		return HEIGHT_UNIT;
	}

	/**
	 * Adds a model whose shape is laid on the ground.
	 *
	 * @param inTheAir whether its shadow lies straight below it, wherever the light is
	 * @param groundZ  the height of the ground under the unit
	 * @param flat     whether the ground the shadow lands on is level, so that it is put on the plane of the ground
	 *                 under the unit without following the light over the height map
	 * @param scenery  whether this is a tree or other scenery, the small cut-out parts of which keep their alpha test
	 */
	public void add(final MdxComplexInstance instance, final boolean inTheAir, final float groundZ, final boolean flat,
			final boolean scenery) {
		add(instance, groundZ, (flat ? ON_FLAT : 0) | (inTheAir ? IN_THE_AIR : 0) | (scenery ? SCENERY : 0));
	}

	/** Adds a model that is drawn as it stands, from the light, into the depth map that the models read to be shadowed. */
	public void addDepth(final MdxComplexInstance instance, final boolean scenery) {
		add(instance, 0f, TO_DEPTH | (scenery ? SCENERY : 0));
	}

	/** Whether a model was added since {@link #beginFrame}. */
	public boolean hasAdded() {
		return this.runs.hasAdded();
	}

	private void add(final MdxComplexInstance instance, final float number, final int variant) {
		if (instance.hasBones()) {
			this.runs.add(instance, number, variant, this.look, 0);
			if (this.picture != null) {
				this.picture.add(instance, number, variant);
			}
		}
	}

	private static boolean sameShadow(final MdxComplexInstance first, final MdxComplexInstance second) {
		if ((first.packedBoneTexture() == null) || (first.packedBoneTexture() != second.packedBoneTexture())) {
			return false;
		}
		final MdxModel model = (MdxModel) first.model;
		return sameShadow(model.opaqueGroups, first, second) && sameShadow(model.translucentGroups, first, second);
	}

	private static boolean sameShadow(final List<GenericGroup> groups, final MdxComplexInstance first,
			final MdxComplexInstance second) {
		for (int i = 0, n = groups.size(); i < n; i++) {
			if ((groups.get(i) instanceof BatchGroup) && !((BatchGroup) groups.get(i)).sameShadow(first, second)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Draws the models that were added, all that cast alike in one draw: what is covered twice is covered, and of the
	 * depths the nearest stays, so the order does not matter.
	 *
	 * @param viewProjection the matrix of the view, or for the depth map that from the world to its clip space
	 * @param light          the direction from the ground towards the light, with a positive z: the shadow slides by
	 *                       its x and y for every unit of height it falls by its z
	 */
	public void drawAdded(final WebGL webGL, final Matrix4 viewProjection, final Vector3 light) {
		final InstanceRuns runs = this.runs;
		runs.end();
		if (runs.size() == 0) {
			return;
		}
		prepare(webGL);
		final ModelViewer viewer = runs.head(0).model.viewer;
		final int screenArrays = viewer.screenVertexArray();
		runs.upload(viewer);
		this.bound = null;
		this.boundBoneTexture = null;
		try {
			for (int i = 0, n = runs.size(); i < n; i++) {
				final MdxModel model = (MdxModel) runs.head(i).model;
				drawGroups(webGL, i, model.opaqueGroups, viewProjection, light);
				drawGroups(webGL, i, model.translucentGroups, viewProjection, light);
			}
		}
		finally {
			this.bound = null;
			Gdx.gl30.glBindVertexArray(screenArrays);
			DrawState.forgetGeometry();
			runs.clear();
		}
	}

	/** Compiles the programs, which on a phone's driver takes long enough to be seen in the first frame that draws. */
	public void prepare(final WebGL webGL) {
		if (this.groups.program == null) {
			this.groups.program = webGL.createShaderProgram(vertexGroups(MARCH_STEPS), GROUND_FRAGMENT);
			this.extended.program = webGL.createShaderProgram("#define EXTENDED_BONES\r\n" + vertexGroups(MARCH_STEPS),
					GROUND_FRAGMENT);
			this.skin.program = webGL.createShaderProgram(vertexSkin(MARCH_STEPS), GROUND_FRAGMENT);
			this.skinMesh.program = webGL.createShaderProgram(vertexRigid(MARCH_STEPS), GROUND_FRAGMENT);
			this.flatGroups.program = webGL.createShaderProgram(vertexGroups(FLAT), GROUND_FRAGMENT);
			this.flatExtended.program = webGL.createShaderProgram("#define EXTENDED_BONES\r\n" + vertexGroups(FLAT),
					GROUND_FRAGMENT);
			this.flatSkin.program = webGL.createShaderProgram(vertexSkin(FLAT), GROUND_FRAGMENT);
			this.flatSkinMesh.program = webGL.createShaderProgram(vertexRigid(FLAT), GROUND_FRAGMENT);
		}
	}

	/** The same for {@link #addDepth}, which a caller compiles before it adds the first. */
	public void prepareDepth(final WebGL webGL) {
		if (this.depthSkinMesh.program == null) {
			this.depthGroups.program = webGL.createShaderProgram(vertexGroups(DEPTH), FRAGMENT);
			this.depthExtended.program = webGL.createShaderProgram("#define EXTENDED_BONES\r\n" + vertexGroups(DEPTH),
					FRAGMENT);
			this.depthSkin.program = webGL.createShaderProgram(vertexSkin(DEPTH), FRAGMENT);
			this.depthSkinMesh.program = webGL.createShaderProgram(vertexRigid(DEPTH), FRAGMENT);
		}
	}

	public boolean isDepthPrepared() {
		return this.depthSkinMesh.program != null;
	}

	private void drawGroups(final WebGL webGL, final int run, final List<GenericGroup> groups,
			final Matrix4 viewProjection, final Vector3 light) {
		final MdxComplexInstance instance = this.runs.head(run);
		final int instances = this.runs.instances(run);
		final int variant = this.runs.variant(run);
		final boolean flat = (variant & ON_FLAT) != 0;
		final boolean depth = (variant & TO_DEPTH) != 0;
		final MdxModel model = (MdxModel) instance.model;
		for (int i = 0, n = groups.size(); i < n; i++) {
			final GenericGroup group = groups.get(i);
			if (!(group instanceof BatchGroup)) {
				continue;
			}
			final BatchGroup batchGroup = (BatchGroup) group;
			final ProgramState state;
			ShadowMesh mesh = null;
			if (batchGroup.hd) {
				mesh = model.shadowMesh((variant & SCENERY) != 0);
				state = depth ? (mesh != null ? this.depthSkinMesh : this.depthSkin)
						: mesh != null ? (flat ? this.flatSkinMesh : this.skinMesh) : (flat ? this.flatSkin : this.skin);
			}
			else if (batchGroup.skinningType == SkinningType.ExtendedVertexGroups) {
				state = depth ? this.depthExtended : flat ? this.flatExtended : this.extended;
			}
			else {
				state = depth ? this.depthGroups : flat ? this.flatGroups : this.groups;
			}
			final ShaderProgram shader = state.program;
			webGL.useProgramWithOwnArrays(shader);
			if (state.frame != this.frame) {
				state.frame = this.frame;
				state.light = null;
				state.cutout = -1;
				state.boneTexture = null;
				state.mesh = null;
				shader.setUniformMatrix("u_vp", viewProjection);
				shader.setUniformi("u_heights", HEIGHT_UNIT);
				shader.setUniformf("u_heightPixel", this.heightRow[0], this.heightRow[1]);
				shader.setUniformf("u_heightOrigin", this.heightRow[2], this.heightRow[3]);
				shader.setUniformi("u_texture", 0);
			}
			if (!depth) {
				if (state.light == null) {
					this.fog.uploadShare(shader);
				}
				final Vector3 from = (variant & IN_THE_AIR) != 0 ? this.straightDown : light;
				if (from != state.light) {
					state.light = from;
					shader.setUniformf("u_light", from.x, from.y, from.z);
				}
			}
			bindArrays(webGL, state, run);
			bindBones(shader, state, instance);
			if (mesh == null) {
				state.mesh = null;
				batchGroup.renderShadow(instance, shader, instances);
				state.cutout = -1;
				continue;
			}
			if (mesh != state.mesh) {
				state.mesh = mesh;
				final GL20 gl = model.viewer.gl;
				DrawState.bindArrayBuffer(gl, mesh.vertexBuffer);
				DrawState.bindElementBuffer(gl, mesh.indexBuffer);
				DrawState.forgetAttributes();
				mesh.bind(shader);
			}
			batchGroup.renderShadowMesh(instance, shader, mesh, state, instances);
		}
	}

	/** Binds the vertex array object of the program, whose attribute of the instances reads those of the run. */
	private void bindArrays(final WebGL webGL, final ProgramState state, final int run) {
		final GL20 gl = webGL.gl;
		final MdxLocations at = MdxLocations.of(state.program);
		if (this.bound != state) {
			if (state.arrays == null) {
				state.arrays = new VertexArrays(Gdx.gl30);
			}
			final boolean isNew = state.arrays.bind(at);
			DrawState.forgetGeometry();
			if (isNew) {
				at.enableArrays(gl);
				webGL.instancedArrays.glVertexAttribDivisorANGLE(at.instance, 1);
			}
			this.bound = state;
			this.boundRun = -1;
		}
		if (this.boundRun != run) {
			this.boundRun = run;
			this.runs.point(gl, run, at.instance, 2);
		}
	}

	private void bindBones(final ShaderProgram shader, final ProgramState state, final MdxComplexInstance instance) {
		final DataTexture atlas = instance.packedBoneTexture();
		if (atlas == null) {
			instance.bindBones(shader);
			state.boneTexture = null;
			this.boundBoneTexture = null;
			return;
		}
		if (atlas != this.boundBoneTexture) {
			atlas.bind(BONE_UNIT);
			this.boundBoneTexture = atlas;
		}
		if (atlas != state.boneTexture) {
			state.boneTexture = atlas;
			shader.setUniformi("u_boneMap", BONE_UNIT);
			shader.setUniformf("u_vectorSize", 1f / atlas.getWidth());
			shader.setUniformf("u_rowSize", 1f / atlas.getHeight());
		}
	}

	public void dispose() {
		for (final ProgramState state : this.states) {
			if (state.arrays != null) {
				state.arrays.dispose();
				state.arrays = null;
			}
		}
	}

	/** The state of the draws into the depth map: the nearest surface wins, and nothing is written to a colour. */
	public static void prepareDepthState(final GL20 gl) {
		gl.glDisable(GL20.GL_BLEND);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		gl.glDepthFunc(GL20.GL_LESS);
		gl.glDepthMask(true);
		gl.glColorMask(false, false, false, false);
	}

	public static void prepareState(final GL20 gl) {
		gl.glDisable(GL20.GL_BLEND);
		gl.glDisable(GL20.GL_CULL_FACE);
		gl.glDisable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(false);
	}
}

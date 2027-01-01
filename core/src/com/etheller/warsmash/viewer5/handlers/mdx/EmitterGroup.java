package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.Model;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;

public class EmitterGroup extends GenericGroup {
	/**
	 * While a scene draws its models the vertex array object of the particles stays bound from one emitter group to the
	 * next, as the groups of the instances in a row mostly follow one another; whatever draws other things in the
	 * meantime ends the session first.
	 */
	private static EmitterLocations sessionLocations;
	private static int vertexArrayBefore;

	private final MdxModel model;

	public EmitterGroup(final MdxModel model) {
		this.model = model;
	}

	@Override
	public void render(final MdxComplexInstance instance, final Matrix4 mvp) {
		if (DynamicShadowManager.IS_SHADOW_MAPPING) {
			return;
		}

		final SkeletalNode[] nodes = instance.nodes;
		final Model<?> model = instance.model;
		final ModelViewer viewer = model.viewer;
		final ShaderProgram shader = ((MdxModel) model).handler.shaders.particles;

		// Most of the time an emitter has no particle alive, and the setup of the program and its attributes below
		// is many calls into the driver.
		if (!GeometryEmitterFuncs.anyToDraw(nodes, getObjectArray())) {
			return;
		}

		final EmitterLocations loc = makeReady(viewer, shader, mvp, true);
		GeometryEmitterFuncs.renderEmitters(nodes, getObjectArray(), viewer, shader, loc);
		PerfStats.count(PerfStats.Count.EMITTER_GROUPS_DRAWN, 1);

		if (!DrawState.isTracking()) {
			endSession();
		}
	}

	/**
	 * Begins or goes on with the drawing of particles.
	 *
	 * @param states whether to set the blending, culling and depth states as at the beginning of a group
	 */
	static EmitterLocations makeReady(final ModelViewer viewer, final ShaderProgram shader, final Matrix4 mvp,
			final boolean states) {
		return makeReady(viewer, shader, viewer.emitterArrays, mvp, states);
	}

	/** @param arrays the vertex array object of the program alone, which would be made anew for each change of it */
	static EmitterLocations makeReady(final ModelViewer viewer, final ShaderProgram shader, final VertexArrays arrays,
			final Matrix4 mvp, final boolean states) {
		if (states) {
			setStates(viewer.gl);
		}

		viewer.webGL.useProgramWithOwnArrays(shader);

		final EmitterLocations loc = EmitterLocations.of(shader);
		shader.setUniformMatrix(loc.mvp, mvp);
		shader.setUniformi(loc.texture, 0);

		if (sessionLocations != loc) {
			sessionLocations = loc;
			vertexArrayBefore = viewer.screenVertexArray();
			if (arrays.bind(loc)) {
				setUpArrays(viewer, loc);
			}
		}
		return loc;
	}

	static void setStates(final GL20 gl) {
		DrawState.depthMask(gl, false);
		DrawState.blend(gl, true);
		DrawState.cullFace(gl, false);
		DrawState.depthTest(gl, true);
	}

	/** The corners of a particle are the same for all of them; everything else is of the particle. */
	private static void setUpArrays(final ModelViewer viewer, final EmitterLocations loc) {
		final GL20 gl = viewer.gl;
		gl.glEnableVertexAttribArray(loc.position);
		DrawState.bindArrayBuffer(gl, viewer.rectBuffer);
		gl.glVertexAttribPointer(loc.position, 1, GL20.GL_UNSIGNED_BYTE, false, 0, 0);
		final ANGLEInstancedArrays instancedArrays = viewer.webGL.instancedArrays;
		for (final int ofParticle : new int[] { loc.places0, loc.places1, loc.places2, loc.health, loc.color,
				loc.tailAndCell }) {
			if (ofParticle >= 0) {
				gl.glEnableVertexAttribArray(ofParticle);
				instancedArrays.glVertexAttribDivisorANGLE(ofParticle, 1);
			}
		}
	}

	/** Another vertex array object is about to be bound, after which the one before is bound again by others. */
	static void leaveSession() {
		sessionLocations = null;
	}

	/** Goes back to the vertex array object that everything else is drawn with, before anything else draws. */
	public static void endSession() {
		if (sessionLocations != null) {
			sessionLocations = null;
			Gdx.gl30.glBindVertexArray(vertexArrayBefore);
		}
	}
}

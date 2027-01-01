package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.VertexArrays;

/**
 * Draws the solid parts of the models of a world. What tests and writes the depth and does not blend looks the same in
 * any order as long as no surfaces lie in one place, so the instances of one model that look alike are one draw for
 * each of its parts, but none is drawn before a model it touches that came before it. A model whose order shows
 * wherever it stands, as one that fades, is drawn alone between those that came before and after it.
 */
public final class OpaqueRuns {
	private static final int TOGETHER = 0;
	private static final int ALONE = 1;

	private final InstanceRuns runs = new InstanceRuns(true);
	private final TouchingModels touching = new TouchingModels();
	private final InstanceRuns.Look look = OpaqueRuns::sameLook;
	/** For each program what its attributes are read from. */
	private final Map<MdxLocations, VertexArrays> arrays = new IdentityHashMap<>();
	private MdxLocations bound;
	private int boundRun;
	private int run;
	private int screenArrays;

	public void render(final ModelViewer viewer, final List<ModelInstance> instances, final Matrix4 mvp) {
		final InstanceRuns runs = this.runs;
		runs.begin();
		this.touching.begin();
		boolean waiting = false;
		for (int i = 0, n = instances.size(); i < n; i++) {
			final ModelInstance instance = instances.get(i);
			if (!(instance instanceof MdxComplexInstance)) {
				waiting = drawWaiting(viewer, waiting, mvp);
				instance.renderOpaque(mvp);
				continue;
			}
			final MdxComplexInstance model = (MdxComplexInstance) instance;
			model.prepareToDraw();
			if (!drawsAnything(model)) {
				continue;
			}
			waiting = true;
			if (isOrderFree(model)) {
				final TouchingModels touching = this.touching;
				touching.look(model);
				final int last = runs.lastRunOf((MdxModel) model.model);
				final int from = last < 0 ? 0 : touching.firstRun(((MdxModel) model.model).firstRun, last, parts(model) > 1);
				touching.put(runs.add(model, 0, TOGETHER, this.look, from));
			}
			else {
				runs.separate();
				runs.add(model, 0, ALONE, this.look, 0);
				runs.separate();
				this.touching.begin();
			}
		}
		drawWaiting(viewer, waiting, mvp);
	}

	private boolean drawWaiting(final ModelViewer viewer, final boolean any, final Matrix4 mvp) {
		if (!any) {
			return false;
		}
		final InstanceRuns runs = this.runs;
		runs.end();
		// without two of a kind the programs that read the bones' place from a buffer gain nothing
		final boolean shared = runs.anyShared();
		if (shared) {
			runs.upload(viewer);
		}
		try {
			for (int i = 0, n = runs.size(); i < n; i++) {
				final MdxComplexInstance head = runs.head(i);
				if (!shared || (runs.variant(i) == ALONE)) {
					leave();
					head.renderOpaque(mvp);
					continue;
				}
				this.run = i;
				final List<GenericGroup> groups = ((MdxModel) head.model).opaqueGroups;
				for (int k = 0, m = groups.size(); k < m; k++) {
					((BatchGroup) groups.get(k)).renderRun(head, mvp, this, runs.instances(i));
				}
			}
		}
		finally {
			leave();
			runs.clear();
			this.touching.begin();
		}
		return false;
	}

	/** Binds the vertex array object of the program in use, whose attribute of the instances reads those of the run. */
	void bind(final ModelViewer viewer, final MdxLocations at) {
		final GL20 gl = viewer.gl;
		if (this.bound != at) {
			if (this.bound == null) {
				this.screenArrays = viewer.screenVertexArray();
			}
			VertexArrays own = this.arrays.get(at);
			if (own == null) {
				own = new VertexArrays(Gdx.gl30);
				this.arrays.put(at, own);
			}
			final boolean isNew = own.bind(at);
			DrawState.forgetGeometry();
			if (isNew) {
				at.enableArrays(gl);
				viewer.webGL.instancedArrays.glVertexAttribDivisorANGLE(at.instance, 1);
			}
			this.bound = at;
			this.boundRun = -1;
		}
		if (this.boundRun != this.run) {
			this.boundRun = this.run;
			this.runs.point(gl, this.run, at.instance, 1);
		}
	}

	private void leave() {
		if (this.bound != null) {
			this.bound = null;
			Gdx.gl30.glBindVertexArray(this.screenArrays);
			DrawState.forgetGeometry();
		}
	}

	private static boolean drawsAnything(final MdxComplexInstance instance) {
		if (instance.additiveOverrideMeshMode) {
			return false;
		}
		final List<GenericGroup> groups = ((MdxModel) instance.model).opaqueGroups;
		for (int i = 0, n = groups.size(); i < n; i++) {
			if (instance.draws(groups.get(i)) && ((BatchGroup) groups.get(i)).anyBatchShown(instance)) {
				return true;
			}
		}
		return false;
	}

	/** How many draws the solid parts are. */
	private static int parts(final MdxComplexInstance instance) {
		final List<GenericGroup> groups = ((MdxModel) instance.model).opaqueGroups;
		int parts = 0;
		for (int i = 0, n = groups.size(); i < n; i++) {
			parts += groups.get(i).objects.size();
		}
		return parts;
	}

	/** Whether it may be drawn together with others, before or after what stands between them. */
	private static boolean isOrderFree(final MdxComplexInstance instance) {
		if ((instance.vertexColor[3] < 1f) || (instance.packedBoneTexture() == null)
				|| ((MdxModel) instance.model).handler.instancedUnsupported) {
			return false;
		}
		final List<GenericGroup> groups = ((MdxModel) instance.model).opaqueGroups;
		for (int i = 0, n = groups.size(); i < n; i++) {
			if (!((BatchGroup) groups.get(i)).isOrderFree(instance)) {
				return false;
			}
		}
		return true;
	}

	private static boolean sameLook(final MdxComplexInstance first, final MdxComplexInstance second) {
		if (!first.looksOnGroundLike(second)) {
			return false;
		}
		final List<GenericGroup> groups = ((MdxModel) first.model).opaqueGroups;
		for (int i = 0, n = groups.size(); i < n; i++) {
			if (!((BatchGroup) groups.get(i)).sameLook(first, second)) {
				return false;
			}
		}
		return true;
	}

	public void dispose() {
		for (final VertexArrays own : this.arrays.values()) {
			own.dispose();
		}
		this.arrays.clear();
	}
}

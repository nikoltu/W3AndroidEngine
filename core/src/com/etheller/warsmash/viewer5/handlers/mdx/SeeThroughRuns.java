package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SceneDepth;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.GpuTimes;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Draws the see-through parts and the particles of the models of a world. What they are made of is put down first, in
 * the order it is drawn in, and neighbours that are drawn with the same state become one draw, which blends them one
 * after the other as before.
 * <p>
 * Only what adds its light to the picture, and leaves the depth alone, may also change places with what does the same
 * directly before and after it: the picture holds whole numbers of which the sum, and what is cut off at white, is the
 * same in any order. So of a crowd of glows and fires each kind is one draw, all models before all particles.
 */
public final class SeeThroughRuns {
	private static final int NONE = -1;
	/** A part is compared with no more runs of its kind than this. */
	private static final int MOST_LOOKS = 16;

	/** What the run is drawn as; those from {@link #PART} on are different programs. */
	private static final byte INSTANCE = 0;
	private static final byte GROUP = 1;
	private static final byte OTHER_EMITTER = 2;
	private static final byte BAND = 3;
	private static final byte PART = 4;
	private static final byte EXTENDED_PART = 5;
	private static final byte HD_PART = 6;
	private static final byte PARTICLES = 7;
	private static final byte SOFT_PARTICLES = 8;
	private static final int KINDS = 9;

	/** The floats of a part in the buffer: where its bones start, how the ground's fog darkens it, and its colour. */
	private static final int PART_FLOATS = 6;
	private static final int COLOR_OFFSET = 2 * 4;

	/** Of a picture, for what fades not to be gone after a slow one. */
	private static final float MOST_SECONDS = 0.1f;

	private final EmitterStaging staging = new EmitterStaging();
	private final RibbonBandDrawer bandDrawer = new RibbonBandDrawer();
	private final EffectLimit effectLimit = new EffectLimit();
	/** By the clock, as effects also fade in a paused game. */
	private long lastPicture;
	private RibbonBand[] bands = new RibbonBand[8];
	private int bandCount;
	private int bandFloats;

	private int count;
	private ModelInstance[] instances = new ModelInstance[64];
	private GenericGroup[] groups = new GenericGroup[64];
	private MdxEmitter<?, ?, ?>[] emitters = new MdxEmitter<?, ?, ?>[64];
	private int[] objects = new int[64];
	/** The next item of the same run. */
	private int[] next = new int[64];

	private int runs;
	private byte[] kinds = new byte[64];
	private int[] heads = new int[64];
	private int[] tails = new int[64];
	private int[] sizes = new int[64];
	/** The run before it of the same part or particles. */
	private int[] before = new int[64];
	/** For other emitters: goes on with the state that the emitter before it left. */
	private boolean[] goesOn = new boolean[64];
	/** For other emitters: the last particles put down before it, whose values its program still reads. */
	private int[] particlesBefore = new int[64];
	/** The runs in the order they are drawn. */
	private int[] order = new int[64];
	private int ordered;
	/** Where the runs begin that may change places with one another, and whether the last ones do. */
	private int blockStart;
	private boolean blockAdds;
	/** Runs of parts that were put down with an earlier stamp cannot be added to. */
	private int stamp;
	private int lastParticles;

	private int places;
	/** The place of the first instance of each run. */
	private int[] firsts = new int[64];
	private int placesFrom;

	private boolean ownArrays;
	/** Of the parts, the vertex array object that is bound and the program it is for. */
	private VertexArrays bound;
	private MdxLocations boundFor;
	private int screenArrays;
	private int drawnRun;
	private final int[] one = new int[1];
	/** What soft particles fade by in this frame; null when they are drawn as the others are. */
	private SceneDepth sceneDepth;
	private WebGL webGL;

	public void render(final ModelViewer viewer, final List<ModelInstance> instances, final Matrix4 mvp,
			final SceneDepth sceneDepth) {
		this.sceneDepth = sceneDepth;
		this.webGL = viewer.webGL;
		this.stamp++;
		this.lastParticles = NONE;
		final long now = System.nanoTime();
		final float seconds = Math.min((now - this.lastPicture) / 1e9f, MOST_SECONDS);
		this.lastPicture = now;
		this.effectLimit.begin();
		for (int i = 0, n = instances.size(); i < n; i++) {
			if (instances.get(i) instanceof MdxComplexInstance) {
				this.effectLimit.add(((MdxComplexInstance) instances.get(i)).particleEmitters2);
			}
		}
		if (!instances.isEmpty()) {
			this.effectLimit.end(instances.get(0).scene.camera.location, seconds);
		}
		try {
			for (int i = 0, n = instances.size(); i < n; i++) {
				final ModelInstance instance = instances.get(i);
				if ((instance instanceof MdxComplexInstance) && ((MdxComplexInstance) instance).drawsSeeThroughInParts()) {
					((MdxComplexInstance) instance).putDownSeeThrough(this);
				}
				else {
					final int run = alone(put(instance, null, null, 0), INSTANCE);
					this.particlesBefore[run] = this.lastParticles;
					// it leaves the values of its own particles, if it has any
					this.lastParticles = NONE;
				}
			}
			endBlock();
			if (this.count == 0) {
				return;
			}
			place();
			upload(viewer);
			final int particlesDrawn = viewer.gpuTimes == null ? draw(viewer, mvp, 0, this.ordered, NONE)
					: drawMeasured(viewer, mvp);
			// the first ribbon of the next frame may read them
			restoreParticles(viewer, mvp, particlesDrawn, this.lastParticles, true);
		}
		finally {
			if (sceneDepth != null) {
				sceneDepth.endReading(viewer.gl);
			}
			leave();
			clear();
		}
	}

	/** Puts down what a group of an instance draws, after all that was put down before. */
	void add(final MdxComplexInstance instance, final GenericGroup group, final int[] objects) {
		if (group instanceof BatchGroup) {
			final BatchGroup batches = (BatchGroup) group;
			for (final int object : objects) {
				if (batches.isShown(instance, object)) {
					addPart(instance, batches, object);
				}
				else {
					PerfStats.count(PerfStats.Count.MODEL_GROUPS_SKIPPED, 1);
				}
			}
			return;
		}
		boolean afterOther = false;
		for (final int node : objects) {
			final MdxEmitter<?, ?, ?> emitter = (MdxEmitter<?, ?, ?>) instance.nodes[node].object;
			if (emitter.drawn > 0) {
				afterOther = addEmitter(instance, group, emitter, afterOther);
			}
		}
	}

	/** Compiles what bands are drawn with. */
	public void prepareBands(final WebGL webGL) {
		this.bandDrawer.isReady(webGL);
	}

	/** Puts down a band, whose item has its number in place of an object. */
	void add(final MdxComplexInstance instance, final RibbonBand band) {
		if (!band.lay(instance.scene.camera.location) || !this.bandDrawer.isReady(this.webGL)) {
			return;
		}
		if (this.bandCount == this.bands.length) {
			this.bands = Arrays.copyOf(this.bands, this.bandCount * 2);
		}
		this.bands[this.bandCount] = band;
		alone(put(instance, null, null, this.bandCount++), BAND);
		this.bandFloats += band.corners * RibbonBand.CORNER_FLOATS;
	}

	/** Puts down one batch that is shown. */
	void addPart(final MdxComplexInstance instance, final BatchGroup group, final int object) {
		final int item = put(instance, group, null, object);
		if ((instance.packedBoneTexture() == null) || (instance.groundShading != null)) {
			alone(item, GROUP);
			return;
		}
		final Batch batch = group.batch(object);
		final boolean adds = batch.layer.adds();
		block(adds);
		int run = (batch.runsOf == this) && (batch.runsStamp == this.stamp) ? batch.lastRun : NONE;
		final int last = run;
		for (int looks = 0; (run != NONE) && (looks < MOST_LOOKS); looks++) {
			if (group.drawsTogether((MdxComplexInstance) this.instances[this.heads[run]], instance, object)) {
				append(run, item);
				return;
			}
			run = this.before[run];
		}
		run = begin(item, batch.hd ? HD_PART : batch.skinningType == SkinningType.ExtendedVertexGroups ? EXTENDED_PART : PART);
		this.before[run] = this.blockAdds ? last : NONE;
		batch.runsOf = this;
		batch.runsStamp = this.stamp;
		batch.lastRun = run;
	}

	/** @return whether the next emitter of the group is drawn with state that this one leaves */
	private boolean addEmitter(final MdxComplexInstance instance, final GenericGroup group,
			final MdxEmitter<?, ?, ?> emitter, final boolean afterOther) {
		final int item = put(instance, group, emitter, 0);
		if (afterOther || !(emitter instanceof ParticleEmitter2)) {
			final int run = alone(item, OTHER_EMITTER);
			this.goesOn[run] = afterOther;
			this.particlesBefore[run] = this.lastParticles;
			if (emitter instanceof ParticleEmitter2) {
				this.lastParticles = item;
			}
			return true;
		}
		this.lastParticles = item;
		final ParticleEmitter2Object particles = ((ParticleEmitter2) emitter).emitterObject;
		block(particles.adds());
		int run = (particles.runsOf == this) && (particles.runsStamp == this.stamp) ? particles.lastRun : NONE;
		final int last = run;
		for (int looks = 0; (run != NONE) && (looks < MOST_LOOKS); looks++) {
			if (((ParticleEmitter2) this.emitters[this.heads[run]]).texture() == ((ParticleEmitter2) emitter).texture()) {
				append(run, item);
				return false;
			}
			run = this.before[run];
		}
		run = begin(item, isSoft(emitter) ? SOFT_PARTICLES : PARTICLES);
		this.before[run] = this.blockAdds ? last : NONE;
		particles.runsOf = this;
		particles.runsStamp = this.stamp;
		particles.lastRun = run;
		return false;
	}

	private boolean isSoft(final MdxEmitter<?, ?, ?> emitter) {
		return (this.sceneDepth != null) && (emitter instanceof ParticleEmitter2)
				&& (((ParticleEmitter2) emitter).emitterObject.softness > 0) && this.sceneDepth.isReady(this.webGL);
	}

	private int put(final ModelInstance instance, final GenericGroup group, final MdxEmitter<?, ?, ?> emitter,
			final int object) {
		if (this.count == this.instances.length) {
			final int size = this.count * 2;
			this.instances = Arrays.copyOf(this.instances, size);
			this.groups = Arrays.copyOf(this.groups, size);
			this.emitters = Arrays.copyOf(this.emitters, size);
			this.objects = Arrays.copyOf(this.objects, size);
			this.next = Arrays.copyOf(this.next, size);
			this.kinds = Arrays.copyOf(this.kinds, size);
			this.heads = Arrays.copyOf(this.heads, size);
			this.tails = Arrays.copyOf(this.tails, size);
			this.sizes = Arrays.copyOf(this.sizes, size);
			this.before = Arrays.copyOf(this.before, size);
			this.goesOn = Arrays.copyOf(this.goesOn, size);
			this.particlesBefore = Arrays.copyOf(this.particlesBefore, size);
			this.order = Arrays.copyOf(this.order, size);
			this.firsts = Arrays.copyOf(this.firsts, size);
		}
		final int item = this.count++;
		this.instances[item] = instance;
		this.groups[item] = group;
		this.emitters[item] = emitter;
		this.objects[item] = object;
		this.next[item] = NONE;
		return item;
	}

	private int begin(final int item, final byte kind) {
		if (!this.blockAdds) {
			// of what blends in its order only the last run can be added to
			endBlock();
		}
		final int run = this.runs++;
		this.kinds[run] = kind;
		this.heads[run] = item;
		this.tails[run] = item;
		this.sizes[run] = 1;
		return run;
	}

	private void append(final int run, final int item) {
		this.next[this.tails[run]] = item;
		this.tails[run] = item;
		this.sizes[run]++;
	}

	/** Nothing else is ever put into the run or changes places with it. */
	private int alone(final int item, final byte kind) {
		block(false);
		final int run = begin(item, kind);
		this.stamp++;
		return run;
	}

	private void block(final boolean adds) {
		if (adds != this.blockAdds) {
			endBlock();
			this.blockAdds = adds;
		}
	}

	/** Puts the runs of the block into the order they are drawn in: those of a program follow one another. */
	private void endBlock() {
		this.stamp++;
		if (this.blockStart == this.runs) {
			return;
		}
		final int firstKind = this.ordered == 0 ? 0 : this.kinds[this.order[this.ordered - 1]];
		for (int i = 0; i < KINDS; i++) {
			final int kind = (firstKind + i) % KINDS;
			for (int run = this.blockStart; run < this.runs; run++) {
				if (this.kinds[run] == kind) {
					this.order[this.ordered++] = run;
				}
			}
		}
		this.blockStart = this.runs;
	}

	/** Gives everything its place in the buffer, where what is drawn together lies together. */
	private void place() {
		this.places = 0;
		for (int i = 0; i < this.ordered; i++) {
			final int run = this.order[i];
			final int head = this.heads[run];
			this.firsts[run] = this.places;
			if (this.kinds[run] == INSTANCE) {
				this.instances[head].stageEmitters(this.staging);
				continue;
			}
			for (int item = head; item != NONE; item = this.next[item]) {
				if (this.emitters[item] != null) {
					this.staging.add(this.emitters[item]);
				}
				else if (this.kinds[run] >= PART) {
					this.places++;
				}
			}
		}
	}

	private void upload(final ModelViewer viewer) {
		final int partFloats = this.places * PART_FLOATS;
		final int floats = partFloats + this.bandFloats;
		this.placesFrom = this.staging.stage(viewer, floats);
		if (floats > 0) {
			final float[] staged = viewer.buffer.staging;
			int at = this.placesFrom;
			for (int i = 0; i < this.ordered; i++) {
				final int run = this.order[i];
				if ((this.kinds[run] < PART) || (this.kinds[run] >= PARTICLES)) {
					continue;
				}
				for (int item = this.heads[run]; item != NONE; item = this.next[item]) {
					((BatchGroup) this.groups[item]).putLook((MdxComplexInstance) this.instances[item], this.objects[item],
							staged, at);
					at += PART_FLOATS;
				}
			}
			at = this.placesFrom + partFloats;
			for (int i = 0; i < this.bandCount; i++) {
				final RibbonBand band = this.bands[i];
				band.firstFloat = at;
				band.stage(staged, at);
				at += band.corners * RibbonBand.CORNER_FLOATS;
			}
			viewer.buffer.commitStaging(this.placesFrom, floats);
		}
		this.staging.send(viewer);
	}

	/** The same in stretches of only models or only particles, each told to the measure. */
	private int drawMeasured(final ModelViewer viewer, final Matrix4 mvp) {
		int turns = 0;
		for (int i = 0; i < this.ordered; i++) {
			if ((i == 0) || (isParticles(i) != isParticles(i - 1))) {
				turns++;
			}
		}
		if (viewer.gpuTimes.isTooMixed(turns)) {
			viewer.gpuTimes.part(GpuTimes.Part.MIXED);
			return draw(viewer, mvp, 0, this.ordered, NONE);
		}
		int particlesDrawn = NONE;
		for (int from = 0; from < this.ordered;) {
			final boolean particles = isParticles(from);
			int to = from + 1;
			while ((to < this.ordered) && (isParticles(to) == particles)) {
				to++;
			}
			viewer.gpuTimes.part(particles ? GpuTimes.Part.PARTICLES : GpuTimes.Part.MODELS);
			particlesDrawn = draw(viewer, mvp, from, to, particlesDrawn);
			from = to;
		}
		return particlesDrawn;
	}

	private boolean isParticles(final int place) {
		final byte kind = this.kinds[this.order[place]];
		return (kind == PARTICLES) || (kind == SOFT_PARTICLES) || (kind == OTHER_EMITTER) || (kind == BAND);
	}

	/** @return the particles drawn last, of these or before them */
	private int draw(final ModelViewer viewer, final Matrix4 mvp, final int from, final int to, final int drawnBefore) {
		int particlesDrawn = drawnBefore;
		for (int i = from; i < to; i++) {
			final int run = this.order[i];
			final int head = this.heads[run];
			final boolean soft = isSoft(this.emitters[head]);
			if ((this.sceneDepth != null) && !soft) {
				this.sceneDepth.endReading(viewer.gl);
			}
			switch (this.kinds[run]) {
			case INSTANCE:
				restoreParticles(viewer, mvp, particlesDrawn, this.particlesBefore[run], true);
				particlesDrawn = NONE;
				leave();
				this.instances[head].renderTranslucent();
				break;
			case GROUP:
				leave();
				this.one[0] = this.objects[head];
				this.groups[head].renderRun((MdxComplexInstance) this.instances[head], mvp, this.one);
				PerfStats.count(PerfStats.Count.MODEL_GROUPS, 1);
				break;
			case BAND:
				leave();
				this.bandDrawer.draw(viewer, mvp, this.instances[head].scene.fogSettings, this.bands[this.objects[head]]);
				break;
			case OTHER_EMITTER:
			case PARTICLES:
			case SOFT_PARTICLES:
				if (soft) {
					// they have a program of their own, and leave the values of the other as they are
				}
				else if (this.kinds[run] == PARTICLES) {
					particlesDrawn = this.tails[run];
				}
				else {
					restoreParticles(viewer, mvp, particlesDrawn, this.particlesBefore[run], !goesOn(run));
					particlesDrawn = this.emitters[head] instanceof ParticleEmitter2 ? head : this.particlesBefore[run];
				}
				drawEmitters(viewer, mvp, run, soft);
				break;
			default:
				this.drawnRun = run;
				this.one[0] = this.objects[head];
				((BatchGroup) this.groups[head]).renderParts((MdxComplexInstance) this.instances[head], mvp, this, this.one,
						this.sizes[run]);
				PerfStats.count(PerfStats.Count.MODEL_GROUPS, 1);
				break;
			}
			if ((this.sceneDepth != null) && ((this.kinds[run] == INSTANCE) || DrawState.mayWriteDepth())) {
				this.sceneDepth.depthDrawn();
			}
			if (WarsmashConstants.ENABLE_DEBUG) {
				final int glGetError = Gdx.gl.glGetError();
				if (glGetError != GL20.GL_NO_ERROR) {
					throw new IllegalStateException(
							"GL ERROR: " + glGetError + " ON " + this.instances[head].model.fetchUrl + " (Translucent)");
				}
			}
		}
		return particlesDrawn;
	}

	private void drawEmitters(final ModelViewer viewer, final Matrix4 mvp, final int run,
			final boolean soft) {
		final long emitterStart = PerfStats.microStart();
		final int head = this.heads[run];
		final MdxEmitter<?, ?, ?> first = this.emitters[head];
		final ShaderProgram shader = soft ? this.sceneDepth.getProgram()
				: ((MdxModel) this.instances[head].model).handler.shaders.particles;
		this.ownArrays = false;
		final EmitterLocations loc = EmitterGroup.makeReady(viewer, shader,
				soft ? this.sceneDepth.getArrays() : viewer.emitterArrays, mvp, !goesOn(run));
		if (soft) {
			this.sceneDepth.read(viewer.gl, loc.sceneDepth, loc.sceneTexel, loc.sceneLinear, loc.softness,
					((ParticleEmitter2) first).emitterObject.softness);
		}
		int drawn = 0;
		for (int item = head; item != NONE; item = this.next[item]) {
			drawn += this.emitters[item].drawn;
		}
		GeometryEmitterFuncs.renderEmitter(first, drawn, viewer, shader, loc);
		PerfStats.micro(PerfStats.Micro.TRANSLUCENT_EMITTERS, emitterStart);
		PerfStats.count(PerfStats.Count.EMITTERS_DRAWN, this.sizes[run]);
		PerfStats.count(PerfStats.Count.EMITTER_GROUPS, 1);
		PerfStats.count(PerfStats.Count.EMITTER_GROUPS_DRAWN, 1);
	}

	private boolean goesOn(final int run) {
		return (this.kinds[run] == OTHER_EMITTER) && this.goesOn[run];
	}

	/**
	 * Ribbons, splats and ubersplats do not set everything their program reads, and are drawn with what the particles
	 * before them had: with that of those that came before them, not of those that changed places with others.
	 */
	private void restoreParticles(final ModelViewer viewer, final Matrix4 mvp, final int drawn, final int wanted,
			final boolean states) {
		if ((wanted == NONE) || ((drawn != NONE)
				&& (this.emitters[drawn].emitterObject == this.emitters[wanted].emitterObject))) {
			return;
		}
		final ParticleEmitter2 particles = (ParticleEmitter2) this.emitters[wanted];
		final ShaderProgram shader = ((MdxModel) this.instances[wanted].model).handler.shaders.particles;
		this.ownArrays = false;
		final EmitterLocations loc = EmitterGroup.makeReady(viewer, shader, mvp, states);
		GeometryEmitterFuncs.bindParticleEmitter2Shader(particles, shader, loc);
	}

	/**
	 * Binds the vertex array object of a part for the program in use, and has it read the places and looks of the run
	 * that is drawn.
	 *
	 * @return the vertex array object is new, and the caller has to set the attributes of the part
	 */
	boolean bindPart(final ModelViewer viewer, final Geoset geoset, final int coordId, final MdxLocations at) {
		if (!this.ownArrays) {
			this.screenArrays = viewer.screenVertexArray();
			EmitterGroup.leaveSession();
			this.ownArrays = true;
			this.bound = null;
		}
		final VertexArrays own = geoset.layout(coordId).ownArrays(coordId);
		if ((this.bound == own) && (this.boundFor == at)) {
			return false;
		}
		this.bound = own;
		this.boundFor = at;
		if (!own.bind(at)) {
			return false;
		}
		at.enableArrays(viewer.gl);
		viewer.webGL.instancedArrays.glVertexAttribDivisorANGLE(at.instance, 1);
		if (at.look >= 0) {
			viewer.webGL.instancedArrays.glVertexAttribDivisorANGLE(at.look, 1);
		}
		DrawState.bindArrayBuffer(viewer.gl, geoset.model.arrayBuffer);
		// past the state of the drawing, which goes on to hold for the vertex array object of the screen
		viewer.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, geoset.model.elementBuffer);
		return true;
	}

	/** Points the attributes of the instances, of the vertex array object that is bound, at the run that is drawn. */
	void pointAtRun(final ModelViewer viewer, final MdxLocations at) {
		final GL20 gl = viewer.gl;
		final int stride = PART_FLOATS * 4;
		final int from = (this.placesFrom * 4) + (this.firsts[this.drawnRun] * stride);
		viewer.emitterStream.bind();
		gl.glVertexAttribPointer(at.instance, 2, GL20.GL_FLOAT, false, stride, from);
		if (at.look >= 0) {
			gl.glVertexAttribPointer(at.look, 4, GL20.GL_FLOAT, false, stride, from + COLOR_OFFSET);
		}
	}

	/** Goes back to the vertex array object of the screen. */
	private void leave() {
		if (this.ownArrays) {
			this.ownArrays = false;
			Gdx.gl30.glBindVertexArray(this.screenArrays);
		}
		else {
			EmitterGroup.endSession();
		}
	}

	public void dispose() {
		this.bandDrawer.dispose();
	}

	private void clear() {
		this.bound = null;
		this.boundFor = null;
		Arrays.fill(this.instances, 0, this.count, null);
		Arrays.fill(this.groups, 0, this.count, null);
		Arrays.fill(this.emitters, 0, this.count, null);
		Arrays.fill(this.bands, 0, this.bandCount, null);
		this.bandCount = 0;
		this.bandFloats = 0;
		this.count = 0;
		this.runs = 0;
		this.ordered = 0;
		this.blockStart = 0;
		this.blockAdds = false;
		this.sceneDepth = null;
	}
}

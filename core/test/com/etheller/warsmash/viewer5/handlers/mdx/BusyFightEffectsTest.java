package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.StreamBuffer;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbRibbons;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbStrands;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/** What the effects of a fight cost in a frame, but for the drawing itself, and which are left out of too many. */
class BusyFightEffectsTest {
	private static final float FRAME = 1 / 60f;
	private static final int EFFECTS = 60;
	private static final Vector3 VIEWER = new Vector3(0, -1500, 1500);

	private Runnable restoreDriver;
	private War3MapViewer viewer;
	private final EmittedObjectUpdater updater = new EmittedObjectUpdater();
	private final List<MdxComplexInstance> instances = new ArrayList<>();
	private final List<ParticleEmitter2> all = new ArrayList<>();
	private final EmitterStaging staging = new EmitterStaging();
	private final EffectLimit limit = new EffectLimit();
	private float[] corners = new float[1 << 21];
	private int frame;
	private int bandCorners;

	@BeforeEach
	void begin() {
		final NoDrawing gl = new NoDrawing();
		this.restoreDriver = gl.install();
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		this.viewer.gl = gl;
		this.viewer.buffer = new ClientBuffer(gl);
		this.viewer.emitterStream = new StreamBuffer(gl);
	}

	@AfterEach
	void end() {
		this.restoreDriver.run();
	}

	private static ParticleLook.Course course(final float[]... values) {
		return new ParticleLook.Course(values, 1, 1);
	}

	private ParticleEmitter2Object object(final float rate, final float life, final float size) {
		final ParticleEmitter2Object object = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(object, "timelineIds", new int[0]);
		object.emissionRate = rate;
		object.lifeSpan = life;
		object.speed = 50;
		object.headOrTail = HeadOrTail.HEAD;
		object.headShape = HeadShape.turned(null);
		object.look = new ParticleLook(course(new float[] { size, size }, new float[] { size / 3, size / 3 }),
				course(new float[] { 1, 0.5f, 0.25f }), course(new float[] { 1 }, new float[] { 0 }));
		object.tint = new float[] { 1, 1, 1, 1 };
		return object;
	}

	private ParticleEmitter2Object ribbon(final float size) {
		final ParticleEmitter2Object object = object(2, 0.5f, size);
		object.strands = PkbRibbons.of(Float.POSITIVE_INFINITY, 60, false, 10, false, 0, 1, 3);
		return object;
	}

	private MdxComplexInstance effect(final float x, final float y, final ParticleEmitter2Object... objects) {
		final WorldScene scene = this.instances.isEmpty() ? TestObjects.allocate(WorldScene.class)
				: (WorldScene) this.instances.get(0).scene;
		TestObjects.set(scene, "emitterObjectUpdater", this.updater);
		final Camera camera = new Camera();
		camera.location.set(VIEWER);
		TestObjects.set(scene, "camera", camera);
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "viewer", this.viewer);
		TestObjects.set(instance, "model", model);
		TestObjects.set(instance, "worldLocation", new Vector3(x, y, 0));
		instance.scene = scene;
		instance.sequence = -1;
		instance.allowParticleSpawn = true;
		final float[] matrix = new float[SkeletalNode.MATRIX_STRIDE];
		final float[] extra = new float[SkeletalNode.EXTRA_STRIDE];
		final MdxNode node = new MdxNode(matrix, 0, extra, 0);
		node.pivot = new Vector3();
		matrix[Matrix4.M03] = x;
		matrix[Matrix4.M13] = y;
		instance.nodes = new MdxNode[] { node };
		instance.particleEmitters2 = new ArrayList<>();
		for (final ParticleEmitter2Object object : objects) {
			final ParticleEmitter2 emitter = object.strands != null ? new RibbonStrandEmitter(instance, object)
					: new ParticleEmitter2(instance, object);
			instance.particleEmitters2.add(emitter);
			this.all.add(emitter);
		}
		this.instances.add(instance);
		return instance;
	}

	/** A missile each, with a trail, two ribbons and sparks. */
	private void fight(final int count) {
		for (int i = 0; i < count; i++) {
			final ParticleEmitter2Object trail = object(0.2f, 0.7f, 10);
			trail.alongWay = true;
			effect(((i % 10) - 5) * 150, (i / 10) * 200, trail, ribbon(8), object(40, 0.8f, 6));
		}
	}

	@SuppressWarnings("unchecked")
	private static List<RibbonBand> bands(final MdxComplexInstance instance) {
		final Object bands = TestObjects.get(instance, "bands");
		return bands == null ? Collections.emptyList() : (List<RibbonBand>) bands;
	}

	/** What a frame does with them, in the order of the scene. */
	private void frame() {
		this.frame++;
		final float step = (this.frame % 120) < 60 ? 10 : -10;
		for (int i = 0; i < this.instances.size(); i++) {
			((float[]) this.matrices[i])[Matrix4.M03] += step;
		}
		for (int i = 0; i < this.all.size(); i++) {
			this.all.get(i).update(FRAME, true);
		}
		this.updater.update(FRAME);
		limit();
		for (int i = 0; i < this.all.size(); i++) {
			final ParticleEmitter2 emitter = this.all.get(i);
			emitter.drawn = GeometryEmitterFuncs.drawCount(emitter);
			if (emitter.drawn > 0) {
				this.staging.add(emitter);
			}
		}
		this.staging.upload(this.viewer);
		this.bandCorners = 0;
		for (int i = 0; i < this.all.size(); i++) {
			if (this.all.get(i) instanceof RibbonStrandEmitter) {
				((RibbonStrandEmitter) this.all.get(i)).fillBands();
			}
		}
		for (int i = 0; i < this.instances.size(); i++) {
			if ((this.bands[i] == null) || this.bands[i].isEmpty()) {
				this.bands[i] = bands(this.instances.get(i));
			}
			final List<RibbonBand> bands = this.bands[i];
			for (int j = 0; j < bands.size(); j++) {
				if (bands.get(j).lay(VIEWER)) {
					bands.get(j).stage(this.corners, this.bandCorners * RibbonBand.CORNER_FLOATS);
					this.bandCorners += bands.get(j).corners;
				}
			}
		}
	}

	private Object[] matrices;
	private List<RibbonBand>[] bands;

	@SuppressWarnings("unchecked")
	private void prepare() {
		this.matrices = new Object[this.instances.size()];
		this.bands = new List[this.instances.size()];
		for (int i = 0; i < this.matrices.length; i++) {
			this.matrices[i] = TestObjects.get(this.instances.get(i).nodes[0], "matrices");
		}
	}

	private void limit() {
		this.limit.begin();
		for (int i = 0; i < this.instances.size(); i++) {
			this.limit.add(this.instances.get(i).particleEmitters2);
		}
		this.limit.end(VIEWER, FRAME);
	}

	private int shown() {
		int shown = 0;
		for (final ParticleEmitter2 emitter : this.all) {
			shown += emitter.leftOut ? 0 : emitter.alive;
		}
		return shown;
	}

	@Test
	void aFrameAllocatesNothing() {
		fight(EFFECTS);
		prepare();
		for (int i = 0; i < 600; i++) {
			frame();
		}
		assertTrue(shown() > 4000, "" + shown());
		assertTrue(this.bandCorners > 10000, "" + this.bandCorners);
		assertTrue(this.all.stream().noneMatch(emitter -> emitter.leftOut), "a usual fight is drawn whole");
		assertEquals(0, AllocatedBytes.perRun(this::frame));
	}

	@Test
	void aFrameOfTooManyAllocatesNothingAndDrawsNoMoreThanTheLimit() {
		fight(3 * EFFECTS);
		prepare();
		for (int i = 0; i < 600; i++) {
			frame();
			assertTrue(shown() <= EffectLimit.MOST, "" + shown());
		}
		assertTrue(shown() > (EffectLimit.MOST / 2), "" + shown());
		assertEquals(0, AllocatedBytes.perRun(this::frame));
	}

	/** An emitter of 5000 particles that rest where they are. */
	private ParticleEmitter2 crowd(final float y, final float size, final float alpha) {
		final ParticleEmitter2Object object = object(5000, ParticleEmitter2Object.STANDING_SECONDS, size);
		object.standing = true;
		object.tint = new float[] { 1, 1, 1, alpha };
		return effect(0, y, object).particleEmitters2.get(0);
	}

	private void rest() {
		for (final ParticleEmitter2 emitter : this.all) {
			emitter.update(FRAME, true);
		}
		this.updater.update(FRAME);
		limit();
	}

	@Test
	void theSmallTheFaintAndTheFarGoFirst() {
		final ParticleEmitter2 large = crowd(0, 20, 1);
		final ParticleEmitter2 small = crowd(0, 5, 1);
		final ParticleEmitter2 faint = crowd(0, 20, 0.01f);
		final ParticleEmitter2 far = crowd(30000, 20, 1);
		final ParticleEmitter2 near = crowd(-1000, 20, 1);
		rest();
		assertFalse(large.leftOut);
		assertFalse(near.leftOut);
		assertTrue(small.leftOut);
		assertTrue(faint.leftOut);
		assertTrue(far.leftOut);
		assertEquals(0, GeometryEmitterFuncs.drawCount(small));
		assertEquals(5000, small.alive, "it goes on meanwhile");
	}

	@Test
	void aLowerSettingOfTheParticlesHasALowerLimit() {
		crowd(0, 20, 1).emitterObject.emissionRate = 4000;
		final ParticleEmitter2 small = crowd(0, 5, 1);
		small.emitterObject.emissionRate = 4000;
		rest();
		assertFalse(small.leftOut);
		final float before = WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
		try {
			WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = 0.5f;
			limit();
			assertTrue(small.leftOut, "8000 are too many then");
		}
		finally {
			WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = before;
		}
	}

	@Test
	void whatIsLeftOutDoesNotComeAndGoWithAFewParticles() {
		crowd(0, 20, 1).emitterObject.emissionRate = 4000;
		crowd(0, 20, 1).emitterObject.emissionRate = 4000;
		final ParticleEmitter2 small = crowd(0, 5, 1);
		small.emitterObject.emissionRate = 3500;
		rest();
		assertFalse(small.leftOut, "11500 are not too many");
		final ParticleEmitter2 more = crowd(0, 20, 1);
		more.emitterObject.emissionRate = 1000;
		rest();
		assertTrue(small.leftOut);
		assertFalse(more.leftOut);
		this.instances.remove(this.instances.size() - 1);
		limit();
		assertTrue(small.leftOut, "they would do, but only just");
		this.instances.remove(0);
		limit();
		assertFalse(small.leftOut);
	}

	@Test
	void twoThatAreAsVisibleDoNotTakeTurns() {
		crowd(0, 20, 1);
		final ParticleEmitter2 one = crowd(0, 5.1f, 1);
		final ParticleEmitter2 other = crowd(0, 5, 1);
		rest();
		assertFalse(one.leftOut);
		assertTrue(other.leftOut);
		other.instance.worldLocation.y = -100;
		limit();
		assertFalse(one.leftOut);
		assertTrue(other.leftOut);
		other.instance.worldLocation.y = -1000;
		limit();
		assertTrue(one.leftOut);
		assertFalse(other.leftOut);
	}

	private static float alphaOf(final ParticleEmitter2 emitter) {
		return emitter.isGone() ? 0 : emitter.shownShare();
	}

	@Test
	void whatWasSeenFadesAndComesBackSo() {
		crowd(0, 20, 1);
		final ParticleEmitter2 small = crowd(0, 5, 1);
		rest();
		assertEquals(1, alphaOf(small));
		crowd(0, 20, 1).emitterObject.emissionRate = 4000;
		rest();
		assertTrue(small.leftOut);
		assertEquals(5000, GeometryEmitterFuncs.drawCount(small), "it is seen still");
		float before = 1;
		for (int i = 0; i < 30; i++) {
			assertTrue(before - alphaOf(small) < 0.2f, "at " + i);
			assertTrue((alphaOf(small) < before) || (before == 0), "at " + i);
			before = alphaOf(small);
			limit();
		}
		assertEquals(0, GeometryEmitterFuncs.drawCount(small));
		this.instances.remove(this.instances.size() - 1);
		before = 0;
		for (int i = 0; i < 30; i++) {
			limit();
			assertTrue(alphaOf(small) - before < 0.2f, "at " + i);
			assertTrue((alphaOf(small) > before) || (before == 1), "at " + i);
			before = alphaOf(small);
		}
		assertEquals(1, before);
	}

	@Test
	void farTooManyGoAtOnce() {
		final ParticleEmitter2 least = crowd(0, 4, 1);
		final ParticleEmitter2 small = crowd(0, 5, 1);
		rest();
		crowd(0, 20, 1);
		crowd(0, 20, 1);
		rest();
		assertTrue(least.isGone(), "20000 at once");
		assertTrue(small.leftOut);
		assertFalse(small.isGone());
	}

	@Test
	void aFadingParticleIsFainter() {
		final ParticleEmitter2 emitter = crowd(0, 20, 1);
		rest();
		final float[] whole = staged(emitter);
		emitter.fade = 0.5f;
		final float[] half = staged(emitter);
		assertEquals(alphaByte(whole) / 2f, alphaByte(half), 1);
		assertEquals(whole[GeometryEmitterFuncs.FLOAT_OFFSET_P3], half[GeometryEmitterFuncs.FLOAT_OFFSET_P3]);
		emitter.emitterObject.blendSrc = GL20.GL_ONE;
		assertEquals(whole[GeometryEmitterFuncs.FLOAT_OFFSET_P3] / 2,
				staged(emitter)[GeometryEmitterFuncs.FLOAT_OFFSET_P3], 1e-6f);
	}

	private float[] staged(final ParticleEmitter2 emitter) {
		this.viewer.buffer.reserve(emitter.alive * GeometryEmitterFuncs.BYTES_PER_OBJECT);
		GeometryEmitterFuncs.bindParticleEmitter2Buffer(emitter, this.viewer.buffer, 0);
		return Arrays.copyOf(this.viewer.buffer.staging, GeometryEmitterFuncs.FLOATS_PER_OBJECT);
	}

	private static int alphaByte(final float[] staged) {
		return Float.floatToRawIntBits(staged[GeometryEmitterFuncs.FLOAT_OFFSET_COLOR]) & 0xFF;
	}

	@Test
	void particlesThatAreNotOfReforgedEffectsStay() {
		final ParticleEmitter2 first = crowd(0, 20, 1);
		crowd(0, 20, 1);
		crowd(0, 20, 1);
		crowd(0, 20, 1);
		first.emitterObject.look = null;
		first.emitterObject.headShape = null;
		rest();
		assertFalse(first.leftOut);
	}

	@Test
	void theBandsOfARibbonLeftOutAreNotDrawn() {
		fight(1);
		prepare();
		for (int i = 0; i < 60; i++) {
			frame();
		}
		assertTrue(this.bandCorners > 0);
		final RibbonStrandEmitter ribbon = (RibbonStrandEmitter) this.all.get(1);
		ribbon.leftOut = true;
		ribbon.fillBands();
		assertTrue(bands(this.instances.get(0)).stream().noneMatch(band -> band.lay(VIEWER)));
		ribbon.leftOut = false;
		ribbon.fillBands();
		assertTrue(bands(this.instances.get(0)).stream().anyMatch(band -> band.lay(VIEWER)));
	}
}

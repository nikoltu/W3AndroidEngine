package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.WorldScene;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/** Particles that a moving model leaves on its way, so many for each stretch of it. */
class ParticlesAlongWayTest {
	private static final float FRAME = 1 / 60f;

	private final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
	private final EmittedObjectUpdater updater = new EmittedObjectUpdater();
	private final float[] matrix = new float[SkeletalNode.MATRIX_STRIDE];
	private final MdxNode node = new MdxNode(this.matrix, 0,
			new float[SkeletalNode.EXTRA_STRIDE], 0);
	private final ParticleEmitter2 emitter;

	ParticlesAlongWayTest() {
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "emitterObjectUpdater", this.updater);
		this.instance.scene = scene;
		this.instance.sequence = -1;
		this.instance.allowParticleSpawn = true;
		this.node.pivot = new Vector3();
		this.instance.nodes = new MdxNode[] { this.node };
		final ParticleEmitter2Object object = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(object, "timelineIds", new int[0]);
		object.alongWay = true;
		object.lifeSpan = 1000;
		object.emissionRate = 0.5f;
		object.headOrTail = HeadOrTail.HEAD;
		this.emitter = new ParticleEmitter2(this.instance, object);
		stand(0);
	}

	private void stand(final float x) {
		this.matrix[Matrix4.M03] = x;
	}

	private void frame(final float x) {
		stand(x);
		this.emitter.update(FRAME, true);
		this.updater.update(FRAME);
	}

	@Test
	void noneComeWhileTheModelStands() {
		for (int i = 0; i < 100; i++) {
			frame(50);
		}
		assertEquals(0, this.emitter.alive);
	}

	@Test
	void theyLieEvenlyOnTheWay() {
		for (int i = 0; i <= 10; i++) {
			frame(i * 10);
		}
		assertEquals(50, this.emitter.alive);
		for (int i = 0; i < 50; i++) {
			assertEquals((i + 1) * 2, this.emitter.objects.get(i).location.x, 1e-3f);
		}
	}

	@Test
	void aJumpLeavesNone() {
		frame(0);
		frame(3000);
		assertEquals(0, this.emitter.alive);
		frame(3010);
		assertEquals(5, this.emitter.alive);
	}

	@Test
	void noneComeForTheWayInWhichTheModelWasNotSeen() {
		frame(0);
		for (int i = 0; i < 5; i++) {
			this.updater.update(FRAME);
		}
		frame(50);
		assertEquals(0, this.emitter.alive);
		frame(60);
		assertEquals(5, this.emitter.alive);
	}

	@Test
	void aFastModelLeavesNoMoreThanAreBearable() {
		this.emitter.emitterObject.emissionRate = 250;
		for (int i = 0; i <= 100; i++) {
			frame(i * 15);
		}
		assertEquals(500, this.emitter.alive);
	}

	@Test
	void aFrameAllocatesNothing() {
		for (int i = 0; i <= 10; i++) {
			frame(i * 10);
		}
		for (int i = 0; i < this.emitter.alive; i++) {
			this.emitter.objects.get(i).health = 0.001f;
		}
		this.emitter.emitterObject.lifeSpan = 0.05f;
		final float[] x = { 100 };
		assertEquals(0, AllocatedBytes.perRun(() -> {
			x[0] += 10;
			frame(x[0]);
		}));
		assertTrue(this.emitter.alive > 0);
	}
}

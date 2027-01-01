package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.WorldScene;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** Particles that never die are made once and rest while the sequence that shows them runs. */
class StandingParticlesTest {
	private static final float FRAME = 1 / 60f;

	private final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
	private final EmittedObjectUpdater updater = new EmittedObjectUpdater();
	private final ParticleEmitter2 emitter;

	StandingParticlesTest() {
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "emitterObjectUpdater", this.updater);
		this.instance.scene = scene;
		this.instance.sequence = -1;
		this.instance.allowParticleSpawn = true;
		final MdxNode node = new MdxNode(new float[SkeletalNode.MATRIX_STRIDE], 0,
				new float[SkeletalNode.EXTRA_STRIDE], 0);
		node.pivot = new Vector3(1, 2, 3);
		this.instance.nodes = new MdxNode[] { node };
		final ParticleEmitter2Object object = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(object, "timelineIds", new int[0]);
		TestObjects.set(object, "modelSpace", 1);
		object.standing = true;
		object.lifeSpan = ParticleEmitter2Object.STANDING_SECONDS;
		object.emissionRate = 3;
		object.speed = 100;
		object.headOrTail = HeadOrTail.HEAD;
		this.emitter = new ParticleEmitter2(this.instance, object);
	}

	private void frames(final int count, final float dt, final boolean shown) {
		for (int i = 0; i < count; i++) {
			this.emitter.update(dt, shown);
			this.updater.update(dt);
		}
	}

	@Test
	void theyAreMadeOnceAndRest() {
		frames(1, FRAME, true);
		assertEquals(3, this.emitter.alive);
		final Particle2 first = this.emitter.objects.get(0);
		frames(2000, FRAME, true);
		frames(5, 3, true);
		assertEquals(3, this.emitter.alive);
		assertEquals(3, this.emitter.objects.size(), "none was made again");
		assertEquals(new Vector3(1, 2, 3), first.location);
	}

	@Test
	void theyAreGoneAtOnceWhenTheSequenceHidesThemAndComeBack() {
		frames(10, FRAME, true);
		frames(1, FRAME, false);
		assertEquals(0, this.emitter.alive);
		frames(1, FRAME, true);
		assertEquals(3, this.emitter.alive);
	}

	@Test
	void theyGoSoonAfterTheSequenceOrTheModel() {
		frames(10, FRAME, true);
		this.instance.allowParticleSpawn = false;
		frames(1, FRAME, true);
		assertEquals(3, this.emitter.alive, "the next sequence may show them on");
		frames(60, FRAME, true);
		assertEquals(0, this.emitter.alive);
		this.instance.allowParticleSpawn = true;
		frames(1, FRAME, true);
		for (int i = 0; i < 60; i++) {
			this.updater.update(FRAME);
		}
		assertEquals(0, this.emitter.alive);
	}

	@Test
	void aSmallShareOfOneIsStillOne() {
		this.emitter.emitterObject.emissionRate = 0.25f;
		frames(3, FRAME, true);
		assertEquals(1, this.emitter.alive);
		this.emitter.emitterObject.emissionRate = 0;
		frames(1, FRAME, false);
		frames(3, FRAME, true);
		assertEquals(0, this.emitter.alive);
	}

	@Test
	void aFrameAllocatesNothing() {
		frames(200, FRAME, true);
		assertEquals(0, AllocatedBytes.perRun(() -> frames(1, FRAME, true)));
		assertTrue(this.emitter.alive > 0);
	}

	private void comeAndGo() {
		final ParticleLook.Course course = new ParticleLook.Course(new float[][] { { 0, 0 }, { 1, 1 } }, 1, 1);
		this.emitter.emitterObject.look = new ParticleLook(course, course, course, false, false, 1, 0.5f);
	}

	@Test
	void theyFadeWhenTheSequenceHidesThemAndComeBackAnew() {
		comeAndGo();
		frames(120, FRAME, true);
		final Particle2 first = this.emitter.objects.get(0);
		assertEquals(2, first.restedSeconds, 1e-3f);
		frames(15, FRAME, false);
		assertEquals(3, this.emitter.alive);
		assertTrue(first.leaving);
		assertEquals(0.25f, first.health, 1e-3f);
		frames(2, FRAME, true);
		assertEquals(3, this.emitter.alive);
		assertTrue(this.emitter.objects.get(0).restedSeconds < 0.1f);
		frames(40, FRAME, false);
		assertEquals(0, this.emitter.alive);
	}

	@Test
	void theyFadeSoonAfterTheModel() {
		comeAndGo();
		frames(10, FRAME, true);
		this.instance.allowParticleSpawn = false;
		frames(10, FRAME, true);
		assertTrue(!this.emitter.objects.get(0).leaving, "the next sequence may show them on");
		frames(20, FRAME, true);
		assertTrue(this.emitter.objects.get(0).leaving);
		frames(60, FRAME, true);
		assertEquals(0, this.emitter.alive);
	}

	private void play(final String... names) {
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = new ArrayList<>();
		for (final String name : names) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval[0] = model.sequences.size() * 1000;
			sequence.interval[1] = sequence.interval[0] + 900;
			model.sequences.add(new Sequence(sequence));
		}
		TestObjects.set(this.instance, "model", model);
		this.instance.sequence = 0;
		comeAndGo();
		frames(10, FRAME, true);
		this.instance.allowParticleSpawn = false;
		frames(1, FRAME, true);
	}

	@Test
	void theyFadeAtOnceWhenNothingThatCanFollowShowsThemOn() {
		play("Death");
		assertTrue(this.emitter.objects.get(0).leaving);
		assertEquals(3, this.emitter.alive);
		frames(35, FRAME, true);
		assertEquals(0, this.emitter.alive);
	}

	@Test
	void theyWaitForASequenceThatMayShowThemOn() {
		play("Birth", "Stand");
		assertFalse(this.emitter.objects.get(0).leaving);
	}

	@Test
	void theyWaitForASequenceThatMayBePlayedAgain() {
		play("Stand");
		assertFalse(this.emitter.objects.get(0).leaving);
	}

	@Test
	void theyFadeWithAModelThatIsTakenAway() {
		comeAndGo();
		frames(10, FRAME, true);
		TestObjects.set(this.instance, "particleEmitters2", Collections.singletonList(this.emitter));
		this.instance.beginAfterlife();
		for (int i = 0; i < 10; i++) {
			this.updater.update(FRAME);
		}
		assertTrue(this.emitter.objects.get(0).leaving);
		assertEquals(3, this.emitter.alive);
		for (int i = 0; i < 25; i++) {
			this.updater.update(FRAME);
		}
		assertEquals(0, this.emitter.alive);
	}

	@Test
	void theyDoNotAgeInAPausedGame() {
		comeAndGo();
		frames(120, FRAME, true);
		final float rested = this.emitter.objects.get(0).restedSeconds;
		frames(600, 0, true);
		assertEquals(3, this.emitter.alive);
		assertEquals(rested, this.emitter.objects.get(0).restedSeconds);
	}

	@Test
	void theirAgeIsThatOfTheEffect() {
		comeAndGo();
		final ParticleLook look = this.emitter.emitterObject.look;
		assertEquals(1 / 3f, look.ageOfEffect(0.5f, -1), 1e-5f);
		assertEquals(2 / 3f, look.ageOfEffect(50, -1), 1e-5f);
		assertEquals(1, look.ageOfEffect(50, 0.5f), 1e-5f);
	}
}

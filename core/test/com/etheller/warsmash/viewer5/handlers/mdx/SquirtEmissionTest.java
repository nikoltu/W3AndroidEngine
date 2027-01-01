package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.WorldScene;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** A particle emitter that squirts gives its whole rate at once, when the rate rises above zero. */
class SquirtEmissionTest {
	private static final class Rates extends ParticleEmitter2Object {
		private float[] rates;
		private int key;

		private Rates() {
			super(null, null, 0);
		}

		@Override
		public int getEmissionRate(final float[] out, final int sequence, final int frame, final int counter) {
			out[0] = this.rates[this.key];
			return this.key;
		}
	}

	private static final class Waiting extends ParticleEmitter2 {
		private Waiting(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
			super(instance, emitterObject);
		}

		float births() {
			return this.currentEmission;
		}
	}

	private static float births(final float... rates) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.sequence = -1;
		instance.nodes = new MdxNode[1];
		instance.allowParticleSpawn = true;
		final Rates emitterObject = TestObjects.allocate(Rates.class);
		TestObjects.set(emitterObject, "squirt", 1L);
		TestObjects.set(emitterObject, "steppedSquirt", true);
		emitterObject.rates = rates;
		final Waiting emitter = new Waiting(instance, emitterObject);
		for (int i = 0; i < rates.length; i++) {
			emitterObject.key = i;
			emitter.updateEmission(0.1f);
		}
		return emitter.births();
	}

	@Test
	void aNegativeRateTakesNothingFromTheNextSquirt() {
		assertEquals(35, births(-25, -25, 35, -25));
	}

	@Test
	void aLaterKeyOfARateThatStaysAboveZeroSquirtsNothing() {
		assertEquals(10, births(0, 10, 35, 0));
		assertEquals(40, births(0, 20, 0, 20));
	}

	/** Has a sequence of two seconds with eight sparks at 300 and at 500 milliseconds. */
	private static ParticleEmitter2 sparks(final boolean ofEffect) {
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = "Stand";
		sequence.interval = new long[] { 0, 2000 };
		model.sequences = new ArrayList<>(Collections.singletonList(new Sequence(sequence)));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "emitterObjectUpdater", new EmittedObjectUpdater());
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(instance, "model", model);
		TestObjects.set(instance, "animationSpeed", 1f);
		instance.scene = scene;
		instance.sequence = 0;
		instance.allowParticleSpawn = true;
		final MdxNode node = new MdxNode(new float[SkeletalNode.MATRIX_STRIDE], 0,
				new float[SkeletalNode.EXTRA_STRIDE], 0);
		node.pivot = new Vector3();
		instance.nodes = new MdxNode[] { node };
		final Sparks object = TestObjects.allocate(Sparks.class);
		TestObjects.set(object, "timelineIds", new int[0]);
		TestObjects.set(object, "squirt", 1L);
		TestObjects.set(object, "steppedSquirt", true);
		object.lifeSpan = 5;
		object.headOrTail = HeadOrTail.HEAD;
		object.ofEffect = ofEffect;
		return new ParticleEmitter2(instance, object);
	}

	private static final class Sparks extends ParticleEmitter2Object {
		private Sparks() {
			super(null, null, 0);
		}

		@Override
		public int getEmissionRate(final float[] out, final int sequence, final int frame, final int counter) {
			out[0] = ((frame >= 300) && (frame < 400)) || ((frame >= 500) && (frame < 600)) ? 8 : 0;
			return 0;
		}
	}

	private static int sparksAt(final boolean ofEffect, final int framesPerSecond, final float speed) {
		final ParticleEmitter2 emitter = sparks(ofEffect);
		final float dt = speed / framesPerSecond;
		for (float time = dt; time < 1.5f; time += dt) {
			emitter.instance.frame = Math.round(time * 1000);
			emitter.update(dt, true);
			emitter.instance.scene.emitterObjectUpdater.update(dt);
		}
		return emitter.alive;
	}

	@Test
	void aFastGameMissesNoSparks() {
		for (final float speed : new float[] { 0.5f, 1, 2, 4, 8 }) {
			for (final int framesPerSecond : new int[] { 15, 20, 30, 60 }) {
				final String when = "speed " + speed + ", " + framesPerSecond + " a second";
				assertEquals(16, sparksAt(true, framesPerSecond, speed), when);
				assertEquals(16, sparksAt(false, framesPerSecond, speed), "of a model file, " + when);
			}
		}
	}

	@Test
	void aPausedGameHasNoneTwice() {
		final ParticleEmitter2 emitter = sparks(true);
		emitter.instance.frame = 310;
		for (int i = 0; i < 100; i++) {
			emitter.update(0, true);
			emitter.instance.scene.emitterObjectUpdater.update(0);
		}
		assertEquals(8, emitter.alive);
	}

	@Test
	void sparksOfTheMomentTheGameWasSavedDoNotComeAgain() {
		final ParticleEmitter2 emitter = sparks(false);
		emitter.emitterObject.lifeSpan = 0.05f;
		emitter.instance.frame = 355;
		emitter.goOn();
		emitter.instance.frame = 365;
		emitter.update(0.1f, true);
		assertEquals(0, emitter.alive);
	}

	@Test
	void theVisibilityTrackDoesNotHoldASquirtBack() {
		final Rates emitterObject = TestObjects.allocate(Rates.class);
		TestObjects.set(emitterObject, "steppedSquirt", true);
		final float[] visibility = new float[1];
		emitterObject.getVisibility(visibility, 0, 0, 0);
		assertEquals(1, visibility[0]);
	}
}

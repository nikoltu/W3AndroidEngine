package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The steps, sounds and blood of an animation: each once in each round, whatever the frame rate and the speed. */
class EventMomentsTest {
	private static final class Counted extends EventObjectSndEmitter {
		private int laid;

		private Counted(final MdxComplexInstance instance, final EventObjectEmitterObject object) {
			super(instance, object);
		}

		@Override
		protected void emit() {
			this.laid++;
			this.currentEmission--;
		}
	}

	private final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
	private final MdxModel model = TestObjects.allocate(MdxModel.class);

	private static Sequence sequence(final long start, final long end, final int flags) {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = "Walk";
		sequence.interval = new long[] { start, end };
		sequence.flags = flags;
		return new Sequence(sequence);
	}

	private Counted emitter(final SequenceLoopMode mode, final long globalSequence, final long... keys) {
		this.model.ok = true;
		this.model.sequences = new ArrayList<>(Arrays.asList(sequence(1000, 2000, 0), sequence(3000, 4000, 1)));
		TestObjects.set(this.instance, "model", this.model);
		TestObjects.set(this.instance, "animationSpeed", 1f);
		TestObjects.set(this.instance, "rendered", true);
		TestObjects.set(this.instance, "particleEmitters2", Collections.emptyList());
		TestObjects.set(this.instance, "attachments", Collections.emptyList());
		this.instance.scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(this.instance.scene, "clockInstances", new ArrayList<>());
		this.instance.sequenceLoopMode = mode;
		final EventObjectEmitterObject object = TestObjects.allocate(EventObjectEmitterObject.class);
		TestObjects.set(object, "ok", true);
		TestObjects.set(object, "model", this.model);
		TestObjects.set(object, "defval", new long[1]);
		TestObjects.set(object, "globalSequence", globalSequence);
		TestObjects.set(object, "keyFrames", keys);
		final Counted emitter = new Counted(this.instance, object);
		TestObjects.set(this.instance, "eventObjectEmitters", new ArrayList<>(Arrays.asList(emitter)));
		this.instance.setSequence(0);
		return emitter;
	}

	/** One frame of an instance in view. */
	private void frame(final Counted emitter, final float dt) {
		TestObjects.call(this.instance, "advanceSeen", new Class<?>[] { float.class }, dt);
		emitter.update(dt, true);
	}

	private static final int[] FRAME_RATES = { 15, 30, 60, 120 };
	private static final float[] SPEEDS = { 0.5f, 1, 2, 3, 8 };

	@Test
	void eachStepOfAWalkIsTakenOnceInEachRound() {
		for (final int framesPerSecond : FRAME_RATES) {
			for (final float speed : SPEEDS) {
				final Counted steps = emitter(SequenceLoopMode.ALWAYS_LOOP, -1, 500, 1000, 1200, 1250, 1700, 1995, 2500);
				int rounds = 0;
				int before = 0;
				while (rounds < 10) {
					frame(steps, speed / framesPerSecond);
					if (this.instance.frame < before) {
						rounds++;
						// the first key of the next round is at its start
						assertEquals((rounds * 5) + 1, steps.laid, framesPerSecond + " a second, speed " + speed);
					}
					before = this.instance.frame;
				}
			}
		}
	}

	@Test
	void aDeathHasAllItsSoundsAndThenNone() {
		for (final int framesPerSecond : FRAME_RATES) {
			for (final float speed : SPEEDS) {
				final Counted sounds = emitter(SequenceLoopMode.NEVER_LOOP, -1, 1100, 1110, 1990);
				for (int i = 0; i < 400; i++) {
					frame(sounds, speed / framesPerSecond);
				}
				assertEquals(3, sounds.laid, framesPerSecond + " a second, speed " + speed);
			}
		}
	}

	@Test
	void whatHappenedOutOfViewDoesNotAllComeAtOnce() {
		final Counted steps = emitter(SequenceLoopMode.NEVER_LOOP, -1, 1100, 1200, 1300, 1700);
		this.instance.advanceClock(0.5f);
		frame(steps, 0.01f);
		assertEquals(1, steps.laid);
		this.instance.advanceClock(0.6f);
		frame(steps, 0.01f);
		assertEquals(1, steps.laid);
	}

	@Test
	void anEffectOfASavedGameDoesNotRepeatItsSound() {
		final Counted sounds = emitter(SequenceLoopMode.NEVER_LOOP, -1, 1000, 1300, 1700);
		this.instance.goOnAt(1500);
		frame(sounds, 0.01f);
		assertEquals(0, sounds.laid);
		frame(sounds, 0.3f);
		assertEquals(1, sounds.laid);
	}

	@Test
	void aUnitThatWalksOnDoesNotTakeItsLastStepAgain() {
		final Counted steps = emitter(SequenceLoopMode.ALWAYS_LOOP, -1, 1200, 1700);
		final MdlxSequence standing = new MdlxSequence();
		standing.name = "Stand";
		standing.interval = new long[] { 5000, 6000 };
		this.model.sequences.set(1, new Sequence(standing));
		final UnitAnimationListenerImpl unit = new UnitAnimationListenerImpl(this.instance, 0, 0);
		unit.playAnimation(true, 0, 1, false);
		frames(steps, 30);
		assertEquals(1, steps.laid);
		for (int i = 0; i < 5; i++) {
			unit.playAnimation(true, 1, 1, false);
			frames(steps, 1);
			unit.playAnimation(true, 0, 1, false);
			frames(steps, 1);
			unit.playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 1, false);
			frames(steps, 1);
			unit.playAnimation(true, PrimaryTag.WALK, SequenceUtils.EMPTY, 1, false);
			frames(steps, 1);
		}
		assertEquals(1, steps.laid);
		frames(steps, 40);
		assertEquals(2, steps.laid);
		// legs that stand still take none
		this.instance.setAnimationSpeed(0);
		frames(steps, 40);
		assertEquals(2, steps.laid);
	}

	private void frames(final Counted emitter, final int count) {
		for (int i = 0; i < count; i++) {
			frame(emitter, 0.01f);
		}
	}

	@Test
	void eventsOfAGlobalSequenceKeepTheirRoundsWhileTheUnitChangesItsAnimation() {
		final Counted sparks = emitter(SequenceLoopMode.ALWAYS_LOOP, 700, 0);
		for (int i = 0; i < 1000; i++) {
			if ((i % 7) == 0) {
				this.instance.setSequence(0);
			}
			frame(sparks, 0.01f);
		}
		assertEquals(1 + (this.instance.counter / 700), sparks.laid);
	}
}

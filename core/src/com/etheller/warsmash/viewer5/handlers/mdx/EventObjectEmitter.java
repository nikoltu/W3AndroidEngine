package com.etheller.warsmash.viewer5.handlers.mdx;

import com.etheller.warsmash.viewer5.EmittedObject;

public abstract class EventObjectEmitter<EMITTER_OBJECT extends EventObjectEmitterObject, EMITTED_OBJECT extends EmittedObject<MdxComplexInstance, ? extends MdxEmitter<MdxComplexInstance, EMITTER_OBJECT, EMITTED_OBJECT>>>
		extends MdxEmitter<MdxComplexInstance, EMITTER_OBJECT, EMITTED_OBJECT> {
	private static final long[] valueHeap = { 0L };

	private int lastEmissionKey;
	/** Up to where the rounds of a global sequence are counted. */
	private int lastCounter;
	/** Those at the end of a sequence that is over by the time this is updated. */
	private int passedAtEnd;

	public EventObjectEmitter(final MdxComplexInstance instance, final EMITTER_OBJECT emitterObject) {
		super(instance, emitterObject);
		this.lastEmissionKey = -1;
	}

	@Override
	public void update(final float dt, final boolean objectVisible) {
		super.update(dt, objectVisible);
		this.passedAtEnd = 0;
	}

	@Override
	protected void updateEmission(final float dt) {
		final MdxComplexInstance instance = this.instance;
		this.currentEmission += this.passedAtEnd;

		if (instance.allowParticleSpawn) {
			final EMITTER_OBJECT emitterObject = this.emitterObject;

			final int keyframe = emitterObject.getValue(valueHeap, instance);

			int passed;
			if (emitterObject.globalSequence == -1) {
				passed = keyframe == this.lastEmissionKey ? 0 : passedUntil(keyframe);
			}
			else {
				passed = emitterObject.passedInRounds(Math.max(instance.eventsFromCounter, this.lastCounter),
						instance.counter);
				this.lastCounter = instance.counter;
			}
			if (keyframe != this.lastEmissionKey) {
				this.lastEmissionKey = keyframe;
				if (keyframe != -1) {
					// before its first key a global sequence that starts over has no event
					passed = Math.max(passed, 1);
				}
			}
			this.currentEmission += passed;
		}

	}

	/** How many keys of the sequence up to this one the last update has passed. */
	private int passedUntil(final int keyframe) {
		final long[] keyFrames = this.emitterObject.keyFrames;
		final long from = this.instance.eventsFromFrame;
		int passed = 0;
		for (int i = keyframe; i > this.lastEmissionKey; i--) {
			// one at the very start of the sequence is passed with its first step
			if ((keyFrames[i] < from) || ((keyFrames[i] == from) && (this.lastEmissionKey != -1))) {
				break;
			}
			passed++;
		}
		return passed;
	}

	/** The sequence has reached its end, and is not at any of its frames any more when this is updated. */
	void passUntil(final int end) {
		final MdxComplexInstance instance = this.instance;
		final EMITTER_OBJECT emitterObject = this.emitterObject;
		if (emitterObject.globalSequence == -1) {
			final long start = emitterObject.model.getSequences().get(instance.sequence).getInterval()[0];
			final int keyframe = emitterObject.getValueAtTime(valueHeap, end, start, end);
			if (keyframe > this.lastEmissionKey) {
				this.passedAtEnd = passedUntil(keyframe);
				this.lastEmissionKey = keyframe;
			}
		}
	}

	/** Goes on in the middle of a sequence, whose events until there happened before the game was saved. */
	void goOn() {
		this.lastEmissionKey = this.emitterObject.getValue(valueHeap, this.instance);
	}

	/** Those on a global sequence do not know of the sequences of the model. */
	public void reset() {
		if (this.emitterObject.globalSequence == -1) {
			this.lastEmissionKey = -1;
		}
	}

	@Override
	protected void emit() {
		this.emitObject(0);
	}

}

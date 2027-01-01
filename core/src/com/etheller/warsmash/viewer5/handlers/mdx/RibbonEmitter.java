package com.etheller.warsmash.viewer5.handlers.mdx;

import com.etheller.warsmash.util.WarsmashConstants;

public class RibbonEmitter extends MdxEmitter<MdxComplexInstance, RibbonEmitterObject, Ribbon> {
	private static final float[] colorHeap = new float[3];
	private static final float[] alphaHeap = new float[1];
	private static final long[] slotHeap = new long[1];

	public Ribbon first;
	public Ribbon last;
	/** What all pieces of the ribbon look like, read when they are drawn. */
	final byte[] color = new byte[4];
	int slot;

	public RibbonEmitter(final MdxComplexInstance instance, final RibbonEmitterObject emitterObject) {
		super(instance, emitterObject);
	}

	void readLook() {
		final MdxComplexInstance instance = this.instance;
		final RibbonEmitterObject emitterObject = this.emitterObject;
		emitterObject.getColor(colorHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getAlpha(alphaHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getTextureSlot(slotHeap, instance.sequence, instance.frame, instance.counter);

		final byte[] color = this.color;
		color[0] = toByte(colorHeap[0]);
		color[1] = toByte(colorHeap[1]);
		color[2] = toByte(colorHeap[2]);
		color[3] = toByte(alphaHeap[0]);

		this.slot = (int) slotHeap[0];
	}

	/** Curves between two keys swing past the full brightness, which is not to come out as black. */
	private static byte toByte(final float part) {
		return (byte) (Math.max(0, Math.min(1, part)) * 255);
	}

	@Override
	protected void updateEmission(final float dt) {
		final MdxComplexInstance instance = this.instance;

		if (instance.allowParticleSpawn) {
			final RibbonEmitterObject emitterObject = this.emitterObject;

			// It doesn't make sense to emit more than 1 ribbon at the same time.
			this.currentEmission = Math.min(this.currentEmission
					+ (emitterObject.emissionRate * dt * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR), 1);
		}

	}

	@Override
	protected void emit() {
		final Ribbon ribbon = emitObject(0);
		final Ribbon last = this.last;

		if (last != null) {
			last.next = ribbon;
			ribbon.prev = last;
		}
		else {
			this.first = ribbon;
		}

		this.last = ribbon;
	}

	@Override
	public void kill(final Ribbon object) {
		super.kill(object);

		final Ribbon prev = object.prev;
		final Ribbon next = object.next;

		if (object == this.first) {
			this.first = next;
		}

		if (object == this.last) {
			this.first = null;
			this.last = null;
		}

		if (prev != null) {
			prev.next = next;
		}

		if (next != null) {
			next.prev = prev;
		}

		object.prev = null;
		object.next = null;
	}

	@Override
	protected Ribbon createObject() {
		return new Ribbon(this);
	}

}

package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.List;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;

public class ParticleEmitter2 extends MdxEmitter<MdxComplexInstance, ParticleEmitter2Object, Particle2> {
	private static final float[] emissionRateHeap = new float[1];
	static final float MAX_FRAME_SECONDS = 0.5f;
	/** Of those that come for the way of the model, which may be fast. */
	private static final int MOST_ALONG_WAY = 500;
	/** The steps in which the past of an effect is gone through; a burst keeps its rate longer. */
	private static final float SAMPLE_SECONDS = 0.02f;
	private static final int SAMPLE_FRAMES = 20;
	/** Particles of the past that come in one frame before the emitters after them have theirs in so many frames. */
	private static final int MOST_AT_ONCE = 1500;
	private static final int PARTS = 4;

	protected final MdxNode node;
	private int lastEmissionKey;
	private float lastSquirtRate;
	private BirthSource birthSource;
	/** Whether {@link EffectLimit} has it not drawn in this frame. */
	boolean leftOut;
	/** How much of it is shown while it goes or comes back for that; below 0 when it does neither. */
	float fade = -1;
	/** Whether it was in a picture before, as only then it is seen to go. */
	boolean seen;
	/** When it was last updated, by the count and the time of the scene; -1 for never. */
	private int lastUpdate = -1;
	private double lastSeconds;
	private int lastSequence = -1;
	private int lastFrame;
	/** The past of which particles are still to come: how old the first are, and when that was. */
	private int partsToCome;
	private float pastAge;
	private float pastStep;
	private float pastRate;
	private int pastSequence;
	private int pastFrame;
	private double pastSeconds;
	/** Of one that has particles along its way: the way of the node, which starts when it is first seen. */
	private NodeWay way;
	private int lastWay = -1;
	private float wayChance;
	/** Only of one whose particles have ways. */
	private WayParticle.Heap wayHeap;

	public ParticleEmitter2(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
		super(instance, emitterObject);

		this.node = instance.nodes[emitterObject.index];
		this.lastEmissionKey = -1;
	}

	/** Puts an emitter without living particles back as it was made, but for the particles it has made already. */
	void renew() {
		this.instance = null;
		this.currentEmission = 0;
		this.lastEmissionKey = -1;
		this.lastSquirtRate = 0;
		this.birthSource = null;
		this.leftOut = false;
		this.fade = -1;
		this.seen = false;
		this.lastWay = -1;
		this.lastUpdate = -1;
		this.lastSequence = -1;
		this.lastSeconds = 0;
		this.lastFrame = 0;
		this.partsToCome = 0;
		this.pastAge = 0;
		this.pastStep = 0;
		this.pastRate = 0;
		this.pastSequence = 0;
		this.pastFrame = 0;
		this.pastSeconds = 0;
		if (this.way != null) {
			this.way.forget();
		}
		for (int i = 0, n = this.objects.size(); i < n; i++) {
			this.objects.get(i).renew();
		}
	}

	/**
	 * Puts the farthest first. From one frame to the next few change their places, so that this is hardly more than one
	 * look at each.
	 *
	 * @param toViewer the direction from the picture to the viewer, in the space that the particles are in
	 */
	void sortByDistance(final Vector3 toViewer) {
		final List<Particle2> objects = this.objects;
		for (int i = 0, n = this.alive; i < n; i++) {
			final Particle2 particle = objects.get(i);
			final float nearness = particle.location.dot(toViewer);
			particle.nearness = nearness;
			int to = i;
			for (; (to > 0) && (objects.get(to - 1).nearness > nearness); to--) {
				final Particle2 nearer = objects.get(to - 1);
				objects.set(to, nearer);
				nearer.index = to;
			}
			if (to != i) {
				objects.set(to, particle);
				particle.index = to;
			}
		}
	}

	/** Whether nothing of it is drawn, for there being too many. */
	boolean isGone() {
		return this.leftOut && (this.fade <= 0);
	}

	/** By how much its particles are fainter than they would be. */
	float shownShare() {
		return this.fade < 0 ? 1 : this.fade;
	}

	Texture texture() {
		final long replaceableId = this.emitterObject.replaceableId;
		if ((replaceableId > 0) && (replaceableId < WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT)
				&& (this.instance.replaceableTextures[(int) replaceableId] != null)) {
			return this.instance.replaceableTextures[(int) replaceableId];
		}
		return this.emitterObject.internalTexture;
	}

	/** How many values {@link #keepEmission} writes. */
	static final int EMISSION_VALUES = 3;

	/** Writes where the emission is, for the emitter that goes on in its place. */
	void keepEmission(final float[] values, final int offset) {
		values[offset] = this.currentEmission;
		values[offset + 1] = this.lastEmissionKey;
		values[offset + 2] = this.lastSquirtRate;
	}

	void resumeEmission(final float[] values, final int offset) {
		this.currentEmission = values[offset];
		this.lastEmissionKey = (int) values[offset + 1];
		this.lastSquirtRate = values[offset + 2];
	}

	/** Has a squirt whose particles would be gone by the frame of the instance not go off when it is first asked. */
	void goOn() {
		this.lastUpdate = -1;
		this.lastSequence = -1;
		this.partsToCome = 0;
		final MdxComplexInstance instance = this.instance;
		if (instance.sequence < 0) {
			return;
		}
		final long start = ((MdxModel) instance.model).sequences.get(instance.sequence).getInterval()[0];
		final int before = instance.frame - Math.round(this.emitterObject.lifeSpan * 1000);
		if (before < start) {
			return;
		}
		final int keyBefore = this.emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, before,
				instance.counter);
		final int key = this.emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, instance.frame,
				instance.counter);
		if (key == keyBefore) {
			this.lastEmissionKey = key;
			this.lastSquirtRate = emissionRateHeap[0];
			this.lastSequence = instance.sequence;
			this.lastFrame = instance.frame;
		}
	}

	/** Decides the births of a frame, and where each is, in place of the model's emission rate and place. */
	public interface BirthSource {
		int births(float dt);

		/** The middle of the area the next particle is born in, in the world. */
		void place(Vector3 out);
	}

	public void setBirthSource(final BirthSource birthSource) {
		this.birthSource = birthSource;
	}

	BirthSource getBirthSource() {
		return this.birthSource;
	}

	/** Measured: the births and the movement of these particles count a frame for 0 to half a second. */
	static float frameSeconds(final float dt) {
		return Math.min(Math.max(dt, 0), MAX_FRAME_SECONDS);
	}

	@Override
	public void update(final float dt, final boolean objectVisible) {
		if (this.emitterObject.standing) {
			stand(objectVisible);
		}
		else {
			if (objectVisible) {
				if (this.partsToCome > 0) {
					emitPast(PARTS - this.partsToCome--, PARTS);
				}
				catchUp(dt);
			}
			super.update(dt, objectVisible);
		}
		if (this.instance.scene != null) {
			noteUpdate();
		}
	}

	/** To be called at the end of each update that may have births. */
	final void noteUpdate() {
		final EmittedObjectUpdater updater = this.instance.scene.emitterObjectUpdater;
		this.lastUpdate = updater.getUpdates();
		this.lastSeconds = updater.getSeconds();
		this.lastSequence = this.instance.sequence;
		this.lastFrame = this.instance.frame;
	}

	/**
	 * Has an effect that comes into view, or that a loaded game goes on with, begin with the particles that it would
	 * have had there, each as old as it would be, and not with none.
	 */
	private void catchUp(final float frameTime) {
		final MdxComplexInstance instance = this.instance;
		final ParticleEmitter2Object object = this.emitterObject;
		if (!object.ofEffect || object.alongWay || (this.birthSource != null) || !instance.allowParticleSpawn
				|| (instance.scene == null) || (instance.sequence < 0) || !(instance.getAnimationSpeed() > 0)) {
			return;
		}
		final EmittedObjectUpdater updater = instance.scene.emitterObjectUpdater;
		final boolean known = this.lastUpdate >= 0;
		if (known && ((updater.getUpdates() - this.lastUpdate) <= 1)) {
			return;
		}
		final float dt = frameSeconds(frameTime);
		final float perSecond = 1000 * instance.getAnimationSpeed();
		final long[] interval = ((MdxModel) instance.model).sequences.get(instance.sequence).getInterval();
		// what it did before the sequence is known only of one that went on with it all the time
		final boolean wentRound = known && (this.lastSequence == instance.sequence) && !instance.endsSequence()
				&& (interval[1] > interval[0]);
		float from = Math.min(object.lifeSpan,
				known ? (float) (updater.getSeconds() - this.lastSeconds) : Float.POSITIVE_INFINITY);
		if (!wentRound) {
			from = Math.min(from, (instance.frame - interval[0]) / perSecond);
		}
		if (from <= (dt + SAMPLE_SECONDS)) {
			return;
		}
		this.pastRate = known && (this.lastSequence == instance.sequence) ? this.lastSquirtRate : 0;
		this.pastAge = from;
		this.pastStep = dt;
		this.pastSequence = instance.sequence;
		this.pastFrame = instance.frame;
		this.pastSeconds = updater.getSeconds();
		// the others come with the next frames, where many effects come into view in one
		final int parts = updater.getCaughtUp() < MOST_AT_ONCE ? 1 : PARTS;
		this.partsToCome = parts - 1;
		this.lastSquirtRate = emitPast(0, parts);
	}

	/**
	 * Goes through the past that was noted, and has each so many-th of its particles there as old as it is by now.
	 *
	 * @return the rate at the end of it
	 */
	private float emitPast(final int part, final int parts) {
		final MdxComplexInstance instance = this.instance;
		final ParticleEmitter2Object object = this.emitterObject;
		final EmittedObjectUpdater updater = instance.scene.emitterObjectUpdater;
		final float passed = (float) (updater.getSeconds() - this.pastSeconds) - this.pastStep;
		final float perSecond = 1000 * instance.getAnimationSpeed();
		final long[] interval = ((MdxModel) instance.model).sequences.get(this.pastSequence).getInterval();
		final int type = object.headOrTail.ordinal();
		final int before = this.alive;
		float rate = this.pastRate;
		float births = part == 0 ? this.currentEmission : 0;
		final float emission = this.currentEmission;
		int born = 0;
		boolean first = this.pastAge >= object.lifeSpan;
		for (float age = this.pastAge; age > this.pastStep; age -= SAMPLE_SECONDS) {
			long frame = this.pastFrame - Math.round((double) age * perSecond);
			if (frame < interval[0]) {
				frame = interval[0] + Math.floorMod(frame - interval[0], interval[1] - interval[0]);
			}
			object.getEmissionRate(emissionRateHeap, this.pastSequence, (int) frame, instance.counter);
			final float now = emissionRateHeap[0];
			if (object.steppedSquirt) {
				// what rose before that has no living particles any more
				births += !first && (now > 0) && (rate <= 0) ? now : 0;
				rate = now;
			}
			else if ((now > 0) && (object.squirt == 0)) {
				object.getVisibility(emissionRateHeap, this.pastSequence, (int) frame, instance.counter);
				births += emissionRateHeap[0] > 0 ? now * Math.min(SAMPLE_SECONDS, age - this.pastStep)
						* WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR : 0;
			}
			first = false;
			for (; births >= 1; births--) {
				if (((born++ % parts) == part) && ((age + passed) < object.lifeSpan) && (this.alive < maxObjects())) {
					((Particle2) emitObject(type)).grow(age + passed);
				}
			}
		}
		// the births counted it down
		this.currentEmission = part == 0 ? births : emission;
		updater.addCaughtUp(this.alive - before);
		return rate;
	}

	private void squirt(final float rate) {
		// Measured on 1.29: all at once when the rate rises above zero, not again at later keys while it stays
		// there; a negative rate counts as zero.
		if ((rate > 0) && (this.lastSquirtRate <= 0)) {
			this.currentEmission += rate;
		}
		this.lastSquirtRate = rate;
	}

	/** Has no burst be missed that begins and ends between two frames of a fast game or a slow picture. */
	private void squirtBetweenFrames(final float dt) {
		final MdxComplexInstance instance = this.instance;
		if (instance.sequence < 0) {
			return;
		}
		// the start of a sequence is as far back as one goes that has just begun
		final int start = (int) ((MdxModel) instance.model).sequences.get(instance.sequence).getInterval()[0];
		int from = Math.max(start, instance.frame - Math.round(dt * 1000 * instance.getAnimationSpeed())) - SAMPLE_FRAMES;
		if ((this.lastSequence == instance.sequence) && (this.lastFrame <= instance.frame)) {
			from = Math.max(from, this.lastFrame);
		}
		for (int frame = from + SAMPLE_FRAMES; frame < instance.frame; frame += SAMPLE_FRAMES) {
			this.emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, frame, instance.counter);
			squirt(emissionRateHeap[0]);
		}
	}

	/** Keeps the particles while the emitter is shown and its sequence runs, and makes them when there are none. */
	private void stand(final boolean objectVisible) {
		final MdxComplexInstance instance = this.instance;
		if (!objectVisible) {
			if (getStopSeconds() > 0) {
				leave(Float.POSITIVE_INFINITY);
			}
			else {
				clear();
			}
			return;
		}
		if (!instance.allowParticleSpawn) {
			if ((getStopSeconds() > 0) && (this.alive > 0) && !this.objects.get(0).leaving) {
				// the next sequence may show them on
				leave(mayBeShownOn() ? this.emitterObject.lifeSpan / 2 : Float.POSITIVE_INFINITY);
			}
			return;
		}
		if ((this.alive > 0) && this.objects.get(0).leaving) {
			clear();
			return;
		}
		if (this.alive > 0) {
			for (int i = 0; i < this.alive; i++) {
				this.objects.get(i).health = this.emitterObject.lifeSpan;
			}
			return;
		}
		this.emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, instance.frame, instance.counter);
		if (emissionRateHeap[0] > 0) {
			final int count = Math.min(Math.max(1, Math.round(emissionRateHeap[0])), maxObjects());
			for (int i = 0; i < count; i++) {
				emit();
			}
			this.currentEmission = 0;
		}
	}

	/** Whether a sequence that can follow on the one that is over may begin with the emitter shown. */
	private boolean mayBeShownOn() {
		final MdxComplexInstance instance = this.instance;
		if (instance.sequence < 0) {
			return true;
		}
		final List<Sequence> sequences = ((MdxModel) instance.model).sequences;
		if (!comesOnce(sequences.get(instance.sequence))) {
			return true;
		}
		for (int i = 0; i < sequences.size(); i++) {
			final int start = (int) sequences.get(i).getInterval()[0];
			if ((i != instance.sequence) && isShown(i, start)) {
				return true;
			}
		}
		return false;
	}

	/** Others may be played again at once. */
	private static boolean comesOnce(final Sequence sequence) {
		return sequence.getPrimaryTags().contains(PrimaryTag.BIRTH) || sequence.getPrimaryTags().contains(PrimaryTag.DEATH)
				|| sequence.getPrimaryTags().contains(PrimaryTag.DISSIPATE);
	}

	private boolean isShown(final int sequence, final int frame) {
		this.emitterObject.getVisibility(emissionRateHeap, sequence, frame, this.instance.counter);
		if (!(emissionRateHeap[0] > 0)) {
			return false;
		}
		this.emitterObject.getEmissionRate(emissionRateHeap, sequence, frame, this.instance.counter);
		return emissionRateHeap[0] > 0;
	}

	/** Has the particles that stay go as they do at a stop: the emitter is not updated any more. */
	void end() {
		if (this.emitterObject.standing && (getStopSeconds() > 0)) {
			leave(Float.POSITIVE_INFINITY);
		}
	}

	/** How long the particles take to go when the effect stops. */
	private float getStopSeconds() {
		return this.emitterObject.look == null ? 0 : this.emitterObject.look.getStopSeconds();
	}

	/** Has the particles go that have no more than some health left. */
	private void leave(final float mostHealth) {
		for (int i = 0; i < this.alive; i++) {
			final Particle2 particle = this.objects.get(i);
			if (!particle.leaving && (particle.health > 0) && (particle.health <= mostHealth)) {
				particle.leaving = true;
				particle.health = getStopSeconds();
			}
		}
	}

	/** Moves the place of a birth back to where the node was then, when it goes on the way of the last frame. */
	void placeOnWay(final Vector3 place) {
		if (this.way != null) {
			this.way.place(place);
		}
	}

	@Override
	protected int maxObjects() {
		return this.emitterObject.alongWay ? MOST_ALONG_WAY : super.maxObjects();
	}

	@Override
	protected void updateEmission(final float frameTime) {
		final float dt = frameSeconds(frameTime);
		final MdxComplexInstance instance = this.instance;
		float share = dt;
		if (this.emitterObject.alongWay) {
			if (this.way == null) {
				this.way = new NodeWay();
			}
			share = this.way.follow(this.node, frameTime, instance.scene.emitterObjectUpdater.getUpdates());
		}

		if (instance.allowParticleSpawn) {
			if (this.birthSource != null) {
				this.currentEmission += this.birthSource.births(dt);
				return;
			}
			final ParticleEmitter2Object emitterObject = this.emitterObject;
			final int keyframe = emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, instance.frame,
					instance.counter);

			if (emitterObject.steppedSquirt) {
				final float rate = emissionRateHeap[0];
				squirtBetweenFrames(frameTime);
				squirt(rate);
			}
			else if (emitterObject.squirt != 0) {
				if (keyframe != this.lastEmissionKey) {
					this.currentEmission += emissionRateHeap[0];
				}

				this.lastEmissionKey = keyframe;
			}
			else {
				this.currentEmission += emissionRateHeap[0] * share * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
			}
			if (this.way != null) {
				this.way.startBirths(this.currentEmission);
			}
		}
	}

	@Override
	protected void emit() {
		emitObject(this.emitterObject.headOrTail.ordinal());
	}

	WayParticle.Heap getWayHeap() {
		if (this.wayHeap == null) {
			this.wayHeap = new WayParticle.Heap();
		}
		return this.wayHeap;
	}

	/** The way of the next particle: all in turn, so that those of one start do not lie on each other. */
	int nextWay() {
		this.lastWay = (this.lastWay + 1) % this.emitterObject.ways.getCount();
		return this.lastWay;
	}

	/** From 0 to 1, evenly spread over any number of them in a row. */
	float nextWayChance() {
		this.wayChance = (this.wayChance + 0.618034f) % 1;
		return this.wayChance;
	}

	float getSequenceSeconds() {
		final int sequence = this.instance.sequence;
		return sequence < 0 ? 0
				: Math.max(this.instance.frame - (int) ((MdxModel) this.instance.model).sequences.get(sequence).getInterval()[0], 0) / 1000f;
	}

	@Override
	protected Particle2 createObject() {
		return this.emitterObject.ways != null ? new WayParticle(this) : new Particle2(this);
	}

}

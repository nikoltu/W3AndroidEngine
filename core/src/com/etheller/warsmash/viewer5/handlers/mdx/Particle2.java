package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.EmittedObject;

public class Particle2 extends EmittedObject<MdxComplexInstance, ParticleEmitter2> {
	private static final Vector3 worldScaleHeap = new Vector3();
	private static final Vector3 placeHeap = new Vector3();
	private static final Matrix4 worldMatrixHeap = new Matrix4();
	private static final Quaternion worldRotationHeap = new Quaternion();
	private static final Quaternion HALF_PI_Z = new Quaternion().setFromAxisRad(0, 0, 1, (float) (Math.PI / 2));
	public int tail = 0;
	private float gravity = 0;
	private boolean resting;
	/** Of a resting one: how long it has been there, and whether it goes now, for as long as its health lasts. */
	float restedSeconds;
	boolean leaving;
	/** What it drew when it was born, from 0 to 1, for heads that differ by particle. */
	float chance;
	float otherChance;
	float axisChance;
	float axisTurnChance;
	float axisLengthChance;
	/** The angle that its head had last, and what comes of that: most keep one, or all of a picture have one. */
	float turnAngle = Float.NaN;
	float turnCos;
	float turnSin;
	/** The direction that the last two but one of its chances give its axis, once that was asked for. */
	boolean directionKnown;
	float directionX;
	float directionY;
	float directionZ;
	/** How near it is to the viewer, for the order of those that are sorted. */
	float nearness;
	public final Vector3 location = new Vector3();
	public final Vector3 velocity = new Vector3();
	public final Vector3 scale = new Vector3(1, 1, 1);

	private static final Quaternion rotationHeap = new Quaternion();
	private static final Quaternion rotationHeap2 = new Quaternion();
	private static final float[] widthHeap = new float[1];
	private static final float[] lengthHeap = new float[1];
	private static final float[] latitudeHeap = new float[1];
	private static final float[] variationHeap = new float[1];
	private static final float[] speedHeap = new float[1];
	private static final float[] gravityHeap = new float[1];

	public Particle2(final ParticleEmitter2 emitter) {
		super(emitter);
	}

	/** Puts the particle back as it was made. */
	void renew() {
		this.health = 0;
		this.index = 0;
		this.tail = 0;
		this.gravity = 0;
		this.resting = false;
		this.restedSeconds = 0;
		this.leaving = false;
		this.chance = 0;
		this.otherChance = 0;
		this.axisChance = 0;
		this.axisTurnChance = 0;
		this.axisLengthChance = 0;
		this.turnAngle = Float.NaN;
		this.turnCos = 0;
		this.turnSin = 0;
		this.directionKnown = false;
		this.directionX = 0;
		this.directionY = 0;
		this.directionZ = 0;
		this.nearness = 0;
		this.location.setZero();
		this.velocity.setZero();
		this.scale.set(1, 1, 1);
	}

	@Override
	protected void bind(final int flags) {
		final MdxComplexInstance instance = this.emitter.instance;
		final ParticleEmitter2Object emitterObject = this.emitter.emitterObject;

		emitterObject.getWidth(widthHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getLength(lengthHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getLatitude(latitudeHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getVariation(variationHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getSpeed(speedHeap, instance.sequence, instance.frame, instance.counter);
		emitterObject.getGravity(gravityHeap, instance.sequence, instance.frame, instance.counter);

		final MdxNode node = this.emitter.node;
		final Vector3 pivot = node.pivot;
		final Vector3 scale = node.getWorldScale(worldScaleHeap);
		final float width = widthHeap[0] * 0.5f;
		final float length = lengthHeap[0] * 0.5f;
		final float latitude = (float) Math.toRadians(latitudeHeap[0]);
		final float variation = variationHeap[0];
		final float speed = speedHeap[0];
		final Vector3 location = this.location;
		final Vector3 velocity = this.velocity;

		this.health = emitterObject.lifeSpan;
		this.tail = flags;
		this.resting = emitterObject.standing;
		this.restedSeconds = 0;
		this.leaving = false;
		if (emitterObject.headShape != null) {
			this.chance = RenderMathUtils.randomInRange(0, 1);
			this.otherChance = RenderMathUtils.randomInRange(0, 1);
			if (emitterObject.headShape.drawsAxes()) {
				this.directionKnown = false;
				this.axisChance = RenderMathUtils.randomInRange(0, 1);
				this.axisTurnChance = RenderMathUtils.randomInRange(0, 1);
				this.axisLengthChance = RenderMathUtils.randomInRange(0, 1);
			}
		}
		// the world matrix scales what is in the space of the model
		this.gravity = emitterObject.modelSpace == 0 ? gravityHeap[0] * scale.z : gravityHeap[0];

		this.scale.set(scale);

		// Local location
		location.x = pivot.x + RenderMathUtils.randomInRange(-width, width);
		location.y = pivot.y + RenderMathUtils.randomInRange(-length, length);
		location.z = pivot.z;

		// World location
		if (emitterObject.modelSpace == 0) {
			final ParticleEmitter2.BirthSource birthSource = this.emitter.getBirthSource();
			if (birthSource != null) {
				birthSource.place(placeHeap);
				location.rot(node.getWorldMatrix(worldMatrixHeap)).add(placeHeap);
			}
			else {
				location.prj(node.getWorldMatrix(worldMatrixHeap));
				this.emitter.placeOnWay(location);
			}
		}

		// Local rotation
		final boolean line = emitterObject.lineEmitter != 0;
		final float tilt = RenderMathUtils.randomInRange(-latitude, latitude);
		final float turn = line ? 0 : RenderMathUtils.randomInRange((float) -Math.PI, (float) Math.PI);
		localRotation(line, tilt, turn, rotationHeap);

		// World rotation
		if (emitterObject.modelSpace == 0) {
			rotationHeap.mulLeft(node.getWorldRotation(worldRotationHeap));
		}

		// Apply the rotation
		velocity.set(RenderMathUtils.VEC3_UNIT_Z);
		rotationHeap.transform(velocity);

		// Apply speed: the variation is a share of the speed, and only ever adds to it.
		velocity.scl(speed * (1 + (variation * RenderMathUtils.randomInRange(0, 1))));

		// Apply the parent's scale
		if (emitterObject.modelSpace == 0) {
			velocity.scl(scale);
		}
	}

	/**
	 * The turn that takes the emitter's up axis to a particle's direction: a flat fan for a line emitter, else a round
	 * cone.
	 *
	 * @param tilt how far the direction leaves the up axis, in radians
	 * @param turn how far it goes round the up axis, in radians; a line emitter has none
	 */
	static Quaternion localRotation(final boolean line, final float tilt, final float turn, final Quaternion out) {
		out.set(HALF_PI_Z);
		// Without a tilt the turn changes nothing but the last digits, by another amount for every particle.
		if (!line && (tilt != 0)) {
			out.mul(rotationHeap2.setFromAxisRad(0, 0, 1, turn));
		}
		return out.mul(rotationHeap2.setFromAxisRad(0, 1, 0, tilt));
	}

	/** Makes one that is born now as old as it would be if it had been born before. */
	void grow(final float seconds) {
		this.health -= seconds;
		this.restedSeconds += seconds;
		if (!this.resting) {
			this.location.mulAdd(this.velocity, seconds);
			this.location.z -= (this.gravity * seconds * seconds) / 2;
			this.velocity.z -= this.gravity * seconds;
		}
	}

	@Override
	public void update(final float frameTime) {
		final float dt = ParticleEmitter2.frameSeconds(frameTime);
		this.health -= dt;
		this.restedSeconds += dt;

		if ((this.health > 0) && !this.resting) {
			this.velocity.z -= this.gravity * dt;

			this.location.x += this.velocity.x * dt;
			this.location.y += this.velocity.y * dt;
			this.location.z += this.velocity.z * dt;
		}
	}

}

package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

/** A particle that goes the way that an effect tells for it, and not straight on. */
final class WayParticle extends Particle2 {
	/** What all particles of an emitter reckon with. */
	static final class Heap {
		private final Matrix4 matrix = new Matrix4();
		private final Vector3 place = new Vector3();
		private final Vector3 step = new Vector3();
	}

	private final ParticleWays ways;
	private final boolean ofModel;
	private final boolean pointsAlong;
	private int way;
	/** The middle of the emitter when the particle was born. */
	private final Vector3 middle = new Vector3();
	/** Where the axes of the emitter pointed then, and how long they were; not used in the space of the model. */
	private final float[] axes = new float[9];

	WayParticle(final ParticleEmitter2 emitter) {
		super(emitter);
		final ParticleEmitter2Object emitterObject = emitter.emitterObject;
		this.ways = emitterObject.ways;
		this.ofModel = emitterObject.modelSpace != 0;
		this.pointsAlong = (emitterObject.headShape != null) && emitterObject.headShape.followsWay();
	}

	@Override
	protected void bind(final int flags) {
		super.bind(flags);
		final ParticleEmitter2Object emitterObject = this.emitter.emitterObject;
		this.way = this.emitter.nextWay();
		this.middle.set(this.location);
		if (emitterObject.modelSpace == 0) {
			if (emitterObject.ways.isTurning()) {
				final float[] matrix = this.emitter.node.getWorldMatrix(this.emitter.getWayHeap().matrix).val;
				for (int i = 0; i < 3; i++) {
					System.arraycopy(matrix, i * 4, this.axes, i * 3, 3);
				}
			}
			else {
				for (int i = 0; i < 9; i++) {
					this.axes[i] = 0;
				}
				this.axes[0] = this.scale.x;
				this.axes[4] = this.scale.y;
				this.axes[8] = this.scale.z;
			}
		}
		final Vector3 start = this.emitter.getWayHeap().place;
		emitterObject.ways.readStart(this.way, this.emitter.getSequenceSeconds(), this.emitter.nextWayChance(), start,
				this.emitter.getWayHeap().step);
		if (emitterObject.modelSpace == 0) {
			turn(start);
		}
		this.middle.add(start);
		this.velocity.setZero();
		go(0);
	}

	@Override
	public void update(final float frameTime) {
		final float dt = ParticleEmitter2.frameSeconds(frameTime);
		this.health -= dt;
		this.restedSeconds += dt;
		if (this.health > 0) {
			go(this.restedSeconds);
		}
	}

	@Override
	void grow(final float seconds) {
		this.health -= seconds;
		this.restedSeconds += seconds;
		go(this.restedSeconds);
	}

	private void go(final float age) {
		final float[] way = this.ways.getWay(this.way);
		final float at = this.ways.placeOf(age);
		final int from = this.ways.stepOf(at);
		final int to = this.ways.after(from);
		final float share = at - (from / ParticleWays.LANES);
		final float stepX = way[to] - way[from];
		final float stepY = way[to + 1] - way[from + 1];
		final float stepZ = way[to + 2] - way[from + 2];
		final float x = way[from] + (stepX * share);
		final float y = way[from + 1] + (stepY * share);
		final float z = way[from + 2] + (stepZ * share);
		final Vector3 middle = this.middle;
		final float[] axes = this.axes;
		if (this.ofModel) {
			this.location.set(middle.x + x, middle.y + y, middle.z + z);
		}
		else {
			this.location.set(middle.x + ((axes[0] * x) + (axes[3] * y) + (axes[6] * z)),
					middle.y + ((axes[1] * x) + (axes[4] * y) + (axes[7] * z)),
					middle.z + ((axes[2] * x) + (axes[5] * y) + (axes[8] * z)));
		}
		final boolean partlyOfWorld = this.ways.isPartlyOfWorld();
		// one that comes to rest goes on pointing where it went
		if (this.pointsAlong && (partlyOfWorld || (stepX != 0) || (stepY != 0) || (stepZ != 0))) {
			this.velocity.set(stepX, stepY, stepZ);
			if (!this.ofModel) {
				turn(this.velocity);
			}
		}
		if (partlyOfWorld) {
			final Vector3 place = this.emitter.getWayHeap().place;
			final Vector3 step = this.emitter.getWayHeap().step;
			this.ways.readOfWorld(age, place, step);
			this.location.add(place.scl(this.scale));
			if (this.pointsAlong) {
				this.velocity.add(step.scl(this.scale));
			}
		}
	}

	private void turn(final Vector3 vector) {
		final float[] axes = this.axes;
		vector.set((axes[0] * vector.x) + (axes[3] * vector.y) + (axes[6] * vector.z),
				(axes[1] * vector.x) + (axes[4] * vector.y) + (axes[7] * vector.z),
				(axes[2] * vector.x) + (axes[5] * vector.y) + (axes[8] * vector.z));
	}
}

package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbStrands;

/** A particle that is drawn as a point of a ribbon. Its place is told for its whole life when it is born. */
final class RibbonPoint extends Particle2 {
	/** Which birth of the emitter it is of, as the object is used again for others. */
	int birth;
	private float lifeSpan;
	private float worldScale;
	private float textureAtBirth;
	private float textureOverLife;
	private float pictureAtBirth;
	private float pictureOverLife;
	private float size;
	private float brightness;
	private float alpha;
	private final Vector3 way = new Vector3();
	private final Vector3 bend = new Vector3();
	private final Vector3 facing = new Vector3();

	RibbonPoint(final RibbonStrandEmitter emitter) {
		super(emitter);
	}

	@Override
	protected void bind(final int flags) {
		final RibbonStrandEmitter emitter = (RibbonStrandEmitter) this.emitter;
		final PkbStrands strands = emitter.emitterObject.strands;
		final float[] values = emitter.values;
		this.birth = emitter.nextBirth();
		this.lifeSpan = emitter.emitterObject.lifeSpan;
		this.health = this.lifeSpan;
		this.restedSeconds = 0;
		this.chance = RenderMathUtils.randomInRange(0, 1);
		this.otherChance = RenderMathUtils.randomInRange(0, 1);
		this.location.set(values[PkbStrands.PLACE], values[PkbStrands.PLACE + 1], values[PkbStrands.PLACE + 2])
				.add(emitter.node.pivot);
		this.way.set(values[PkbStrands.WAY], values[PkbStrands.WAY + 1], values[PkbStrands.WAY + 2]);
		this.bend.set(values[PkbStrands.BEND], values[PkbStrands.BEND + 1], values[PkbStrands.BEND + 2]);
		this.facing.set(values[PkbStrands.FACING], values[PkbStrands.FACING + 1], values[PkbStrands.FACING + 2]);
		this.textureAtBirth = values[PkbStrands.TEXTURE];
		this.textureOverLife = values[PkbStrands.TEXTURE + 1] - values[PkbStrands.TEXTURE];
		this.pictureAtBirth = values[PkbStrands.PICTURE];
		this.pictureOverLife = values[PkbStrands.PICTURE + 1] - values[PkbStrands.PICTURE];
		this.size = values[PkbStrands.SIZE];
		this.brightness = values[PkbStrands.BRIGHTNESS];
		this.alpha = values[PkbStrands.ALPHA];
		this.worldScale = emitter.worldScale;
		if (!strands.follow) {
			this.location.prj(emitter.matrix);
			emitter.nodeWay.goBack(this.location, emitter.left);
			this.way.rot(emitter.matrix);
			this.bend.rot(emitter.matrix);
			this.facing.rot(emitter.matrix);
		}
	}

	@Override
	public void update(final float frameTime) {
		final float dt = ParticleEmitter2.frameSeconds(frameTime);
		this.health -= dt;
		this.restedSeconds += dt;
	}

	/** Adds the point to a band as it is now, with the emitter's matrix that of this frame. */
	void addTo(final RibbonBand band, final RibbonStrandEmitter emitter) {
		final ParticleEmitter2Object object = emitter.emitterObject;
		final PkbStrands strands = object.strands;
		final float age = Math.min(Math.max(1 - (this.health / this.lifeSpan), 0), 1);
		final Vector3 place = emitter.place.set(this.location).mulAdd(this.way, age).mulAdd(this.bend, age * age);
		final Vector3 facing = emitter.facing.setZero();
		if (strands.faces) {
			facing.set(this.facing);
		}
		if (strands.follow) {
			final Matrix4 matrix = emitter.matrix;
			place.prj(matrix);
			facing.rot(matrix);
		}
		final float[] color = emitter.color;
		final float alpha = object.look.writeColor(age, this.restedSeconds, this.chance, object.tint, color, 0);
		// the size is how far it reaches to either side
		final float width = 2 * object.look.getSize().at(age, 0) * object.look.sizeFactor(this.otherChance, this.restedSeconds)
				* this.worldScale * this.size;
		float along = strands.ownTexture ? this.textureAtBirth + (this.textureOverLife * age) : this.birth;
		if (strands.reversed) {
			along = 1 - along;
		}
		band.addFacing(place.x, place.y, place.z, width, color[0] * this.brightness, color[1] * this.brightness,
				color[2] * this.brightness, alpha * this.alpha * emitter.shownShare(), along, facing.x, facing.y, facing.z,
				(int) (this.pictureAtBirth + (this.pictureOverLife * age)));
	}
}

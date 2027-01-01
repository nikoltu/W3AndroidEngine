package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbStrands;

/**
 * An emitter whose particles are the points of ribbons. What it emits are the parents, each of which starts the points
 * of one ribbon while it lives.
 */
final class RibbonStrandEmitter extends ParticleEmitter2 {
	private static final int MOST_STRANDS = 16;
	private static final int MOST_POINTS = 256;

	/** The points of one parent, the oldest first. */
	private static final class Strand {
		private boolean living;
		private int parent;
		private float age;
		/** The way that the effect has covered since the parent was born. */
		private float covered;
		private float toCome;
		private final RibbonPoint[] points = new RibbonPoint[MOST_POINTS];
		private final int[] births = new int[MOST_POINTS];
		private int first;
		private int count;
		private RibbonBand band;
		/** Whether the instance has the band. */
		private boolean shown;

		private void add(final RibbonPoint point) {
			if (this.count == MOST_POINTS) {
				this.first = (this.first + 1) % MOST_POINTS;
				this.count--;
			}
			final int place = (this.first + this.count) % MOST_POINTS;
			this.points[place] = point;
			this.births[place] = point.birth;
			this.count++;
		}

		/** They die in the order of their births, as all live as long. */
		private void dropDead() {
			while ((this.count > 0) && !isAlive(this.first)) {
				this.points[this.first] = null;
				this.first = (this.first + 1) % MOST_POINTS;
				this.count--;
			}
		}

		private boolean isAlive(final int place) {
			return (this.points[place].health > 0) && (this.points[place].birth == this.births[place]);
		}
	}

	private final float[] rateHeap = new float[1];
	private final List<Strand> strands = new ArrayList<>();
	private int births;
	private int parents;

	/** What a point is born with and drawn with. */
	final float[] values = new float[PkbStrands.VALUES_OF_START];
	final Matrix4 matrix = new Matrix4();
	final NodeWay nodeWay = new NodeWay();
	final Vector3 place = new Vector3();
	final Vector3 facing = new Vector3();
	final float[] color = new float[3];
	float worldScale;
	/** The share of the frame that was yet to come at the birth. */
	float left;

	RibbonStrandEmitter(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
		super(instance, emitterObject);
		this.values[PkbStrands.SIZE] = 1;
		this.values[PkbStrands.BRIGHTNESS] = 1;
		this.values[PkbStrands.ALPHA] = 1;
	}

	int nextBirth() {
		return ++this.births;
	}

	@Override
	protected Particle2 createObject() {
		return new RibbonPoint(this);
	}

	@Override
	void renew() {
		for (final Strand strand : this.strands) {
			strand.living = false;
			strand.first = 0;
			strand.count = 0;
			hide(strand);
		}
		this.nodeWay.forget();
		super.renew();
	}

	private void hide(final Strand strand) {
		if (strand.shown) {
			this.instance.removeBand(strand.band);
			strand.shown = false;
		}
	}

	@Override
	public void update(final float frameTime, final boolean objectVisible) {
		if (this.instance.scene == null) {
			return;
		}
		final float dt = frameSeconds(frameTime);
		final float covered = this.nodeWay.follow(this.node, frameTime,
				this.instance.scene.emitterObjectUpdater.getUpdates());
		final boolean endless = this.emitterObject.strands.isOfEndlessParents();
		if (!objectVisible || !this.instance.allowParticleSpawn) {
			this.currentEmission = 0;
			for (int i = 0; i < this.strands.size(); i++) {
				this.strands.get(i).living = false;
			}
			return;
		}
		if (this.nodeWay.hasJumped() && !this.emitterObject.strands.follow) {
			breakOff();
		}
		this.node.getWorldMatrix(this.matrix);
		this.worldScale = this.node.getWorldScale(this.place).x;
		if (endless) {
			startEndless();
		}
		else {
			updateEmission(frameTime);
			for (; this.currentEmission >= 1; this.currentEmission--) {
				start(this.parents++);
			}
		}
		if (dt > 0) {
			for (int i = 0; i < this.strands.size(); i++) {
				if (this.strands.get(i).living) {
					grow(this.strands.get(i), dt, covered);
				}
			}
		}
		noteUpdate();
	}

	/** Has the parents go on with ribbons of their own, so that none leads from where the model was to where it is. */
	private void breakOff() {
		for (int i = 0, n = this.strands.size(); i < n; i++) {
			final Strand strand = this.strands.get(i);
			strand.dropDead();
			if (strand.living && (strand.count > 0)) {
				strand.living = false;
				final Strand next = start(strand.parent);
				if (next != null) {
					next.age = strand.age;
					next.covered = strand.covered;
					next.toCome = strand.toCome;
				}
			}
		}
	}

	/** Has the parents that live as long as the effect, when they are not there. */
	private void startEndless() {
		for (int i = 0; i < this.strands.size(); i++) {
			if (this.strands.get(i).living) {
				return;
			}
		}
		this.emitterObject.getEmissionRate(this.rateHeap, this.instance.sequence, this.instance.frame,
				this.instance.counter);
		final int count = this.rateHeap[0] > 0 ? Math.max(1, Math.round(this.rateHeap[0])) : 0;
		for (int i = 0; i < Math.min(count, MOST_STRANDS); i++) {
			start(i);
		}
	}

	private Strand start(final int parent) {
		Strand free = null;
		for (int i = 0; (i < this.strands.size()) && (free == null); i++) {
			final Strand strand = this.strands.get(i);
			strand.dropDead();
			free = !strand.living && (strand.count == 0) ? strand : null;
		}
		if (free == null) {
			if (this.strands.size() == MOST_STRANDS) {
				return null;
			}
			free = new Strand();
			this.strands.add(free);
		}
		free.living = true;
		free.parent = parent;
		free.age = 0;
		free.covered = 0;
		free.toCome = 0;
		return free;
	}

	/** Has a parent start the points of a frame, on the way of the node in it. */
	private void grow(final Strand strand, final float dt, final float covered) {
		final PkbStrands strands = this.emitterObject.strands;
		final int variant = strand.parent % strands.getParentCount();
		if (strands.isOfOneStart()) {
			startAtOnce(strand, variant);
			return;
		}
		final float from = strand.age;
		final float to = Math.min(from + dt, strands.parentLife);
		// no more than the ribbon has room for while they live; it is as long with fewer
		final float most = (MOST_POINTS * (to - from)) / (this.emitterObject.lifeSpan * 1.1f);
		strand.toCome += Math.min(strands.count(from, to, covered), Math.max(most, 0));
		final int count = (int) strand.toCome;
		final float parentsToCome = this.currentEmission;
		strand.toCome -= count;
		for (int i = 1; i <= count; i++) {
			final float share = i / (float) count;
			this.left = 1 - (((to - from) / dt) * share);
			strands.read(variant, from + ((to - from) * share), this.values);
			final float texture = strands.textureByWay * (strand.covered + (covered * share));
			this.values[PkbStrands.TEXTURE] += texture;
			this.values[PkbStrands.TEXTURE + 1] += texture;
			strand.add((RibbonPoint) emitObject(0));
		}
		// the points are not among what it counts
		this.currentEmission = parentsToCome;
		strand.covered += covered;
		strand.age = to;
		if (to >= strands.parentLife) {
			strand.living = false;
		}
		else if (strands.isMoving(variant) && (to >= strands.seconds)) {
			strand.living = false;
			start(strand.parent);
		}
	}

	/** Has a parent that lives for no time start its points, all where the node is now. */
	private void startAtOnce(final Strand strand, final int variant) {
		final PkbStrands strands = this.emitterObject.strands;
		final float parentsToCome = this.currentEmission;
		this.left = 0;
		for (int i = 0, n = Math.min(strands.getStartCount(variant), MOST_POINTS); i < n; i++) {
			strands.readOfStart(variant, i, this.values);
			strand.add((RibbonPoint) emitObject(0));
		}
		this.currentEmission = parentsToCome;
		strand.living = false;
	}

	/** Puts the points into the bands as they are in this frame. */
	void fillBands() {
		for (int i = 0; i < this.strands.size(); i++) {
			final Strand strand = this.strands.get(i);
			strand.dropDead();
			if (strand.band != null) {
				strand.band.clear();
			}
			if ((strand.count < 2) || isGone()) {
				continue;
			}
			if ((strand.band == null) || (strand.band.texture != texture())) {
				// the first, or the instance is of another player now
				hide(strand);
				strand.band = newBand();
			}
			if (!strand.shown) {
				this.instance.addBand(strand.band);
				strand.shown = true;
			}
			if (this.emitterObject.strands.follow) {
				this.node.getWorldMatrix(this.matrix);
			}
			for (int j = 0; j < strand.count; j++) {
				final int place = (strand.first + j) % MOST_POINTS;
				if (strand.isAlive(place)) {
					strand.points[place].addTo(strand.band, this);
				}
			}
		}
	}

	private RibbonBand newBand() {
		final PkbStrands strands = this.emitterObject.strands;
		final RibbonBand band = new RibbonBand(MOST_POINTS, texture(),
				strands.adds() ? RibbonBand.Blend.ADDITIVE
						: strands.isKeyed() ? RibbonBand.Blend.ALPHA_KEY : RibbonBand.Blend.BLEND,
				strands.alongHeight, this.emitterObject.unfogged != 0);
		band.setPictures((int) this.emitterObject.columns, (int) this.emitterObject.rows);
		return band;
	}
}

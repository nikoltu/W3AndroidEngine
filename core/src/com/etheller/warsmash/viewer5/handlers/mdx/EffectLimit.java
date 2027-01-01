package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.IndexSorter;
import com.etheller.warsmash.util.WarsmashConstants;

/**
 * Leaves out the least visible particles and ribbons of Reforged effects in a frame that has more of them than it has
 * time for. They go on meanwhile, so that they come back as if they had been there. Those that were seen fade.
 */
final class EffectLimit {
	/** Particles and parts of ribbons in a frame, at the highest setting of the particles. */
	static final int MOST = 12000;
	/** What was left out comes back when so many would do, as it would come and go in each frame otherwise. */
	private static final int COMES_BACK = 10500;
	/** So many more are drawn while some of them fade; beyond that the least visible go at once. */
	static final int FADING = MOST / 4;
	private static final float FADE_SECONDS = 0.3f;
	/** By so much another one has to be less visible to be left out in place of one that already is. */
	private static final float STAYS_OUT = 0.8f;
	/**
	 * The share of ribbons in a usual fight, which have as many parts at a lower setting of the particles: the limit
	 * goes down only as far as such a fight does, so that nothing of it is left out at any setting.
	 */
	private static final float OF_RIBBONS = 0.3f;
	/** At which shares of their life the look of the particles is asked for. */
	private static final int AGES = 4;

	private ParticleEmitter2[] emitters = new ParticleEmitter2[64];
	private int[] sizes = new int[64];
	private boolean[] wereOut = new boolean[64];
	private int count;
	private int total;
	private boolean anyLeftOut;
	private final IndexSorter order = new IndexSorter();
	private final Vector3 scale = new Vector3();
	private final float[] color = new float[3];

	void begin() {
		this.count = 0;
		this.total = 0;
		this.anyLeftOut = false;
	}

	/** Takes the particles of an instance that is drawn in this frame. */
	void add(final List<ParticleEmitter2> particles) {
		for (int i = 0, n = particles.size(); i < n; i++) {
			final ParticleEmitter2 emitter = particles.get(i);
			if ((emitter.emitterObject.look == null) || (emitter.alive == 0)) {
				continue;
			}
			final boolean wasOut = emitter.leftOut;
			this.anyLeftOut |= wasOut;
			emitter.leftOut = false;
			final int size = emitter.emitterObject.strands != null ? emitter.alive
					: GeometryEmitterFuncs.drawCount(emitter);
			if (this.count == this.emitters.length) {
				this.emitters = Arrays.copyOf(this.emitters, this.count * 2);
				this.sizes = Arrays.copyOf(this.sizes, this.count * 2);
				this.wereOut = Arrays.copyOf(this.wereOut, this.count * 2);
			}
			this.emitters[this.count] = emitter;
			this.wereOut[this.count] = wasOut;
			this.sizes[this.count++] = size;
			this.total += size;
		}
	}

	/**
	 * Decides which of them are not drawn.
	 *
	 * @param seconds since the picture before, also in a paused game
	 */
	void end(final Vector3 viewer, final float seconds) {
		final float setting = OF_RIBBONS + ((1 - OF_RIBBONS) * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR);
		final int most = Math.round((this.anyLeftOut ? COMES_BACK : MOST) * setting);
		if (this.total > most) {
			this.order.clear();
			for (int i = 0; i < this.count; i++) {
				this.order.add(IndexSorter.descending(
						visibility(this.emitters[i], viewer) * (this.wereOut[i] ? STAYS_OUT : 1)));
			}
			this.order.sort();
			for (int i = this.count - 1; (i >= 0) && (this.total > most); i--) {
				final int least = this.order.get(i);
				final ParticleEmitter2 emitter = this.emitters[least];
				emitter.leftOut = true;
				if (this.total > ((MOST + FADING) * setting)) {
					emitter.seen = false;
				}
				this.total -= this.sizes[least];
			}
		}
		final float step = seconds / FADE_SECONDS;
		for (int i = 0; i < this.count; i++) {
			fade(this.emitters[i], this.wereOut[i], step);
		}
		Arrays.fill(this.emitters, 0, this.count, null);
	}

	private static void fade(final ParticleEmitter2 emitter, final boolean wasOut, final float step) {
		if (!emitter.seen) {
			emitter.fade = -1;
		}
		else if ((emitter.fade >= 0) || (emitter.leftOut != wasOut)) {
			final float from = emitter.fade >= 0 ? emitter.fade : wasOut ? 0 : 1;
			final float to = from + (emitter.leftOut ? -step : step);
			emitter.fade = (to <= 0) || (to >= 1) ? -1 : to;
		}
		emitter.seen = true;
	}

	/** How much of the picture one of the particles covers or lights, against those of other emitters. */
	private float visibility(final ParticleEmitter2 emitter, final Vector3 viewer) {
		final ParticleEmitter2Object object = emitter.emitterObject;
		final ParticleLook look = object.look;
		float most = 0;
		for (int i = 0; i < AGES; i++) {
			final float age = (i + 0.5f) / AGES;
			final float size = Math.abs(look.getSize().at(age, 0));
			final float alpha = look.writeColor(age, 0, 0.5f, object.tint, this.color, 0);
			most = Math.max(most,
					(object.headShape == null ? size * size : object.headShape.extent(age, size)) * alpha);
		}
		final float scale = emitter.node.getWorldScale(this.scale).x;
		return (most * scale * scale) / Math.max(viewer.dst2(emitter.instance.worldLocation), 1);
	}
}

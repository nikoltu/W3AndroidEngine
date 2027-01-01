package com.etheller.warsmash.viewer5.handlers.mdx;

import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbStrands;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;

/**
 * Made by code, never by a model file: an emitter whose heads are not simply turned to the screen, or whose look three
 * keys do not tell.
 */
public final class OrientedParticleEmitter extends MdlxParticleEmitter2 {
	final HeadShape headShape;
	final ParticleLook look;
	final float[] tint;
	/** What its particles are the points of, when they are drawn as ribbons; else null. */
	final PkbStrands strands;
	/** The ways of its particles; null when they fly as the emitter tells. */
	final ParticleWays ways;
	/** Whether its alpha only covers what is behind and its color is added as it is, whatever the filter mode says. */
	public boolean addsAndCovers;

	/** @param tint red, green, blue and alpha, by which the look is multiplied */
	public OrientedParticleEmitter(final HeadShape headShape, final ParticleLook look, final float[] tint) {
		this(headShape, look, tint, null, null);
	}

	/** @param headShape and look are null for heads that the keys of the emitter tell */
	public OrientedParticleEmitter(final HeadShape headShape, final ParticleLook look, final float[] tint,
			final PkbStrands strands, final ParticleWays ways) {
		this.ways = ways;
		this.strands = strands;
		this.headShape = headShape;
		this.look = look;
		this.tint = tint;
	}
}

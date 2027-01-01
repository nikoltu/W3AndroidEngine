package com.etheller.warsmash.viewer5.handlers.mdx;

import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLight;

public class Light extends GenericObject {

	private final Type type;
	private final float[] attenuation;
	private final float[] color;
	private final float intensity;
	private final float[] ambientColor;
	private final float ambientIntensity;
	/** Where the depth cube of a light without a range of its own for it starts. */
	private static final float SHADOW_NEAR = 8f;
	private final boolean shadowCasting;
	private final float[] shadowCastingRange;
	private final float shadowIntensity;

	public Light(final MdxModel model, final MdlxLight light, final int index) {
		super(model, light, index);

		switch (light.getType()) {
		case OMNIDIRECTIONAL:
			this.type = Type.OMNIDIRECTIONAL;
			break;
		case DIRECTIONAL:
			this.type = Type.DIRECTIONAL;
			break;
		case AMBIENT:
			this.type = Type.AMBIENT;
			break;
		default:
			this.type = Type.DIRECTIONAL;
			break;
		}
		this.attenuation = light.getAttenuation();
		this.color = light.getColor();
		this.intensity = light.getIntensity();
		this.ambientColor = light.getAmbientColor();
		this.ambientIntensity = light.getAmbientIntensity();
		this.shadowCasting = light.shadowCasting;
		this.shadowCastingRange = light.shadowCastingRange;
		this.shadowIntensity = light.shadowIntensity;
	}

	public Type getType() {
		return this.type;
	}

	/** Whether this is a light to all sides whose file says that it casts shadows. */
	public boolean isPointShadowCasting() {
		return this.shadowCasting && (this.type == Type.OMNIDIRECTIONAL);
	}

	/** How much of its light a place wholly in its shadow loses, 0 to 1. */
	public float getShadowIntensity() {
		return this.shadowIntensity;
	}

	private boolean hasShadowRange() {
		return (this.shadowCastingRange[1] > this.shadowCastingRange[0]) && (this.shadowCastingRange[0] > 0);
	}

	public float getShadowNear() {
		return hasShadowRange() ? this.shadowCastingRange[0] : SHADOW_NEAR;
	}

	/** @param attenuationEnd how far the light reaches now */
	public float getShadowFar(final float attenuationEnd) {
		return hasShadowRange() ? this.shadowCastingRange[1] : attenuationEnd;
	}

	public int getAttenuationStart(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KLAS.getWar3id(), sequence, frame, counter, this.attenuation[0]);
	}

	public int getAttenuationEnd(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KLAE.getWar3id(), sequence, frame, counter, this.attenuation[1]);
	}

	public int getIntensity(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KLAI.getWar3id(), sequence, frame, counter, this.intensity);
	}

	public int getColor(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getVectorValue(out, AnimationMap.KLAC.getWar3id(), sequence, frame, counter, this.color);
	}

	public int getAmbientIntensity(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KLBI.getWar3id(), sequence, frame, counter, this.ambientIntensity);
	}

	public int getAmbientColor(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getVectorValue(out, AnimationMap.KLBC.getWar3id(), sequence, frame, counter, this.ambientColor);
	}

	@Override
	public int getVisibility(final float[] out, final int sequence, final int frame, final int counter) {
		return this.getScalarValue(out, AnimationMap.KLAV.getWar3id(), sequence, frame, counter, 1);
	}

	@Override
	boolean isVisibilityVariant(final int sequence) {
		return this.isVariant(AnimationMap.KLAV.getWar3id(), sequence);
	}

	public static enum Type {
		// Omnidirectional light used for in-game sun
		OMNIDIRECTIONAL,
		// Directional light used for torches in the game world, and similar objects
		// that "glow"
		DIRECTIONAL,
		// Directional ambient light used for torches in the game world, and similar
		// objects that "glow"
		AMBIENT;
	}
}

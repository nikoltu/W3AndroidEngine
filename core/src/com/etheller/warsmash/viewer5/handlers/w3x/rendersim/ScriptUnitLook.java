package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

/** What a script gave one unit in place of its type's look; what is null is still the type's. */
final class ScriptUnitLook {
	Float maxPitch;
	Float maxRoll;
	Integer elevationPoints;
	Float elevationRadius;
	String shadowFile;
	Float shadowX;
	Float shadowY;
	Float shadowWidth;
	Float shadowHeight;
	Boolean shadowOnWater;
	/** The shadow made of these and the type's; only asked while one of them is set. */
	RenderShadowType shadow;
	/** The id of the ground texture. */
	String uberSplat;
	/** Null for an id that names no ground texture. */
	String uberSplatTexture;
	float uberSplatScale;
	/** Whether the ground texture is gone because the script gave an id that names none. */
	boolean uberSplatTaken;

	boolean hasShadow() {
		return (this.shadowFile != null) || (this.shadowX != null) || (this.shadowY != null)
				|| (this.shadowWidth != null) || (this.shadowHeight != null) || (this.shadowOnWater != null);
	}
}

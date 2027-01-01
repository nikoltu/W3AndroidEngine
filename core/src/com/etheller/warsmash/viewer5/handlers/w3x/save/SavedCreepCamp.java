package com.etheller.warsmash.viewer5.handlers.w3x.save;

/** A creep camp as the player knows it from the minimap, which may be another than what stands there now. */
public final class SavedCreepCamp {
	public float x;
	public float y;
	public int levels;
	/** The handles of its creeps that live. */
	public int[] creeps;
}

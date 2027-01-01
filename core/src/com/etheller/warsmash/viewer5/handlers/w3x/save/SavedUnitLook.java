package com.etheller.warsmash.viewer5.handlers.w3x.save;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The animation a unit shows, a dead one its death or decay, those queued behind it, and what a script lets it look at. */
public final class SavedUnitLook {
	public CUnit unit;

	/** The names of the tags every animation of the unit is chosen by, null for no others than those of its type. */
	@SavedDefault("null")
	public String[] tags;
	/** The name of the sequence that plays, with its number in the model and how far it has come; null while none does. */
	public String sequence;
	public int sequenceIndex;
	public int sequenceTime;
	/** Whether it was asked for as itself rather than by its tags. */
	public boolean exactSequence;
	/** The tags the animation was asked for by; null when the unit only stands. */
	public String animation;
	public boolean rarityAllowed;
	public float speed;
	/** The tags of the animations that follow, and the names of those a script named by a sequence's own, else null. */
	public String[] queuedAnimations;
	public String[] queuedNames;

	/** Null for none. */
	public Gaze head;
	public Gaze turret;
	@SavedDefault("null")
	public Gaze chest;

	/** SetUnitLookAt. */
	public static final class Gaze {
		public CUnit target;
		public float offsetX;
		public float offsetY;
		public float offsetZ;
	}
}

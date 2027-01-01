package com.etheller.warsmash.input.touch;

/** What lies under a screen point, as far as a touch order cares. */
public enum PointKind {
	/** Open ground, or anything a plain left click leaves alone. */
	GROUND,
	/** A unit the player controls: a tap selects it. */
	OWN_UNIT,
	/** A unit the player is hostile to. */
	ENEMY,
	/** A tree or a gold mine. */
	RESOURCE,
	/** An item lying on the ground. */
	ITEM,
	/** Any other unit or object that a tap would select: allies, shops, neutral units. */
	OTHER,
	/** A button, the minimap, an overlay or anything else that is not the world. */
	INTERFACE,
	/**
	 * A tree or another object that the selection's order does nothing to. An order goes there as to open ground, but a
	 * plain click selects it, so with double tap the click waits for the second tap.
	 */
	SCENERY;

	/**
	 * A destructable that nobody selected gathers from. It is never ground to a finger when the order would attack it: a
	 * plain click selects it, which would take the selection away before a second tap could give the order.
	 */
	public static PointKind ofDestructable(final boolean selectionActsOnIt) {
		return selectionActsOnIt ? ENEMY : SCENERY;
	}
}

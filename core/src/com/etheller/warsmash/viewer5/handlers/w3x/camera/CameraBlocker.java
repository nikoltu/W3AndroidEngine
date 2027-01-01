package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import com.badlogic.gdx.math.Rectangle;

/** An area a script keeps the player's camera out of, as its rect was when the script asked. Part of a saved game. */
public final class CameraBlocker {
	/** The script's own rect, which names the blocker; the script may have moved it since. */
	private final Rectangle rect;
	final float minX;
	final float minY;
	final float maxX;
	final float maxY;

	public CameraBlocker(final Rectangle rect) {
		this.rect = rect;
		this.minX = rect.x;
		this.minY = rect.y;
		this.maxX = rect.x + rect.width;
		this.maxY = rect.y + rect.height;
	}

	public boolean isOf(final Rectangle other) {
		return this.rect == other;
	}
}

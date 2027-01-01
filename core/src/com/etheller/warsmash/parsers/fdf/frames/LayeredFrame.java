package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.math.Rectangle;

/** A frame that can be drawn in layers, the lowest first, with the same layers of its siblings between them. */
public interface LayeredFrame {
	int ALL_LAYERS = -1;

	int getLayerCount();

	/** What the next renders draw, {@link #ALL_LAYERS} for the whole frame. */
	void setDrawnLayer(int layer);

	/** All the room the frame draws in now, which may be more than its own. */
	Rectangle getDrawnBounds();
}

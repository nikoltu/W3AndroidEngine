package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/** What this machine's player does to the interface's frames, told to the map script's Frame API. */
public interface FrameEventSink {
	void mouseEnter(UIFrame frame);

	void mouseLeave(UIFrame frame);

	/** Whether the map's script made the frame, so that only the script shows and hides it. */
	default boolean isOfScript(final UIFrame frame) {
		return false;
	}

	/** Whether the map's script has made any frames. */
	default boolean hasFramesOfScript() {
		return false;
	}

	/**
	 * The pointer is at this point of the interface.
	 *
	 * @param under the frame there that takes the clicks, or null
	 */
	void pointerAt(UIFrame under, float x, float y);

	/** A finger came down on the frame; whether it clicks it shows only when it lifts. */
	void fingerDown(UIFrame frame);

	/** The finger was lifted or called off, whatever became of the press. */
	void fingerUp();

	/** The finger that pointed was lifted. */
	void pointerGone();

	void mouseDown(UIFrame frame);

	void mouseUp(UIFrame frame);

	/** The frame was clicked: pressed and released on it. */
	void click(UIFrame frame);

	/** A turn of the mouse wheel over the frame; positive is away from the player. */
	void mouseWheel(UIFrame frame, float amount);
}

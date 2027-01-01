package com.etheller.warsmash.input;

/** A platform that keeps the size and the place of its window while it is fullscreen. */
public interface FullscreenSwitch {
	void toggleFullscreen();

	WindowMode windowMode();

	/** Takes effect after what the program is doing now, as the window is opened anew for it. */
	void setWindowMode(WindowMode mode);
}

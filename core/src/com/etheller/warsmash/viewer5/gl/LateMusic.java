package com.etheller.warsmash.viewer5.gl;

import com.badlogic.gdx.audio.Music;

/** Music whose file is opened on another thread, so that it is known only later whether it plays. */
public interface LateMusic extends Music {
	/** Whether the file is still being opened; meanwhile the track counts as playing once it is asked to. */
	boolean isOpening();
}

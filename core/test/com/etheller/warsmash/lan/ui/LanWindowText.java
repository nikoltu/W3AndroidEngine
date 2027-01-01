package com.etheller.warsmash.lan.ui;

import com.etheller.warsmash.lan.LanPlay;

/** What a player reads in the waiting window, for tests in other packages. */
public final class LanWindowText {
	private LanWindowText() {
	}

	public static String of(final LanPlay.Window window) {
		return LanOverlay.textOf(window);
	}
}

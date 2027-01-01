package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.Input;

/** The keys held with Alt or Control that the game keeps to itself. */
enum QuickKey {
	SAVE, LOAD, HELP, OPTIONS, QUIT, MUSIC, SOUND, CENTER;

	/** @return null for any other key; both Alt and Control down is how some keyboards type letters */
	static QuickKey of(final int keycode, final boolean control, final boolean alt, final boolean shift) {
		if (shift || (control == alt)) {
			return null;
		}
		if (keycode == Input.Keys.C) {
			return CENTER;
		}
		if (control) {
			return keycode == Input.Keys.M ? MUSIC : keycode == Input.Keys.S ? SOUND : null;
		}
		switch (keycode) {
		case Input.Keys.S:
			return SAVE;
		case Input.Keys.L:
			return LOAD;
		case Input.Keys.H:
			return HELP;
		case Input.Keys.O:
			return OPTIONS;
		case Input.Keys.Q:
			return QUIT;
		default:
			return null;
		}
	}
}

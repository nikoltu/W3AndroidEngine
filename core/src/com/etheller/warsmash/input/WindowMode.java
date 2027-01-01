package com.etheller.warsmash.input;

/** How the program stands on the desktop, in the order the options offer it; {@link #label} is a launcher text. */
public enum WindowMode {
	WINDOW("options_window"), FULLSCREEN("options_fullscreen"), BORDERLESS("options_borderless");

	public final String label;

	WindowMode(final String label) {
		this.label = label;
	}

	public static WindowMode at(final int choice) {
		return choice == 1 ? FULLSCREEN : choice == 2 ? BORDERLESS : WINDOW;
	}
}

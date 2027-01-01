package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherOptionsSmoothZoomTest {
	@TempDir
	File temp;

	private EngineSettings engine() {
		return new EngineSettings(new File(this.temp, "Save"), "p", new File(this.temp, "warsmash.ini"));
	}

	@Test
	void theZoomIsSmoothInSettingsFromBeforeItUntilItIsSwitchedOff() {
		LauncherOptions.COOLDOWN_NUMBERS.set(engine(), 0);
		assertEquals(1, LauncherOptions.SMOOTH_ZOOM.value(engine()));
		LauncherOptions.SMOOTH_ZOOM.set(engine(), 0);
		assertEquals(0, LauncherOptions.SMOOTH_ZOOM.value(engine()));
		assertEquals(0, LauncherOptions.COOLDOWN_NUMBERS.value(engine()));
		assertTrue(LauncherOptions.ALL.contains(LauncherOptions.SMOOTH_ZOOM));
	}
}

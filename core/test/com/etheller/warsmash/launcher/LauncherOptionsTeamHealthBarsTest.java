package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherOptionsTeamHealthBarsTest {
	@TempDir
	File temp;

	@Test
	void teamColoredBarsAreOffUntilTurnedOnAndAreKept() {
		final File save = new File(this.temp, "Save");
		final File ini = new File(this.temp, "warsmash.ini");
		final EngineSettings engine = new EngineSettings(save, "p", ini);
		assertEquals(0, LauncherOptions.HEALTH_BAR_COLORS.value(engine));
		LauncherOptions.HEALTH_BAR_COLORS.set(engine, 1);
		assertEquals(true, new EngineSettings(save, "p", ini).flag("teamColorBars", false));
	}

	@Test
	void theThreeColoursAreOneChoiceOverTheTwoStoredSwitches() {
		final File save = new File(this.temp, "Save");
		final File ini = new File(this.temp, "warsmash.ini");
		for (final int colors : new int[] { 2, 1, 2, 0, 1, 0 }) {
			LauncherOptions.HEALTH_BAR_COLORS.set(new EngineSettings(save, "p", ini), colors);
			final EngineSettings read = new EngineSettings(save, "p", ini);
			assertEquals(colors, LauncherOptions.HEALTH_BAR_COLORS.value(read));
			assertEquals(colors == 1, read.flag("teamColorBars", false));
			assertEquals(colors == 2, read.flag("sideColorBars", false));
		}
		// as a launcher that knew only the switch of the team colours left them
		final EngineSettings both = new EngineSettings(save, "p", ini);
		both.setFlag("teamColorBars", true);
		both.setFlag("sideColorBars", true);
		assertEquals(1, LauncherOptions.HEALTH_BAR_COLORS.value(both));
	}
}

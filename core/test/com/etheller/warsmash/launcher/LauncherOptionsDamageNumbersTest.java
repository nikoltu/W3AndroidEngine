package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchLayout;

class LauncherOptionsDamageNumbersTest {
	@TempDir
	File temp;

	private EngineSettings engine() {
		return new EngineSettings(new File(this.temp, "Save"), "p", new File(this.temp, "warsmash.ini"));
	}

	@Test
	void theNumbersAreOnInHeroArenaOnlyUntilTheyAreChosen() {
		assertEquals(0, LauncherOptions.DAMAGE_NUMBERS.value(engine()));
		engine().setExperimentalControls(true);
		engine().setControlScheme(ControlScheme.TOUCH);
		for (final TouchLayout layout : TouchLayout.values()) {
			engine().setTouchLayout(layout);
			assertEquals(layout == TouchLayout.HERO_ARENA ? 1 : 0,
					LauncherOptions.DAMAGE_NUMBERS.value(engine()));
		}
		engine().setTouchLayout(TouchLayout.HERO_ARENA);
		assertEquals(1, LauncherOptions.DAMAGE_NUMBERS.value(engine()));
		engine().setControlScheme(ControlScheme.MOUSE_KEYBOARD);
		assertEquals(0, LauncherOptions.DAMAGE_NUMBERS.value(engine()));
		LauncherOptions.DAMAGE_NUMBERS.set(engine(), 1);
		assertEquals(1, LauncherOptions.DAMAGE_NUMBERS.value(engine()));
		engine().setControlScheme(ControlScheme.TOUCH);
		LauncherOptions.DAMAGE_NUMBERS.set(engine(), 0);
		assertEquals(0, LauncherOptions.DAMAGE_NUMBERS.value(engine()));
	}
}

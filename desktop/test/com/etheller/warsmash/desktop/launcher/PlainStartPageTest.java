package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Preferences;
import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;

class PlainStartPageTest {
	@TempDir
	File temp;

	@Test
	void onlyTheLookIsReset() {
		final File file = new File(this.temp, LauncherScreen.PREFERENCES);
		final Preferences preferences = new KeptPreferences(file);
		preferences.putString(LauncherKeys.KEY_SKIN, "reforged").putString(LauncherKeys.KEY_EDITION, "roc")
				.putBoolean(LauncherKeys.KEY_FORSAKEN_SCENE, false).putBoolean(LauncherKeys.KEY_ANIMATED, false)
				.putInteger(LauncherScreen.KEY_UI_SCALE, 150);
		final Set<String> kept = new HashSet<>();
		for (final String key : new String[] { LauncherKeys.KEY_CAMPAIGN, LauncherKeys.KEY_SAVE, LauncherKeys.KEY_MAP,
			LauncherKeys.KEY_MUSIC, LauncherKeys.KEY_GRAPHICS, LauncherLanguage.KEY, LauncherScreen.KEY_WINDOW }) {
			preferences.putString(key, "chosen");
			kept.add(key);
		}
		preferences.flush();
		PlainStartPage.resetLook(new KeptPreferences(file));
		assertEquals(kept, new KeptPreferences(file).get().keySet());
	}
}

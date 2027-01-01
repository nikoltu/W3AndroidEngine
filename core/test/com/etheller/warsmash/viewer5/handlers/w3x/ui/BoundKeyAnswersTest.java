package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.launcher.KeyEditor;

/** A key the hotkey editor takes is the one the game answers, whatever the keyboard's layout types with it. */
class BoundKeyAnswersTest {
	@Test
	void everyKeyBindsAsTheGameReadsIt() {
		int bound = 0;
		for (int code = 0; code <= Input.Keys.MAX_KEYCODE; code++) {
			final String key = KeyEditor.keyOfAndroidPress(code);
			if (key != null) {
				assertEquals(String.valueOf(MeleeUIInput.keyLetter(code)), CustomKeys.shown(key), "key " + code);
				bound++;
			}
		}
		// the letters and digits, the number pad's too, and the punctuation marks
		assertEquals(26 + 10 + 10 + 15, bound);
		assertNull(KeyEditor.keyOfAndroidPress(Input.Keys.SPACE));
		assertNull(KeyEditor.keyOfAndroidPress(Input.Keys.ESCAPE));
		assertNull(KeyEditor.keyOfAndroidPress(Input.Keys.SHIFT_LEFT));
	}

	@Test
	void theMarksLieAtTheirKeys() {
		assertEquals("44", KeyEditor.keyOfAndroidPress(Input.Keys.COMMA));
		assertEquals("/", KeyEditor.keyOfAndroidPress(Input.Keys.SLASH));
		assertEquals("[", KeyEditor.keyOfAndroidPress(Input.Keys.LEFT_BRACKET));
	}
}

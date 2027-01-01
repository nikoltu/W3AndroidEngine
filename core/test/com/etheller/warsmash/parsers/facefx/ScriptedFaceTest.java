package com.etheller.warsmash.parsers.facefx;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** The set a script names for a line is used where the speaker's own sets lack it. */
class ScriptedFaceTest {
	@Test
	void theNamedSetIsUsed() {
		final String path = "Sound\\Dialogue\\FacialAnimation\\BanditMage.animset_ingame";
		final FaceFxAnimIndex index = new FaceFxAnimIndex(Arrays.asList(path),
				(wanted) -> wanted.equalsIgnoreCase(path) ? FaceFxTest.animSet() : null);
		final String line = "Units\\Creeps\\Bandit\\Line01.flac";
		assertNull(index.find("bandit", line));
		assertNotNull(index.find("bandit", line, "Line01", "Sound/Dialogue/FacialAnimation/BanditMage.animset"));
		assertNull(index.find("bandit", line, "Line01", ""));
	}
}

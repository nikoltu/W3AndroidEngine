package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.junit.jupiter.api.Test;

/** The launcher's texts and their translations. */
class LauncherStringsTest {
	private static ByteArrayInputStream xml(final String body) {
		return new ByteArrayInputStream(("<resources>" + body + "</resources>").getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void aTranslationReplacesOnlyTheTextsItHas() throws IOException {
		final LauncherStrings strings = new LauncherStrings(xml(
				"<string name=\"back\">Back</string><string name=\"delete\">Delete '%1$s'?</string>"));
		strings.overlay(xml("<string name=\"back\">Atrás</string>"));
		assertEquals("Atrás", strings.get("back"));
		assertEquals("Delete 'x'?", strings.get("delete", "x"));
	}

	@Test
	void argumentsAreFilledInAsAFormatDoes() throws IOException {
		final Object[] arguments = { -12, "a%1$s", 34567890123L, null, 1.5, 'c' };
		for (final String text : new String[] { "", "plain", "%1$d", "%1$s and %2$s, %3$d%%", "%2$s%2$s", "%4$s", "%5$s",
			"%5$.2f", "%1$03d", "%s", "%d of %s", "%6$s%n", "100%% %3$s." }) {
			assertEquals(String.format(Locale.ROOT, text, arguments),
					new LauncherStrings(xml("<string name=\"a\">" + text + "</string>")).get("a", arguments));
		}
	}

	@Test
	void picturesOfPortraitsKeepTheirNames() {
		for (int i = 0; i < 130; i++) {
			assertEquals(String.format(Locale.ROOT, "portrait-%02d.png", i), SkinArt.portraitFile(i));
			assertEquals(String.format(Locale.ROOT, "portrait-reforged-%03d.png", i + 1), SkinArt.portraitFile(true, i, false));
			assertEquals(String.format(Locale.ROOT, "portrait-classic-%02d.png", i), SkinArt.portraitFile(false, i, true));
		}
	}
}

package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.CustomKeys;

/** The launcher of a test keeps the player's keys in the test's folder, not in the one the tests run in. */
class LauncherStageFilesTest {
	@Test
	void theKeysAndTheirLayoutAreWrittenIntoTheTestsFolder(@TempDir final Path folder) throws Exception {
		final File own = CustomKeys.layoutFile(new File(CustomKeys.FILE));
		final byte[] before = own.isFile() ? Files.readAllBytes(own.toPath()) : new byte[0];
		try (LauncherStage stage = new LauncherStage(folder)) {
			final File keys = CustomKeys.playerFile();
			assertEquals(folder.toFile(), keys.getParentFile());
			assertTrue(CustomKeys.writeLayout(keys, true));
			assertTrue(CustomKeys.writeLayout(keys, false));
		}
		assertArrayEquals(before, own.isFile() ? Files.readAllBytes(own.toPath()) : new byte[0]);
	}
}

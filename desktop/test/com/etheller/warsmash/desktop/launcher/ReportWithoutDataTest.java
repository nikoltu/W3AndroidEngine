package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.ProblemReport;
import com.etheller.warsmash.testing.TestObjects;

/** A player whose game data is gone can still send a report of it. */
class ReportWithoutDataTest {
	@Test
	void aReportIsMadeWithoutTheGameData(@TempDir final Path folder) throws Exception {
		try (LauncherStage stage = new LauncherStage(folder)) {
			stage.gameData("Human");
			stage.player = "Player";
			stage.start(true);
			stage.settle();
			final Object catalog = stage.get("catalog");
			stage.set("catalog", null);
			TestObjects.call(stage.screen, "makeReport", new Class<?>[] { File.class }, new Object[] { null });
			stage.screen.disk.finish();
			stage.set("catalog", catalog);
			stage.settle();
			final ProblemReport.Result made = stage.get("reportMade");
			assertNotNull(made);
			assertTrue(made.file.delete());
		}
	}
}

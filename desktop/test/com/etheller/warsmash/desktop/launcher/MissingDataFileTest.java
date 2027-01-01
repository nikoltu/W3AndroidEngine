package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.testing.TestObjects;

/** A file of the game data that is gone when a game is started is named; the game does not start and end in an error. */
class MissingDataFileTest {
	@Test
	void aGameWhoseDataLacksAFileIsNotStartedAndTheFileIsNamed(@TempDir final Path folder) throws Exception {
		try (LauncherStage stage = new LauncherStage(folder)) {
			stage.gameData("Human");
			stage.maps(1, "Map");
			stage.player = "Player";
			stage.start(true);
			stage.settle();
			final LaunchRequest request = new LaunchRequest();
			request.mapFile = "Maps\\Custom\\m0.w3x";
			stage.screen.launchGame(request, LauncherScreen.Page.CUSTOM);
			stage.settle();
			assertNotNull(stage.started());
			Files.delete(folder.resolve("data/Units/MiscData.txt"));
			DataFolderCheck.forget(folder.resolve("data").toFile());
			stage.screen.launchGame(request, LauncherScreen.Page.CUSTOM);
			stage.settle();
			assertNull(stage.started());
			assertEquals("NOT_STARTED", stage.get("dialog").toString());
			assertTrue(stage.written.stream().anyMatch(one -> one.text.contains("MiscData.txt")), stage.written.toString());
		}
	}

	@Test
	void aSavedGameThatIsGoneIsToldAsSuch(@TempDir final Path folder) throws Exception {
		try (LauncherStage stage = new LauncherStage(folder)) {
			stage.gameData("Human");
			stage.player = "Player";
			stage.start(true);
			stage.settle();
			final LaunchRequest request = new LaunchRequest();
			request.saveFile = "Gone.w3z";
			TestObjects.set(request, "chosen", folder.resolve("Gone.w3z").toFile());
			stage.screen.launchGame(request, LauncherScreen.Page.LOAD);
			stage.settle();
			assertNull(stage.started());
			assertEquals("MESSAGE", stage.get("dialog").toString());
			assertEquals("Gone.w3z cannot be opened: the file is not there any more.", stage.get("messageLine"));
		}
	}
}

package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.viewer5.handlers.w3x.save.TestSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** Home offers the game the player left by leaving the program. */
class LeftGameLineTest {
	@TempDir
	Path folder;
	private LauncherStage stage;

	@BeforeEach
	void start() throws Exception {
		this.stage = new LauncherStage(this.folder);
		this.stage.gameData("Human");
		this.stage.maps(2, "Green Valley");
		this.stage.start(false);
		this.stage.settle();
	}

	@AfterEach
	void stop() throws Exception {
		this.stage.close();
		TestSaves.forgetChecked();
	}

	private File left() throws Exception {
		return this.stage.save(this.stage.screen.profiles.current(), CSaveStorage.LEFT_GAME);
	}

	private void home() throws Exception {
		this.stage.screen.showPage(LauncherScreen.Page.LOAD);
		this.stage.settle();
		this.stage.screen.showPage(LauncherScreen.Page.HOME);
		this.stage.settle();
	}

	private String line() {
		return this.stage.<GameCatalog.LeftGameEntry>get("leftGame").line((key, values) -> key);
	}

	@Test
	void theGameIsOfferedWithItsMapAndItsTime() throws Exception {
		assertFalse(this.stage.isShown("leftGame"));
		left();
		home();
		assertTrue(this.stage.isShown("leftGame"));
		assertEquals("Green Valley 0 \u2013 34:17:36", line());
		assertEquals(0, this.stage.<List<?>>get("saveList").size(), "it is none of the player's saves");
		assertEquals(0, this.stage.screen.profiles.savedGames(this.stage.screen.profiles.current()));
		this.stage.press("leftGame");
		this.stage.settle();
		final LaunchRequest request = this.stage.started();
		assertEquals(CSaveStorage.LEFT_GAME, request.saveFile);
	}

	@Test
	void aGameThatCannotGoOnSaysWhy() throws Exception {
		final File save = left();
		TestSaves.write(save, "Maps/Custom/gone.w3x", 60, 1);
		home();
		assertFalse(this.stage.isShown("leftGame"));
		assertEquals("game_save_map_missing", line());

		final byte[] bytes = Files.readAllBytes(save.toPath());
		bytes[7] = 1;
		Files.write(save.toPath(), bytes);
		TestSaves.forgetChecked();
		home();
		assertEquals("game_save_other_version", line());
		assertNull(this.stage.started());
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

import net.warsmash.lan.protocol.LanProtocol;

/** The text boxes of a game take no more than what they are for can hold. */
class TypedTooLongTest {
	@TempDir
	Path saves;

	private GameWindows windows() throws IOException {
		return new GameWindows(new HudStage(1920, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f)), 2,
				this.saves);
	}

	@Test
	void aSavedGameHasANameThatAFileCanHave() throws IOException {
		try (GameWindows windows = windows()) {
			windows.menu();
			windows.openMenu();
			windows.press("SaveGameButton");
			final EditBoxFrame box = (EditBoxFrame) windows.hud.stage.root.getFrameByName("SaveGameFileEditBox", 0);
			box.setText("", windows.hud.stage.root, windows.hud.stage.viewport);
			for (int i = 0; i < 300; i++) {
				box.keyTyped('\uAC00');
			}
			assertTrue(box.getText().length() > 20);
			final File file = CSaveStorage.savedGame(box.getText()).file();
			assertTrue(file.getName().getBytes(StandardCharsets.UTF_8).length <= 255, file.getName());
		}
	}

	/** A longer line was cut on its way to the others, and its writer never knew. */
	@Test
	void aLineOfTheChatIsNoLongerThanTheOthersGet() throws IOException {
		try (GameWindows windows = windows()) {
			windows.openChatLine();
			for (int i = 0; i < 300; i++) {
				windows.chat().getEntryBox().keyTyped('a');
			}
			assertEquals(LanProtocol.MAX_CHAT, windows.chat().getEntryBox().getText().length());
		}
	}
}

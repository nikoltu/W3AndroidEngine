package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.testing.TestObjects;

/** The lines of the Message Log and the messages on the screen, as the maps' texts make them. */
class MessageLogTest {
	@TempDir
	Path saves;
	private GameWindows windows;
	private MeleeMessageLog log;

	@BeforeEach
	void open() throws IOException {
		this.windows = new GameWindows(
				new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f)), 2,
				this.saves);
		this.windows.messageLog();
		this.log = this.windows.hud.stage.ui.messageLog;
		TestObjects.set(this.log, "lines", new ArrayDeque<>());
	}

	@AfterEach
	void close() {
		this.windows.close();
	}

	private List<?> shownLines() {
		return (List<?>) TestObjects.get(TestObjects.get(this.log, "area"), "listItems");
	}

	@Test
	void aColorEndsWithItsMessage() {
		this.log.add("|cffff0000Red|nstill red|n");
		this.log.add("White |cff00ff00green|r");
		this.log.add("Bars||not a break");
		this.log.update();
		assertEquals(Arrays.asList("|cffff0000Red|r", "|cffff0000still red|r", "White |cff00ff00green|r",
				"Bars||not a break"), shownLines());
	}

	@Test
	void aReaderWhoWentBackKeepsTheLinesInSight() {
		for (int i = 0; i < 120; i++) {
			this.log.add("message " + i);
		}
		this.log.update();
		final TextAreaFrame area = (TextAreaFrame) TestObjects.get(this.log, "area");
		final GameUI root = this.windows.hud.stage.root;
		final int shown = area.getScrolledLines();
		assertEquals("message 119", lineAt(shown - 1));
		this.log.add("message 120");
		this.log.update();
		assertEquals("message 120", lineAt(shown - 1), "the end is followed");
		area.scrollLines(root, this.windows.hud.stage.viewport, -40);
		final String read = lineAt(0);
		for (int i = 121; i < 140; i++) {
			this.log.add("message " + i);
			this.log.update();
			assertEquals(read, lineAt(0));
		}
		assertEquals("message 12", shownLines().get(0), "the oldest messages are gone");
		for (int i = 140; i < 300; i++) {
			this.log.add("message " + i);
		}
		this.log.update();
		assertEquals("message 172", lineAt(0), "what was read is no longer there");
		area.scrollLines(root, this.windows.hud.stage.viewport, 1000);
		this.log.add("the last");
		this.log.update();
		assertEquals("the last", lineAt(shown - 1));
	}

	private String lineAt(final int row) {
		return ((StringFrame) ((List<?>) TestObjects.get(TestObjects.get(this.log, "area"), "stringFrames")).get(row))
				.getText();
	}

	@Test
	void theOpenChatWindowShowsALineAsItComes() {
		final MeleeChat chat = this.windows.chat();
		this.windows.chatWindow();
		chat.showWatcherLine("A referee", MeleeChat.Recipient.ALL, "first");
		final TextAreaFrame area = (TextAreaFrame) TestObjects.get(chat, "historyDisplay");
		assertTrue(area.getText().endsWith(": first\n"), area.getText());
		for (int i = 0; i < 40; i++) {
			chat.showWatcherLine("A referee", MeleeChat.Recipient.ALL, "line " + i);
		}
		area.scrollLines(this.windows.hud.stage.root, this.windows.hud.stage.viewport, -20);
		final List<?> rows = (List<?>) TestObjects.get(area, "stringFrames");
		final String read = ((StringFrame) rows.get(0)).getText();
		assertTrue(read.contains("line "), read);
		chat.showWatcherLine("A referee", MeleeChat.Recipient.ALL, "the last");
		assertEquals(read, ((StringFrame) rows.get(0)).getText());
		assertTrue(area.getText().endsWith(": the last\n"));
	}

	@Test
	void manyMessagesOfOneStepAreLaidOutOnce() {
		final Object before = shownLines().toString();
		for (int i = 0; i < 200; i++) {
			this.log.add("message " + i);
		}
		assertEquals(before, shownLines().toString(), "the lines are made once, for the next frame");
		this.log.update();
		assertEquals(128, shownLines().size());
		assertEquals("message 72", shownLines().get(0));
		assertEquals("message 199", shownLines().get(127));
	}
}

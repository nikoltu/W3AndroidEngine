package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/** A multiboard, a leaderboard and timers of a map together leave everything that is pressed free. */
class BoardsBesideButtonsTest {
	private static final int[][] PHONES = { { 1280, 720 }, { 2400, 1080 }, { 1920, 1080 }, { 2208, 1840 }, { 1600, 1200 } };
	private static final float SLACK = 0.0005f;

	@TempDir
	Path saves;

	@Test
	void nothingThatIsPressedIsUnderABoard() throws IOException {
		final Map<String, String> faults = new TreeMap<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : PHONES) {
				for (final int size : new int[] { 80, 100, 120, 150 }) {
					final String at = screen[0] + "x" + screen[1] + " " + size + " % " + data;
					try (GameWindows windows = new GameWindows(new HudStage(screen[0], screen[1], size, data, false, 3,
							WindowFrames.all(0.432f)), 12, this.saves)) {
						fill(windows);
						look(windows, at, faults);
					}
				}
			}
		}
		assertEquals("{}", faults.toString().replace(", ", "\n"));
	}

	private static void fill(final GameWindows windows) {
		windows.boards();
		final CMultiboard board = windows.hud.stage.simulation.getShownMultiboard();
		board.setRowCount(13);
		board.setColumnCount(7);
		board.setItemsWidth(0.03f);
		board.setItemsValue("123");
		final CLeaderboard leaders = windows.hud.stage.messages.getLeaderboard();
		for (int i = 0; i < 8; i++) {
			leaders.addItem("Player " + i, 1234, -2);
		}
		for (int i = 0; i < 3; i++) {
			final CTimerDialog timer = windows.hud.stage.messages.createTimerDialog(null);
			timer.setTitle("The next wave " + i, Runnable::run);
			timer.setVisible(true, Runnable::run);
		}
		windows.boardsFrame();
		windows.hud.measure();
	}

	private static void look(final GameWindows windows, final String at, final Map<String, String> faults) {
		for (final GameWindows.Control board : windows.boardFrames()) {
			for (final HudStage.Part part : windows.hud.parts()) {
				final Rectangle b = part.at;
				if (part.touchable && ((Math.min(board.at.x + board.at.width, b.x + b.width) - Math.max(board.at.x, b.x)) > SLACK)
						&& ((Math.min(board.at.y + board.at.height, b.y + b.height) - Math.max(board.at.y, b.y)) > SLACK)) {
					faults.merge(board.name + " over " + part.name, at, (one, more) -> one + "; " + more);
				}
			}
		}
	}
}

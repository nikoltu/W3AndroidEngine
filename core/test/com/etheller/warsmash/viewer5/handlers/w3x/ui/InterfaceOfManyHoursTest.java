package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.HeldObjects;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/**
 * Maps make and destroy windows, boards and messages for hours. What the interface holds after thousands of them is
 * what it held after the first hundreds.
 */
class InterfaceOfManyHoursTest {
	private static final int WARM = 400;
	private static final int ROUNDS = 4000;

	@Test
	void nothingIsKeptOfWhatIsGone() throws IOException {
		try (HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f))) {
			final InterfaceStage stage = hud.stage;
			// as of a viewer that is played with, not one that hurries through a replay
			TestObjects.set(stage.viewer, "fastForwardTarget", -1);
			TestObjects.set(stage.ui, "messageLog", new MeleeMessageLog(stage.root, stage.viewport));
			if (TestObjects.get(stage.messages, "errorMessageFrame") == null) {
				TestObjects.set(stage.messages, "errorMessageFrame",
						stage.root.createStringFrame("SmashErrorMessageFrame", null, Color.WHITE, TextJustify.LEFT,
								TextJustify.MIDDLE, 0.013f));
			}
			final Random random = new Random(7);
			for (int i = 0; i < WARM; i++) {
				round(stage, random, i);
			}
			// the widths of the texts are kept for two layouts
			rest(stage);
			rest(stage);
			rest(stage);
			final List<String> frames = names(stage);
			final HeldObjects held = new HeldObjects(stage.ui);
			for (int i = 0; i < ROUNDS; i++) {
				round(stage, random, WARM + i);
			}
			rest(stage);
			rest(stage);
			rest(stage);
			assertEquals(frames, names(stage));
			assertEquals("", new HeldObjects(stage.ui).moreThan(held));
		}
	}

	private static void round(final InterfaceStage stage, final Random random, final int round) {
		final MeleeUIMessages messages = stage.messages;
		final int shown = random.nextInt(4);
		for (int i = shown; i > 0; i--) {
			messages.displayTimedText(0, 0, random.nextInt(20), "Message " + round + " |cff00ff00" + i + "|r");
		}
		if (random.nextInt(4) == 0) {
			messages.showChatMessage("Player: " + round, 5);
		}
		final List<CTimerDialog> timers = new ArrayList<>();
		for (int i = random.nextInt(4); i > 0; i--) {
			final CTimerDialog timer = messages.createTimerDialog(null);
			timer.setTitle("Wave " + round, Runnable::run);
			timer.setVisible(random.nextInt(3) > 0, Runnable::run);
			timers.add(timer);
		}
		final List<CScriptDialog> dialogs = new ArrayList<>();
		for (int i = random.nextInt(3); i > 0; i--) {
			final CScriptDialog dialog = messages.createScriptDialog(null);
			choices(stage, random, dialog, round);
			if (random.nextInt(3) == 0) {
				messages.clearDialog(dialog);
				choices(stage, random, dialog, round);
			}
			dialogs.add(dialog);
		}
		CLeaderboard leaders = null;
		if (random.nextInt(3) == 0) {
			leaders = new CLeaderboard();
			leaders.setLabel("Leaders " + round);
			for (int i = random.nextInt(12); i >= 0; i--) {
				leaders.addItem("Name " + round, i, -2 - i);
			}
			messages.setLeaderboard(leaders);
		}
		if (random.nextInt(3) > 0) {
			stage.simulation.setShownMultiboard(board(random.nextInt(12), random.nextInt(6), "Board " + round));
		}
		stage.frame();
		stage.frame();
		assertTrue((shown == 0) || (messages(stage) > 0));
		Collections.shuffle(timers, random);
		for (final CTimerDialog timer : timers) {
			messages.removeTimerDialog(timer);
		}
		Collections.shuffle(dialogs, random);
		for (final CScriptDialog dialog : dialogs) {
			messages.destroyDialog(dialog);
		}
		if (leaders != null) {
			messages.hideLeaderboard(leaders);
		}
		if (random.nextBoolean()) {
			stage.simulation.setShownMultiboard(null);
		}
		if (random.nextInt(10) == 0) {
			messages.clearTextMessages();
		}
		else {
			// some of them are gone by then, others fade
			messages.updateMessages(System.currentTimeMillis() + random.nextInt(25000));
		}
		stage.frame();
	}

	private static void choices(final InterfaceStage stage, final Random random, final CScriptDialog dialog,
			final int round) {
		stage.messages.setScriptDialogTitle(dialog, "Choose " + round);
		for (int i = random.nextInt(5); i >= 0; i--) {
			stage.messages.createScriptDialogButton(dialog, "Choice " + i, (char) ('A' + i));
		}
		stage.messages.displayScriptDialog(dialog, true);
	}

	private static CMultiboard board(final int rows, final int columns, final String title) {
		final CMultiboard board = new CMultiboard();
		board.setRowCount(rows);
		board.setColumnCount(columns);
		board.setItemsWidth(0.05f);
		board.setItemsValue(title);
		board.setItemsIcon(InterfaceStage.ICON);
		board.setTitle(title);
		board.setDisplayed(true);
		return board;
	}

	/** One of each of a size that is always the same, and then none. */
	private static void rest(final InterfaceStage stage) {
		final MeleeUIMessages messages = stage.messages;
		final CTimerDialog timer = messages.createTimerDialog(null);
		timer.setVisible(true, Runnable::run);
		final CScriptDialog dialog = messages.createScriptDialog(null);
		stage.messages.createScriptDialogButton(dialog, "Choice", 'A');
		messages.displayScriptDialog(dialog, true);
		final CLeaderboard leaders = new CLeaderboard();
		leaders.addItem("Name", 1, -1);
		messages.setLeaderboard(leaders);
		messages.displayTimedText(0, 0, 5, "Message");
		stage.simulation.setShownMultiboard(board(14, 7, "Board"));
		stage.frame();
		messages.removeTimerDialog(timer);
		messages.destroyDialog(dialog);
		messages.hideLeaderboard(leaders);
		messages.clearTextMessages();
		stage.simulation.setShownMultiboard(null);
		stage.frame();
	}

	private static int messages(final InterfaceStage stage) {
		return Collections.frequency(names(stage), "SmashGameMessageFrame");
	}

	private static List<String> names(final InterfaceStage stage) {
		final List<String> names = new ArrayList<>();
		for (final UIFrame frame : stage.root.getChildFrames()) {
			names.add(frame.getName());
		}
		return names;
	}
}

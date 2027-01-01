package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.VirtualCursorAccess;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;

/** Every list and long text in the windows of a game is moved by a finger that drags it, by the wheel and by keys. */
class ScrolledWindowsTest {
	private static final int[][] SHAPES = { { 2208, 1840 }, { 2400, 1080 } };

	@TempDir
	Path saves;
	private final List<String> faults = new ArrayList<>();
	private String at;

	@AfterEach
	void noFinger() {
		OnscreenKeyboard.setTextFieldFocused(false);
		VirtualCursorAccess.finger(false);
		VirtualCursorAccess.system();
	}

	private interface Look {
		void at(GameFingers fingers) throws IOException;
	}

	private void everywhere(final int players, final Look look) throws IOException {
		for (final int[] screen : SHAPES) {
			for (final HudStage.Data data : new HudStage.Data[] { HudStage.Data.WIDE, HudStage.Data.OLD }) {
				this.at = " at " + screen[0] + "x" + screen[1] + " " + data;
				try (GameFingers fingers = GameFingers.ofAWholeGame(screen, 100, data, players, this.saves, () -> {
				})) {
					look.at(fingers);
				}
			}
		}
		assertEquals("", String.join("\n", this.faults));
	}

	private void check(final boolean good, final String fault) {
		if (!good) {
			this.faults.add(fault + this.at);
		}
	}

	private static void drag(final GameFingers fingers, final float[] from, final float[] to) {
		fingers.down(0, from);
		fingers.glide(0, from, to);
		fingers.move(0, to);
		fingers.up(0, to);
		fingers.pass(400);
	}

	/** The list goes there and back again under each of the three. */
	private void scrolls(final GameFingers fingers, final UIFrame list, final String name, final Supplier<Integer> first,
			final boolean wheel) {
		final Rectangle place = fingers.windows.place(list);
		final float[] low = fingers.point(place, 0.4f, 0.2f);
		final float[] high = fingers.point(place, 0.4f, 0.8f);
		fingers.ui.keyDown(Input.Keys.HOME);
		final int top = first.get();
		drag(fingers, low, high);
		final int dragged = first.get();
		check(dragged > top, name + " does not follow a finger up (" + top + ", " + dragged + ")");
		drag(fingers, high, low);
		check(first.get() < dragged, name + " does not follow a finger down");

		fingers.ui.keyDown(Input.Keys.HOME);
		check(first.get() == top, name + " is not at its start after Home");
		fingers.ui.keyDown(Input.Keys.PAGE_DOWN);
		final int page = first.get();
		check(page > top, name + " does not know Page Down");
		fingers.ui.keyDown(Input.Keys.END);
		final int end = first.get();
		check(end >= page, name + " does not know End");
		fingers.ui.keyDown(Input.Keys.PAGE_UP);
		check(first.get() < end, name + " does not know Page Up");
		fingers.ui.keyDown(Input.Keys.HOME);
		check(first.get() == top, name + " does not know Home");

		if (wheel) {
			VirtualCursorAccess.finger(false);
			final float[] middle = fingers.middle(place);
			VirtualCursorAccess.at(new int[] { Math.round(middle[0]), Math.round(middle[1]) });
			fingers.ui.scrolled(0, 1);
			check(first.get() == (top + 1), name + " does not follow the wheel");
			fingers.ui.scrolled(0, -1);
			check(first.get() == top, name + " does not follow the wheel back");
			VirtualCursorAccess.system();
		}
	}

	private static Supplier<Integer> firstLine(final TextAreaFrame area) {
		return () -> (Integer) TestObjects.call(area, "computeScrollOffset", new Class<?>[] { int.class },
				((List<?>) TestObjects.get(area, "stringFrames")).size());
	}

	private static UIFrame frame(final GameFingers fingers, final String name) {
		return fingers.windows.hud.stage.root.getFrameByName(name, 0);
	}

	private void scrollsText(final GameFingers fingers, final String name) {
		final TextAreaFrame area = (TextAreaFrame) frame(fingers, name);
		scrolls(fingers, area, name, firstLine(area), true);
	}

	@Test
	void theMessageLogAndTheChat() throws IOException {
		everywhere(4, fingers -> {
			for (int i = 0; i < 60; i++) {
				fingers.ui.messageLog.add("Line " + i);
				fingers.ui.chat.showWatcherLine("Player", MeleeChat.Recipient.ALL, "Line " + i);
			}
			fingers.ui.messageLog.setVisible(true);
			fingers.windows.hud.setUnscaled(true);
			scrollsText(fingers, "LogArea");
			fingers.ui.messageLog.setVisible(false);
			fingers.ui.chat.showDialog();
			scrollsText(fingers, "ChatHistoryDisplay");
		});
	}

	private static void quests(final GameFingers fingers) {
		final StringBuilder text = new StringBuilder("a");
		for (int i = 0; i < 60; i++) {
			text.append("|nline ").append(i);
		}
		for (int i = 0; i < 24; i++) {
			final CQuest quest = fingers.windows.hud.stage.simulation.getQuestLog().createQuest();
			quest.setTitle("Quest " + i);
			quest.setDescription(text.toString());
			quest.setRequired((i % 2) == 0);
			quest.setDiscovered(true);
			quest.setEnabled(true);
			for (int k = 0; k < 9; k++) {
				quest.createItem().setDescription("Task " + k);
			}
		}
	}

	@Test
	void theQuestLog() throws IOException {
		everywhere(4, fingers -> {
			quests(fingers);
			fingers.windows.questLog();
			final Object dialog = fingers.ui.questDialog;
			final Object chosen = TestObjects.get(dialog, "selected");
			for (final String list : new String[] { "mainList", "optionalList" }) {
				final Object rows = TestObjects.get(dialog, list);
				final UIFrame container = (UIFrame) TestObjects.get(rows, "listContainer");
				final float[] middle = fingers.middle(fingers.windows.place(container));
				fingers.ui.mouseMoved(Math.round(middle[0]), Math.round(middle[1]), 0);
				scrolls(fingers, container, list, () -> (Integer) TestObjects.get(rows, "firstRow"), true);
			}
			check(chosen == TestObjects.get(dialog, "selected"), "a finger that moved the list chose a quest");
			final UIFrame tasks = frame(fingers, "QuestItemListContainer");
			scrolls(fingers, tasks, "tasks", () -> (Integer) TestObjects.get(dialog, "firstRequirement"), true);
			scrollsText(fingers, "QuestDisplay");
		});
	}

	@Test
	void theAlliesAndTheScores() throws IOException {
		everywhere(24, fingers -> {
			fingers.windows.allianceWindow();
			scrolls(fingers, fingers.ui.allianceDialog.getFrame(), "allies",
					() -> (Integer) TestObjects.get(fingers.ui.allianceDialog, "firstRow"), false);
			fingers.ui.allianceDialog.setVisible(false);
			fingers.ui.scoreScreen.show();
			fingers.windows.hud.measure();
			scrolls(fingers, (UIFrame) TestObjects.get(fingers.ui.scoreScreen, "frame"), "scores",
					() -> (Integer) TestObjects.get(fingers.ui.scoreScreen, "firstShownPlayer"), true);
		});
	}

	@Test
	void theMenuInFrontOfTheQuestLog() throws IOException {
		everywhere(4, fingers -> {
			for (int i = 0; i < 40; i++) {
				final Path save = CSaveStorage.savedGame("Game " + i).file().toPath();
				Files.createDirectories(save.getParent());
				Files.write(save, new byte[4]);
			}
			quests(fingers);
			fingers.windows.questLog();
			final Object quests = TestObjects.get(fingers.ui.questDialog, "mainList");
			fingers.windows.openMenu();
			fingers.windows.press("HelpButton");
			final TextAreaFrame help = (TextAreaFrame) frame(fingers, "HelpTextArea");
			final StringBuilder text = new StringBuilder("a");
			for (int i = 0; i < 90; i++) {
				text.append("|nline ").append(i);
			}
			help.setText(text.toString(), fingers.windows.hud.stage.root, fingers.windows.hud.stage.viewport);
			scrollsText(fingers, "HelpTextArea");
			fingers.windows.press("HelpOKButton");
			fingers.windows.press("LoadGameButton");
			final ListBoxFrame list = (ListBoxFrame) TestObjects.get(TestObjects.get(fingers.ui.gameMenu, "savedGames"),
					"fileList");
			assertTrue(((List<?>) TestObjects.get(list, "listItems")).size() > 20);
			scrolls(fingers, list, "saved games", () -> (Integer) TestObjects.call(list, "computeScrollOffset",
					new Class<?>[] { int.class }, ((List<?>) TestObjects.get(list, "listFrames")).size()), true);
			check((Integer) TestObjects.get(quests, "firstRow") == 0, "the quests behind the menu moved");
		});
	}
}

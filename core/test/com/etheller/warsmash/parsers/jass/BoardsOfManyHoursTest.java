package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.HeldObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;

/**
 * A script goes on for hours making dialogs, boards and quests, some of which live longer than others, and destroys each
 * of them. The game and its interface then hold what they held after the first hundreds.
 */
class BoardsOfManyHoursTest {
	private static final int WARM = 500;
	private static final int ROUNDS = 5000;
	private static final int ALIVE = 12;

	private final Random random = new Random(11);
	/** What is there now: the kind and the object. */
	private final List<Object[]> alive = new ArrayList<>();
	private int made;

	@Test
	void nothingIsKeptOfWhatIsDestroyed() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1)) {
			final StagedNatives natives = new StagedNatives(stage);
			stage.questDialog();
			for (int i = 0; i < WARM; i++) {
				round(natives);
			}
			rest(natives);
			final HeldObjects held = new HeldObjects(stage, natives.program);
			final List<String> frames = names(stage);
			for (int i = 0; i < ROUNDS; i++) {
				round(natives);
			}
			rest(natives);
			assertEquals("", new HeldObjects(stage, natives.program).moreThan(held));
			assertEquals(frames, names(stage));
		}
	}

	private static List<String> names(final InterfaceStage stage) {
		final List<String> names = new ArrayList<>();
		for (final UIFrame frame : stage.root.getChildFrames()) {
			names.add(frame.getName());
		}
		return names;
	}

	private void round(final StagedNatives natives) {
		if (this.random.nextInt(3) > 0) {
			final int kind = this.random.nextInt(5);
			this.alive.add(new Object[] { kind, make(natives, kind, 1 + this.random.nextInt(6)) });
		}
		else if (!this.alive.isEmpty()) {
			change(natives, this.alive.get(this.random.nextInt(this.alive.size())));
		}
		if (this.alive.size() > this.random.nextInt(ALIVE)) {
			destroy(natives, this.alive.remove(this.random.nextInt(this.alive.size())));
		}
		natives.stage.simulation.getHandleIdAllocator().endStep();
		natives.stage.frame();
	}

	/** Everything destroyed, after a board of the largest size. */
	private void rest(final StagedNatives natives) {
		while (!this.alive.isEmpty()) {
			destroy(natives, this.alive.remove(this.alive.size() - 1));
		}
		for (int i = 0; i < 3; i++) {
			for (int kind = 0; kind < 5; kind++) {
				this.alive.add(new Object[] { kind, make(natives, kind, 7) });
			}
			natives.stage.simulation.getHandleIdAllocator().endStep();
			natives.stage.frame();
			while (!this.alive.isEmpty()) {
				destroy(natives, this.alive.remove(0));
			}
			natives.stage.simulation.getHandleIdAllocator().endStep();
			natives.stage.frame();
		}
	}

	private Object make(final StagedNatives natives, final int kind, final int size) {
		final String text = "Number " + ++this.made;
		final Object made;
		switch (kind) {
		case 0:
			made = natives.make("DialogCreate");
			natives.callValue("DialogSetMessage", made, text);
			for (int i = 0; i < size; i++) {
				natives.callValue("DialogAddButton", made, text + i, 'A' + i);
			}
			natives.callValue("DialogDisplay", natives.players.get(0), made, true);
			return made;
		case 1:
			made = natives.make("CreateLeaderboard");
			natives.callValue("LeaderboardSetLabel", made, text);
			for (int i = 0; i < size; i++) {
				natives.callValue("LeaderboardAddItem", made, text + i, i, (Object) null);
			}
			natives.callValue("PlayerSetLeaderboard", natives.players.get(this.random.nextInt(4)), made);
			natives.callValue("LeaderboardDisplay", made, true);
			return made;
		case 2:
			made = natives.make("CreateMultiboard");
			natives.callValue("MultiboardSetRowCount", made, size);
			natives.callValue("MultiboardSetColumnCount", made, size);
			natives.callValue("MultiboardSetItemsIcon", made, InterfaceStage.ICON);
			natives.callValue("MultiboardSetItemsWidth", made, 0.05);
			natives.callValue("MultiboardSetTitleText", made, text);
			natives.callValue("MultiboardDisplay", made, true);
			return made;
		case 3:
			made = natives.make("CreateTimerDialog", new CTimerJass(1));
			natives.callValue("TimerDialogSetTitle", made, text);
			natives.callValue("TimerDialogDisplay", made, true);
			return made;
		default:
			made = natives.make("CreateQuest");
			natives.callValue("QuestSetTitle", made, text);
			natives.callValue("QuestSetDiscovered", made, true);
			for (int i = 0; i < size; i++) {
				natives.callValue("QuestItemSetDescription", (Object) natives.make("QuestCreateItem", made), text + i);
			}
			return made;
		}
	}

	private void change(final StagedNatives natives, final Object[] one) {
		switch ((int) one[0]) {
		case 0:
			natives.callValue("DialogClear", one[1]);
			natives.callValue("DialogAddButton", one[1], "Again", 0);
			natives.callValue("DialogDisplay", natives.players.get(0), one[1], this.random.nextBoolean());
			break;
		case 1:
			natives.callValue("LeaderboardDisplay", one[1], this.random.nextBoolean());
			break;
		case 2:
			// some scripts never let go of the items
			final Object item = natives.make("MultiboardGetItem", one[1], 0, 0);
			natives.callValue("MultiboardSetItemValue", item, "a value that is longer |n and has two lines");
			if (this.random.nextBoolean()) {
				natives.callValue("MultiboardReleaseItem", item);
			}
			natives.callValue("MultiboardSetRowCount", one[1], this.random.nextInt(8));
			break;
		case 3:
			natives.callValue("TimerDialogDisplay", one[1], this.random.nextBoolean());
			break;
		default:
			natives.callValue("QuestSetCompleted", one[1], this.random.nextBoolean());
			break;
		}
	}

	private static void destroy(final StagedNatives natives, final Object[] one) {
		final String[] kinds = { "DialogDestroy", "DestroyLeaderboard", "DestroyMultiboard", "DestroyTimerDialog",
				"DestroyQuest" };
		natives.callValue(kinds[(int) one[0]], one[1]);
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CDefeatCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestLog;

/** What the open quest log shows is what the script has made of its quests, after every change and with nothing renewed without one. */
class QuestDialogFollowsScriptTest {
	private static final int ROWS = 3;
	private static final int REQUIREMENTS = 4;

	private final Random random = new Random(11);
	private int made;

	private static String word(final MeleeQuestDialog dialog, final String key) {
		return ((com.etheller.warsmash.parsers.fdf.GameUI) TestObjects.get(dialog, "rootFrame")).getTemplates().getDecoratedString(key);
	}

	/** The rows of a list as the quests have them: open ones, then failed, then completed. */
	private static List<String> wanted(final MeleeQuestDialog dialog, final CQuestLog log, final boolean required) {
		final List<String> rows = new ArrayList<>();
		for (int pass = 0; pass < 3; pass++) {
			for (final CQuest quest : log.getQuests()) {
				if (quest.isEnabled() && (quest.isRequired() == required)
						&& (pass == (quest.isCompleted() ? 2 : quest.isFailed() ? 1 : 0))) {
					rows.add((quest.isDiscovered() ? quest.getTitle() : word(dialog, "UNDISCOVERED_QUEST")) + "/"
							+ word(dialog, pass == 2 ? "QUESTCOMPLETED" : pass == 1 ? "QUESTFAILED" : ""));
				}
			}
		}
		return rows;
	}

	private static List<String> shown(final Object list) {
		final List<String> rows = new ArrayList<>();
		for (final Object item : (List<?>) TestObjects.get(list, "items")) {
			if (((UIFrame) TestObjects.get(item, "frame")).isVisible()) {
				rows.add(text(item, "title") + "/" + text(item, "status"));
			}
		}
		return rows;
	}

	private static String text(final Object owner, final String frame) {
		return ((StringFrame) TestObjects.get(owner, frame)).getText();
	}

	private void change(final CQuestLog log) {
		final List<CQuest> quests = log.getQuests();
		final int kind = this.random.nextInt(14);
		if (quests.isEmpty() || (kind == 0)) {
			final CQuest quest = log.createQuest();
			quest.setTitle("Q" + ++this.made);
			quest.setDescription("About " + this.made);
			return;
		}
		final CQuest quest = quests.get(this.random.nextInt(quests.size()));
		final boolean flag = this.random.nextBoolean();
		switch (kind) {
		case 1:
			log.destroyQuest(quest);
			break;
		case 2:
			quest.setTitle("T" + ++this.made);
			break;
		case 3:
			quest.setDescription("New " + ++this.made);
			break;
		case 4:
			quest.setRequired(flag);
			break;
		case 5:
			quest.setCompleted(flag);
			break;
		case 6:
			quest.setFailed(flag);
			break;
		case 7:
			quest.setDiscovered(flag);
			break;
		case 8:
			quest.setEnabled(flag);
			break;
		case 9:
			quest.createItem().setDescription("I" + ++this.made);
			break;
		case 10:
			if (!log.getDefeatConditions().isEmpty() && flag) {
				log.destroyDefeatCondition(log.getDefeatConditions().get(0));
			}
			else {
				log.createDefeatCondition().setDescription("D" + ++this.made);
			}
			break;
		case 11:
			if (!log.getDefeatConditions().isEmpty()) {
				log.getDefeatConditions().get(0).setDescription("E" + ++this.made);
			}
			break;
		default:
			if (!quest.getItems().isEmpty()) {
				quest.getItems().get(this.random.nextInt(quest.getItems().size())).setCompleted(flag);
			}
			break;
		}
	}

	private static void check(final MeleeQuestDialog dialog, final CQuestLog log, final String at) {
		for (final boolean required : new boolean[] { true, false }) {
			final Object list = TestObjects.get(dialog, required ? "mainList" : "optionalList");
			final List<String> wanted = wanted(dialog, log, required);
			final int first = (int) TestObjects.get(list, "firstRow");
			assertEquals(wanted.subList(first, Math.min(wanted.size(), first + ROWS)), shown(list), at);
			assertEquals(Math.min(ROWS, wanted.size()), shown(list).size(), at);
		}
		final CQuest selected = (CQuest) TestObjects.get(dialog, "selected");
		final List<String> requirements = new ArrayList<>();
		String title = "";
		String about = "";
		if (selected != null) {
			title = selected.isDiscovered() ? selected.getTitle() : word(dialog, "UNDISCOVERED_QUEST");
			about = selected.isDiscovered() ? selected.getDescription() : word(dialog, "QUESTNOTDISCOVERED");
			if (selected.isDiscovered()) {
				for (final CQuestItem item : selected.getItems()) {
					requirements.add("- " + item.getDescription() + (item.isCompleted() ? " ( " + word(dialog, "QUESTCOMPLETED") + " )" : ""));
				}
				for (final CDefeatCondition condition : log.getDefeatConditions()) {
					requirements.add("- " + condition.getDescription());
				}
			}
		}
		else {
			assertEquals(0, wanted(dialog, log, true).size() + wanted(dialog, log, false).size(), at);
		}
		assertEquals(title, text(dialog, "detailsTitle"), at);
		assertEquals(about, ((TextAreaFrame) TestObjects.get(dialog, "display")).getText(), at);
		final int first = (int) TestObjects.get(dialog, "firstRequirement");
		final List<?> lines = (List<?>) TestObjects.get(dialog, "requirementLines");
		for (int i = 0; i < REQUIREMENTS; i++) {
			assertEquals((first + i) < requirements.size() ? requirements.get(first + i) : "", ((StringFrame) lines.get(i)).getText(), at);
		}
		assertEquals(wanted(dialog, log, true).size() + wanted(dialog, log, false).size() > 0, dialog.hasQuests(), at);
	}

	@Test
	void theLogShowsEveryChangeAndNothingElseRenewsIt() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final MeleeQuestDialog dialog = stage.questDialog();
			final CQuestLog log = stage.simulation.getQuestLog();
			for (int step = 0; step < 4000; step++) {
				if (this.random.nextInt(12) == 0) {
					dialog.setVisible(!dialog.isVisible());
				}
				for (int i = this.random.nextInt(3); i > 0; i--) {
					change(log);
				}
				if (this.random.nextInt(8) == 0) {
					final List<CQuest> quests = (List<CQuest>) TestObjects.get(TestObjects.get(dialog, "mainList"), "quests");
					if (dialog.isVisible() && !quests.isEmpty() && log.getQuests().contains(quests.get(0))) {
						TestObjects.call(dialog, "select", new Class<?>[] { CQuest.class }, quests.get(this.random.nextInt(quests.size())));
					}
				}
				dialog.update();
				if (dialog.isVisible()) {
					check(dialog, log, "step " + step);
					final List<?> requirements = (List<?>) TestObjects.get(dialog, "requirements");
					final Object first = requirements.isEmpty() ? null : requirements.get(0);
					dialog.update();
					assertSame(first, requirements.isEmpty() ? null : requirements.get(0), "renewed without a change");
				}
			}
		}
	}
}

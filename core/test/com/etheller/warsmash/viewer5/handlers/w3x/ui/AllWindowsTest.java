package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.SLACK;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.TOUCH_INCHES;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.outside;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.input.touch.ScreenEdges;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.ui.LanOverlay;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.OwnWords;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanData.LagEntry;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/**
 * Every window of a game with the longest names a player or a map can give and numbers of six digits: nothing leaves the
 * screen, lies over something else or runs over an edge, beside a cut-out and on half of a screen too. A few screens
 * and languages stand for all of them; WARSMASH_ALL_WINDOWS=1 in the environment looks at every one.
 */
class AllWindowsTest {
	private static final boolean ALL = System.getenv("WARSMASH_ALL_WINDOWS") != null;
	/** Width, height, the radius of the corners, and the cut-out by its left, top, right and bottom edge. */
	private static final int[][] SCREENS = { { 800, 600, 0, 0, 0, 0, 0 }, { 1920, 1080, 0, 0, 0, 0, 0 },
			{ 2400, 1080, 90, 0, 490, 100, 590 }, { 1190, 1080, 90, 0, 490, 100, 590 }, { 2048, 1536, 40, 0, 0, 0, 0 },
			{ 2400, 1080, 90, 2300, 490, 2400, 590 }, { 2160, 1440, 50, 0, 0, 0, 0 }, { 2560, 1600, 60, 0, 0, 0, 0 }, { 2520, 1080, 90, 0, 0, 0, 0 },
			{ 5120, 1440, 0, 0, 0, 0, 0 }, { 1080, 1200, 90, 0, 0, 0, 0 }, { 2208, 1840, 80, 2090, 40, 2160, 110 },
			{ 1100, 1840, 80, 0, 0, 0, 0 }, { 3440, 1440, 0, 0, 0, 0, 0 }, { 640, 480, 0, 0, 0, 0, 0 },
			// windows pushed together
			{ 1280, 200, 0, 0, 0, 0, 0 }, { 320, 200, 0, 0, 0, 0, 0 } };
	private static final int SAMPLE = 4;
	private static final float BAR = 0.0328f;
	private static final String[] LANGUAGES = { "enUS", "deDE", "ruRU" };
	private static final String NAME = "WWWarchief of the Northern Frozen Wastes MMMMMMMMMMMM";
	private static final String WORD = "Donaudampfschifffahrtsgesellschaftskapitaenswitwenversicherung";
	private static final String TITLE = "The long way through the northern forests to the gates of " + WORD;

	@TempDir
	Path saves;
	private final Map<String, Set<String>> faults = new TreeMap<>();

	@AfterEach
	void restore() {
		ScreenEdges.show(ScreenEdges.NONE);
		LauncherText.useLanguages(null);
		GameLanguage.useInGame(new DataTable(StringBundle.EMPTY));
	}

	private interface Look {
		void at(GameWindows windows) throws IOException;
	}

	private String at;
	private int[] edges;

	private void everywhere(final boolean words, final Look look) throws IOException {
		LauncherText.useLanguages(OwnWords::of);
		final String[] languages = !words ? new String[] { "enUS" } : ALL ? LauncherLanguage.codes() : LANGUAGES;
		for (final String language : languages) {
			final DataTable ini = new DataTable(StringBundle.EMPTY);
			final Element section = new Element(GameLanguage.SECTION, ini);
			section.setField(GameLanguage.KEY_LOCALE, language);
			ini.put(GameLanguage.SECTION, section);
			GameLanguage.useInGame(ini);
			for (final int[] s : ALL ? SCREENS : Arrays.copyOf(SCREENS, SAMPLE)) {
				this.edges = s;
				ScreenEdges.show(ScreenEdges.of(s[0], s[1], s[2], s[3], s[4], s[5], s[6]));
				for (final int size : new int[] { 100, 150 }) {
					for (final HudStage.Data data : ALL ? HudStage.Data.values() : new HudStage.Data[] { HudStage.Data.WIDE }) {
						this.at = s[0] + "x" + s[1] + " " + size + " % " + data + " " + language;
						try (GameWindows windows = new GameWindows(new HudStage(s[0], s[1], size, data, false, 3,
								WindowFrames.all(0.432f) + WatcherPanelsTest.STATISTICS_FRAMES + WatcherPanelsTest.PRODUCTION_FRAMES), 12, this.saves)) {
							windows.hud.stage.useLettersOfManyWidths();
							for (int i = 0; i < 16; i++) {
								windows.hud.stage.simulation.getPlayer(i).setName(NAME + i);
							}
							look.at(windows);
						}
					}
				}
			}
		}
		final StringBuilder told = new StringBuilder();
		this.faults.forEach((fault, where) -> told.append(fault).append(": ").append(where).append('\n'));
		assertEquals("", told.toString());
	}

	private void fault(final String what) {
		this.faults.computeIfAbsent(what, key -> new TreeSet<>()).add(this.at);
	}

	/** The window is whole on the screen, what is pressed in it is clear and large enough, and its texts have room. */
	private void look(final GameWindows windows, final UIFrame window, final String name) {
		final Rectangle screen = windows.hud.screen();
		final Rectangle paper = windows.place(window);
		if (outside(screen, paper) > SLACK) {
			fault(name + " leaves the screen by " + outside(screen, paper));
		}
		final List<GameWindows.Control> controls = windows.controls(window);
		final float reach = 2 * windows.hud.reach();
		for (int i = 0; i < controls.size(); i++) {
			final GameWindows.Control a = controls.get(i);
			if (outside(screen, a.at) > SLACK) {
				fault(name + ": " + a.name + " leaves the screen");
			}
			if (isHidden(windows, screen, a.at)) {
				fault(name + ": " + a.name + " is under the cut-out or a round corner");
			}
			final float across = a.name.endsWith("ScrollBar") ? Math.max(a.at.width, a.at.height)
					: Math.min(a.at.width, a.at.height);
			if ((across + reach) < windows.hud.inches(TOUCH_INCHES)) {
				fault(name + ": " + a.name + " is too small");
			}
			for (int k = 0; k < i; k++) {
				final Rectangle b = controls.get(k).at;
				// where the bar of the quests stands is up to the game's file, which is made up here
				if (!controls.get(k).name.startsWith("Quest") && (Math.min(a.at.x + a.at.width, b.x + b.width) - Math.max(a.at.x, b.x) > SLACK)
						&& (Math.min(a.at.y + a.at.height, b.y + b.height) - Math.max(a.at.y, b.y) > SLACK)) {
					fault(name + ": " + a.name + " over " + controls.get(k).name);
				}
			}
		}
		for (final String text : WrittenTexts.faults(windows, window, paper, true)) {
			fault(name + ": " + text);
		}
	}

	private boolean isHidden(final GameWindows windows, final Rectangle screen, final Rectangle at) {
		final int[] s = this.edges;
		// a screen narrower than the design shows some more over and under it
		final float height = windows.hud.stage.viewport.getWorldHeight() / GameUI.convertY(windows.hud.stage.viewport, 1);
		final float across = screen.width / s[0];
		final float up = height / s[1];
		final float lowest = 0.3f - (height / 2);
		final float left = (at.x - screen.x) / across;
		final float right = left + (at.width / across);
		final float bottom = (at.y - lowest) / up;
		final float top = bottom + (at.height / up);
		if ((s[5] > s[3]) && (left < s[5]) && (right > s[3]) && ((s[1] - top) < s[6]) && ((s[1] - bottom) > s[4])) {
			return true;
		}
		final float x = s[2] - Math.min(left, s[0] - right);
		final float y = s[2] - Math.min(bottom, s[1] - top);
		return (x > 0) && (y > 0) && (((x * x) + (y * y)) > (s[2] * s[2]));
	}

	@Test
	void theDialogOfAMap() throws IOException {
		everywhere(false, windows -> {
			for (final int buttons : new int[] { 0, 1, 4, 12 }) {
				windows.hud.setUnscaled(true);
				final MeleeUIMessages messages = windows.hud.stage.messages;
				final CScriptDialog dialog = messages.createScriptDialog(null);
				messages.setScriptDialogTitle(dialog, TITLE + ", " + TITLE);
				for (int i = 0; i < buttons; i++) {
					messages.createScriptDialogButton(dialog, (i % 2) == 0 ? TITLE : "123456 gold, 654321 lumber", 'A');
				}
				messages.displayScriptDialog(dialog, true);
				look(windows, dialog.getScriptDialogFrame(), "a dialog of " + buttons);
				messages.destroyDialog(dialog);
			}
		});
	}

	@Test
	void theWindowThatWaitsForPlayers() throws IOException {
		everywhere(true, windows -> {
			windows.input();
			for (final int waited : new int[] { 1, 11 }) {
				for (final int seconds : new int[] { 0, 9999 }) {
					final LanPlay play = lan();
					windows.hud.stage.ui.createLanOverlay(play);
					final List<LagEntry> lag = new ArrayList<>();
					for (int i = 0; i < waited; i++) {
						lag.add(new LagEntry(i + 2, LanProtocol.LAG_RECONNECTING, seconds * 1000));
					}
					play.onLag(lag);
					windows.hud.setUnscaled(true);
					showWaiting(windows, "waiting for " + waited);
					play.onLagEnd();
					play.onMigrating();
					showWaiting(windows, "looking for a host");
				}
			}
		});
	}

	private void showWaiting(final GameWindows windows, final String name) {
		final LanOverlay overlay = (LanOverlay) TestObjects
				.get(windows.hud.stage.ui, "lanOverlay");
		overlay.update(0);
		overlay.update(0);
		look(windows, overlay.getFrame(), name);
		overlay.close();
	}

	private static LanPlay lan() {
		final LanGameSetup setup = new LanGameSetup();
		for (int i = 0; i < 12; i++) {
			final SlotInfo slot = new SlotInfo();
			slot.index = i;
			slot.kind = LanProtocol.SLOT_HUMAN;
			slot.color = i;
			setup.slots.add(slot);
			final ParticipantInfo player = new ParticipantInfo();
			player.id = i + 1;
			player.name = NAME.substring(0, 24);
			player.slot = i;
			setup.participants.add(player);
		}
		return new LanPlay(setup, 1, new LanTimings(), vote -> {
		}, () -> 0L);
	}

	@Test
	void chatAndMessages() throws IOException {
		everywhere(false, windows -> {
			windows.hud.setUnscaled(true);
			final MeleeChat chat = windows.chat();
			for (int i = 0; i < 30; i++) {
				chat.showWatcherLine(NAME, MeleeChat.Recipient.ALL, TITLE + " " + i);
			}
			windows.chatWindow();
			look(windows, chat.getDialogFrame(), "chat");
			chat.hideDialog();
			windows.messageLog();
			final MeleeMessageLog log = windows.hud.stage.ui.messageLog;
			log.add(NAME + ": " + TITLE + " " + WORD + WORD);
			look(windows, log.getFrame(), "message log");
		});
	}

	@Test
	void alliesAndQuests() throws IOException {
		everywhere(true, windows -> {
			windows.allianceWindow();
			for (final Object row : (Iterable<?>) TestObjects.get(windows.allies(), "rows")) {
				TestObjects.set(row, "gold", 888800);
				TestObjects.set(row, "lumber", 888800);
				TestObjects.call(row, "updateTradeTexts", new Class<?>[0]);
			}
			windows.hud.measure();
			look(windows, windows.allies().getFrame(), "allies");
			windows.allies().setVisible(false);
			for (int i = 0; i < 16; i++) {
				final CQuest quest = windows.hud.stage.simulation.getQuestLog().createQuest();
				quest.setTitle(TITLE);
				quest.setDescription(TITLE + "|n" + WORD + WORD);
				quest.setDiscovered(true);
				quest.setEnabled(true);
				quest.setRequired((i % 2) == 0);
				quest.setCompleted((i % 3) == 0);
				quest.setFailed((i % 4) == 0);
				for (int k = 0; k < 7; k++) {
					quest.createItem().setDescription(TITLE + " 123456/654321");
				}
			}
			windows.questLog();
			look(windows, windows.hud.stage.ui.questDialog.getFrame(), "quest log");
		});
	}

	@Test
	void savingAndItsQuestions() throws IOException {
		everywhere(false, windows -> {
			final String save = CSaveStorage.safeName(TITLE);
			Files.createDirectories(Path.of(CSaveStorage.savedGame(save).file().getPath()).getParent());
			Files.write(Path.of(CSaveStorage.savedGame(save).file().getPath()), new byte[10]);
			windows.menu();
			windows.openMenu();
			final UIFrame menu = windows.hud.stage.ui.smashEscMenu;
			look(windows, menu, "menu");
			windows.press("LoadGameButton");
			look(windows, menu, "load game");
			windows.press("LoadGameCancelButton");
			windows.press("SaveGameButton");
			final EditBoxFrame name = (EditBoxFrame) windows.hud.stage.root.getFrameByName("SaveGameFileEditBox", 0);
			name.setText(save, windows.hud.stage.root, windows.hud.stage.viewport);
			look(windows, menu, "save game");
			windows.press("SaveGameSaveButton");
			look(windows, menu, "overwrite");
			windows.press("OverwriteCancelButton");
			windows.press("SaveGameDeleteButton");
			look(windows, menu, "delete");
			windows.press("DeleteCancelButton");
			windows.press("SaveGameCancelButton");
			windows.press("EndGameButton");
			look(windows, menu, "end game");
			windows.press("ExitButton");
			look(windows, menu, "quit");
		});
	}

	@Test
	void theScoreScreen() throws IOException {
		everywhere(true, windows -> {
			for (int i = 0; i < 12; i++) {
				for (final CPlayerScore score : CPlayerScore.values()) {
					((int[]) TestObjects.get(windows.hud.stage.simulation.getPlayer(i), "scores"))[score.ordinal()] = 654321;
				}
			}
			final MeleeScoreScreen scores = windows.closedScoreScreen(() -> {
			});
			scores.show();
			for (int tab = 0; tab < 4; tab++) {
				TestObjects.call(scores, "selectTab", new Class<?>[] { int.class }, tab);
				// the height of a bar is that of its model, which is not here
				for (final Object row : (Iterable<?>) TestObjects.get(scores, "rows")) {
					((UIFrame) TestObjects.get(row, "bar")).setHeight(GameUI.convertY(windows.hud.stage.viewport, BAR));
				}
				windows.hud.measure();
				look(windows, (UIFrame) TestObjects.get(scores, "frame"), "score screen " + tab);
			}
		});
	}

	/** Every page of the options, whose buttons the engine adds to those of the game's file. */
	@Test
	void theOptions() throws IOException {
		everywhere(true, windows -> {
			windows.menu();
			windows.openMenu();
			final UIFrame menu = windows.hud.stage.ui.smashEscMenu;
			windows.press("OptionsButton");
			look(windows, menu, "options");
			for (final String page : new String[] { "GameplayButton", "VideoButton", "SoundButton" }) {
				windows.press(page);
				look(windows, menu, page);
				windows.press("OptionsCancelButton");
			}
		});
	}

	/** What a map keeps on the screen beside the console: a board, a leaderboard, timers. */
	@Test
	void boardsAndTimers() throws IOException {
		everywhere(false, windows -> {
			windows.boards();
			windows.hud.stage.simulation.getShownMultiboard().setTitle(NAME);
			windows.hud.stage.messages.getLeaderboard().setLabel(TITLE);
			for (int i = 0; i < 4; i++) {
				windows.hud.stage.messages.getLeaderboard().addItem(NAME, -654321, -2);
			}
			windows.hud.stage.timerDialogs.get(0).setTitle("Reinforcements arrive in", Runnable::run);
			windows.boardsFrame();
			for (final UIFrame frame : windows.hud.stage.root.getChildFrames()) {
				final String name = String.valueOf(frame.getName());
				if (frame.isVisible() && (name.startsWith("Multiboard") || name.startsWith("SmashMultiboard")
						|| name.startsWith("Leaderboard") || name.startsWith("SmashLeaderboard")
						|| name.startsWith("TimerDialog"))) {
					seen(windows, frame, name);
				}
			}
		});
	}

	/** The score of a big map: twelve narrow columns with an icon and a number each for fifteen players. */
	@Test
	void aBigBoardWithIconsBesideALongLeaderboardAndTimers() throws IOException {
		everywhere(false, windows -> {
			windows.boards();
			final CMultiboard board = windows.hud.stage.simulation.getShownMultiboard();
			board.setTitle(NAME);
			board.setRowCount(15);
			board.setColumnCount(12);
			board.setItemsWidth(0.025f);
			board.setItemsValue("123");
			board.setItemsIcon(InterfaceStage.ICON);
			for (int i = 0; i < 9; i++) {
				windows.hud.stage.messages.getLeaderboard().addItem("Player " + i, 1234, -2);
			}
			for (int i = 0; i < 4; i++) {
				final CTimerDialog timer = windows.hud.stage.messages.createTimerDialog(null);
				timer.setTitle("Wave " + i, Runnable::run);
				timer.setVisible(true, Runnable::run);
			}
			windows.boardsFrame();
			for (final UIFrame frame : windows.hud.stage.root.getChildFrames()) {
				final String name = String.valueOf(frame.getName());
				if (frame.isVisible() && (name.startsWith("Multiboard") || name.startsWith("SmashMultiboard")
						|| name.startsWith("Leaderboard") || name.startsWith("SmashLeaderboard")
						|| name.startsWith("TimerDialog"))) {
					seen(windows, frame, name);
				}
			}
		});
	}

	/** Errors, texts of the map and lines of the chat, as many as there is room for. */
	/** The card of a replay with each of the watcher's panels open. */
	@Test
	void theReplayCardAndItsPanels() throws IOException {
		everywhere(false, windows -> {
			WatcherPanelsTest.withoutUnitArt(windows);
			final ReplayPanel card = windows.replayCard();
			// where the times and the speed stand on the card is up to the game's file, which is made up here
			for (final String text : new String[] { "ReplayElapsedTime", "ReplaySpeedAtLabel", "ReplaySpeedMultiplier",
					"ReplaySpeedLabel" }) {
				windows.hud.stage.root.getFrameByName(text, 0).setVisible(false);
			}
			look(windows, windows.hud.stage.root.getFrameByName("SmashReplayPanel", 0), "the replay card");
			final MenuFrame players = (MenuFrame) ((PopupMenuFrame) windows.hud.stage.root.getFrameByName("ReplayVisionMenu", 0))
					.getPopupMenuFrame();
			players.setVisible(true);
			players.positionBounds(windows.hud.stage.root, windows.hud.stage.viewport);
			for (int i = 0; i < players.getMenuItemCount(); i++) {
				final StringFrame player = players.getItemText(i);
				if (player.getPredictedViewportWidth() > (player.getRenderBounds().width * 1.001f)) {
					fault("the replay's list of players: " + player.getText() + " is wider than the list");
				}
			}
			players.setVisible(false);
			for (int kind = 1; kind <= 3; kind++) {
				WatcherPanelsTest.open(windows, card, kind, 12, 8);
				final Rectangle panel = WatcherPanelsTest.panel(windows, card);
				if (outside(windows.hud.screen(), panel) > SLACK) {
					fault("panel " + kind + " leaves the screen by " + outside(windows.hud.screen(), panel));
				}
				if (isHidden(windows, windows.hud.screen(), panel)) {
					fault("panel " + kind + " is under the cut-out or a round corner");
				}
			}
		});
	}

	@Test
	void manyMessages() throws IOException {
		everywhere(false, windows -> {
			windows.messages();
			for (int i = 0; i < 20; i++) {
				windows.hud.stage.messages.showGameMessage(TITLE + " " + i, 60);
			}
			windows.hud.stage.messages.showChatMessage(NAME + ": " + WORD + WORD, 60);
			windows.hud.measure();
			for (final UIFrame frame : windows.hud.stage.root.getChildFrames()) {
				final String name = String.valueOf(frame.getName());
				if (frame.isVisible() && (name.equals("SmashGameMessageFrame") || name.equals("SmashErrorMessageFrame"))) {
					seen(windows, frame, name);
				}
			}
		});
	}

	private void seen(final GameWindows windows, final UIFrame frame, final String name) {
		final Rectangle screen = windows.hud.screen();
		final Rectangle at = windows.place(frame);
		if (outside(screen, at) > SLACK) {
			fault(name + " leaves the screen by " + outside(screen, at));
		}
		if (isHidden(windows, screen, at)) {
			fault(name + " is under the cut-out or a round corner");
		}
		for (final String text : WrittenTexts.faults(windows, frame, screen, true)) {
			fault(name + ": " + text);
		}
	}
}

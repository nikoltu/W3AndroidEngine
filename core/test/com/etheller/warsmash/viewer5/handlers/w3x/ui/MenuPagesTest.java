package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import net.warsmash.lan.LanGameSetup;
import com.etheller.warsmash.lan.LanPlay;
import net.warsmash.lan.protocol.LanTimings;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

/**
 * Every page of the game's menu with each of its buttons and every way back, in any order, by finger, by mouse and by key,
 * alone and in a network game, with a dialog of the map coming up meanwhile, over a folder of 500 saves.
 */
class MenuPagesTest {
	private static final String CLOSED = "closed";
	private static final String STAYS = "stays";
	private static final int SAVES = 500;
	private static final String[] ODD_NAMES = { "\u4E2D\u6587\u5B58\u6863", "\u0421\u043E\u0445\u0440\u0430\u043D\u0435\u043D\u0438\u0435",
			"\uD55C\uAD6D\uC5B4 \uC800\uC7A5", "\u05E9\u05DE\u05D9\u05E8\u05D4 1", "\u0627\u0644\u0644\u0639\u0628\u0629", "a %s $1 b", "it's [x] {y} #1 & co", "Z\u0061\u0308hler",
			"\uD83D\uDE00 smile", "50% + 1", "name.with.dots", "a.w3z.b" };

	@TempDir
	Path saves;
	private GameFingers fingers;

	@AfterEach
	void restore() {
		OnscreenKeyboard.setCoveredHeightPixels(0);
	}

	/** Each page by the frame that is shown on it alone. */
	private Map<String, UIFrame> pages() {
		final Map<String, UIFrame> pages = new LinkedHashMap<>();
		for (final String[] page : new String[][] { { "main", "MainPanel" }, { "end", "EndGamePanel" }, { "quit", "ConfirmQuitPanel" },
				{ "help", "HelpPanel" }, { "tips", "TipsPanel" }, { "save", "SaveOnly" }, { "load", "LoadOnly" },
				{ "overwrite", "OverwriteOnly" }, { "delete", "DeleteOnly" } }) {
			pages.put(page[0], this.fingers.windows.hud.stage.root.getFrameByName(page[1], 0));
		}
		return pages;
	}

	private String page() {
		final List<String> shown = new ArrayList<>();
		final MeleeUI ui = this.fingers.ui;
		if (!ui.smashEscMenu.isVisible()) {
			return CLOSED;
		}
		pages().forEach((name, frame) -> {
			if (frame.isVisibleOnScreen()) {
				shown.add(name);
			}
		});
		final Object options = TestObjects.get(ui.gameMenu, "options");
		if ((boolean) TestObjects.get(options, "showing")) {
			shown.add(((UIFrame) TestObjects.get(options, "activePanel")).getName());
		}
		return shown.toString();
	}

	private static Map<String, String> ways(final String page) {
		final String[] ways;
		switch (page) {
		case "[main]":
			ways = new String[] { "ReturnButton", CLOSED, "SaveGameButton", "[save]", "LoadGameButton", "[load]", "OptionsButton",
					"[OptionsPanel]", "HelpButton", "[help]", "TipsButton", "[tips]", "EndGameButton", "[end]", "PauseButton", STAYS };
			break;
		case "[end]":
			ways = new String[] { "PreviousButton", "[main]", "ExitButton", "[quit]" };
			break;
		case "[quit]":
			ways = new String[] { "ConfirmQuitCancelButton", "[end]" };
			break;
		case "[help]":
			ways = new String[] { "HelpOKButton", "[main]" };
			break;
		case "[tips]":
			ways = new String[] { "TipsOKButton", "[main]", "TipsNextButton", STAYS, "TipsBackButton", STAYS };
			break;
		case "[save]":
			ways = new String[] { "SaveGameCancelButton", "[main]", "SaveGameSaveButton", "[overwrite]", "SaveGameDeleteButton", "[delete]" };
			break;
		case "[load]":
			ways = new String[] { "LoadGameCancelButton", "[main]" };
			break;
		case "[overwrite]":
			ways = new String[] { "OverwriteCancelButton", "[save]", "OverwriteOverwriteButton", CLOSED };
			break;
		case "[delete]":
			ways = new String[] { "DeleteCancelButton", "[save]", "DeleteDeleteButton", "[save]" };
			break;
		case "[OptionsPanel]":
			ways = new String[] { "OptionsPreviousButton", "[main]", "GameplayButton", "[GameplayPanel]", "VideoButton", "[VideoPanel]",
					"SoundButton", "[SoundPanel]" };
			break;
		default:
			ways = new String[] { "OptionsOKButton", "[OptionsPanel]", "OptionsCancelButton", "[OptionsPanel]" };
			break;
		}
		final Map<String, String> all = new LinkedHashMap<>();
		for (int i = 0; i < ways.length; i += 2) {
			all.put(ways[i], ways[i + 1]);
		}
		return all;
	}

	/** Where Escape and the system's Back lead. */
	private static String back(final String page) {
		return page.equals("[main]") ? CLOSED : ways(page).entrySet().iterator().next().getValue();
	}

	private void key(final int key) {
		this.fingers.ui.keyDown(key);
		this.fingers.ui.keyUp(key);
	}

	private boolean press(final String name, final int how) {
		for (final GameWindows.Control control : this.fingers.windows.controls(this.fingers.ui.smashEscMenu)) {
			if (!name.equals(control.name)) {
				continue;
			}
			if (!((GlueButtonFrame) this.fingers.windows.hud.stage.root.getFrameByName(name, 0)).isEnabled()) {
				return false;
			}
			final float[] at = this.fingers.middle(control.at);
			if (how == 0) {
				this.fingers.down(0, at);
				this.fingers.up(0, at);
			}
			else {
				this.fingers.mouse(at, 0);
				this.fingers.mouse(at, 1);
				this.fingers.mouse(at, 0);
			}
			this.fingers.pass(600);
			return true;
		}
		return false;
	}

	private void lan() {
		final LockstepTurnManager turns = TestObjects.allocate(LockstepTurnManager.class);
		TestObjects.set(turns, "play", new LanPlay(new LanGameSetup(), 1, new LanTimings(), vote -> {
		}, () -> 0L));
		TestObjects.set(this.fingers.windows.hud.stage.viewer, "gameTurnManager", turns);
	}

	private void choose(final int row) {
		final Object dialog = TestObjects.get(this.fingers.ui.gameMenu, "savedGames");
		final ListBoxFrame list = (ListBoxFrame) TestObjects.get(dialog, "fileList");
		final String name = CSaveStorage.savedGameNames().get(row);
		list.setSelectedIndex(row);
		((ListBoxFrame.ListBoxSelelectionListener) TestObjects.get(list, "selectionListener")).onSelectionChanged(row, name);
		assertEquals(name, ((EditBoxFrame) TestObjects.get(dialog, "nameBox")).getText());
	}

	private void everyWay(final boolean lan, final int[] screen, final int percent, final long seed) throws IOException {
		final Random random = new Random(seed);
		final Set<String> taken = new TreeSet<>();
		this.fingers = GameFingers.ofAWholeGame(screen, percent, HudStage.Data.WIDE, 4, this.saves, () -> {
		});
		try {
			final Path folder = CSaveStorage.savedGame("x").file().toPath().getParent();
			Files.createDirectories(folder);
			for (int i = 0; i < (SAVES - ODD_NAMES.length); i++) {
				Files.write(folder.resolve("Save " + i + ".w3z"), new byte[4]);
			}
			// a machine whose file names have only plain letters keeps the others out
			final CharsetEncoder letters = Charset.forName(System.getProperty("sun.jnu.encoding", "UTF-8")).newEncoder();
			for (final String name : ODD_NAMES) {
				if (!letters.canEncode(name)) {
					continue;
				}
				Files.write(folder.resolve(name + ".w3z"), new byte[4]);
			}
			if (lan) {
				lan();
			}
			final War3MapViewer viewer = this.fingers.windows.hud.stage.viewer;
			final List<CScriptDialog> dialogs = new ArrayList<>();
			for (int step = 0; step < 700; step++) {
				// as the interface does in every frame: a window is laid out at the usual size
				this.fingers.windows.hud.setUnscaled(this.fingers.ui.smashEscMenu.isVisible());
				final String before = page();
				String at = screen[0] + "x" + screen[1] + " " + percent + " % " + (lan ? "LAN " : "") + "step " + step + ", from " + before;
				String expected;
				if (before.equals(CLOSED)) {
					while (!dialogs.isEmpty()) {
						this.fingers.ui.messages.destroyDialog(dialogs.remove(0));
					}
					this.fingers.ui.menus.updateAlliesButton();
					key(random.nextBoolean() ? Input.Keys.F10 : Input.Keys.BACK);
					expected = "[main]";
				}
				else if (random.nextInt(20) == 0) {
					dialogs.add(this.fingers.windows.scriptDialog());
					expected = before;
					at += " a dialog comes";
				}
				else if (random.nextInt(4) == 0) {
					final int key = new int[] { Input.Keys.ESCAPE, Input.Keys.BACK, Input.Keys.F10 }[random.nextInt(3)];
					key(key);
					final boolean menuPage = Arrays.asList("[main]", "[end]", "[quit]").contains(before);
					expected = key != Input.Keys.F10 ? back(before) : menuPage ? CLOSED : before;
					at += " key " + Input.Keys.toString(key);
					taken.add(before + " " + Input.Keys.toString(key));
				}
				else {
					if (before.equals("[save]")) {
						choose(random.nextInt(CSaveStorage.savedGameNames().size()));
					}
					final List<Map.Entry<String, String>> ways = new ArrayList<>(ways(before).entrySet());
					final Map.Entry<String, String> way = ways.get(random.nextInt(ways.size()));
					final int how = random.nextInt(2);
					expected = press(way.getKey(), how) && !way.getValue().equals(STAYS) ? way.getValue() : before;
					at += " " + way.getKey() + (how == 0 ? " by finger" : " by mouse");
					if (!expected.equals(before)) {
						taken.add(before + " " + way.getKey());
					}
				}
				assertEquals(expected, page(), at);
				assertEquals(!lan && !expected.equals(CLOSED), viewer.isGamePaused(War3MapViewer.PauseSource.MENU), at);
				assertTrue(this.fingers.atRest(), at);
			}
			assertTrue(taken.size() > (lan ? 30 : 45), taken.size() + " " + taken);
			assertFalse(lan && taken.contains("[main] SaveGameButton"));
		}
		finally {
			this.fingers.close();
		}
	}

	@Test
	void everyPageLeadsWhereItSaysAndBack() throws IOException {
		everyWay(false, new int[] { 1920, 1080 }, 100, 1);
		everyWay(false, new int[] { 2400, 1080 }, 150, 2);
		everyWay(false, new int[] { 2048, 1536 }, 80, 3);
		everyWay(true, new int[] { 2400, 1080 }, 100, 4);
	}

	/** Whatever is typed: the game can be saved only under a name that the list shows again. */
	@Test
	void aNameThatNoFileCanHaveIsNotTaken() throws IOException {
		this.fingers = GameFingers.ofAWholeGame(new int[] { 1920, 1080 }, 100, HudStage.Data.WIDE, 4, this.saves, () -> {
		});
		try {
			key(Input.Keys.F10);
			this.fingers.windows.press("SaveGameButton");
			final EditBoxFrame box = (EditBoxFrame) this.fingers.windows.hud.stage.root.getFrameByName("SaveGameFileEditBox", 0);
			final GlueButtonFrame save = (GlueButtonFrame) this.fingers.windows.hud.stage.root.getFrameByName("SaveGameSaveButton", 0);
			for (final String typed : new String[] { "", "   ", ".", "...", " . . " }) {
				box.setText(typed, this.fingers.windows.hud.stage.root, this.fingers.windows.hud.stage.viewport);
				TestObjects.call(TestObjects.get(this.fingers.ui.gameMenu, "savedGames"), "updateButtons", new Class<?>[0]);
				box.keyDown(Input.Keys.ENTER);
				assertEquals("[save]", page(), "Enter on \"" + typed + "\"");
				assertFalse(save.isEnabled(), "\"" + typed + "\"");
			}
			for (final String typed : new String[] { " .a", "1.", "?", "a/b" }) {
				box.setText(typed, this.fingers.windows.hud.stage.root, this.fingers.windows.hud.stage.viewport);
				TestObjects.call(TestObjects.get(this.fingers.ui.gameMenu, "savedGames"), "updateButtons", new Class<?>[0]);
				assertTrue(save.isEnabled(), typed);
			}
		}
		finally {
			this.fingers.close();
		}
	}
}

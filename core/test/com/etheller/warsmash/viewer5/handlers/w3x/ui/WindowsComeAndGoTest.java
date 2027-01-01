package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.lan.ui.LanOverlay;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanData.LagEntry;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/** The windows of a game come up, go away and meet each other, by finger and by key, and the game goes on after them. */
class WindowsComeAndGoTest {
	private static final int[][] SHAPES = { { 2208, 1840 }, { 2400, 1080 } };

	private static final int SEEDS = 300;
	/** What ends the game, and the buttons of a unit, which these games have none of. */
	private static final String NOT_PRESSED = "Smash(Command|Inventory)Button.*|QuitButton|RestartButton|ConfirmQuitQuitButton|LeaveButton";

	@TempDir
	Path saves;

	/** What the player of the LAN game chose in the waiting window. */
	private final List<Integer> votes = new ArrayList<>();
	private LanPlay play;

	@AfterEach
	void noKeyboard() {
		OnscreenKeyboard.setTextFieldFocused(false);
	}

	private GameFingers fingers(final int[] screen, final HudStage.Data data) throws IOException {
		return fingers(screen, data, () -> {
		});
	}

	private GameFingers fingers(final int[] screen, final HudStage.Data data, final Runnable leave) throws IOException {
		final GameFingers fingers = GameFingers.ofAWholeGame(screen, 100, data, 4, this.saves, leave);
		final CQuest quest = fingers.windows.hud.stage.simulation.getQuestLog().createQuest();
		quest.setTitle("Hold the pass");
		quest.setDescription("Hold it");
		quest.setDiscovered(true);
		quest.setEnabled(true);
		fingers.ui.messages.clearTextMessages();
		final List<List<RenderUnit>> groups = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			groups.add(new ArrayList<>());
		}
		TestObjects.set(fingers.ui, "controlGroups", groups);
		TestObjects.set(fingers.windows.hud.stage.simulation.getGameplayConstants(), "upkeepUsage", new int[] { 100 });
		TestObjects.set(fingers.windows.hud.stage.simulation.getGameplayConstants(), "upkeepGoldTax", new float[] { 0 });
		TestObjects.set(fingers.windows.hud.stage.simulation.getGameplayConstants(), "upkeepLumberTax", new float[] { 0 });
		return fingers;
	}

	/** The game is one over a local network from here on. */
	private void lan(final GameFingers fingers) {
		final LanGameSetup setup = new LanGameSetup();
		for (int i = 0; i < 2; i++) {
			final SlotInfo slot = new SlotInfo();
			slot.index = i;
			slot.kind = LanProtocol.SLOT_HUMAN;
			slot.team = i;
			slot.color = i;
			setup.slots.add(slot);
			final ParticipantInfo player = new ParticipantInfo();
			player.id = i + 1;
			player.name = "Player " + (i + 1);
			player.slot = i;
			setup.participants.add(player);
		}
		this.play = new LanPlay(setup, 1, new LanTimings(), this.votes::add, () -> 0L);
		final LockstepTurnManager turns = TestObjects.allocate(LockstepTurnManager.class);
		TestObjects.set(turns, "play", this.play);
		TestObjects.set(fingers.windows.hud.stage.viewer, "gameTurnManager", turns);
		fingers.ui.createLanOverlay(this.play);
	}

	private LanOverlay overlay(final GameFingers fingers) {
		return (LanOverlay) TestObjects.get(fingers.ui, "lanOverlay");
	}

	private void playerDrops(final GameFingers fingers) {
		this.play.onLag(Arrays.asList(new LagEntry(2, LanProtocol.LAG_BACKGROUND, 70000)));
		overlay(fingers).update(0);
	}

	private static SimpleFrame waitingWindow(final LanOverlay overlay) {
		return (SimpleFrame) TestObjects.get(overlay, "frame");
	}

	/** Taps all over what an open window covers of a dialog, and says whether one was taken by the dialog. */
	private static boolean pressesUnder(final GameFingers fingers, final SimpleFrame dialog) {
		final Rectangle place = fingers.windows.place(dialog);
		boolean covered = false;
		for (int across = 0; across < 6; across++) {
			for (int up = 0; up < 24; up++) {
				final float[] point = fingers.point(place, (across + 0.5f) / 6, (up + 0.5f) / 24);
				final Vector2 at = fingers.windows.hud.stage.viewport.unproject(new Vector2(point[0], point[1]));
				if (fingers.ui.windowAt(at.x, at.y) <= fingers.windows.hud.stage.root.getChildFrames().indexOf(dialog)) {
					continue;
				}
				covered = true;
				fingers.answers.clear();
				fingers.down(0, point);
				fingers.up(0, point);
				fingers.pass(400);
				if (fingers.answers.contains("ScriptDialogButton")) {
					return true;
				}
			}
		}
		if (!covered) {
			throw new AssertionError("nothing is covered");
		}
		return false;
	}

	private static boolean paused(final GameFingers fingers) {
		return fingers.windows.hud.stage.viewer.isGamePaused(War3MapViewer.PauseSource.MENU);
	}

	private static void key(final GameFingers fingers, final int key) {
		fingers.ui.keyDown(key);
		fingers.ui.keyUp(key);
	}

	private static void tap(final GameFingers fingers, final UIFrame window, final String button) {
		for (final GameWindows.Control control : fingers.windows.controls(window)) {
			if (button.equals(control.name)) {
				final float[] at = fingers.middle(control.at);
				fingers.down(0, at);
				fingers.up(0, at);
				fingers.pass(600);
				return;
			}
		}
		throw new AssertionError(button);
	}

	private static List<String> open(final GameFingers fingers) {
		final List<String> open = new ArrayList<>();
		final MeleeUI ui = fingers.ui;
		if (ui.smashEscMenu.isVisible()) {
			open.add("menu");
		}
		if (ui.questDialog.isVisible()) {
			open.add("quest log");
		}
		if (ui.allianceDialog.isVisible()) {
			open.add("allies");
		}
		if (ui.chat.isDialogVisible()) {
			open.add("chat window");
		}
		if (ui.chat.isEntryOpen()) {
			open.add("chat line");
		}
		if (ui.messageLog.isVisible()) {
			open.add("message log");
		}
		return open;
	}

	private static Map<String, Consumer<GameFingers>> windows() {
		final Map<String, Consumer<GameFingers>> all = new LinkedHashMap<>();
		all.put("menu", fingers -> fingers.windows.openMenu());
		all.put("quest log", fingers -> fingers.ui.questDialog.setVisible(true));
		all.put("allies", fingers -> fingers.ui.allianceDialog.setVisible(true));
		all.put("chat window", fingers -> fingers.ui.chat.showDialog());
		all.put("message log", fingers -> fingers.ui.messageLog.setVisible(true));
		return all;
	}

	private interface Check {
		void on(GameFingers fingers, String at) throws IOException;
	}

	private void everywhere(final Check check) throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SHAPES) {
				try (GameFingers fingers = fingers(screen, data)) {
					check.on(fingers, " at " + screen[0] + "x" + screen[1] + ", " + data);
				}
			}
		}
	}

	/** In a cinematic or whenever a map holds the player's hands, what it has open can still be pressed. */
	@Test
	void theMenuAnswersWhileAMapHasTheControl() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final boolean before : new boolean[] { true, false }) {
			everywhere((fingers, at) -> {
				if (before) {
					fingers.windows.openMenu();
				}
				fingers.ui.cinematics.enableUserControl(false);
				if (!before) {
					key(fingers, Input.Keys.F10);
				}
				tap(fingers, fingers.ui.smashEscMenu, "ReturnButton");
				if (!open(fingers).isEmpty() || paused(fingers)) {
					faults.add("the menu opened " + (before ? "before" : "in") + " a scene stays" + at);
				}
			});
		}
		none(faults);
	}

	/** The mouse of a player whose control a map has taken away is seen over the menu, and gone again after it. */
	@Test
	void thePointerIsSeenOverAWindowInAScene() throws IOException {
		try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.WIDE)) {
			TestObjects.set(fingers.ui, "showing", true);
			fingers.mouse(new float[] { 300, 300 }, 0);
			fingers.ui.cinematics.enableUserControl(false);
			assertFalse(pointerShown(fingers));
			key(fingers, Input.Keys.F10);
			assertTrue(pointerShown(fingers));
			key(fingers, Input.Keys.F10);
			assertFalse(pointerShown(fingers));
			key(fingers, Input.Keys.F10);
			fingers.ui.cinematics.enableUserControl(true);
			key(fingers, Input.Keys.F10);
			assertTrue(pointerShown(fingers));
		}
	}

	private static boolean pointerShown(final GameFingers fingers) {
		TestObjects.call(fingers.ui, "showPointerOverWindow", new Class<?>[0]);
		return fingers.ui.cursorFrame.isVisible();
	}

	@Test
	void theWaitingWindowAnswersWhileAMapHasTheControl() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((fingers, at) -> {
			lan(fingers);
			fingers.ui.cinematics.enableUserControl(false);
			playerDrops(fingers);
			this.votes.clear();
			tap(fingers, waitingWindow(overlay(fingers)), "ScriptDialogButton");
			if (this.votes.size() != 1) {
				faults.add("the waiting window took " + this.votes + at);
			}
		});
		none(faults);
	}

	/** The menu lies over the waiting window, so what is seen there is what takes the press. */
	@Test
	void aPressOnTheMenuIsNotTheWaitingWindows() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final boolean before : new boolean[] { true, false }) {
			everywhere((fingers, at) -> {
				lan(fingers);
				if (before) {
					fingers.windows.openMenu();
				}
				playerDrops(fingers);
				if (!before) {
					fingers.windows.openMenu();
				}
				if (pressesUnder(fingers, waitingWindow(overlay(fingers)))) {
					faults.add("the waiting window takes a press on the menu" + at);
				}
			});
		}
		none(faults);
	}

	/** What a window covers takes no press through the places of the window that take none themselves. */
	@Test
	void aPressOnAWindowIsNotThatOfADialogUnderIt() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final Map.Entry<String, Consumer<GameFingers>> window : windows().entrySet()) {
			everywhere((fingers, at) -> {
				window.getValue().accept(fingers);
				final CScriptDialog dialog = fingers.windows.scriptDialog();
				if (pressesUnder(fingers, dialog.getScriptDialogFrame())) {
					faults.add("the dialog takes a press on the " + window.getKey() + at);
				}
			});
		}
		none(faults);
	}

	/** Escape and Back close the window that is open, and nothing else is done by them. */
	@Test
	void escapeAndBackCloseTheWindow() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final Map.Entry<String, Consumer<GameFingers>> window : windows().entrySet()) {
			for (final int key : new int[] { Input.Keys.ESCAPE, Input.Keys.BACK }) {
				everywhere((fingers, at) -> {
					window.getValue().accept(fingers);
					if (!open(fingers).contains(window.getKey())) {
						throw new AssertionError(window.getKey() + " does not open");
					}
					fingers.answered();
					key(fingers, key);
					final List<String> left = open(fingers);
					left.addAll(fingers.answered());
					if (!left.isEmpty() || paused(fingers)) {
						faults.add(Input.Keys.toString(key) + " on the " + window.getKey() + " leaves " + left + at);
					}
				});
			}
		}
		none(faults);
	}

	/** The Enter key of the number pad answers a window as the other one does. */
	@Test
	void bothEnterKeysAnswerAWindow() throws IOException {
		final List<List<String>> after = new ArrayList<>();
		for (final int enter : new int[] { Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER }) {
			try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.WIDE)) {
				fingers.ui.messageLog.setVisible(true);
				key(fingers, enter);
				assertEquals(new ArrayList<>(), open(fingers));
				fingers.windows.openMenu();
				fingers.windows.press("SaveGameButton");
				final Set<String> asked = names(fingers.windows.menuControls());
				key(fingers, enter);
				final List<String> now = open(fingers);
				now.addAll(names(fingers.windows.menuControls()));
				assertFalse(now.containsAll(asked) && (now.size() == (asked.size() + 1)), now.toString());
				after.add(now);
			}
		}
		assertEquals(after.get(0), after.get(1));
	}

	/** A window opened by its key is still there when the app comes back, and the same key closes it. */
	@Test
	void theKeyOfAWindowClosesItAfterTheAppWasAway() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final boolean lan : new boolean[] { false, true }) {
			for (final int key : new int[] { Input.Keys.F9, Input.Keys.F10, Input.Keys.F11, Input.Keys.F12, Input.Keys.ENTER }) {
				everywhere((fingers, at) -> {
					if (lan) {
						lan(fingers);
					}
					key(fingers, key);
					frame(fingers);
					final List<String> opened = open(fingers);
					fingers.ui.releaseKeys();
					fingers.ui.screenWasAway(60000);
					frame(fingers);
					final List<String> back = open(fingers);
					if ((opened.size() != 1) || !back.equals(opened)) {
						faults.add(Input.Keys.toString(key) + (lan ? " in a network game" : "") + " opens " + opened + ", " + back + at);
					}
					key(fingers, key == Input.Keys.ENTER ? Input.Keys.BACK : key);
					frame(fingers);
					if (!open(fingers).isEmpty() || paused(fingers)) {
						faults.add(Input.Keys.toString(key) + (lan ? " in a network game" : "") + " leaves " + open(fingers) + at);
					}
				});
			}
		}
		none(faults);
	}

	private static final String[] KEYS = { "Back", "Escape", "F10", "F9", "F11", "F12", "Enter", "S", "L", "O", "E" };

	/** What the interface does of itself in a frame. */
	private void frame(final GameFingers fingers) {
		if (overlay(fingers) != null) {
			overlay(fingers).update(0);
		}
		TestObjects.call(fingers.ui, "followDialogScale", new Class<?>[0]);
		fingers.ui.menus.updateAlliesButton();
		fingers.pass(16);
	}

	/** With a mouse too, a map's dialogs, the app away and the end of the game: nothing stays that should not. */
	@Test
	void theGameGoesOnAfterDialogsAndMouseAndAway() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			final Random random = new Random(7000 + seed);
			final boolean lan = random.nextBoolean();
			final List<String> done = new ArrayList<>();
			final int[] left = new int[1];
			try (GameFingers fingers = fingers(SHAPES[random.nextInt(2)], HudStage.Data.values()[random.nextInt(3)],
					() -> left[0]++)) {
				if (lan) {
					lan(fingers);
				}
				TestObjects.set(fingers.ui, "exitGameRunnable", (Runnable) () -> left[0]++);
				final CScriptDialog dialog = fingers.windows.scriptDialog();
				for (int i = 0; (i < 50) && (left[0] == 0); i++) {
					switch (random.nextInt(7)) {
					case 0:
						final boolean dialogShown = random.nextBoolean();
						fingers.ui.displayScriptDialog(dialog, dialogShown);
						done.add("dialog " + dialogShown);
						break;
					case 1:
						fingers.ui.releaseKeys();
						fingers.ui.screenWasAway(60000);
						done.add("away");
						break;
					case 2:
					case 3: {
						final List<GameWindows.Control> controls = fingers.windows.controls(fingers.windows.hud.stage.root);
						if (!controls.isEmpty()) {
							final GameWindows.Control control = controls.get(random.nextInt(controls.size()));
							if (!String.valueOf(control.name).matches(NOT_PRESSED)) {
								final float[] at = fingers.middle(control.at);
								fingers.mouse(at, 0);
								fingers.mouse(at, 1);
								fingers.mouse(at, 0);
								done.add("mouse " + control.name);
							}
						}
						break;
					}
					default:
						done.add(step(fingers, random, lan));
					}
					if (left[0] != 0) {
						break;
					}
					frame(fingers);
					final String now = fault(fingers, lan);
					if (now != null) {
						faults.add(now + " after " + done.subList(Math.max(0, done.size() - 8), done.size()) + ", seed " + seed);
						break;
					}
				}
				if (left[0] != 0) {
					continue;
				}
				if (lan) {
					this.play.onLagEnd();
				}
				if (random.nextInt(3) == 0) {
					fingers.ui.endGame(true);
					frame(fingers);
					if (!open(fingers).isEmpty()) {
						faults.add("the end leaves " + open(fingers) + " after " + done + ", seed " + seed);
					}
					key(fingers, Input.Keys.BACK);
					if (left[0] != 1) {
						faults.add("the end is left " + left[0] + " times after " + done + ", seed " + seed);
					}
					continue;
				}
				fingers.ui.displayScriptDialog(dialog, false);
				fingers.ui.cinematics.enableUserControl(true);
				fingers.ui.cinematics.showInterface(true, 0);
				for (int i = 0; (i < 8) && !open(fingers).isEmpty(); i++) {
					key(fingers, Input.Keys.BACK);
					frame(fingers);
				}
				fingers.pass(1000);
				if (!open(fingers).isEmpty() || paused(fingers) || !fingers.atRest()) {
					faults.add("Back leaves " + open(fingers) + ", paused " + paused(fingers) + " after " + done + ", seed " + seed);
				}
				fingers.answered();
				key(fingers, Input.Keys.F10);
				if (!open(fingers).equals(Arrays.asList("menu"))) {
					faults.add("F10 opens " + open(fingers) + " after " + done + ", seed " + seed);
				}
				key(fingers, Input.Keys.F10);
				if (!open(fingers).isEmpty() || paused(fingers)) {
					faults.add("F10 leaves " + open(fingers) + " after " + done + ", seed " + seed);
				}
			}
			catch (final RuntimeException exc) {
				faults.add(exc + " after " + done.subList(Math.max(0, done.size() - 8), done.size()) + ", seed " + seed + " "
						+ Arrays.asList(exc.getStackTrace()).subList(0, 4));
			}
			finally {
				OnscreenKeyboard.setTextFieldFocused(false);
			}
		}
		none(faults);
	}

	private String step(final GameFingers fingers, final Random random, final boolean lan) {
		final MeleeUI ui = fingers.ui;
		switch (random.nextInt(11)) {
		case 0:
			final boolean control = random.nextBoolean();
			ui.cinematics.enableUserControl(control);
			return control ? "control" : "no control";
		case 1:
			if (lan) {
				if (random.nextBoolean()) {
					this.play.onLag(Arrays.asList(new LagEntry(2, LanProtocol.LAG_BACKGROUND, 70000)));
					return "a player drops";
				}
				this.play.onLagEnd();
				return "the player is back";
			}
			return "";
		case 2:
			final int[] size = SHAPES[random.nextInt(SHAPES.length)];
			final Object camera = ui.cameraManager;
			fingers.windows.hud.resize(size[0], size[1]);
			TestObjects.set(ui, "cameraManager", camera);
			return "size " + size[0];
		case 9:
			if (!ui.smashEscMenu.isVisible()) {
				ui.menus.displayLoadDialog();
			}
			return "load dialog";
		case 10:
			final boolean shown = random.nextBoolean();
			ui.cinematics.showInterface(shown, 0);
			return shown ? "scene over" : "scene";
		case 3:
		case 4:
		case 5:
			final String key = KEYS[random.nextInt(KEYS.length)];
			key(fingers, Input.Keys.valueOf(key));
			return key;
		default:
			final List<GameWindows.Control> controls = new ArrayList<>(
					fingers.windows.controls(fingers.windows.hud.stage.root));
			if (controls.isEmpty()) {
				return "";
			}
			final GameWindows.Control control1 = controls.get(random.nextInt(controls.size()));
			if (String.valueOf(control1.name).matches(NOT_PRESSED)) {
				return "";
			}
			final float[] at = fingers.middle(control1.at);
			fingers.down(0, at);
			fingers.up(0, at);
			if (random.nextBoolean()) {
				fingers.down(0, at);
				fingers.up(0, at);
				return "twice " + control1.name;
			}
			return control1.name;
		}
	}

	/** Whatever a player and the game do with the windows, the game is paused by the open menu alone and Back leads out. */
	@Test
	void theGameGoesOnAfterAnyWindows() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (int seed = 0; seed < 120; seed++) {
			final Random random = new Random(seed);
			final boolean lan = (seed % 2) == 1;
			final List<String> done = new ArrayList<>();
			try (GameFingers fingers = fingers(SHAPES[seed % SHAPES.length], HudStage.Data.values()[seed % 3])) {
				if (lan) {
					lan(fingers);
				}
				final boolean[] left = new boolean[1];
				TestObjects.set(fingers.ui, "exitGameRunnable", (Runnable) () -> left[0] = true);
				for (int i = 0; i < 60; i++) {
					done.add(step(fingers, random, lan));
					if (left[0]) {
						// the second of two quick taps may be on the button that ends the mission
						break;
					}
					frame(fingers);
					final String now = fault(fingers, lan);
					if (now != null) {
						faults.add(now + " after " + done.subList(Math.max(0, done.size() - 8), done.size()) + ", seed " + seed);
						break;
					}
				}
				if (left[0]) {
					continue;
				}
				if (lan) {
					this.play.onLagEnd();
				}
				fingers.ui.cinematics.enableUserControl(true);
				fingers.ui.cinematics.showInterface(true, 0);
				for (int i = 0; (i < 8) && !open(fingers).isEmpty(); i++) {
					key(fingers, Input.Keys.BACK);
					frame(fingers);
				}
				fingers.pass(1000);
				if (!open(fingers).isEmpty() || paused(fingers) || !fingers.atRest()) {
					faults.add("Back leaves " + open(fingers) + ", paused " + paused(fingers) + " after " + done + ", seed " + seed);
				}
			}
			catch (final RuntimeException exc) {
				faults.add(exc + " after " + done.subList(Math.max(0, done.size() - 8), done.size()) + ", seed " + seed + " "
						+ Arrays.asList(exc.getStackTrace()).subList(0, 4));
			}
		}
		none(faults);
	}

	private static String fault(final GameFingers fingers, final boolean lan) {
		final boolean menu = fingers.ui.smashEscMenu.isVisible();
		if (paused(fingers) != (menu && !lan)) {
			return "paused " + paused(fingers) + " with menu " + menu;
		}
		int pages = 0;
		for (final String page : new String[] { "MainPanel", "EndGamePanel", "ConfirmQuitPanel", "HelpPanel", "TipsPanel",
				"EscMenuSaveGamePanel", "EscMenuOptionsPanel" }) {
			final UIFrame panel = fingers.windows.hud.stage.root.getFrameByName(page, 0);
			pages += (panel != null) && panel.isVisible() ? 1 : 0;
		}
		return pages > (menu ? 1 : 0) ? pages + " pages with menu " + menu : null;
	}

	/** The menu closed by F10 from one of the pages of End Game comes back with its first page alone. */
	@Test
	void theMenuOpensOnItsFirstPage() throws IOException {
		for (final String[] way : new String[][] { { "EndGameButton" }, { "EndGameButton", "ExitButton" } }) {
			try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.WIDE)) {
				fingers.windows.openMenu();
				final Set<String> first = names(fingers.windows.menuControls());
				for (final String button : way) {
					fingers.windows.press(button);
				}
				key(fingers, Input.Keys.F10);
				assertEquals(new ArrayList<>(), open(fingers));
				key(fingers, Input.Keys.F10);
				assertEquals(first, names(fingers.windows.menuControls()));
			}
		}
	}

	private static Set<String> names(final List<GameWindows.Control> controls) {
		final Set<String> names = new TreeSet<>();
		for (final GameWindows.Control control : controls) {
			names.add(control.name);
		}
		return names;
	}

	/** One window over another: Escape closes the one that is seen first, down to the last. */
	@Test
	void escapeClosesTheUppermostWindowFirst() throws IOException {
		try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.WIDE)) {
			for (final Map.Entry<String, Consumer<GameFingers>> window : windows().entrySet()) {
				if (!window.getKey().equals("menu")) {
					window.getValue().accept(fingers);
				}
			}
			for (final String next : new String[] { "message log", "chat window", "quest log", "allies" }) {
				final List<String> before = open(fingers);
				key(fingers, Input.Keys.ESCAPE);
				before.remove(next);
				assertEquals(before, open(fingers));
			}
		}
	}
}

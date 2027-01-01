package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.outside;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.input.touch.CapturedMouse;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.ArenaOptions;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.LetterWidths;
import com.etheller.warsmash.testing.OwnWords;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.DebugPaths;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.StatDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHeroStatistic;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;

/**
 * The engine's own words in the windows of a game have the room they need in every language: no text is wider or higher
 * than its place, none lies over another or over a control, and no tool tip leaves the screen. The letters are about as
 * wide as the game's; how the game's own words fit its own frames is not looked at.
 */
class WordsRoomTest {
	private static final int[][] SCREENS = { { 1280, 720 }, { 1600, 720 }, { 1920, 1080 }, { 2340, 1080 },
			{ 2560, 1600 } };

	@TempDir
	Path saves;
	private TouchHudLayoutStore storeBefore;
	private boolean debuggingBefore;
	private final Map<String, Set<String>> faults = new TreeMap<>();
	private String language;
	private String at;

	private static Field debugging() throws ReflectiveOperationException {
		final Field available = DebugPaths.class.getDeclaredField("available");
		available.setAccessible(true);
		return available;
	}

	@BeforeEach
	void allRows() throws ReflectiveOperationException {
		this.storeBefore = TouchHudLayoutStore.Holder.get();
		TouchHudLayoutStore.Holder.install(InterfaceStage.nothing(TouchHudLayoutStore.class));
		this.debuggingBefore = DebugPaths.isAvailable();
		DebugPaths.makeAvailable();
		CapturedMouse.setActive(true);
		LauncherText.useLanguages(OwnWords::of);
	}

	@AfterEach
	void restore() throws ReflectiveOperationException {
		LauncherText.useLanguages(null);
		GameLanguage.useInGame(new DataTable(StringBundle.EMPTY));
		CapturedMouse.setActive(false);
		TouchHudLayoutStore.Holder.install(this.storeBefore);
		debugging().setBoolean(null, this.debuggingBefore);
	}

	private interface Look {
		void at(GameWindows windows) throws IOException;
	}

	private void everywhere(final boolean arena, final String moreFrames, final Look look) throws IOException {
		assertEquals(12, LauncherLanguage.codes().length);
		for (final String code : LauncherLanguage.codes()) {
			this.language = code;
			final DataTable ini = new DataTable(StringBundle.EMPTY);
			final Element section = new Element(GameLanguage.SECTION, ini);
			section.setField(GameLanguage.KEY_LOCALE, code);
			ini.put(GameLanguage.SECTION, section);
			GameLanguage.useInGame(ini);
			for (final int[] screen : SCREENS) {
				for (final int size : new int[] { 100, 150 }) {
					this.at = screen[0] + "x" + screen[1] + " " + size + " %";
					try (GameWindows windows = new GameWindows(new HudStage(screen[0], screen[1], size,
							HudStage.Data.WIDE, arena, 3, WindowFrames.all(0.432f) + moreFrames), 12, this.saves)) {
						final GameUI root = windows.hud.stage.root;
						GameUI.readTOCFile(new FolderDataSource(new File("../resources").toPath()), root.getTemplates(),
								"UI\\FrameDef\\SmashFrameDef.toc");
						windows.hud.stage.useLettersOfManyWidths();
						Gdx.gl = roomyGraphics();
						look.at(windows);
					}
				}
			}
		}
		final StringBuilder told = new StringBuilder();
		this.faults.forEach((fault, where) -> told.append(fault).append(": ").append(where).append('\n'));
		assertEquals("", told.toString());
	}

	/** A graphics card with room for every switch of the video page. */
	private static GL20 roomyGraphics() {
		return (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[] { GL20.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("glGetIntegerv")) {
						((IntBuffer) arguments[1]).put(0, 64);
					}
					return method.getReturnType() == int.class ? (Object) 0
							: method.getReturnType() == boolean.class ? (Object) false : null;
				});
	}

	private void fault(final String what) {
		this.faults.computeIfAbsent(this.language + " " + what, key -> new java.util.TreeSet<>()).add(this.at);
	}

	/** @param paper what the texts have to stay on */
	private void look(final GameWindows windows, final UIFrame window, final Rectangle paper, final String page) {
		for (final String fault : WrittenTexts.faults(windows, window, paper, false)) {
			fault(page + " " + fault);
		}
	}

	private void menu(final GameWindows windows, final String page) {
		final Rectangle panel = windows.place("OptionsPanel");
		if (outside(windows.hud.screen(), panel) > WrittenTexts.SLACK) {
			fault(page + " leaves the screen");
		}
		for (final GameWindows.Control control : windows.menuControls()) {
			if (outside(panel, control.at) > WrittenTexts.SLACK) {
				fault(page + " " + control.name + " leaves the page");
			}
		}
		look(windows, windows.hud.stage.ui.smashEscMenu, panel, page);
		tips(windows, page);
	}

	/** The tool tip of everything that has one and is shown, with the pointer at both its ends. */
	private void tips(final GameWindows windows, final String page) {
		final MeleeUI ui = windows.hud.stage.ui;
		@SuppressWarnings("unchecked")
		final Map<UIFrame, String> tips = (Map<UIFrame, String>) TestObjects.get(ui.tooltips, "menuTips");
		assertTrue(tips.size() > 10, "only " + tips.size() + " tool tips");
		for (final Map.Entry<UIFrame, String> tip : tips.entrySet()) {
			if (!tip.getKey().isVisibleOnScreen()) {
				continue;
			}
			final Rectangle over = ((AbstractRenderableFrame) tip.getKey()).getRenderBounds();
			for (final float x : new float[] { over.x, over.x + over.width }) {
				ui.tooltips.setPointer(x);
				ui.tooltips.loadFrameTooltip(tip.getKey());
				tipOnScreen(windows, page, tip.getValue());
			}
		}
		ui.tooltipFrame.setVisible(false);
	}

	private void tipOnScreen(final GameWindows windows, final String page, final String tip) {
		final Rectangle box = windows.place(windows.hud.stage.ui.tooltipFrame);
		if (outside(windows.hud.screen(), box) > WrittenTexts.SLACK) {
			fault(page + " tool tip \"" + tip + "\" leaves the screen");
		}
		final Object text = TestObjects.get(windows.hud.stage.ui.tooltips, "tooltipText");
		if (outside(box, windows.place((UIFrame) TestObjects.get(text, "internalFramesContainer"))) > WrittenTexts.SLACK) {
			fault(page + " tool tip \"" + tip + "\" leaves its box");
		}
	}

	private void openOptions(final GameWindows windows) {
		GameOptions.get().noteStartedReforged(true);
		windows.menu();
		windows.openMenu();
		windows.press("OptionsButton");
	}

	@Test
	void theGameplayPage() throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			everywhere(arena, "", windows -> {
				openOptions(windows);
				windows.press("GameplayButton");
				final GameUI root = windows.hud.stage.root;
				final StringFrame colors = (StringFrame) ((GlueTextButtonFrame) root
						.getFrameByName("SmashHeroColorsButton", 0)).getButtonText();
				final String first = colors.getText();
				menu(windows, "gameplay");
				windows.press("SmashHeroColorsButton");
				assertTrue(!first.equals(colors.getText()));
				for (final TouchLayout layout : TouchLayout.values()) {
					TouchInputRouter.installedRouter().setTouchLayout(layout);
					final Object options = TestObjects.get(windows.hud.stage.ui.gameMenu, "options");
					final Object button = TestObjects.get(options, "schemeButton");
					TestObjects.call(options, "showTouchScheme", new Class<?>[] { GlueTextButtonFrame.class }, button);
					menu(windows, "gameplay");
				}
				// the main menu's page has one more button of the same size
				final String folder = root.smashString("SMASH_CUSTOM_CONTENT_FOLDER", "Custom Content Folder...");
				final Rectangle button = windows.place("SmashHeroColorsButton");
				if (LetterWidths.of(folder, 0.011f) > (button.width - (2 * WrittenTexts.RIM))) {
					fault("gameplay \"" + folder + "\" is wider than its button");
				}
			});
		}
	}

	@Test
	void theVideoPage() throws IOException {
		everywhere(false, "", windows -> {
			openOptions(windows);
			windows.press("VideoButton");
			for (final String name : new String[] { "SmashWaterDetail", "SmashAmbientOcclusion", "SmashReforgedParticles",
					"SmashEdgeSmoothing" }) {
				assertTrue(windows.hud.stage.root.getFrameByName(name, 0).isVisible(), name);
			}
			menu(windows, "video");
			final Object options = TestObjects.get(windows.hud.stage.ui.gameMenu, "options");
			for (final Object one : (List<?>) TestObjects.get(options, "popups")) {
				final PopupMenuFrame popup = (PopupMenuFrame) one;
				final MenuFrame list = (MenuFrame) popup.getPopupMenuFrame();
				for (int i = 0; i < list.getMenuItemCount(); i++) {
					popup.onClickItem(0, i);
					list.setVisible(false);
					menu(windows, "video");
				}
				list.setVisible(true);
				list.positionBounds(windows.hud.stage.root, windows.hud.stage.viewport);
				look(windows, list, windows.place(list), "video list " + popup.getName());
				list.setVisible(false);
			}
		});
	}

	@Test
	void thePagesOfTheHeroArena() throws IOException {
		everywhere(true, "", windows -> {
			openOptions(windows);
			windows.press("GameplayButton");
			((GlueTextButtonFrame) TestObjects.get(TestObjects.get(windows.hud.stage.ui.gameMenu, "options"),
					"arenaButton")).onClick(0);
			for (final ArenaOptions page : ArenaOptions.values()) {
				menu(windows, "arena " + page);
				windows.press("SmashArenaNext");
			}
		});
	}

	@Test
	void thePageOfTheDebugging() throws IOException {
		everywhere(false, "", windows -> {
			openOptions(windows);
			menu(windows, "options");
			windows.press("SoundButton");
			menu(windows, "sound");
			windows.press("OptionsCancelButton");
			windows.press("NetworkButton");
			assertNotNull(windows.hud.stage.root.getFrameByName("SmashDebugPathsLabel", 0));
			menu(windows, "debugging");
		});
	}

	/** The button the engine adds, and why a save cannot be loaded, which has a few lines under the list. */
	@Test
	void theGameMenu() throws IOException {
		everywhere(false, "", windows -> {
			final MeleeUI ui = windows.hud.stage.ui;
			windows.menu();
			windows.openMenu();
			assertNotNull(windows.hud.stage.root.getFrameByName("MarkMomentButton", 0));
			look(windows, ui.smashEscMenu, windows.place("MainPanel"), "menu");
			windows.press("LoadGameButton");
			final Object saves = TestObjects.get(ui.gameMenu, "savedGames");
			final StringFrame reason = (StringFrame) TestObjects.get(saves, "reasonText");
			final List<String> reasons = new ArrayList<>();
			for (final MapIssue issue : MapIssue.values()) {
				if (issue.message != null) {
					reasons.add(LauncherText.inGame(issue.message));
				}
			}
			for (final SavedGame.Loadability state : SavedGame.Loadability.values()) {
				final String key = SavedGameDialog.reasonKey(state);
				if (key != null) {
					reasons.add(windows.hud.stage.root.smashString(key, key));
				}
			}
			assertTrue(reasons.size() > 4, reasons.toString());
			for (final String one : reasons) {
				TestObjects.call(saves, "showReason", new Class<?>[] { String.class }, one);
				look(windows, ui.smashEscMenu, windows.place("EscMenuSaveLoadContainer"), "load game");
			}
		});
	}

	@Test
	void theWatchersPanels() throws IOException {
		everywhere(false, WatcherPanelsTest.STATISTICS_FRAMES + WatcherPanelsTest.PRODUCTION_FRAMES, windows -> {
			WatcherPanelsTest.withoutUnitArt(windows);
			final ReplayPanel card = windows.replayCard();
			final MeleeUI ui = windows.hud.stage.ui;
			for (int kind = 1; kind <= 3; kind++) {
				final CommandCardIcon button = ((CommandCardIcon[]) TestObjects.get(WatcherPanelsTest.bar(card),
						"buttons"))[kind - 1];
				for (final boolean enhanced : new boolean[] { false, true }) {
					GameOptions.get().setEnhancedTooltips(enhanced);
					ui.tooltips.setPointer(button.getRenderBounds().x);
					ui.tooltips.loadTooltip(button);
					tipOnScreen(windows, "watcher", button.getToolTip());
				}
				ui.tooltipFrame.setVisible(false);
				WatcherPanelsTest.open(windows, card, kind, 24, 12);
				if (outside(windows.hud.screen(), WatcherPanelsTest.panel(windows, card)) > WrittenTexts.SLACK) {
					fault("panel " + kind + " leaves the screen");
				}
			}
		});
	}

	/** The words of its rows that the game data does not have stand clear of the numbers. */
	@Test
	void theStatisticsOfAHero() throws IOException {
		everywhere(false, StatDetailsPanelTest.frames(true), windows -> {
			final MeleeUI ui = windows.hud.stage.ui;
			windows.hud.setHeroes(3);
			windows.input();
			ui.statDetailsPanel.create(null);
			windows.selectHero(HudStage.FIRST_HERO);
			final StatDetailsModel model = ui.commands.frameState(false).statDetails;
			model.unit = HudStage.FIRST_HERO;
			model.listed = (1 << CHeroStatistic.count()) - 1;
			for (int i = 0; i < CHeroStatistic.count(); i++) {
				model.values[i] = 999.99f;
			}
			ui.statDetailsPanel.toggle();
			final Rectangle panel = windows.place("SimpleStatDetailsPanel");
			if (outside(windows.hud.screen(), panel) > WrittenTexts.SLACK) {
				fault("the statistics leave the screen by " + outside(windows.hud.screen(), panel));
			}
			look(windows, windows.hud.stage.root.getFrameByName("SimpleStatDetailsPanel", 0), panel, "statistics");
		});
	}
}

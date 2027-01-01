package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherBar;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/** The watcher's panels of a replay and of a network game: who sees them, their lines, what fits in one, and their place among the rest of the screen. */
class WatcherPanelsTest {
	private static final int[][] SHAPES = { { 1080, 1200 }, { 1024, 768 }, { 2208, 1840 }, { 1920, 1080 },
			{ 2400, 1080 } };
	private static final float SLACK = 0.0005f;
	private static final int STATISTICS = 1;
	private static final int PRODUCTION = 2;
	private static final int HEROES = 3;
	private static final String FONT = "FrameFont \"MasterFont\", 0.01, \"\",";
	static final String STATISTICS_FRAMES = String.join("\n", "",
			"Frame \"FRAME\" \"PlayerStatisticsPanelFrame\" { }",
			"Frame \"SIMPLEFRAME\" \"PlayerStatisticsRowFrame\" { Width 0.4, Height 0.024,",
			"  Frame \"BACKDROP\" \"PlayerColourBackdrop\" { Width 0.01, Height 0.01, }",
			"  Frame \"BACKDROP\" \"PlayerRaceBanner\" { Width 0.04, Height 0.02, }", text("PlayerNameText"),
			text("TeamNumberText"), text("GoldText"), text("LumberText"), text("SupplyText"), text("APMText"), "}", "");
	/** Room for six units beside the name. */
	static final String PRODUCTION_FRAMES = String.join("\n", "", "Frame \"FRAME\" \"ProductionPanelFrame\" { }",
			"Frame \"SIMPLEFRAME\" \"ProductionPanelRowFrame\" { Width 0.28, Height 0.03,",
			"  Frame \"BACKDROP\" \"ProductionRowPlayerColourIcon\" { Width 0.01, Height 0.01, }",
			text("ProductionPanelRowPlayerNameText"), "}",
			"Frame \"SIMPLEFRAME\" \"ProductionPanelUnitFrame\" { Width 0.03, Height 0.03,",
			"  Frame \"BACKDROP\" \"ProductionPanelUnitTexture\" { Width 0.03, Height 0.03, }",
			"  Frame \"SIMPLESTATUSBAR\" \"ProductionPanelUnitProgressBar\" { Width 0.03, Height 0.004, }",
			text("ProductionPanelUnitNumber"), "}", "");

	@TempDir
	Path saves;

	private static String text(final String name) {
		return "  Frame \"TEXT\" \"" + name + "\" { " + FONT + " }";
	}

	private GameWindows windows(final int[] screen, final int size, final HudStage.Data data, final String frames)
			throws IOException {
		final GameWindows windows = new GameWindows(
				new HudStage(screen[0], screen[1], size, data, false, 3, WindowFrames.all(0.432f) + frames), 8, this.saves);
		withoutUnitArt(windows);
		return windows;
	}

	static void withoutUnitArt(final GameWindows windows) {
		final AbilityDataUI icons = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(icons, "rawcodeToUnitUI", new HashMap<>());
		TestObjects.set(icons, "rawcodeToUpgradeUI", new HashMap<>());
		TestObjects.set(windows.hud.stage.viewer, "abilityDataUI", icons);
	}

	static void open(final GameWindows windows, final ReplayPanel card, final int kind, final int players,
			final int entries) {
		bar(card).onClick(0, kind, false);
		show(windows, card, stats(players, entries));
	}

	private static WatcherStats stats(final int players, final int entries) {
		final WatcherStats stats = new WatcherStats();
		stats.players = new WatcherStats.PlayerRow[players];
		stats.playerCount = players;
		for (int i = 0; i < players; i++) {
			final WatcherStats.PlayerRow row = new WatcherStats.PlayerRow();
			stats.players[i] = row;
			row.playerIndex = i;
			row.name = "Player " + (i + 1);
			row.color = i;
			row.team = i / 2;
			row.gold = 100 * i;
			row.actionsPerMinute = i == 0 ? -1 : i;
			row.production = new WatcherStats.ProductionEntry[entries];
			row.productionCount = entries;
			row.heroes = new WatcherStats.HeroRow[entries];
			row.heroCount = entries;
			for (int j = 0; j < entries; j++) {
				row.production[j] = new WatcherStats.ProductionEntry();
				row.production[j].typeId = j + 1;
				row.production[j].count = j + 1;
				row.production[j].progress = 0.5f;
				row.heroes[j] = new WatcherStats.HeroRow();
				row.heroes[j].typeId = j + 1;
				row.heroes[j].level = 3;
				row.heroes[j].life = 0.75f;
			}
		}
		return stats;
	}

	static WatcherBar bar(final ReplayPanel card) {
		return (WatcherBar) TestObjects.get(card, "watcherBar");
	}

	private static Object panels(final ReplayPanel card) {
		return TestObjects.get(bar(card), "panels");
	}

	/** What the panel shows when the game stands as these numbers have it. */
	static void show(final GameWindows windows, final ReplayPanel card, final WatcherStats stats) {
		TestObjects.call(panels(card), "show", new Class<?>[] { WatcherStats.class }, stats);
		TestObjects.set(panels(card), "readNow", false);
		TestObjects.set(panels(card), "sinceRead", 0f);
		windows.updateReplayCard();
	}

	private static UIFrame frame(final GameWindows windows, final String name, final int context) {
		return windows.hud.stage.root.getFrameByNameInContext(name, context);
	}

	private static String textOf(final GameWindows windows, final String name, final int context) {
		return ((StringFrame) frame(windows, name, context)).getText();
	}

	static Rectangle panel(final GameWindows windows, final ReplayPanel card) {
		final UIFrame holder = (UIFrame) TestObjects.get(panels(card), "holder");
		assertTrue(holder.isVisible());
		final Rectangle at = windows.place(holder);
		final float scale = ((AbstractRenderableFrame) holder).getRenderScale();
		// it is drawn smaller towards its top left corner
		return new Rectangle(at.x, (at.y + at.height) - (at.height * scale), at.width * scale, at.height * scale);
	}

	@Test
	void eightPlayersHaveEightLinesInTheOrderOfTheirSlots() throws IOException {
		try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
			final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
			TestObjects.set(constants, "upkeepUsage", new int[] { 50, 80 });
			TestObjects.set(windows.hud.stage.simulation, "gameplayConstants", constants);
			final ReplayPanel card = windows.replayCard();
			bar(card).onClick(0, STATISTICS, false);
			// the game's own eight players, read by the panel itself
			windows.updateReplayCard();
			for (int i = 0; i < 8; i++) {
				assertTrue(frame(windows, "PlayerStatisticsRowFrame", i).isVisible());
				assertTrue(textOf(windows, "PlayerNameText", i).contains("Player " + (i + 1)));
				if (i > 0) {
					final Rectangle above = windows.place(frame(windows, "PlayerStatisticsRowFrame", i - 1));
					final Rectangle line = windows.place(frame(windows, "PlayerStatisticsRowFrame", i));
					assertEquals(above.x, line.x, SLACK);
					assertEquals(above.y, line.y + line.height, SLACK);
				}
			}
			assertNull(frame(windows, "PlayerStatisticsRowFrame", 8));
			show(windows, card, stats(8, 0));
			for (int i = 0; i < 8; i++) {
				assertEquals(Integer.toString((i / 2) + 1), textOf(windows, "TeamNumberText", i));
				assertEquals(Integer.toString(100 * i), textOf(windows, "GoldText", i));
				assertEquals(i == 0 ? "-" : Integer.toString(i), textOf(windows, "APMText", i));
			}
			// the game went back to where fewer had come in: no line of another moment stays
			show(windows, card, stats(5, 0));
			for (int i = 0; i < 8; i++) {
				assertEquals(i < 5, frame(windows, "PlayerStatisticsRowFrame", i).isVisible());
			}
		}
	}

	@Test
	void whatDoesNotFitInALineIsCounted() throws IOException {
		try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, PRODUCTION_FRAMES)) {
			final ReplayPanel card = windows.replayCard();
			bar(card).onClick(0, PRODUCTION, false);
			show(windows, card, stats(2, 12));
			assertEquals(5, unitsShown(windows));
			assertEquals("+7", more(windows, card));
			assertEquals("", textOf(windows, "ProductionPanelUnitNumber", 0));
			assertEquals("2", textOf(windows, "ProductionPanelUnitNumber", 1));
			assertEquals(0.5f, ((SimpleStatusBarFrame) frame(windows, "ProductionPanelUnitProgressBar", 0)).getValue());
			final Rectangle line = windows.place(frame(windows, "ProductionPanelRowFrame", 0));
			final Rectangle last = windows.place(frame(windows, "ProductionPanelUnitFrame", 4));
			assertTrue((last.x + (2 * last.width)) <= (line.x + line.width + SLACK), "the count has its place in the line");
			show(windows, card, stats(2, 6));
			assertEquals(6, unitsShown(windows));
			assertEquals("", more(windows, card));
			show(windows, card, stats(2, 1));
			assertEquals(1, unitsShown(windows));
		}
	}

	private static int unitsShown(final GameWindows windows) {
		int shown = 0;
		for (int i = 0; i < 12; i++) {
			final UIFrame unit = frame(windows, "ProductionPanelUnitFrame", i);
			shown += (unit != null) && unit.isVisible() ? 1 : 0;
		}
		return shown;
	}

	private static String more(final GameWindows windows, final ReplayPanel card) {
		final Object[] open = (Object[]) TestObjects.get(panels(card), "panels");
		final Object row = ((Object[]) TestObjects.get(open[PRODUCTION - STATISTICS], "rows"))[0];
		return ((StringFrame) TestObjects.get(TestObjects.get(row, "more"), "text")).getText();
	}

	@Test
	void oldDataHasNoButtonForAPanelItLacks() throws IOException {
		final String[] frames = { "", STATISTICS_FRAMES, PRODUCTION_FRAMES, STATISTICS_FRAMES + PRODUCTION_FRAMES };
		final int[] buttons = { 0, 1, 2, 3 };
		for (int i = 0; i < frames.length; i++) {
			try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, frames[i])) {
				final ReplayPanel card = windows.replayCard();
				assertEquals(buttons[i], ((Object[]) TestObjects.get(bar(card), "buttons")).length);
			}
		}
	}

	@Test
	void oneIsOpenAtATimeAndATapOrAKeyClosesIt() throws IOException {
		try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
			final ReplayPanel card = windows.replayCard();
			final UIFrame holder = (UIFrame) TestObjects.get(panels(card), "holder");
			assertFalse(holder.isVisible());
			assertFalse(card.keyDown(Input.Keys.ESCAPE), "without a panel the key is the menu's");
			bar(card).onClick(0, STATISTICS, false);
			show(windows, card, stats(8, 2));
			bar(card).onClick(0, HEROES, false);
			show(windows, card, stats(8, 2));
			final Object[] made = (Object[]) TestObjects.get(panels(card), "panels");
			assertFalse(((UIFrame) TestObjects.get(made[0], "frame")).isVisible());
			assertTrue(((UIFrame) TestObjects.get(made[2], "frame")).isVisible());
			final Rectangle at = ((AbstractRenderableFrame) holder)
					.getRenderBounds();
			final UIFrame touched = windows.hud.stage.root.touchDown(at.x + (at.width / 2), at.y + (at.height / 2), 0);
			assertTrue(touched instanceof GlueButtonFrame, String.valueOf(touched));
			((GlueButtonFrame) touched).onClick(0);
			assertFalse(holder.isVisible());
			bar(card).onClick(0, PRODUCTION, false);
			show(windows, card, stats(8, 2));
			assertTrue(card.keyDown(Input.Keys.ESCAPE));
			assertFalse(holder.isVisible());
			bar(card).onClick(0, PRODUCTION, false);
			bar(card).onClick(0, PRODUCTION, false);
			assertFalse(card.keyDown(Input.Keys.ESCAPE));
		}
	}

	@Test
	void panelsAndButtonsCoverNothingThatIsNeeded() throws IOException {
		final Set<String> faults = new TreeSet<>();
		final Set<Boolean> arrangements = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] shape : SHAPES) {
				for (final int size : new int[] { 80, 100, 150 }) {
					try (GameWindows windows = windows(shape, size, data, STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
						final String at = " at " + shape[0] + "x" + shape[1] + ", " + size + " %, " + data;
						final ReplayPanel card = windows.replayCard();
						windows.hud.measure();
						final List<GameWindows.Control> controls = windows.replayControls();
						final List<GameWindows.Control> needed = new ArrayList<>(controls);
						final boolean phone = (boolean) TestObjects.get(card, "phone");
						arrangements.add(phone);
						for (final HudStage.Part part : windows.hud.parts()) {
							final boolean kept = part.name.equals("minimap") || part.name.startsWith("Mini")
									|| part.name.startsWith("group") || part.name.startsWith("menu button")
									|| part.name.startsWith("hero button");
							if (!kept) {
								continue;
							}
							needed.add(new GameWindows.Control(part.name, part.at));
							for (final GameWindows.Control control : controls) {
								if (!phone && control.name.startsWith("SmashWatcherButton_") && overlap(part.at, control.at)) {
									faults.add(control.name + control.at + " over " + part.name + part.at + at);
								}
							}
						}
						for (final int kind : new int[] { STATISTICS, PRODUCTION, HEROES }) {
							bar(card).onClick(0, kind, false);
							show(windows, card, stats(24, 12));
							final Rectangle panel = panel(windows, card);
							for (final GameWindows.Control control : needed) {
								if (!control.name.startsWith("group") && overlap(panel, control.at)) {
									faults.add("panel " + kind + panel + " over " + control.name + control.at + at);
								}
							}
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertEquals(2, arrangements.size(), "the phone's arrangement and the card were both looked at");
	}

	private static LanPlay lanPlay(final int role) {
		final LanGameSetup setup = new LanGameSetup();
		final ParticipantInfo me = new ParticipantInfo();
		me.id = 1;
		me.name = "Me";
		me.role = role;
		me.slot = role == LanProtocol.ROLE_PLAYER ? 0 : LanProtocol.NO_SLOT;
		setup.participants.add(me);
		return new LanPlay(setup, 1, new LanTimings(), null, () -> 0);
	}

	/** The interface of a network game, or of one that is none when there is no part in it. */
	private static MeleeUI network(final GameWindows windows, final LanPlay play) {
		final MeleeUI ui = windows.hud.stage.ui;
		if (play != null) {
			final LockstepTurnManager turns = TestObjects.allocate(LockstepTurnManager.class);
			TestObjects.set(turns, "play", play);
			TestObjects.set(windows.hud.stage.viewer, "gameTurnManager", turns);
		}
		ui.cinematicPanel = new SimpleFrame("CinematicPanel", windows.hud.stage.root);
		ui.cinematicPanel.setVisible(false);
		TestObjects.set(ui, "watcherBar", WatcherBar.overCommandCard(windows.hud.stage.root, windows.hud.stage.viewport,
				windows.hud.stage.viewer, ui.commandCard[0][0]));
		windows.hud.measure();
		return ui;
	}

	private static int buttonsSeen(final GameWindows windows, final MeleeUI ui) {
		ui.updateWatcherBar(0);
		return windows.controls(windows.hud.stage.root.getFrameByName("SmashWatcherBar", 0)).size();
	}

	@Test
	void onlyWhoWatchesANetworkGameSeesTheButtons() throws IOException {
		final String frames = STATISTICS_FRAMES + PRODUCTION_FRAMES;
		for (final int role : new int[] { LanProtocol.ROLE_REFEREE, LanProtocol.ROLE_OBSERVER }) {
			try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, frames)) {
				final MeleeUI ui = network(windows, lanPlay(role));
				assertEquals(3, buttonsSeen(windows, ui), "role " + role);
				ui.cinematicPanel.setVisible(true);
				assertEquals(0, buttonsSeen(windows, ui), "a cinematic covers them");
			}
		}
		try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, frames)) {
			final MeleeUI ui = network(windows, lanPlay(LanProtocol.ROLE_PLAYER));
			assertEquals(0, buttonsSeen(windows, ui));
			final CPlayer me = (CPlayer) TestObjects.get(ui, "localPlayer");
			TestObjects.set(me, "slotState", CPlayerSlotState.LEFT);
			TestObjects.set(me, "observer", true);
			assertEquals(0, buttonsSeen(windows, ui), "defeated, and the map not opened");
			TestObjects.set(windows.hud.stage.viewer, "observerFogOfWar", TestObjects.allocate(CPlayerFogOfWar.class));
			assertEquals(3, buttonsSeen(windows, ui), "the whole map is seen");
		}
		try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, frames)) {
			assertFalse(network(windows, null).watchesNetworkGame());
		}
	}

	@Test
	void theButtonsOfANetworkGameOpenAndCloseThePanels() throws IOException {
		try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
			final MeleeUI ui = network(windows, lanPlay(LanProtocol.ROLE_OBSERVER));
			final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
			TestObjects.set(constants, "upkeepUsage", new int[] { 50, 80 });
			TestObjects.set(windows.hud.stage.simulation, "gameplayConstants", constants);
			assertEquals(3, buttonsSeen(windows, ui));
			final WatcherBar bar = (WatcherBar) TestObjects.get(ui, "watcherBar");
			final UIFrame holder = (UIFrame) TestObjects.get(TestObjects.get(bar, "panels"), "holder");
			((CommandCardIcon[]) TestObjects.get(bar, "buttons"))[0].onClick(0);
			ui.updateWatcherBar(0);
			assertTrue(holder.isVisible());
			assertTrue(textOf(windows, "PlayerNameText", 7).contains("Player 8"));
			assertEquals(0, windows.hud.stage.simulation.getPlayerCommandLog().size());
			ui.cinematicPanel.setVisible(true);
			ui.updateWatcherBar(0);
			assertFalse(holder.isVisible());
			ui.cinematicPanel.setVisible(false);
			ui.updateWatcherBar(0);
			assertTrue(holder.isVisible());
			assertTrue(bar.keyDown(Input.Keys.ESCAPE));
			assertFalse(holder.isVisible());
			assertFalse(bar.keyDown(Input.Keys.ESCAPE), "without a panel the key is the menu's");
		}
	}

	@Test
	void theButtonsOfANetworkGameCoverNothing() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] shape : SHAPES) {
				for (final int size : new int[] { 80, 100, 150 }) {
					try (GameWindows windows = windows(shape, size, data, STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
						assertEquals(3, buttonsSeen(windows, network(windows, lanPlay(LanProtocol.ROLE_OBSERVER))));
						for (final GameWindows.Control button : windows
								.controls(windows.hud.stage.root.getFrameByName("SmashWatcherBar", 0))) {
							for (final HudStage.Part part : windows.hud.parts()) {
								if (part.touchable && overlap(part.at, button.at)) {
									faults.add(button.name + button.at + " over " + part.name + part.at + " at " + shape[0]
											+ "x" + shape[1] + ", " + size + " %, " + data);
								}
							}
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	private static boolean overlap(final Rectangle a, final Rectangle b) {
		return ((Math.min(a.x + a.width, b.x + b.width) - Math.max(a.x, b.x)) > SLACK)
				&& ((Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y)) > SLACK);
	}

	/** The interface of a replay or a watched network game with the list of heroes open. */
	private static MeleeUI listOpen(final GameWindows windows, final boolean replay) throws IOException {
		final MeleeUI ui = windows.hud.stage.ui;
		windows.input();
		TestObjects.set(ui, "unitOrderListener", windows.commandListener());
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "upkeepUsage", new int[] { 50, 80 });
		TestObjects.set(windows.hud.stage.simulation, "gameplayConstants", constants);
		final WatcherBar bar;
		if (replay) {
			final ReplayPanel card = windows.replayCard();
			ui.replayPanel = card;
			bar = bar(card);
			assertFalse(ui.isBackTaken());
			bar.onClick(0, HEROES, false);
			show(windows, card, stats(8, 2));
		}
		else {
			network(windows, lanPlay(LanProtocol.ROLE_OBSERVER));
			ui.updateWatcherBar(0);
			bar = (WatcherBar) TestObjects.get(ui, "watcherBar");
			assertFalse(ui.isBackTaken());
			bar.onClick(0, HEROES, false);
			ui.updateWatcherBar(0);
		}
		assertTrue(list(windows, ui).isVisibleOnScreen());
		return ui;
	}

	private static UIFrame list(final GameWindows windows, final MeleeUI ui) {
		final Object bar = ui.replayPanel == null ? TestObjects.get(ui, "watcherBar") : bar(ui.replayPanel);
		return (UIFrame) TestObjects.get(TestObjects.get(bar, "panels"), "holder");
	}

	@Test
	void backClosesAListThatIsSeen() throws IOException {
		for (final boolean replay : new boolean[] { true, false }) {
			try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD, STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
				final MeleeUI ui = listOpen(windows, replay);
				assertTrue(ui.isBackTaken());
				list(windows, ui).getParent().setVisible(false);
				assertFalse(ui.isBackTaken());
				list(windows, ui).getParent().setVisible(true);
				assertTrue(ui.keyDown(Input.Keys.BACK));
				assertFalse(list(windows, ui).isVisible());
				assertFalse(ui.isBackTaken());
			}
		}
	}

	@Test
	void escapeClosesTheWindowsOverAListBeforeIt() throws IOException {
		for (final boolean replay : new boolean[] { true, false }) {
			for (int i = 0; i < 3; i++) {
				try (GameWindows windows = windows(SHAPES[1], 100, HudStage.Data.OLD,
						STATISTICS_FRAMES + PRODUCTION_FRAMES)) {
					final MeleeUI ui = listOpen(windows, replay);
					final UIFrame window = i == 0 ? ui.messageLog.getFrame()
							: i == 1 ? ui.chat.getDialogFrame() : ui.allianceDialog.getFrame();
					if (i == 0) {
						ui.messageLog.setVisible(true);
					}
					else if (i == 1) {
						ui.chat.showDialog();
					}
					else {
						ui.allianceDialog.setVisible(true);
					}
					final String at = "window " + i + ", replay " + replay;
					assertTrue(window.isVisible(), at);
					assertTrue(ui.keyDown(Input.Keys.ESCAPE), at);
					assertFalse(window.isVisible(), at);
					assertTrue(list(windows, ui).isVisible(), at);
					assertTrue(ui.keyDown(Input.Keys.ESCAPE), at);
					assertFalse(list(windows, ui).isVisible(), at);
				}
			}
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.launcher.ButtonFlash;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.SkippedMoments;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedMinimapPing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestLog;

/** What the player chose last, or has still to look at, is so in the loaded game too. */
class SavedChoicesTest {
	private OldSaveWorld world;
	private CUnit hero;
	private CUnit otherHero;
	private CUnit enemy;
	private final CQuestLog quests = new CQuestLog();

	private Application application;

	@BeforeEach
	void aScreen() {
		this.application = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class },
				(proxy, method, args) -> method.getName().equals("getType") ? Application.ApplicationType.Desktop : null);
	}

	@AfterEach
	void noScreen() {
		Gdx.app = this.application;
	}

	@BeforeEach
	void unitsOnTheMap() throws IOException {
		this.world = new OldSaveWorld();
		this.hero = this.world.game.createUnit(OldSaveWorld.HERO, 0, 1500, 1024, 90);
		this.otherHero = this.world.game.createUnit(OldSaveWorld.HERO, 0, 1700, 1024, 90);
		this.enemy = this.world.game.createUnit(OldSaveWorld.HERO, 1, 1500, 1200, 90);
		this.world.step(5);
	}

	private RenderUnit shown(final CUnit unit) {
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		return render;
	}

	private MeleeUI screen() throws ReflectiveOperationException {
		final War3MapViewer viewer = TestObjects.allocate(InterfaceStage.Viewer.class);
		final Map<CUnit, RenderUnit> peers = new HashMap<>();
		for (final CUnit unit : new CUnit[] { this.hero, this.otherHero, this.enemy }) {
			peers.put(unit, shown(unit));
		}
		TestObjects.set(viewer, "simulation", this.world.game);
		TestObjects.set(viewer, "unitToRenderPeer", peers);
		final SimFrame frame = TestObjects.allocate(SimFrame.class);
		TestObjects.set(frame, "units", new UnitFrameState());
		TestObjects.set(viewer, "selected", new ArrayList<>());
		TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(viewer, "presentation", Proxy.newProxyInstance(PresentationClock.class.getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> frame));
		final Object thread = TestObjects.allocate(War3MapViewer.class.getDeclaredField("simThread").getType());
		// one that was not started: a hold of the game does not wait
		final SimThread idle = TestObjects.allocate(SimThread.class);
		TestObjects.set(thread, "free", idle);
		TestObjects.set(thread, "thread", idle);
		TestObjects.set(viewer, "simThread", thread);
		TestObjects.set(viewer, "gameData", this.world.game.getGameData());
		TestObjects.set(viewer, "fastForwardTarget", -1);

		final MeleeUI ui = MadeInterface.ui();
		TestObjects.set(ui, "war3MapViewer", viewer);
		TestObjects.set(ui, "renderThread", Thread.currentThread());
		TestObjects.set(ui, "panelSetGate", new PanelSetGate());
		TestObjects.set(ui, "unitView", new UnitFrameView(viewer));
		TestObjects.set(ui, "inventoryIcons", new CommandCardIcon[0][0]);
		TestObjects.set(ui, "selectedUnitFrames", new MultiSelectionIcon[0]);
		TestObjects.set(ui, "groups", TestObjects.allocate(MeleeUIControlGroups.class));
		TestObjects.set(ui, "arenaLock", new ArenaTargetLock());
		ui.questButtonFlashTime = ButtonFlash.OFF;
		ui.questDialog = TestObjects.allocate(MeleeQuestDialog.class);
		TestObjects.set(ui.questDialog, "questLog", this.quests);
		final MeleeUIMinimapPanel minimap = new MeleeUIMinimapPanel(ui);
		@SuppressWarnings("unchecked")
		final ArrayDeque<SpriteFrame> free = (ArrayDeque<SpriteFrame>) TestObjects.get(minimap, "freeMinimapPings");
		for (int i = 0; i < 4; i++) {
			free.add(new SpriteFrame("ping", null, null, null));
		}
		TestObjects.set(ui, "minimapPanel", minimap);
		ui.meleeUIMinimap = TestObjects.allocate(MeleeUIMinimap.class);
		TestObjects.set(ui.meleeUIMinimap, "minimapFilledArea", new Rectangle(0, 0, 100, 100));
		TestObjects.set(ui.meleeUIMinimap, "playableMapArea", new Rectangle(0, 0, 1000, 1000));
		final UiFrameSource source = new UiFrameSource(new UiFrameWriter(null, null, null, null, 0));
		source.present(new UiFrameState());
		final MeleeUICommands commands = new MeleeUICommands(ui);
		TestObjects.set(commands, "frames", source);
		TestObjects.set(ui, "commands", commands);
		final MeleeUIInfoPanel panel = TestObjects.allocate(MeleeUIInfoPanel.class);
		TestObjects.set(panel, "ui", ui);
		TestObjects.set(ui, "infoPanel", panel);
		ui.selectedUnits = new ArrayList<>(Arrays.asList(peers.get(this.hero)));
		return ui;
	}

	private MeleeUI loaded(final MeleeUI saved) throws ReflectiveOperationException {
		final SavedInterfaceState state = new SavedInterfaceState();
		saved.captureChoices(state);
		state.selectedUnitHandleIds = handles(saved.selectedUnits);
		final MeleeUI loaded = screen();
		loaded.restoreChoices(state);
		return loaded;
	}

	private static int[] handles(final List<RenderUnit> units) {
		return units.stream().mapToInt(unit -> unit.getSimulationUnit().getHandleId()).toArray();
	}

	private static ArenaTargetLock lock(final MeleeUI ui) {
		return (ArenaTargetLock) TestObjects.get(ui, "arenaLock");
	}

	@Test
	void theUnitWhoseCardIsShownLeadsTheSelection() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		ui.selectedUnits = new ArrayList<>(Arrays.asList(shown(this.hero), shown(this.otherHero)));
		ui.selectedUnit = ui.selectedUnits.get(1);
		final MeleeUI loaded = loaded(ui);
		assertEquals(Arrays.toString(handles(ui.selectedUnits)), Arrays.toString(handles(loaded.selectedUnits)));
		assertSame(this.otherHero, loaded.selectedUnit.getSimulationUnit());
	}

	@Test
	void theFirstLeadsWhenTheLeadIsGoneOrTheSaveIsOlder() throws ReflectiveOperationException {
		final SavedInterfaceState state = new SavedInterfaceState();
		state.selectedUnitHandleIds = new int[] { this.hero.getHandleId(), this.otherHero.getHandleId() };
		final MeleeUI loaded = screen();
		loaded.restoreChoices(state);
		assertSame(this.hero, loaded.selectedUnit.getSimulationUnit());
		assertFalse(ButtonFlash.isRunning(loaded.questButtonFlashTime));
		assertEquals(0, lock(loaded).target());
		assertNull(TestObjects.get(loaded, "arenaChosenHero"));
	}

	@Test
	void theHeroButtonsTheScriptReservesStayReserved() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		ui.setReservedLocalHeroButtons(1);
		assertEquals(1, loaded(ui).groups.reservedLocalHeroButtons());
	}

	@Test
	void theQuestsButtonFlashesOn() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		assertFalse(ButtonFlash.isRunning(loaded(ui).questButtonFlashTime));
		ui.questButtonFlashTime = 7.3f;
		assertTrue(ButtonFlash.isRunning(loaded(ui).questButtonFlashTime));
	}

	@Test
	void theHeroArenaKeepsItsHeroAndTarget() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		TestObjects.set(ui, "arenaChosenHero", this.otherHero);
		lock(ui).attacked(this.enemy.getHandleId(), this.enemy.getCreationSerial());
		final SavedInterfaceState state = new SavedInterfaceState();
		ui.captureChoices(state);
		// as in a loaded game, whose units have no serial of their own
		TestObjects.set(this.enemy, "creationSerial", 0);
		state.selectedUnitHandleIds = handles(ui.selectedUnits);
		final MeleeUI loaded = screen();
		loaded.restoreChoices(state);
		assertSame(this.otherHero, TestObjects.get(loaded, "arenaChosenHero"));
		assertEquals(this.enemy.getHandleId(), lock(loaded).target());
		assertEquals(this.enemy.getCreationSerial(), lock(loaded).targetSerial());
	}

	@Test
	void theQuestLogShowsTheQuestPickedLast() throws ReflectiveOperationException {
		this.quests.createQuest();
		final CQuest picked = this.quests.createQuest();
		final MeleeUI ui = screen();
		assertNull(TestObjects.get(loaded(ui).questDialog, "selected"));
		TestObjects.set(ui.questDialog, "selected", picked);
		assertSame(picked, TestObjects.get(loaded(ui).questDialog, "selected"));
		// a quest that is no more is not kept in the save
		this.quests.destroyQuest(picked);
		assertNull(TestObjects.get(loaded(ui).questDialog, "selected"));
	}

	@Test
	void thePingsOfTheMinimapRunOnForWhatIsLeftOfThem() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		ui.pingMinimap(200, 300, 30, 10, 20, 30, false);
		ui.pingMinimap(400, 500, 0, 1, 2, 3, false);
		ui.pingMinimap(600, 700, 60, 40, 50, 60, true);
		final List<?> running = (List<?>) TestObjects.get(ui.minimapPanel, "minimapPings");
		// the first has run for ten seconds
		TestObjects.set(running.get(0), "expireMillis", ((Long) TestObjects.get(running.get(0), "expireMillis")) - 10000);
		final List<SavedMinimapPing> pings = loaded(ui).minimapPanel.capturePings();
		assertEquals(2, pings.size());
		assertEquals("200.0 300.0 10 20 30", describe(pings.get(0)));
		assertEquals(20, pings.get(0).secondsLeft, 1);
		assertEquals("600.0 700.0 40 50 60", describe(pings.get(1)));
		assertEquals(60, pings.get(1).secondsLeft, 1);
	}

	private static String camps(final MeleeUI ui) {
		final CreepCamps camps = (CreepCamps) TestObjects.get(ui.minimapPanel, "creepCamps");
		final StringBuilder marks = new StringBuilder();
		for (final CreepCamps.Camp camp : camps.getCamps()) {
			marks.append((int) camp.x).append(':').append(camp.getLevels()).append(' ');
		}
		return marks.toString().trim();
	}

	@Test
	void theMinimapStillHasTheCampsClearedOutOfSight() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		TestObjects.set(ui.war3MapViewer, "miscData", new com.etheller.warsmash.units.DataTable(null));
		final List<CreepCamps.Creep> placed = new ArrayList<>();
		TestObjects.set(ui.war3MapViewer, "initialCreeps", placed);
		ui.war3MapViewer.addInitialCreep(this.hero, 100, 0, 5);
		ui.war3MapViewer.addInitialCreep(this.otherHero, 300, 0, 4);
		ui.war3MapViewer.addInitialCreep(this.enemy, 5000, 0, 9);
		final int gone = this.enemy.getHandleId();
		this.enemy.setLife(this.world.game, 0);
		// a creep that walked far away stays one of its camp
		final MeleeUI loaded = loaded(ui);
		assertEquals("100:9 5000:9", camps(loaded));
		final CreepCamps camps = (CreepCamps) TestObjects.get(loaded.minimapPanel, "creepCamps");
		camps.update(Arrays.asList(new CreepCamps.Creep(this.hero.getHandleId(), this.hero.getCreationSerial(), 9000, 0,
				5, false)), 832);
		assertEquals("100:9 5000:9", camps(loaded));
		camps.forgetEmpty(camp -> true);
		assertEquals("100:9", camps(loaded), "the dead " + gone + " is of no camp");
		assertEquals("100:9 5000:9", camps(loaded(ui)), "saved twice");
	}

	@Test
	void aPingHasTheTimeOfTheGameItRanIn() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		final SkippedMoments skips = new SkippedMoments();
		TestObjects.set(ui.war3MapViewer, "skippedMoments", skips);
		ui.minimapPanel.followSkips();
		ui.pingMinimap(200, 300, 30, 10, 20, 30, false);
		ui.screenWasAway(60000);
		assertEquals(90, ui.minimapPanel.capturePings().get(0).secondsLeft, 1, "nobody saw it behind another app");
		// a skip of ten seconds, and one past its end
		TestObjects.call(skips, "showLasting", new Class<?>[] { int.class, int.class }, 100, 300);
		assertEquals(80, ui.minimapPanel.capturePings().get(0).secondsLeft, 1);
		TestObjects.call(skips, "showLasting", new Class<?>[] { int.class, int.class }, 300, 6000);
		assertEquals(0, ui.minimapPanel.capturePings().size());
	}

	@Test
	void thePingsOfScriptsAreNotCutToTheMinimap() throws ReflectiveOperationException {
		final MeleeUI ui = screen();
		final Scene shown = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(shown, "camera", new Camera());
		shown.camera.rect.set(3, 4, 500, 600);
		shown.show = true;
		final Scene pings = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(pings, "camera", new Camera());
		TestObjects.set(ui, "uiScene", shown);
		TestObjects.set(ui.minimapPanel, "pingScene", pings);
		TestObjects.set(TestObjects.get(ui, "war3MapViewer"), "miscData",
				new com.etheller.warsmash.units.DataTable(null));
		ui.pingMinimap(200, 300, 30);
		ui.pingMinimap(200, 300, 30, 10, 20, 30, false);
		ui.pingMinimap(200, 300, 30, 10, 20, 30, true);
		((List<?>) TestObjects.get(ui.minimapPanel, "minimapPings")).clear();
		ui.meleeUIMinimap = null;
		ui.minimapPanel.updateMinimapPings(0);
		assertNull(pings.clip);
		assertTrue(pings.show);
		assertEquals(shown.camera.rect, pings.camera.rect);
	}

	private static String describe(final SavedMinimapPing ping) {
		return ping.x + " " + ping.y + " " + ping.red + " " + ping.green + " " + ping.blue;
	}
}

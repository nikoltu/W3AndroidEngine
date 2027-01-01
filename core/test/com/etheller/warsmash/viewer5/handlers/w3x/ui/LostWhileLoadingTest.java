package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxGame;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.lan.LanGameStart;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** The menu that is taken down while it loads a game takes that game down with it. */
class LostWhileLoadingTest {
	private final RecordedContext context = new RecordedContext(new NoDrawing());
	private Runnable restore;
	private Viewer viewer;
	private MenuMapStart start;

	private static final class Viewer extends War3MapViewer {
		private int disposed;

		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public void dispose() {
			this.disposed++;
		}
	}

	@BeforeEach
	void aGameLoads() throws Exception {
		this.restore = this.context.install();
		this.viewer = TestObjects.allocate(Viewer.class);
		this.start = TestObjects.allocate(MenuMapStart.class);
		final Object loading = TestObjects.allocate(Class.forName(MenuMapStart.class.getName() + "$LoadingMap"));
		TestObjects.set(loading, "viewer", this.viewer);
		TestObjects.set(this.start, "loadingMap", loading);
	}

	@AfterEach
	void restore() {
		WarsmashGdxGame.VAO = 0;
		this.restore.run();
	}

	private WarsmashGdxMapScreen screen() {
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", this.viewer);
		TestObjects.set(screen, "screenManager", TestObjects.allocate(WarsmashGdxMultiScreenGame.class));
		return screen;
	}

	@Test
	void theMapThatIsRead() {
		this.start.dispose();
		this.start.dispose();
		assertEquals(1, this.viewer.disposed);
	}

	@Test
	void theGameWhoseScreenIsSetUp() {
		TestObjects.set(this.start, "startingScreen", screen());
		this.start.dispose();
		assertEquals(1, this.viewer.disposed);
		assertEquals(Collections.emptyList(), this.context.faults);
	}

	/** A menu that loads a game, for a launcher that shows its own screen. */
	private BeginGameInformation loads(final List<String> left) {
		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		final BeginGameInformation game = new BeginGameInformation();
		game.loadingStarted = true;
		menu.beginGameInformation = game;
		TestObjects.set(menu, "loadingScreen", TestObjects.allocate(MenuLoadingScreen.class));
		TestObjects.set(this.start, "menu", menu);
		TestObjects.set(this.start, "loadingMapFilename", "Maps\\Large.w3x");
		this.start.setLeaveListener(map -> left.add(map));
		return game;
	}

	private BeginGameInformation gameOfTheMenu() {
		return ((MenuUI) TestObjects.get(this.start, "menu")).beginGameInformation;
	}

	@Test
	void theGameThePlayerGoesBackFrom() {
		final List<String> left = new ArrayList<>();
		loads(left);
		this.start.askToLeave();
		assertEquals(0, this.viewer.disposed, "in the middle of a frame");
		assertTrue(this.start.update(0.03f));
		assertEquals(1, this.viewer.disposed);
		assertEquals(Collections.singletonList("Maps\\Large.w3x"), left);
		assertNull(gameOfTheMenu());
		assertNull(this.start.loadingMap());
		assertFalse(this.start.update(0.03f));
	}

	@Test
	void theGameThePlayerGoesBackFromAsItsScreenIsSetUp() {
		final List<String> left = new ArrayList<>();
		loads(left);
		TestObjects.set(this.start, "startingScreen", screen());
		this.start.askToLeave();
		assertTrue(this.start.update(0.03f));
		assertEquals(1, this.viewer.disposed);
		assertEquals(1, left.size());
		assertEquals(Collections.emptyList(), this.context.faults);
	}

	/** Leaving would drop the player from a game the others are still starting. */
	@Test
	void notTheGameOtherPlayersStartToo() {
		final List<String> left = new ArrayList<>();
		final BeginGameInformation game = loads(left);
		game.lan = TestObjects.allocate(LanGameStart.class);
		TestObjects.set(this.start, "loadingMap", null);
		this.start.askToLeave();
		TestObjects.set(((MenuUI) TestObjects.get(this.start, "menu")), "campaigns", campaigns());
		this.start.update(0.03f);
		assertEquals(0, this.viewer.disposed);
		assertEquals(Collections.emptyList(), left);
		assertSame(game, gameOfTheMenu());
	}

	private static MenuCampaigns campaigns() {
		final MenuCampaigns campaigns = TestObjects.allocate(MenuCampaigns.class);
		TestObjects.set(campaigns, "campaignFade", TestObjects.allocate(SpriteFrame.class));
		return campaigns;
	}

	@Test
	void theGameOnTheScreenDoesNotBindTheMenusVertexArrayInTheNewContext() {
		final WarsmashGdxMapScreen screen = screen();
		final java.nio.IntBuffer names = java.nio.IntBuffer.allocate(2);
		Gdx.gl30.glGenVertexArrays(2, names);
		TestObjects.set(screen, "vaoGl", Gdx.gl30);
		TestObjects.set(screen, "previousVao", names.get(0));
		TestObjects.set(screen, "vao", names.get(1));
		final RecordedContext now = this.context.lose();
		screen.dispose();
		assertEquals(Collections.emptyList(), this.context.faults);
		assertEquals(Collections.emptyList(), now.faults);
	}

	private static MenuMapStart start(final MenuUI menu) {
		TestObjects.set(menu, "campaigns", new MenuCampaigns(menu));
		final MenuMapStart start = new MenuMapStart(menu);
		TestObjects.set(menu, "mapStart", start);
		return start;
	}

	/** Not the one the program was asked for, which an earlier game went on from. */
	@Test
	void theLevelAScriptChangedToIsTheOneStartedAgain() {
		final MenuUI lost = TestObjects.allocate(MenuUI.class);
		final MenuMapStart lostStart = start(lost);
		lostStart.setCampaign(3, true);
		lost.currentMapConfig = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
		lost.currentMapConfig.setGameDifficulty(CMapDifficulty.HARD);
		lost.beginGameInformation = new BeginGameInformation();
		assertNull(lostStart.gameToStartAgain(), "a game the program is asked for is asked for anew");
		lost.beginGameInformation.again = new GameToStartAgain("Maps\\Second.w3x");
		final GameToStartAgain again = lostStart.gameToStartAgain();
		assertEquals("Maps\\Second.w3x", again.getMap());
		final MenuUI made = TestObjects.allocate(MenuUI.class);
		final MenuMapStart madeStart = start(made);
		madeStart.takeUpCampaign(again);
		assertEquals(3, TestObjects.get(madeStart, "campaign"));
		assertEquals(true, TestObjects.get(madeStart, "reforgedCampaign"));
		assertEquals(true, TestObjects.get(madeStart, "campaignGame"));
		assertEquals(CMapDifficulty.HARD, made.currentMapConfig.getGameDifficulty());
	}

	/** The app goes away a second time before the menu made after the first is built. */
	@Test
	void theSaveOfTheGameIsStillGoneOnWithWhenTheContextGoesTwice() {
		final WarsmashGdxMenuScreen menu = new WarsmashGdxMenuScreen(null, null);
		assertNull(menu.gameToStartAgain());
		final FileHandle save = new FileHandle(CSaveStorage.CONTINUATION_SAVE);
		menu.setGameToStartAgain(GameToStartAgain.save("Maps\\Long.w3x", save));
		assertSame(save, menu.gameToStartAgain().getSavedGame());
		final MenuUI built = TestObjects.allocate(MenuUI.class);
		final MenuMapStart start = start(built);
		built.beginGameInformation = new BeginGameInformation();
		built.beginGameInformation.again = GameToStartAgain.save("Maps\\Long.w3x", save);
		assertSame(save, start.gameToStartAgain().getSavedGame());
	}

	/** Saved and loaded it would be a game of the player's own. */
	@Test
	void aReplayIsWatchedOnFromItsStep() {
		final WarsmashGdxMapScreen screen = screen();
		final ReplayPlayback playback = TestObjects.allocate(ReplayPlayback.class);
		final FileHandle replay = new FileHandle("Watched.w3g");
		TestObjects.set(playback, "file", replay);
		TestObjects.set(playback, "forced", true);
		TestObjects.set(this.viewer, "replaySession", playback);
		TestObjects.set(this.viewer, "mapFileName", "Maps\\Seen.w3x");
		this.viewer.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.viewer.simulation, "gameTurnTick", 700);
		final GameToStartAgain again = screen.goOnAfterContextLoss(new FileHandle("not-written.w3z"));
		assertNull(again.getSavedGame());
		assertSame(replay, again.replay);
		assertEquals(700, again.replayStep);
		assertTrue(again.replayForced);
		assertFalse(screen.saveAfterContextLoss(new FileHandle("not-written.w3z")));
	}
}

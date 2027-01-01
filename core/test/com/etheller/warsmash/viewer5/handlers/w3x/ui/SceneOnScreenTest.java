package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame2;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.SkippedMoments;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPanControls;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CBlendMode;

/** What a scene of a map puts on the screen lasts as long as the script waits for it, whatever the frame rate. */
class SceneOnScreenTest {
	private final MeleeUI ui = MadeInterface.ui();
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final GameUI root = TestObjects.allocate(GameUI.class);
	private final MeleeUICinematics cinematics = new MeleeUICinematics(this.ui);
	private final Face face = TestObjects.allocate(Face.class);
	private SimpleFrame scenePanel;
	private MeleeUICinematics.CinematicPortrait head;
	private MeleeUIInfoPanel.Portrait portrait;

	/** A head whose model has an animation for everything, each going on until it is ended. */
	static class Face extends SpriteFrame2 {
		private boolean playing;
		private boolean talking;

		private Face() {
			super(null, null, null, null);
		}

		@Override
		public void setModel(final MdxModel model) {
			this.playing = false;
		}

		@Override
		public boolean isSequenceEnded() {
			return !this.playing;
		}

		@Override
		public void setSequenceEnded(final boolean ended) {
			this.playing = !ended;
		}

		@Override
		public Sequence setSequence(final AnimationTokens.PrimaryTag name,
				final EnumSet<AnimationTokens.SecondaryTag> tags) {
			this.playing = true;
			this.talking = tags.contains(AnimationTokens.SecondaryTag.TALK);
			return null;
		}
	}

	@BeforeEach
	void makeScreen() {
		TestObjects.set(this.root, "renderBounds", new Rectangle(0, 0, 1600, 1200));
		TestObjects.set(this.root, "childFrames", new ArrayList<>());
		this.scenePanel = new SimpleFrame("CinematicScenePanel", this.root);
		this.head = new MeleeUICinematics.CinematicPortrait(this.face, this.scenePanel);
		final SimpleScene scene = TestObjects.allocate(SimpleScene.class);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 100, 100));
		TestObjects.set(scene, "camera", camera);
		TestObjects.set(scene, "viewer", this.viewer);
		this.portrait = new MeleeUIInfoPanel.Portrait(this.viewer, scene);
		TestObjects.set(this.viewer, "scriptDialogPause", (java.util.function.BooleanSupplier) () -> false);
		setSpeed(1, 1);
		TestObjects.set(this.viewer, "fastForwardTarget", -1);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "cinematicPortrait", this.head);
		TestObjects.set(this.ui, "cineFilter", new CineFilter());
		TestObjects.set(this.ui, "cinematicPanel", new SimpleFrame("CinematicPanel", this.root));
		TestObjects.set(this.ui, "portrait", this.portrait);
		for (final String name : new String[] { "consoleUI", "resourceBar", "minimapButtonBar", "smashSimpleInfoPanel",
				"smashCommandButtons", "upperButtonBar" }) {
			TestObjects.set(this.ui, name, new SimpleFrame(name, this.root));
		}
		for (final String name : new String[] { "timeIndicator", "cursorFrame" }) {
			final SpriteFrame sprite = TestObjects.allocate(SpriteFrame.class);
			TestObjects.set(sprite, "childFrames", new ArrayList<>());
			TestObjects.set(this.ui, name, sprite);
		}
		TestObjects.set(this.ui, "meleeUIMinimap", TestObjects.allocate(MeleeUIMinimap.class));
		TestObjects.set(this.ui, "tempRect", new Rectangle());
		TestObjects.set(this.ui, "uiViewport", new HudViewport(1600, 1200, new OrthographicCamera()));
		TestObjects.set(this.ui, "cinematics", this.cinematics);
		final GameCameraManager cameras = TestObjects.allocate(GameCameraManager.class);
		TestObjects.set(cameras, "cameraPanControls", new CameraPanControls());
		TestObjects.set(this.ui, "cameraManager", cameras);
		TestObjects.set(this.ui, "dragSelectPreviewUnits", new HashSet<>());
		TestObjects.set(this.ui, "userUIEnabled", true);
		TestObjects.set(this.ui, "userControlEnabled", true);
		TestObjects.set(this.viewer, "mouseHighlightSplatModelKeys", new HashSet<>());
		TestObjects.set(this.viewer, "mouseHighlightWidgets", new ArrayList<>());
		TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
	}

	private boolean isShown(final String frame) {
		return ((UIFrame) TestObjects.get(this.ui, frame)).isVisible();
	}

	private void frames(final int frames) {
		for (int i = 0; i < frames; i++) {
			this.cinematics.advanceScene(1f / 60);
		}
	}

	@Test
	void theScoreScreenOfAGameThatEndsInAFadeStaysAlone() {
		for (final boolean show : new boolean[] { false, true }) {
			this.cinematics.showInterface(!show, 0);
			this.cinematics.showInterface(show, 2);
			frames(30);
			this.cinematics.updateInterfaceVisibility(false);
			this.ui.cinematicPanel.setVisible(false);
			final MeleeScoreScreen score = TestObjects.allocate(MeleeScoreScreen.class);
			TestObjects.set(score, "frame", new SimpleFrame("ScoreScreen", this.root));
			TestObjects.set(this.ui, "scoreScreen", score);
			frames(180);
			assertFalse(isShown("cinematicPanel"), "letterbox");
			assertFalse(isShown("consoleUI"), "console");
			TestObjects.set(this.ui, "scoreScreen", null);
		}
	}

	@Test
	void noOrderOfTheCallsLeavesAnythingOfASceneBehind() {
		final float[] times = { -1, 0, 0.01f, 0.5f, 3 };
		for (int seed = 0; seed < 300; seed++) {
			final Random random = new Random(seed);
			final CineFilter filter = this.cinematics.getCineFilter();
			for (int i = 0; i < 40; i++) {
				final boolean on = random.nextBoolean();
				final float time = times[random.nextInt(times.length)];
				switch (random.nextInt(6)) {
				case 0:
					this.cinematics.showInterface(on, time);
					break;
				case 1:
					this.cinematics.enableUserUI(on);
					break;
				case 2:
					this.cinematics.enableUserControl(on);
					break;
				case 3:
					filter.setDuration(time);
					filter.setBlendMode(CBlendMode.VALUES[random.nextInt(CBlendMode.VALUES.length)]);
					filter.display(on);
					break;
				case 4:
					this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, time);
					this.head.talk(null, 1);
					break;
				default:
					frames(random.nextInt(60));
				}
			}
			final List<Runnable> end = new ArrayList<>(Arrays.asList(
					() -> this.cinematics.showInterface(true, times[random.nextInt(times.length)]),
					() -> this.cinematics.enableUserControl(true), () -> filter.display(false),
					() -> frames(random.nextInt(30))));
			Collections.shuffle(end, random);
			end.forEach(Runnable::run);
			frames(240);
			for (final String frame : new String[] { "consoleUI", "resourceBar", "minimapButtonBar",
					"smashCommandButtons", "cursorFrame", "timeIndicator" }) {
				assertTrue(isShown(frame), frame + ", seed " + seed);
			}
			assertFalse(isShown("cinematicPanel"), "letterbox, seed " + seed);
			assertFalse(this.cinematics.isInterfaceFading(), "fade, seed " + seed);
			assertEquals(1, this.cinematics.getGameInterfaceAlpha(), "seed " + seed);
			assertFalse(filter.isDisplayed(), "filter, seed " + seed);
			assertTrue((Boolean) TestObjects.get(this.ui, "userControlEnabled"), "control, seed " + seed);
		}
	}

	@Test
	void aFadeOfASavedGameGoesOn() {
		for (final boolean show : new boolean[] { false, true }) {
			this.cinematics.showInterface(!show, 0);
			this.cinematics.showInterface(show, 2);
			frames(30);
			final float alpha = this.cinematics.getGameInterfaceAlpha();
			assertEquals(show ? 0.25f : 0.75f, alpha, 0.01f);
			final SavedInterfaceState state = new SavedInterfaceState();
			this.cinematics.captureInterface(state);
			makeScreen();
			this.cinematics.restoreInterface(state);
			assertEquals(alpha, this.cinematics.getGameInterfaceAlpha(), 0.001f);
			assertTrue(isShown("cinematicPanel"));
			frames(80);
			assertTrue(this.cinematics.isInterfaceFading());
			frames(20);
			assertFalse(this.cinematics.isInterfaceFading());
			assertEquals(!show, isShown("cinematicPanel"));
			final SavedInterfaceState after = new SavedInterfaceState();
			this.cinematics.captureInterface(after);
			assertEquals(0, after.interfaceFadeLeft);
		}
	}

	private void setSpeed(final float speed, final float replaySpeed) {
		TestObjects.set(this.viewer, "timeScale", speed);
		TestObjects.set(this.viewer, "replaySpeed", replaySpeed);
	}

	/** For how long the head of a line of ten seconds is on the screen. */
	private float secondsShown(final int framesASecond, final float line) {
		this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, line);
		this.head.talk(null, 8);
		int frames = 0;
		while (this.scenePanel.isVisible()) {
			this.cinematics.advanceScene(1f / framesASecond);
			frames++;
		}
		return frames / (float) framesASecond;
	}

	@Test
	void aHeadIsShownForItsTimeAtEveryFrameRateAndSpeed() {
		for (final int framesASecond : new int[] { 20, 60, 144 }) {
			assertEquals(10, secondsShown(framesASecond, 10), 0.1f, framesASecond + " frames a second");
		}
		setSpeed(0.5f, 1);
		assertEquals(20, secondsShown(60, 10), 0.1f, "at half the speed");
		setSpeed(1, 3);
		assertEquals(10 / 3f, secondsShown(60, 10), 0.1f, "a replay at three times the speed");
	}

	@Test
	void aFadeKeepsStepWithTheScriptThatWaitsForIt() {
		setSpeed(2, 1);
		final CineFilter filter = (CineFilter) TestObjects.get(this.ui, "cineFilter");
		filter.setDuration(2);
		filter.display(true);
		for (int i = 0; i < 60; i++) {
			this.cinematics.advanceScene(1f / 60);
		}
		assertEquals(2, filter.capture()[4], 0.01f);
	}

	private void skipTo(final int tick) {
		TestObjects.call(this.viewer, "skipPlays", new Class<?>[] { int.class }, tick);
	}

	@Test
	void aSkipTakesTheFadesAlongWithTheGame() {
		TestObjects.set(this.viewer, "skippedMoments", new SkippedMoments());
		TestObjects.set(this.viewer, "textTags", new ArrayList<>());
		TestObjects.set(this.viewer, "skipTick", -1);
		this.cinematics.followSkips();
		final CineFilter filter = (CineFilter) TestObjects.get(this.ui, "cineFilter");
		this.cinematics.showInterface(false, 0);
		TestObjects.set(this.viewer, "fastForwardTarget", 1000);
		skipTo(100);
		filter.setDuration(4);
		filter.display(true);
		this.cinematics.showInterface(true, 2);
		skipTo(120);
		// the few frames that are drawn while it skips take no time of the game
		frames(600);
		assertEquals(1, filter.capture()[4], 0.01f);
		assertEquals(0.5f, this.cinematics.getGameInterfaceAlpha(), 0.01f);
		skipTo(141);
		assertFalse(isShown("cinematicPanel"), "the letterbox is gone for the lines that follow");
		skipTo(300);
		assertEquals(10, filter.capture()[4], 0.01f);
	}

	@Test
	void aLineOfAUnitWithoutAPortraitLeavesThePortraitEmptyForItsTime() {
		this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 2, null, 1);
		assertTrue(this.portrait.isFaceLocked());
		assertNull(this.portrait.modelInstance);
	}

	@Test
	void theEndOfALineLeavesTheSelectionAndTheOpenMenuAlone() {
		TestObjects.set(this.ui, "rootFrame", this.root);
		for (final String text : new String[] { "cinematicSpeakerText", "cinematicDialogueText" }) {
			final UIFrame frame = TestObjects.allocate(ClearedPanelTest.SilentText.class);
			TestObjects.set(frame, "framePointToAssignment", new EnumMap<>(FramePoint.class));
			TestObjects.set(frame, "filledPoints", EnumSet.noneOf(FramePoint.class));
			TestObjects.set(frame, "renderBounds", new Rectangle());
			TestObjects.set(this.cinematics, text, frame);
		}
		final RenderItem onTheGround = TestObjects.allocate(RenderItem.class);
		TestObjects.set(this.ui.input, "selectedItemWidget", onTheGround);
		this.ui.subMenuOrderIdStack.add(1);
		this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 2, null, 1);
		this.cinematics.endCinematicScene();
		assertFalse(this.portrait.isFaceLocked());
		assertEquals(1, this.ui.subMenuOrderIdStack.size(), "the menu of the worker");
		assertSame(onTheGround, TestObjects.get(this.ui.input, "selectedItemWidget"));
		assertSame(onTheGround, TestObjects.get(this.portrait, "lastUnit"), "the portrait is the item's again");
	}

	@Test
	void aLineOnTopOfAnotherHasItsOwnTime() {
		for (final float[] lines : new float[][] { { 10, 2 }, { 2, 10 }, { 3, 3 } }) {
			for (final int said : new int[] { 0, 1, 60, 119 }) {
				this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, lines[0]);
				this.head.talk(null, lines[0]);
				this.cinematics.showInterface(false, 0);
				frames(said);
				assertTrue(this.scenePanel.isVisible());
				assertEquals(lines[1], secondsShown(60, lines[1]), 0.05f, "after " + said + " frames");
				this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, lines[0], null, 1);
				for (int i = 0; i < said; i++) {
					this.portrait.update(1f / 60);
				}
				this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, lines[1], null, 1);
				float seconds = 0;
				while (!this.portrait.isResetNeeded()) {
					this.portrait.update(1f / 60);
					seconds += 1f / 60;
				}
				assertEquals(lines[1], seconds, 0.05f, "over the console, after " + said + " frames");
			}
		}
	}

	@Test
	void anOpenMenuOrDialogHoldsTheLine() {
		this.cinematics.showInterface(false, 0);
		this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 3);
		this.head.talk(null, 3);
		frames(60);
		TestObjects.set(this.viewer, "scriptDialogPause", (java.util.function.BooleanSupplier) () -> true);
		frames(600);
		assertTrue(this.scenePanel.isVisible());
		TestObjects.set(this.viewer, "scriptDialogPause", (java.util.function.BooleanSupplier) () -> false);
		frames(110);
		assertTrue(this.scenePanel.isVisible());
		frames(20);
		assertFalse(this.scenePanel.isVisible());
	}

	@Test
	void aSceneOfNoTimeGivesThePortraitBack() {
		this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 0, null, 0);
		this.portrait.update(0.016f);
		assertTrue(this.portrait.isResetNeeded());
	}

	@Test
	void theHeadOfALineThatIsOverIsNotInTheNextScene() {
		this.cinematics.showInterface(false, 0);
		this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 5);
		this.head.talk(null, 5);
		frames(60);
		this.cinematics.showInterface(true, 0);
		frames(600);
		this.cinematics.showInterface(false, 0);
		frames(1);
		assertFalse(this.scenePanel.isVisible());
	}

	@Test
	void aLineGoesWhereItStaysOnTheScreen() {
		withLines(this::sayLinesWhileTheInterfaceFades);
	}

	/** Makes what the lines of a scene need, and has the subtitles off. */
	private void withLines(final Runnable play) {
		makeLines();
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>(Collections.singletonMap("subtitles", 0)));
		final Object optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);
		try {
			play.run();
		}
		finally {
			TestObjects.set(options, "current", optionsBefore);
		}
	}

	private void makeLines() {
		TestObjects.set(this.root, "nameToFrame", new HashMap<>(
				Collections.singletonMap("CinematicPortraitCover", new SimpleFrame("CinematicPortraitCover", this.root))));
		TestObjects.set(this.root, "namedByContext", new HashMap<>());
		TestObjects.set(this.ui, "rootFrame", this.root);
		for (final String text : new String[] { "cinematicSpeakerText", "cinematicDialogueText" }) {
			final UIFrame frame = TestObjects.allocate(ClearedPanelTest.SilentText.class);
			TestObjects.set(frame, "framePointToAssignment", new EnumMap<>(FramePoint.class));
			TestObjects.set(frame, "filledPoints", EnumSet.noneOf(FramePoint.class));
			TestObjects.set(frame, "renderBounds", new Rectangle());
			TestObjects.set(this.cinematics, text, frame);
		}
		TestObjects.set(this.ui, "lipSync", new PortraitLipSync(null, null));
		TestObjects.set(this.ui, "messages", new MeleeUIMessages(this.ui));
		TestObjects.set(this.ui, "messageLog", TestObjects.allocate(MeleeMessageLog.class));
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "portraitLoader", (java.util.function.Supplier<Object>) () -> null);
		TestObjects.set(type, "requiredAnimationNames", SequenceUtils.EMPTY);
		final RenderUnitTypeData types = TestObjects.allocate(RenderUnitTypeData.class);
		TestObjects.set(types, "unitIdToTypeData", new HashMap<>(Collections.singletonMap(new War3ID(7), type)));
		TestObjects.set(this.viewer, "renderUnitTypeData", types);
	}

	private void sayLinesWhileTheInterfaceFades() {
		// the interface fades in: the line outlasts the panel
		this.cinematics.showInterface(false, 0);
		this.cinematics.showInterface(true, 0.5f);
		this.cinematics.setCinematicScene(7, null, "Thrall", "", 5, 5);
		frames(60);
		assertFalse(isShown("cinematicPanel"));
		assertTrue(this.portrait.isFaceLocked(), "over the console");
		assertFalse(this.scenePanel.isVisible());
		// it fades out
		this.cinematics.showInterface(false, 0.5f);
		this.cinematics.setCinematicScene(7, null, "Jaina", "", 5, 5);
		frames(60);
		assertTrue(this.scenePanel.isVisible(), "in the panel");
	}

	private SavedInterfaceState save() {
		final SavedInterfaceState state = new SavedInterfaceState();
		state.userUIEnabled = true;
		this.cinematics.captureInterface(state);
		this.cinematics.captureScene(state);
		return state;
	}

	/** What is on the screen of a new game, and then what was saved. */
	private void load(final SavedInterfaceState state) {
		this.cinematics.endCinematicScene();
		this.cinematics.showInterface(true, 0);
		this.cinematics.restoreInterface(state);
		this.cinematics.restoreScene(state);
	}

	@Test
	void aHeadThatHasSaidItsLineIsSilentInALoadedGame() {
		withLines(() -> {
			this.cinematics.showInterface(false, 0);
			this.cinematics.setCinematicScene(7, null, "Thrall", "", 8, 2);
			frames(60);
			load(save());
			frames(2);
			assertTrue(this.face.talking);
			frames(120);
			assertFalse(this.face.talking);
			load(save());
			frames(2);
			assertTrue(this.scenePanel.isVisible());
			assertFalse(this.face.talking);
		});
	}

	@Test
	void savesAndPausesAtAnyMomentChangeNothingOfAScene() {
		final SceneOnScreenTest plain = new SceneOnScreenTest();
		plain.makeScreen();
		plain.makeLines();
		final float[] times = { 0.1f, 0.5f, 1, 3 };
		withLines(() -> {
			for (int seed = 0; seed < 200; seed++) {
				final Random random = new Random(seed);
				for (final SceneOnScreenTest game : new SceneOnScreenTest[] { plain, this }) {
					game.cinematics.endCinematicScene();
					game.cinematics.showInterface(false, 0);
				}
				for (int i = 0; i < 30; i++) {
					final int what = random.nextInt(8);
					final float time = times[random.nextInt(times.length)];
					final float voice = times[random.nextInt(times.length)];
					for (final SceneOnScreenTest game : new SceneOnScreenTest[] { plain, this }) {
						if (what < 4) {
							game.cinematics.setCinematicScene(7, null, "Thrall", "", time, voice);
						}
						else if (what == 4) {
							game.cinematics.endCinematicScene();
						}
					}
					final int frames = random.nextInt(90);
					plain.frames(frames);
					frames(frames);
					if (random.nextBoolean()) {
						load(save());
					}
					if (random.nextBoolean()) {
						TestObjects.set(this.viewer, "scriptDialogPause", (java.util.function.BooleanSupplier) () -> true);
						frames(100);
						TestObjects.set(this.viewer, "scriptDialogPause", (java.util.function.BooleanSupplier) () -> false);
					}
					plain.frames(1);
					frames(1);
					if ((plain.scenePanel.isVisible() != this.scenePanel.isVisible())
							|| (plain.face.talking != this.face.talking)) {
						// an end that falls on this very frame, which the rounding of the save puts on the next one
						plain.frames(3);
						frames(3);
					}
					final String at = "seed " + seed + ", call " + i;
					assertEquals(plain.scenePanel.isVisible(), this.scenePanel.isVisible(), at);
					assertEquals(plain.scenePanel.isVisible() && plain.face.talking,
							this.scenePanel.isVisible() && this.face.talking, at);
				}
			}
		});
	}

	private void gameSteps(final int steps) {
		frames(steps * 3);
		for (int i = 0; i < (steps * 3); i++) {
			if (this.portrait.isFaceLocked()) {
				this.portrait.update(1f / 60);
			}
		}
	}

	private void saveAndLoad() {
		final CineFilter filter = this.cinematics.getCineFilter();
		final float[] filterState = filter.capture();
		final SavedInterfaceState state = save();
		state.userUIEnabled = (Boolean) TestObjects.get(this.ui, "userUIEnabled");
		filter.display(false);
		load(state);
		filter.restore(null, filterState);
	}

	private static String shown(final SceneOnScreenTest plain) {
		final float alpha = (Float) TestObjects.get(plain.cinematics, "interfaceOpacity");
		if (plain.cinematics.isInterfaceFading() && ((alpha < 0.001f) || (alpha > 0.999f))) {
			// what rounding has left of a fade that is over
			return shownOf(plain, alpha < 0.5f, alpha > 0.5f, false);
		}
		return shownOf(plain, plain.isShown("cinematicPanel"), plain.isShown("consoleUI"),
				plain.cinematics.isInterfaceFading());
	}

	private static String shownOf(final SceneOnScreenTest plain, final boolean letterbox,
			final boolean console, final boolean fading) {
		return "letterbox " + letterbox + ", console " + console + ", head "
				+ (letterbox && plain.scenePanel.isVisible()) + ", portrait "
				+ plain.portrait.isFaceLocked() + ", filter " + plain.cinematics.getCineFilter().isDisplayed()
				+ ", fading " + fading;
	}

	/** One game is played as it is, one is saved and loaded all the time, one is skipped through in places. */
	@Test
	void fadesAndLinesOverEachOtherAreTheSameInSavesAndSkips() {
		final SceneOnScreenTest plain = new SceneOnScreenTest();
		final SceneOnScreenTest skipped = new SceneOnScreenTest();
		for (final SceneOnScreenTest game : new SceneOnScreenTest[] { plain, skipped }) {
			game.makeScreen();
			game.makeLines();
		}
		TestObjects.set(skipped.viewer, "skippedMoments", new SkippedMoments());
		TestObjects.set(skipped.viewer, "textTags", new ArrayList<>());
		TestObjects.set(skipped.viewer, "skipTick", -1);
		skipped.cinematics.followSkips();
		final SceneOnScreenTest[] games = { plain, this, skipped };
		final float[] times = { -1, 0, 0.1f, 0.5f, 1, 3, (float) Math.pow(2, 128) };
		withLines(() -> {
			for (int seed = 0; seed < 400; seed++) {
				final Random random = new Random(seed);
				final List<String> log = new ArrayList<>();
				int tick = 100;
				for (final SceneOnScreenTest game : games) {
					game.cinematics.endCinematicScene();
					game.cinematics.enableUserUI(true);
					game.cinematics.enableUserControl(true);
					game.cinematics.getCineFilter().display(false);
					game.cinematics.showInterface(true, 0);
				}
				for (int i = 0; i < 30; i++) {
					final boolean skips = random.nextInt(3) == 0;
					if (skips) {
						TestObjects.set(skipped.viewer, "fastForwardTarget", 100000);
						skipped.skipTo(tick);
					}
					for (int n = random.nextInt(3); n >= 0; n--) {
						final int what = random.nextInt(7);
						final boolean on = random.nextBoolean();
						final float time = times[random.nextInt(times.length)];
						final float voice = times[random.nextInt(times.length)];
						log.add(what + " " + on + " " + time + " " + voice);
						for (final SceneOnScreenTest game : games) {
							final MeleeUICinematics scenes = game.cinematics;
							switch (what) {
							case 0:
							case 1:
								scenes.showInterface(on, time);
								break;
							case 2:
							case 3:
								scenes.setCinematicScene(7, null, "Thrall", "", time, voice);
								break;
							case 4:
								scenes.endCinematicScene();
								break;
							case 5:
								scenes.getCineFilter().setDuration(time);
								scenes.getCineFilter().display(on);
								break;
							default:
								scenes.enableUserUI(on);
								break;
							}
						}
					}
					final int steps = random.nextInt(40);
					log.add((skips ? "skipped " : "steps ") + steps);
					tick += steps;
					plain.gameSteps(steps);
					gameSteps(steps);
					if (random.nextBoolean()) {
						log.add("load");
						saveAndLoad();
					}
					if (skips) {
						skipped.skipTo(tick);
						TestObjects.set(skipped.viewer, "fastForwardTarget", -1);
						TestObjects.call(skipped.viewer, "skipOver", new Class<?>[0]);
					}
					else {
						skipped.gameSteps(steps);
					}
					for (final SceneOnScreenTest game : games) {
						game.gameSteps(1);
					}
					if (!shown(plain).equals(shown(this)) || !shown(plain).equals(shown(skipped))) {
						// an end that falls on this very step
						for (final SceneOnScreenTest game : games) {
							game.gameSteps(2);
						}
						tick += 2;
					}
					tick++;
					assertEquals(shown(plain), shown(this), "saved, seed " + seed + " " + log);
					assertEquals(shown(plain), shown(skipped), "skipped, seed " + seed + " " + log);
					final float opacity = (Float) TestObjects.get(plain.cinematics, "interfaceOpacity");
					for (final SceneOnScreenTest game : games) {
						assertEquals(opacity, (Float) TestObjects.get(game.cinematics, "interfaceOpacity"), 0.2f);
					}
				}
			}
		});
	}

	@Test
	void aLineOfALoadedGameIsWhereItWasPutAlthoughTheInterfaceHasChangedSince() {
		withLines(() -> {
			for (final boolean console : new boolean[] { false, true }) {
				this.cinematics.showInterface(console, 0);
				this.cinematics.setCinematicScene(7, null, "Thrall", "", 8, 2);
				this.cinematics.showInterface(!console, 0);
				frames(60);
				assertEquals(console, this.portrait.isFaceLocked());
				final SavedInterfaceState state = save();
				load(state);
				frames(2);
				assertEquals(console, this.portrait.isFaceLocked());
				assertEquals(!console, this.scenePanel.isVisible());
				// an older save does not tell
				state.sceneInPanel = -1;
				load(state);
				frames(2);
				assertEquals(!console, this.portrait.isFaceLocked());
				this.cinematics.endCinematicScene();
			}
		});
	}
}

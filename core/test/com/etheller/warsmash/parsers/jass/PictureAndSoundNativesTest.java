package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CBlendMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CTexMapFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CineFilter;

/** What a script says about the picture, the sound, the music and the campaign menu arrives there as it was said. */
class PictureAndSoundNativesTest {
	private NativeTestWorld world;
	private final List<String> told = new ArrayList<>();
	private final CineFilter filter = new CineFilter();
	private GameCameraManager camera;
	private int tick;
	private final List<CUnit> units = new ArrayList<>();
	@TempDir
	File temp;

	@BeforeEach
	void make() throws Exception {
		this.world = new NativeTestWorld(true);
		this.world.renderSide = Runnable::run;
		this.world.interfaceCalls = (name, arguments) -> this.told
				.add(name + (arguments == null ? "" : Arrays.toString(arguments)));
		this.camera = new GameCameraManager(
				new CameraPreset[] { new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0) },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		this.camera.target = new Vector3();
		TestObjects.set(this.camera, "position", new Vector3());
		this.camera.setStepClock(() -> this.tick, (x, y) -> 0);
		TestObjects.set(this.world.viewer.getGameUI(), "skin",
				new Element("Default", new DataTable(StringBundle.EMPTY)));
		this.world.interfaceAnswers.put("getCameraManager", arguments -> this.camera);
		this.world.interfaceAnswers.put("getCineFilter", arguments -> this.filter);
		for (final String music : new String[] { "playMusic", "setMapMusic", "playMusicEx" }) {
			this.world.interfaceAnswers.put(music, arguments -> {
				this.told.add(music + Arrays.toString(arguments));
				return null;
			});
		}
	}

	@AfterEach
	void restore() {
		if (Gdx.files != null) {
			CSaveStorage.finishSmallWrites();
			forgetProgress();
			StorageRoot.set(null);
			Gdx.files = null;
		}
	}

	/** As a new start of the program does: the progress is read from its file again. */
	private static void forgetProgress() {
		try {
			final java.lang.reflect.Method forget = CCampaignProgress.class.getDeclaredMethod("forgetLoaded");
			forget.setAccessible(true);
			forget.invoke(null);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private <T> T call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(StagedNatives.value(argument));
		}
		final JassValue value = this.world.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
		return value instanceof HandleJassValue ? value.visit(ObjectJassValueVisitor.<T>getInstance()) : null;
	}

	private void hears(final String expected, final String name, final Object... arguments) {
		this.told.clear();
		call(name, arguments);
		assertEquals(expected, String.join("; ", this.told), name);
	}

	@Test
	void theMusicIsToldWhatTheScriptSays() {
		hears("setMapMusic[a.mp3, true, 2]", "SetMapMusic", "a.mp3", true, 2);
		hears("setMapMusic[null, false, 0]", "ClearMapMusic");
		hears("playMusic[a.mp3, true, 0]", "PlayMusic", "a.mp3");
		hears("playMusicEx[a.mp3, true, 0, 3000, 500]", "PlayMusicEx", "a.mp3", 3000, 500);
		hears("stopMusic[true]", "StopMusic", true);
		hears("resumeMusic", "ResumeMusic");
		hears("playThematicMusic[a.mp3, 0]", "PlayThematicMusic", "a.mp3");
		hears("playThematicMusic[a.mp3, 700]", "PlayThematicMusicEx", "a.mp3", 700);
		hears("endThematicMusic", "EndThematicMusic");
		hears("setMusicVolume[90]", "SetMusicVolume", 90);
		hears("setMusicPlayPosition[1500]", "SetMusicPlayPosition", 1500);
		hears("setThematicMusicPlayPosition[1600]", "SetThematicMusicPlayPosition", 1600);
		hears("setThematicMusicVolume[40]", "SetThematicMusicVolume", 40);
		hears("enableUserUI[false]", "EnableUserUI", false);
		hears("displayTimedText[0.1, 0.2, 5.0, from  to you]", "DisplayTimedTextFromPlayer", null, 0.1, 0.2, 5.0,
				"from %s to you");
	}

	@Test
	void theVolumesOfTheGroupsAreSetAndComeBack() {
		final CSoundMixer mixer = new CSoundMixer();
		TestObjects.set(this.world.viewer, "soundMixer", mixer);
		final CSoundVolumeGroup music = CSoundVolumeGroup.MUSIC;
		call("VolumeGroupSetVolume", music, 0.25);
		assertEquals(0.25f, mixer.getGroupScale(music));
		call("VolumeGroupSetVolume", null, 0.5);
		call("VolumeGroupSetVolume", music, -3.0);
		assertEquals(0f, mixer.getGroupScale(music));
		call("VolumeGroupReset");
		assertEquals(1f, mixer.getGroupScale(music));
		call("NewSoundEnvironment", "Mountains");
		assertEquals("Mountains", mixer.getEnvironment());
		call("SetCinematicAudio", true);
		assertTrue(mixer.isCinematicAudio());
	}

	@Test
	void aSoundTakesWhatIsSetOnIt() {
		this.world.renderAnswers.add("sound");
		final CSound sound = (CSound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { CSound.class },
				(proxy, method, arguments) -> {
					this.told.add(method.getName() + (arguments == null ? "" : Arrays.toString(arguments)));
					return null;
				});
		hears("setPitch[1.5]", "SetSoundPitch", sound, 1.5);
		hears("setVolume[100]", "SetSoundVolume", sound, 100);
		hears("setChannel[0]", "SetSoundChannel", sound, 0);
		hears("setChannel[15]", "SetSoundChannel", sound, 15);
		hears("", "SetSoundChannel", sound, 16);
		hears("", "SetSoundChannel", sound, -1);
		hears("setPosition[1.0, 2.0, 3.0]", "SetSoundPosition", sound, 1.0, 2.0, 3.0);
		hears("setPlayPosition[1200]", "SetSoundPlayPosition", sound, 1200);
		hears("setVelocity[1.0, 2.0, 3.0]", "SetSoundVelocity", sound, 1.0, 2.0, 3.0);
		hears("setDistances[600.0, 1000.0]", "SetSoundDistances", sound, 600.0, 1000.0);
		hears("setDistanceCutoff[3000.0]", "SetSoundDistanceCutoff", sound, 3000.0);
		hears("setConeAngles[10.0, 20.0, 64]", "SetSoundConeAngles", sound, 10.0, 20.0, 64);
		hears("setConeOrientation[1.0, 2.0, 3.0]", "SetSoundConeOrientation", sound, 1.0, 2.0, 3.0);
		hears("killWhenDone", "KillSoundWhenDone", sound);
		hears("stop[true]; killWhenDone", "StopSound", sound, true, true);
	}

	@Test
	void theFilterOverThePictureIsAsDescribed() {
		call("SetCineFilterTexture", "Fade.blp");
		call("SetCineFilterBlendMode", CBlendMode.MODULATE);
		call("SetCineFilterTexMapFlags", CTexMapFlags.WRAP_UV);
		call("SetCineFilterStartUV", 0.1, 0.2, 0.3, 0.4);
		call("SetCineFilterEndUV", 0.5, 0.6, 0.7, 0.8);
		call("SetCineFilterStartColor", 1, 2, 3, 4);
		call("SetCineFilterEndColor", 5, 6, 7, 8);
		call("SetCineFilterDuration", 2.5);
		call("DisplayCineFilter", true);
		assertEquals("Fade.blp", this.filter.getTexturePath());
		assertEquals("[1.0, 4.0, 3.0, 2.5, 0.0, 0.0, 0.0, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 1.0, 2.0, 3.0, 4.0, 5.0,"
				+ " 6.0, 7.0, 8.0]", Arrays.toString(this.filter.capture()));
		call("DisplayCineFilter", false);
		assertFalse(this.filter.isDisplayed());
	}

	private float field(final CCameraField field) {
		return this.camera.getField(field);
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			this.camera.syncToGameStep();
		}
	}

	private String shown() {
		return Math.round(this.camera.target.x) + " " + Math.round(this.camera.target.y) + " distance " + Math.round(field(CCameraField.TARGET_DISTANCE))
				+ " height " + Math.round(field(CCameraField.ZOFFSET));
	}

	@Test
	void theCameraGoesWhereTheScriptSays() {
		steps(1);
		final CCameraField distance = CCameraField.TARGET_DISTANCE;
		call("SetCameraField", distance, 2000.0, 0.0);
		steps(2);
		assertEquals("0 0 distance 2000 height 0", shown());
		call("AdjustCameraField", distance, -300.0, 0.0);
		call("PanCameraToTimedWithZ", 400.0, 500.0, 60.0, 1.0);
		steps(30);
		assertEquals("400 500 distance 1700 height 60", shown());
		call("SetCameraPosition", 1000.0, 900.0);
		steps(1);
		assertEquals("1000 900 distance 1700 height 60", shown());
		call("PanCameraToTimed", 2000.0, 900.0, 2.0);
		steps(10);
		call("StopCamera");
		steps(1);
		final String stopped = shown();
		steps(40);
		assertEquals(stopped, shown());
		call("PanCameraToWithZ", 700.0, 600.0, 20.0);
		steps(400);
		assertEquals("700 600 distance 1700 height 20", shown());
		final Object setup = call("CreateCameraSetup");
		call("CameraSetupSetField", setup, distance, 2500.0, 0.0);
		call("CameraSetupSetDestPosition", setup, 300.0, 200.0, 0.0);
		call("CameraSetupApplyForceDurationWithZ", setup, 35.0, 0.5);
		steps(30);
		assertEquals("300 200 distance 2500 height 35", shown());
		call("ResetToGameCamera", 0.0);
		steps(2);
		assertEquals("300 200 distance 1650 height 0", shown());
		call("CameraSetupApplyWithZ", setup, 45.0);
		steps(400);
		assertEquals("300 200 distance 2500 height 45", shown());
		call("SetCameraQuickPosition", 800.0, 850.0);
		call("SetCameraBounds", 0.0, 0.0, 0.0, 500.0, 600.0, 500.0, 600.0, 0.0);
		assertEquals("[0.0,0.0,600.0,500.0]", this.camera.getCameraBounds().toString());
		call("CameraSetupApplyWithZ", null, 45.0);
		call("CameraSetupApply", null, true, true);
		call("CameraSetupApplyForceDuration", null, true, 1.0);
		call("CameraSetupApplyForceDurationWithZ", null, 1.0, 1.0);
	}

	@Test
	void theCameraShakesAndCalmsDown() {
		steps(1);
		final float eye = this.camera.getEyeZ();
		for (final boolean source : new boolean[] { true, false }) {
			final String name = source ? "CameraSetSourceNoise" : "CameraSetTargetNoise";
			for (final boolean onlyUpAndDown : new boolean[] { true, false }) {
				call(onlyUpAndDown ? name + "Ex" : name, onlyUpAndDown ? new Object[] { 50.0, 100.0, true }
						: new Object[] { 50.0, 100.0 });
				float up = 0;
				float aside = 0;
				for (int i = 0; i < 100; i++) {
					steps(1);
					up = Math.max(up, Math.abs(source ? this.camera.getEyeZ() - eye : this.camera.getNoisyTargetZ()));
					aside = Math.max(aside, Math.abs(source ? this.camera.getEyeX() : this.camera.getNoisyTargetX()));
				}
				assertTrue(up > 1, name + " " + up);
				assertEquals(onlyUpAndDown, aside < 0.01f, name + " " + aside);
			}
			call(name, 0.0, 0.0);
			steps(200);
			assertEquals(0f, this.camera.getNoisyTargetZ(), 0.01f);
			assertEquals(eye, this.camera.getEyeZ(), 0.01f);
		}
	}

	@Test
	void theSwitchesOfThePictureAreSet() throws Exception {
		final java.lang.reflect.Field field = War3MapViewer.class.getField("viewSettings");
		TestObjects.set(this.world.viewer, "viewSettings", field.getType().getDeclaredConstructor().newInstance());
		for (final boolean on : new boolean[] { true, false, true }) {
			call("EnableOcclusion", on);
			call("EnableWorldFogBoundary", on);
			call("SetWaterDeforms", on);
			assertEquals(on + " " + on + " " + on, this.world.viewer.viewSettings.occlusion + " "
					+ this.world.viewer.viewSettings.worldFogBoundary + " " + this.world.viewer.viewSettings.waterDeforms);
		}
	}

	private static String look(final FogSettings fog) {
		return fog.style + " from " + fog.start + " to " + fog.end + " density " + fog.density + " color " + fog.color;
	}

	@Test
	void theFogIsAsTheScriptSaysUntilItIsTakenBack() {
		this.world.viewer.worldScene = TestObjects.allocate(WorldScene.class);
		final FogSettings fog = new FogSettings();
		this.world.viewer.worldScene.fogSettings = fog;
		final FogSettings ofTheMap = new FogSettings();
		ofTheMap.end = 700;
		TestObjects.set(this.world.viewer, "defaultFogSettings", ofTheMap);
		call("SetTerrainFogEx", 0, 1000.0, 5000.0, 0.5, 0.0, 1.0, 0.0);
		assertEquals("LINEAR from 1000.0 to 5000.0 density 0.5 color 00ff00ff", look(fog));
		call("SetTerrainFogEx", 1, 1000.0, 5000.0, 0.5, 1.0, 1.0, 0.0);
		assertEquals("EXPONENTIAL_1 from 1000.0 to 5000.0 density 0.5 color ffff00ff", look(fog));
		call("ResetTerrainFog");
		assertEquals("NONE from 0.0 to 700.0 density 0.0 color 000000ff", look(fog));
	}

	@Test
	void theMinimapIsPinged() {
		hears("pingMinimap[10.0, 20.0, 3.0]", "PingMinimap", 10.0, 20.0, 3.0);
		hears("pingMinimap[10.0, 20.0, 3.0, 255, 128, 0, true]", "PingMinimapEx", 10.0, 20.0, 3.0, 255, 128, 0, true);
	}

	@Test
	void anImageLooksAsTheScriptMadeIt() {
		this.world.renderSide = null;
		final CImage image = new CImage("a.blp", 64, 64, 1, 2, 3, 0, 0, 1);
		this.world.game.addImage(image);
		call("SetImageColor", image, 10, 20, 30, 40);
		call("SetImageConstantHeight", image, true, 77.0);
		call("SetImagePosition", image, 5.0, 6.0, 7.0);
		call("SetImageRenderAlways", image, true);
		call("SetImageAboveWater", image, true, true);
		call("SetImageType", image, 2);
		call("ShowImage", image, true);
		assertEquals("5.0 6.0 7.0 type 2 shown true drawn true constant true 77.0 above true color a141e28",
				image.getMinX() + " " + image.getMinY() + " " + image.getZ() + " type " + image.getImageType() + " shown "
						+ image.isShown() + " drawn " + image.isDrawn() + " constant " + image.isConstantHeight() + " "
						+ image.getHeight() + " above " + image.isAboveWater() + " color "
						+ Integer.toHexString(image.getColor()));
		call("SetImageRender", image, false);
		assertFalse(image.isDrawn());
	}

	@Test
	void theCampaignMenuShowsWhatAMissionOpened() {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class },
				(proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		StorageRoot.set(new File(this.temp, "root"));
		forgetProgress();
		for (final boolean open : new boolean[] { true, false }) {
			call("SetCampaignAvailable", 3, open);
			call("SetMissionAvailable", 3, 4, open);
			call("SetOpCinematicAvailable", 3, open);
			call("SetEdCinematicAvailable", 3, open);
			CSaveStorage.finishSmallWrites();
			forgetProgress();
			final CCampaignProgress.Snapshot progress = CCampaignProgress.currentSnapshot();
			assertEquals(open + " " + open + " " + open + " " + open,
					progress.isCampaignAvailable(3) + " " + progress.isMissionAvailable(3, 4) + " "
							+ progress.isOpeningCinematicAvailable(3) + " " + progress.isEndingCinematicAvailable(3));
			assertFalse(progress.isMissionAvailable(4, 3));
		}
		call("SetCampaignMenuRaceEx", 2);
		assertEquals(2, CCampaignProgress.currentSnapshot().getCombinedMenuCampaignIndex());
		call("SetCampaignMenuRace", new CRace(2));
		assertEquals(3, CCampaignProgress.currentSnapshot().getClassicMenuCampaignIndex());
		assertEquals(2, CCampaignProgress.currentSnapshot().getMenuCampaignIndex());
	}

	/** A unit with the picture of it, which does nothing but hold what it is told. */
	private RenderUnit shownUnit(final CUnit unit) {
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(peer, "simulationUnit", unit);
		TestObjects.set(peer, "unitAnimationListenerImpl",
				TestObjects.allocate(RenderWidget.UnitAnimationListenerImpl.class));
		if (TestObjects.get(this.world.viewer, "unitToRenderPeer") == null) {
			TestObjects.set(this.world.viewer, "unitToRenderPeer", new HashMap<>());
		}
		@SuppressWarnings("unchecked")
		final Map<CUnit, RenderUnit> peers = (Map<CUnit, RenderUnit>) TestObjects.get(this.world.viewer,
				"unitToRenderPeer");
		peers.put(unit, peer);
		return peer;
	}

	private CUnit unit(final int place) {
		while (this.units.size() <= place) {
			this.units.add(this.world.game.createUnit(War3ID.fromString("x001"), 0, 900 + (200 * this.units.size()), 900, 0));
		}
		return this.units.get(place);
	}

	private static String gaze(final RenderUnit unit, final String part) {
		final Object lock = TestObjects.get(TestObjects.get(unit, "unitAnimationListenerImpl"), part + "FacingLock");
		return lock == null ? "ahead"
				: "after " + ((RenderUnit) TestObjects.get(lock, "target")).getSimulationUnit().getHandleId() + " "
						+ TestObjects.get(lock, "offset");
	}

	@Test
	void aUnitLooksAfterAnother() {
		final RenderUnit looking = shownUnit(unit(0));
		shownUnit(unit(1));
		final String other = "after " + unit(1).getHandleId();
		call("SetUnitLookAt", unit(0), "Head", unit(1), 1.0, 2.0, 90.0);
		assertEquals(other + " (1.0,2.0,90.0) ahead", gaze(looking, "head") + " " + gaze(looking, "turret"));
		call("SetUnitLookAt", unit(0), "turret", unit(1), 0.0, 0.0, 30.0);
		call("SetUnitLookAt", unit(0), "bone_chest", unit(1), 0.0, 0.0, 70.0);
		call("SetUnitLookAt", unit(0), "head", null, 0.0, 0.0, 70.0);
		call("SetUnitLookAt", null, "head", unit(1), 0.0, 0.0, 70.0);
		assertEquals(other + " (1.0,2.0,90.0) " + other + " (0.0,0.0,30.0)",
				gaze(looking, "head") + " " + gaze(looking, "turret"));
		call("ResetUnitLookAt", unit(0));
		call("ResetUnitLookAt", (Object) null);
		assertEquals("ahead ahead", gaze(looking, "head") + " " + gaze(looking, "turret"));
	}

	@Test
	void aSoundGoesWithItsUnit() {
		final RenderUnit speaking = shownUnit(unit(0));
		final List<Object> attached = new ArrayList<>();
		final CSound sound = (CSound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { CSound.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("attachToUnit")) {
						attached.add(arguments[0]);
					}
					return null;
				});
		call("AttachSoundToUnit", sound, unit(0));
		call("AttachSoundToUnit", sound, null);
		call("AttachSoundToUnit", null, unit(0));
		assertEquals(Arrays.asList(speaking), attached);
	}

	@Test
	void theCameraGoesWithAUnitAndTurnsAboutAPoint() {
		final RenderUnit followed = shownUnit(unit(0));
		call("SetCameraTargetController", unit(0), 30.0, 40.0, true);
		assertSame(followed, this.camera.getTargetControllerUnit());
		assertEquals("30.0 40.0 true", TestObjects.get(this.camera, "targetControllerXOffset") + " "
				+ TestObjects.get(this.camera, "targetControllerYOffset") + " "
				+ TestObjects.get(this.camera, "targetControllerInheritOrientation"));
		steps(1);
		assertEquals(unit(0).getX() + 30, this.camera.target.x, 0.5f);
		assertEquals(unit(0).getY() + 40, this.camera.target.y, 0.5f);
		call("SetCameraTargetController", null, 0.0, 0.0, false);
		assertSame(followed, this.camera.getTargetControllerUnit());
		call("SetCameraOrientController", unit(0), 5.0, 6.0);
		assertSame(followed, TestObjects.get(this.camera, "orientUnit"));
		assertEquals("5.0 6.0", TestObjects.get(this.camera, "orientXOffset") + " "
				+ TestObjects.get(this.camera, "orientYOffset"));
		call("SetCameraOrientController", null, 0.0, 0.0);
		assertEquals(null, TestObjects.get(this.camera, "orientUnit"));
		call("SetCameraRotateMode", 700.0, 800.0, 1.0, 0.0);
		call("SetCameraRotateMode", 700.0, 800.0, 0.5, 2.0);
		assertEquals("true 700.0 800.0 from 1.0 to 1.5 in 2.0",
				TestObjects.get(this.camera, "rotateModeActive") + " " + TestObjects.get(this.camera, "rotatePivotX") + " "
						+ TestObjects.get(this.camera, "rotatePivotY") + " from " + TestObjects.get(this.camera, "rotateFrom")
						+ " to " + TestObjects.get(this.camera, "rotateTo") + " in "
						+ TestObjects.get(this.camera, "rotateDuration"));
	}

	@Test
	void theCameraKeepsItsSmoothnessItsMarginsAndItsPlaces() {
		call("CameraSetSmoothingFactor", 0.5);
		assertEquals(0.5f, TestObjects.get(this.camera, "smoothingFactor"));
		call("CameraSetSmoothingFactor", -1.0);
		assertEquals(0f, TestObjects.get(this.camera, "smoothingFactor"));
		call("SetCameraQuickPosition", 800.0, 850.0);
		assertTrue(this.camera.jumpToQuickPosition());
		assertEquals("800 850", Math.round(this.camera.target.x) + " " + Math.round(this.camera.target.y));
		this.world.game.setPlayableMapArea(new Rectangle(-100, -200, 5000, 6000));
		this.world.game.setDefaultCameraBounds(new float[] { 0, 0, 4096, 4096, 0, 4096, 4096, 0 });
		final List<String> margins = new ArrayList<>();
		for (int which = 0; which < 5; which++) {
			margins.add(String.valueOf(this.world.program.getJassNativeManager().getUndeclaredNative("GetCameraMargin")
					.call(Arrays.asList(StagedNatives.value(which)), this.world.program.getGlobalScope(),
							TriggerExecutionScope.EMPTY)
					.visit(RealJassValueVisitor.getInstance())));
		}
		assertEquals("[100.0, 804.0, 1704.0, 200.0, 0.0]", margins.toString());
	}

	@Test
	void theWaterTakesItsColourAndAMovieWaitsToBeShown() {
		TestObjects.set(this.world.viewer, "terrain", TestObjects.allocate(Terrain.class));
		for (final String shade : new String[] { "minDeepColor", "maxDeepColor", "minShallowColor", "maxShallowColor" }) {
			TestObjects.set(this.world.viewer.terrain, shade, new float[] { 1, 1, 1, 1 });
			TestObjects.set(this.world.viewer.terrain, shade + "Applied", new float[4]);
		}
		call("SetWaterBaseColor", 255, 51, 0, 256 + 102);
		assertEquals("[1.0, 0.2, 0.0, 0.4]",
				Arrays.toString((float[]) TestObjects.get(this.world.viewer.terrain, "maxDeepColorApplied")));
		call("PlayCinematic", "Outro");
		call("PlayCinematic", "");
		call("PlayCinematic", (Object) null);
		assertEquals("[Outro]", this.world.game.takeQueuedCinematics().toString());
	}
}

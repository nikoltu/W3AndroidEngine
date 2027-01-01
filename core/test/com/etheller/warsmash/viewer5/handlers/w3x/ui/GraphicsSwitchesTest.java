package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.input.FullscreenSwitch;
import com.etheller.warsmash.input.WindowMode;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.PointShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;

/** The switches of the newer graphics: off until chosen, kept, and offered only where they do something. */
class GraphicsSwitchesTest {
	private static final String[] NAMES = { "SmashWaterDetail", "SmashGroundGrass", "SmashAmbientOcclusion",
			"SmashDepthOfField", "SmashReforgedParticles" };

	@TempDir
	File temp;
	private Runnable restoreGdx;
	private com.badlogic.gdx.Files filesBefore;
	private File rootBefore;
	private int pixelUnits;
	private int units;
	private final Map<UIFrame, String> tips = new HashMap<>();

	@BeforeEach
	void standIns() {
		this.restoreGdx = new NoDrawing() {
			@Override
			public void glGetIntegerv(final int name, final IntBuffer into) {
				if (name == GL20.GL_MAX_TEXTURE_IMAGE_UNITS) {
					into.put(0, GraphicsSwitchesTest.this.pixelUnits);
				}
				else if (name == GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) {
					into.put(0, GraphicsSwitchesTest.this.units);
				}
			}
		}.install();
		this.filesBefore = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> "absolute".equals(method.getName()) ? new FileHandle((String) args[0])
						: new FileHandle(new File(this.temp, (String) args[0])));
		this.rootBefore = StorageRoot.root();
		StorageRoot.set(this.temp);
	}

	@AfterEach
	void restore() {
		StorageRoot.set(this.rootBefore);
		forget();
		Gdx.files = this.filesBefore;
		this.restoreGdx.run();
	}

	/** The next use reads the stored options again. */
	private static void forget() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", null);
	}

	private static boolean[] values() {
		final GameOptions options = GameOptions.get();
		return new boolean[] { options.isHdWaterDetail(), options.isGroundGrass(), options.isAmbientOcclusion(),
				options.isDepthOfField(), options.isReforgedParticles() };
	}

	private static void set(final int index, final boolean value) {
		final GameOptions options = GameOptions.get();
		switch (index) {
		case 0:
			options.setHdWaterDetail(value);
			break;
		case 1:
			options.setGroundGrass(value);
			break;
		case 2:
			options.setAmbientOcclusion(value);
			break;
		case 3:
			options.setDepthOfField(value);
			break;
		default:
			options.setReforgedParticles(value);
			break;
		}
	}

	@Test
	void eachIsOffUntilItIsChosenAndKeptByItself() {
		for (int i = 0; i < NAMES.length; i++) {
			for (final boolean value : values()) {
				assertFalse(value);
			}
			set(i, true);
			assertTrue(GameOptions.get().save());
			forget();
			for (int j = 0; j < NAMES.length; j++) {
				assertEquals(i == j, values()[j], NAMES[j]);
			}
			set(i, false);
			assertTrue(GameOptions.get().save());
			forget();
		}
	}

	private static String button(final String name) {
		return "Frame \"GLUETEXTBUTTON\" \"" + name + "\" { Width 0.1, Height 0.02, }";
	}

	private GameOptionsDialog dialog(final InterfaceStage stage) throws IOException {
		final String frames = "Frame \"FRAME\" \"Backing\" { }\n" //
				+ "Frame \"FRAME\" \"EscMenuOptionsPanel\" { Frame \"FRAME\" \"OptionsPanel\" { "
				+ button("GameplayButton") + button("VideoButton") + button("SoundButton") + button("NetworkButton")
				+ button("OptionsPreviousButton") + "} Frame \"FRAME\" \"GameplayPanel\" { }"
				+ "Frame \"FRAME\" \"VideoPanel\" { Frame \"TEXT\" \"OcclusionLabel\" { Height 0.01, "
				+ "SetPoint TOPLEFT, \"OptionsPanel\", TOPLEFT, 0.024, -0.3, FrameFont \"MasterFont\", 0.011, \"\", }"
				+ "Frame \"POPUPMENU\" \"EscOptionsWindowModeMenu\" { Width 0.14, Height 0.026, PopupButtonInset 0.01, "
				+ "PopupTitleFrame \"ModeTitle\", PopupMenuFrame \"ModeList\", "
				+ "Frame \"GLUETEXTBUTTON\" \"ModeTitle\" { Width 0.12, Height 0.026, ButtonText \"ModeTitleText\", "
				+ "Frame \"TEXT\" \"ModeTitleText\" { FrameFont \"MasterFont\", 0.011, \"\", } } "
				+ "Frame \"MENU\" \"ModeList\" { FrameFont \"MasterFont\", 0.011, \"\", MenuItemHeight 0.014, "
				+ "MenuBorder 0.009, MenuItem \"NONE\", -2, } } }"
				+ "Frame \"FRAME\" \"SoundPanel\" { } Frame \"FRAME\" \"NetworkPanel\" { }"
				+ "Frame \"FRAME\" \"BottomButtonPanel\" { " + button("OptionsOKButton") + button("OptionsCancelButton")
				+ "} }\nFrame \"GLUECHECKBOX\" \"EscMenuCheckBoxTemplate\" { Width 0.024, Height 0.024, }\n"
				+ "Frame \"TEXT\" \"EscMenuLabelTextTemplate\" { FrameFont \"MasterFont\", 0.011, \"\", }\n";
		final DataSource files = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getName().equals("getResourceAsStream") ? new ByteArrayInputStream(
						("first.toc".equals(arguments[0]) ? "first.fdf" : frames).getBytes(StandardCharsets.UTF_8))
						: method.getReturnType() == boolean.class ? (Object) true : null);
		GameUI.readTOCFile(files, stage.root.getTemplates(), "first.toc");
		final SimpleFrame holder = (SimpleFrame) stage.root.createSimpleFrame("Holder", stage.root, 0);
		final GameOptionsDialog dialog = new GameOptionsDialog(stage.root, stage.viewport, holder,
				stage.root.createFrame("Backing", holder, 0, 0), new GameOptionsDialog.Host() {
					@Override
					public void closed() {
					}

					@Override
					public void applied() {
					}

					@Override
					public void tip(final UIFrame control, final String text) {
						GraphicsSwitchesTest.this.tips.put(control, text);
					}
				}, true, true);
		dialog.prepare();
		return dialog;
	}

	@Test
	void noneIsOfferedBeforeItsFeatureIsThere() throws IOException {
		final boolean[] available = { GameOptions.availableHdWaterDetail(), GameOptions.availableGroundGrass(),
				GameOptions.availableAmbientOcclusion(), GameOptions.availableDepthOfField(),
				GameOptions.availableReforgedParticles() };
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			dialog(stage);
			for (int i = 0; i < NAMES.length; i++) {
				if (!available[i]) {
					assertNull(stage.root.getFrameByName(NAMES[i], 0), NAMES[i]);
				}
			}
		}
	}

	@Test
	void theWaterDetailIsOfferedWhereItCanBeDrawn() throws IOException {
		this.pixelUnits = 16;
		this.units = 32;
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			Gdx.gl = Gdx.gl30;
			final GameOptionsDialog dialog = dialog(stage);
			final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName("SmashWaterDetail", 0);
			GameOptions.get().noteStartedReforged(false);
			TestObjects.call(dialog, "openVideo", new Class<?>[0]);
			assertFalse(box.isVisible());
			assertFalse(stage.root.getFrameByName("SmashWaterDetailLabel", 0).isVisible());

			GameOptions.get().noteStartedReforged(true);
			TestObjects.call(dialog, "openVideo", new Class<?>[0]);
			assertTrue(box.isVisible());
			assertTrue(stage.root.getFrameByName("SmashWaterDetailLabel", 0).isVisible());
			assertFalse(box.isChecked());
			box.setChecked(true);
			TestObjects.call(dialog, "writeVideo", new Class<?>[0]);
			assertTrue(GameOptions.get().isHdWaterDetail());
		}
	}

	@Test
	void aGameOffersTheThreeWaysTheWindowCanStand() throws IOException {
		final Application app = Gdx.app;
		final WindowMode[] mode = { WindowMode.FULLSCREEN };
		final int[] changes = new int[1];
		Gdx.app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { Application.class, FullscreenSwitch.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getType":
						return Application.ApplicationType.Desktop;
					case "windowMode":
						return mode[0];
					case "setWindowMode":
						mode[0] = (WindowMode) args[0];
						changes[0]++;
						return null;
					default:
						return null;
					}
				});
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final GameOptionsDialog dialog = dialog(stage);
			final PopupMenuFrame popup = (PopupMenuFrame) stage.root.getFrameByName("EscOptionsWindowModeMenu", 0);
			final StringFrame title = (StringFrame) ((GlueTextButtonFrame) popup.getPopupTitleFrame()).getButtonText();
			TestObjects.call(dialog, "openVideo", new Class<?>[0]);
			assertEquals(LauncherText.inGame("options_fullscreen"), title.getText());
			TestObjects.call(dialog, "writeVideo", new Class<?>[0]);
			assertEquals(0, changes[0], "nothing was chosen");
			for (final WindowMode next : new WindowMode[] { WindowMode.BORDERLESS, WindowMode.WINDOW,
					WindowMode.FULLSCREEN }) {
				popup.onClickItem(0, next.ordinal());
				assertEquals(LauncherText.inGame(next.label), title.getText());
				TestObjects.call(dialog, "writeVideo", new Class<?>[0]);
				assertSame(next, mode[0]);
			}
		}
		finally {
			Gdx.app = app;
		}
	}

	@Test
	void theWaterDetailNeedsRoomForItsTextures() {
		this.pixelUnits = samplers(TerrainShaders.Water.frag);
		this.units = this.pixelUnits + samplers(TerrainShaders.Water.vert());
		assertTrue(GameOptions.availableHdWaterDetail());
		this.pixelUnits--;
		assertFalse(GameOptions.availableHdWaterDetail());
		this.pixelUnits++;
		this.units--;
		assertFalse(GameOptions.availableHdWaterDetail());
	}

	@Test
	void theShadowsOfPointLightsAreNotOffered() throws IOException {
		this.pixelUnits = TerrainShaders.GROUND_PIXEL_TEXTURES + 1;
		this.units = PointShadowManager.FIRST_UNIT + 1;
		assertTrue(GameOptions.availablePointShadows());
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			Gdx.gl = Gdx.gl30;
			dialog(stage);
			assertNull(stage.root.getFrameByName("SmashPointShadows", 0));
		}
		this.units--;
		assertFalse(GameOptions.availablePointShadows());
		this.units++;
		this.pixelUnits--;
		assertFalse(GameOptions.availablePointShadows());
	}

	@Test
	void pointLightsCastShadowsOnlyWhereAsked() {
		assertFalse(GameOptions.get().isPointShadows());
		GameOptions.get().setPointShadows(true);
		assertTrue(GameOptions.get().save());
		forget();
		assertTrue(GameOptions.get().isPointShadows());
	}

	private static int samplers(final String shader) {
		return shader.split("uniform sampler", -1).length - 1;
	}

	private static void add(final GameOptionsDialog dialog, final boolean packageOnly, final String name,
			final Predicate<GameOptions> get, final BiConsumer<GameOptions, Boolean> set) {
		TestObjects.call(dialog, "addGraphicsSwitch", new Class<?>[] { boolean.class, boolean.class, String.class,
				String.class, Predicate.class, BiConsumer.class, GameOptions.Feature.class }, true, packageOnly, name,
				"options_hdr", get, set, null);
	}

	@Test
	void theClassicGraphicsGetOnlyTheOnesThatAreNotOfAPackage() throws IOException {
		for (final int height : new int[] { 1200, 700 }) {
			try (InterfaceStage stage = new InterfaceStage(1600, height, 1f)) {
				final GameOptionsDialog dialog = dialog(stage);
				add(dialog, true, "OfPackage", GameOptions::isGroundGrass, GameOptions::setGroundGrass);
				add(dialog, false, "OfAll", GameOptions::isDepthOfField, GameOptions::setDepthOfField);
				final CheckBoxFrame ofPackage = (CheckBoxFrame) stage.root.getFrameByName("OfPackage", 0);
				final CheckBoxFrame ofAll = (CheckBoxFrame) stage.root.getFrameByName("OfAll", 0);
				final UIFrame above = stage.root.getFrameByName("SmashEdgeSmoothing", 0);

				GameOptions.get().noteStartedReforged(false);
				TestObjects.call(dialog, "openVideo", new Class<?>[0]);
				assertFalse(ofPackage.isVisible());
				assertFalse(stage.root.getFrameByName("OfPackageLabel", 0).isVisible());
				assertTrue(ofAll.isVisible());
				assertEquals(above.getFramePointY(FramePoint.BOTTOM), ofAll.getFramePointY(FramePoint.TOP), 0.01f);
				ofPackage.setChecked(true);
				ofAll.setChecked(true);
				TestObjects.call(dialog, "writeVideo", new Class<?>[0]);
				assertFalse(GameOptions.get().isGroundGrass());
				assertTrue(GameOptions.get().isDepthOfField());

				GameOptions.get().noteStartedReforged(true);
				TestObjects.call(dialog, "openVideo", new Class<?>[0]);
				assertTrue(ofPackage.isVisible());
				assertFalse(ofPackage.isChecked());
				assertEquals(ofPackage.getFramePointY(FramePoint.BOTTOM), ofAll.getFramePointY(FramePoint.TOP), 0.01f);
				GameOptions.get().setDepthOfField(false);
			}
		}
	}

	@Test
	void ambientOcclusionIsOfferedWhereItCanBeDrawn() throws IOException {
		final com.badlogic.gdx.Application app = Gdx.app;
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final GameOptionsDialog dialog = dialog(stage);
			final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName("SmashAmbientOcclusion", 0);
			GameOptions.get().noteStartedReforged(true);
			TestObjects.call(dialog, "openVideo", new Class<?>[0]);
			assertTrue(box.isVisible());
			assertFalse(box.isChecked());
			GameOptions.get().noteStartedReforged(false);
			TestObjects.call(dialog, "openVideo", new Class<?>[0]);
			assertFalse(box.isVisible());

			GameOptions.get().noteStartedReforged(true);
			GameOptions.get().noteRefused(GameOptions.Feature.AMBIENT_OCCLUSION);
			assertFalse(GameOptions.availableAmbientOcclusion());
			TestObjects.call(dialog, "openVideo", new Class<?>[0]);
			assertTrue(box.isVisible());
			assertFalse(box.isEnabled());
			forget();
			assertTrue(GameOptions.availableAmbientOcclusion());
			Gdx.app = app(com.badlogic.gdx.Application.ApplicationType.Android);
			assertFalse(GameOptions.availableAmbientOcclusion());
			Gdx.app = app(com.badlogic.gdx.Application.ApplicationType.Desktop);
			assertTrue(GameOptions.availableAmbientOcclusion());
		}
		finally {
			Gdx.app = app;
		}
	}

	/** What a measured run changes takes effect at once, and neither a save meanwhile nor the end of the run keeps it. */
	@Test
	void whatAMeasuredRunSetsIsNeverSaved() {
		final GameOptions options = GameOptions.get();
		options.setEdgeSmoothing(true);
		options.setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		options.save();
		options.measure(measured -> {
			measured.setEdgeSmoothing(false);
			measured.setAmbientOcclusion(true);
			measured.setUnitShadows(false);
		});
		options.measure(measured -> measured.setUnitShadows(true));
		options.measure(measured -> measured.setUnitShadows(false));
		options.setGamma(70);
		options.save();
		assertFalse(options.isEdgeSmoothing());
		assertTrue(options.isAmbientOcclusion());
		assertFalse(options.isUnitShadows());
		forget();
		assertTrue(GameOptions.get().isEdgeSmoothing());
		assertFalse(GameOptions.get().isAmbientOcclusion());
		assertEquals(GameOptions.UNIT_SHADOWS_FULL, GameOptions.get().getUnitShadowMode());
		assertEquals(70, GameOptions.get().getGamma());

		options.endMeasuring();
		assertTrue(options.isEdgeSmoothing());
		assertFalse(options.isAmbientOcclusion());
		assertEquals(GameOptions.UNIT_SHADOWS_FULL, options.getUnitShadowMode());
	}

	/** Each switch of the page, with what the player had chosen before the device refused it. */
	@SuppressWarnings("unchecked")
	@Test
	void whatTheDeviceRefusesIsGreyedOutAndSaysWhy() throws IOException {
		this.pixelUnits = 32;
		this.units = 64;
		final Object[][] switches = {
				{ "SmashEdgeSmoothing", GameOptions.Feature.EDGE_SMOOTHING,
						(BiConsumer<GameOptions, Boolean>) GameOptions::setEdgeSmoothing,
						(Predicate<GameOptions>) GameOptions::isEdgeSmoothing },
				{ "SmashWaterDetail", GameOptions.Feature.WATER_DETAIL,
						(BiConsumer<GameOptions, Boolean>) GameOptions::setHdWaterDetail,
						(Predicate<GameOptions>) GameOptions::isHdWaterDetail },
				{ "SmashAmbientOcclusion", GameOptions.Feature.AMBIENT_OCCLUSION,
						(BiConsumer<GameOptions, Boolean>) GameOptions::setAmbientOcclusion,
						(Predicate<GameOptions>) GameOptions::isAmbientOcclusion } };
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			Gdx.gl = Gdx.gl30;
			final GameOptionsDialog dialog = dialog(stage);
			GameOptions.get().noteStartedReforged(true);
			for (final Object[] one : switches) {
				final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName((String) one[0], 0);
				((BiConsumer<GameOptions, Boolean>) one[2]).accept(GameOptions.get(), true);
				this.tips.clear();
				TestObjects.call(dialog, "openVideo", new Class<?>[0]);
				assertTrue(box.isEnabled() && box.isChecked(), box.getName());
				assertNull(this.tips.get(box), box.getName());

				GameOptions.get().noteRefused((GameOptions.Feature) one[1]);
				TestObjects.call(dialog, "openVideo", new Class<?>[0]);
				assertTrue(box.isVisible(), box.getName());
				assertFalse(box.isEnabled() || box.isChecked(), box.getName());
				assertEquals(LauncherText.inGame("options_refused_tip"), this.tips.get(box));
				final float x = (box.getFramePointX(FramePoint.LEFT) + box.getFramePointX(FramePoint.RIGHT)) / 2;
				final float y = (box.getFramePointY(FramePoint.TOP) + box.getFramePointY(FramePoint.BOTTOM)) / 2;
				assertSame(box, box.getFrameChildUnderMouse(x, y), "the mouse finds it for the tip");
				assertNull(box.touchDown(x, y, 0), "but does not press it");
				TestObjects.call(dialog, "writeVideo", new Class<?>[0]);
				assertTrue(((Predicate<GameOptions>) one[3]).test(GameOptions.get()), "the choice stays");
			}
		}
	}

	private static com.badlogic.gdx.Application app(final com.badlogic.gdx.Application.ApplicationType type) {
		return (com.badlogic.gdx.Application) Proxy.newProxyInstance(GraphicsSwitchesTest.class.getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Application.class },
				(proxy, method, args) -> "getType".equals(method.getName()) ? type : null);
	}
}

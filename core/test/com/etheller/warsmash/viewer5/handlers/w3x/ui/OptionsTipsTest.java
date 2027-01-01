package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;

/** The tool tips of the check boxes in the Options of a game. */
class OptionsTipsTest {
	private Application app;
	private Input input;
	private Object optionsBefore;
	private final Map<UIFrame, String> tips = new LinkedHashMap<>();

	@BeforeEach
	void onADesktop() {
		this.app = Gdx.app;
		this.input = Gdx.input;
		Gdx.app = (Application) java.lang.reflect.Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class },
				(proxy, method, arguments) -> method.getName().equals("getType") ? Application.ApplicationType.Desktop
						: null);
		Gdx.input = InterfaceStage.nothing(Input.class);
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>());
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);
	}

	@AfterEach
	void restore() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
		Gdx.app = this.app;
		Gdx.input = this.input;
	}

	private static String button(final String name) {
		return "Frame \"GLUETEXTBUTTON\" \"" + name + "\" { Width 0.1, Height 0.02, }";
	}

	private static String text(final String name) {
		return "Frame \"TEXT\" \"" + name + "\" { FrameFont \"MasterFont\", 0.011, \"\", }";
	}

	private static InterfaceStage stage(final int width, final int height) {
		final String frames = "Frame \"FRAME\" \"Backing\" { }\n" //
				+ "Frame \"FRAME\" \"EscMenuOptionsPanel\" { Frame \"FRAME\" \"OptionsPanel\" { "
				+ button("GameplayButton") + button("VideoButton") + button("SoundButton") + button("NetworkButton")
				+ button("OptionsPreviousButton") + "} Frame \"FRAME\" \"GameplayPanel\" { "
				+ "Frame \"GLUECHECKBOX\" \"HealthBarsCheckBox\" { Width 0.02, Height 0.02, "
				+ "SetPoint TOPLEFT, \"OptionsPanel\", TOPLEFT, 0.024, -0.1, } }"
				+ "Frame \"FRAME\" \"VideoPanel\" { " + text("OcclusionLabel") + " }"
				+ "Frame \"FRAME\" \"SoundPanel\" { Frame \"GLUECHECKBOX\" \"SoundCheckBox\" { Width 0.02, Height 0.02, } }"
				+ "Frame \"FRAME\" \"NetworkPanel\" { } Frame \"FRAME\" \"BottomButtonPanel\" { "
				+ button("OptionsOKButton") + button("OptionsCancelButton") + "} }\n"
				+ "Frame \"GLUECHECKBOX\" \"EscMenuCheckBoxTemplate\" { Width 0.02, Height 0.02, }\n"
				+ text("EscMenuLabelTextTemplate") + "\n" + text("EscMenuButtonTextTemplate") + "\n"
				+ "Frame \"GLUETEXTBUTTON\" \"EscMenuButtonTemplate\" { }\n" //
				+ "Frame \"FRAME\" \"SmashToolTip\" { " + text("SmashToolTipText") + text("SmashUberTipText")
				+ text("SmashToolTipInfoText") + "}\n" //
				+ "Frame \"FRAME\" \"SmashHoverTip\" { " + text("SmashHoverTipText") + "}\n"
				+ "Frame \"SIMPLEFRAME\" \"SmashToolTipIconResource\" { "
				+ "Texture \"SmashToolTipIconResourceBackdrop\" { File \"icon.blp\", } "
				+ "String \"SmashToolTipIconResourceLabel\" { Font \"MasterFont\", 0.011, Text \"\", } }\n";
		return new InterfaceStage(width, height, 1f, frames, new Element("skin", null));
	}

	private GameOptionsDialog options(final InterfaceStage stage) {
		TestObjects.set(stage.ui, "tooltips", new MeleeUITooltips(stage.ui));
		stage.ui.tooltips.createTooltips();
		final SimpleFrame holder = (SimpleFrame) stage.root.createSimpleFrame("Holder", stage.root, 0);
		stage.root.add(holder);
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
						OptionsTipsTest.this.tips.put(control, text);
						stage.ui.tooltips.setMenuTip(control, text);
					}
				}, true, true);
		dialog.prepare();
		return dialog;
	}

	@Test
	void everyBoxButThoseOfTheSoundPageHasAText() {
		try (InterfaceStage stage = stage(1600, 1200)) {
			options(stage);
			for (final String name : new String[] { "HealthBarsCheckBox", "CinematicPortraitsCheckBox",
					"NewHeroBarsCheckBox", "TeamHealthBarsCheckBox", "GoldmineCounterCheckBox",
					"CooldownNumbersCheckBox", "DamageNumbersCheckBox", "SmashDamagedHealthBars", "SmashAllyHealthBars",
					"SmashEnemyHealthBars", "SmashSideHealthBars", "SmashSmoothZoom", "SmashKeepReplays", "SmashShowClock", "SmashShowActions",
					"SmashEdgeSmoothing" }) {
				final String tip = this.tips.get(stage.root.getFrameByName(name, 0));
				assertTrue((tip != null) && tip.contains(" "), name + ": " + tip);
			}
			assertFalse(this.tips.containsKey(stage.root.getFrameByName("SoundCheckBox", 0)));
			for (final UIFrame control : this.tips.keySet()) {
				assertTrue(control instanceof CheckBoxFrame);
			}
		}
	}

	@Test
	void theTipStandsOverItsBoxOnTheScreenAndGoesWithIt() {
		for (final int[] size : new int[][] { { 1600, 1200 }, { 2400, 1080 }, { 1000, 1200 } }) {
			for (final boolean enhanced : new boolean[] { true, false }) {
				try (InterfaceStage stage = stage(size[0], size[1])) {
					GameOptions.get().setEnhancedTooltips(enhanced);
					final GameOptionsDialog dialog = options(stage);
					dialog.show();
					TestObjects.call(dialog, "openGameplay", new Class<?>[0]);
					stage.root.positionBounds(stage.root, stage.viewport);
					final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName("HealthBarsCheckBox", 0);
					final Rectangle over = box.getRenderBounds();
					stage.ui.tooltips.setPointer(over.x + (over.width / 2));
					stage.ui.tooltips.loadFrameTooltip(box);

					assertTrue(stage.ui.tooltipFrame.isVisible());
					final StringFrame text = (StringFrame) stage.root.getFrameByName("SmashToolTipText", 0);
					assertEquals(LauncherText.inGame("options_health_bars_tip"), text.getText());
					final Rectangle tip = ((AbstractRenderableFrame) stage.ui.tooltipFrame).getRenderBounds();
					final Rectangle screen = stage.screen();
					assertTrue(tip.y >= (over.y + over.height), tip + " over " + over);
					assertTrue((tip.width > 0) && (tip.height > 0) && (tip.x >= screen.x)
							&& ((tip.x + tip.width) <= (screen.x + screen.width))
							&& ((tip.y + tip.height) <= (screen.y + screen.height)), tip + " on " + screen);
					stage.ui.tooltips.hideTipOfGoneControl();
					assertTrue(stage.ui.tooltipFrame.isVisible());
					TestObjects.call(dialog, "showOptionsPanel", new Class<?>[0]);
					stage.ui.tooltips.hideTipOfGoneControl();
					assertFalse(stage.ui.tooltipFrame.isVisible());
				}
			}
		}
	}

	@Test
	void aTipOfTheGameIsNotLiftedOverTheMenu() {
		try (InterfaceStage stage = stage(1600, 1200)) {
			final GameOptionsDialog dialog = options(stage);
			final SimpleFrame menu = new SimpleFrame("Menu", stage.root);
			TestObjects.set(stage.ui, "smashEscMenu", menu);
			stage.ui.tooltipFrame.setVisible(true);
			assertFalse(stage.ui.isTipOfWindow());
			dialog.show();
			TestObjects.call(dialog, "openGameplay", new Class<?>[0]);
			stage.root.positionBounds(stage.root, stage.viewport);
			stage.ui.tooltips.loadFrameTooltip(stage.root.getFrameByName("HealthBarsCheckBox", 0));
			assertTrue(stage.ui.isTipOfWindow());
			menu.setVisible(false);
			assertFalse(stage.ui.isTipOfWindow());
		}
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

class ScriptDialogDimTest {
	/** The defeat dialog a game was left from stays open; the dim under it must not reach the score screen. */
	@Test
	void theScoreScreenIsNotDimmedForADialogLeftOpen() {
		final MeleeUI ui = MadeInterface.ui();
		final CScriptDialog dialog = TestObjects.allocate(CScriptDialog.class);
		TestObjects.set(dialog, "visible", true);
		final List<CScriptDialog> dialogs = new ArrayList<>();
		dialogs.add(dialog);
		TestObjects.set(ui, "scriptDialogs", dialogs);
		final MeleeScoreScreen scoreScreen = TestObjects.allocate(MeleeScoreScreen.class);
		TestObjects.set(ui, "scoreScreen", scoreScreen);
		final MeleeUICinematics cinematics = TestObjects.allocate(MeleeUICinematics.class);
		TestObjects.set(cinematics, "ui", ui);
		TestObjects.set(cinematics, "interfaceShown", true);
		assertTrue(cinematics.isScriptDialogDim());
		TestObjects.set(cinematics, "interfaceShown", false);
		assertTrue(cinematics.isScriptDialogDim());
		TestObjects.set(scoreScreen, "frame", new SimpleFrame("ScoreScreenFrame", null));
		assertFalse(cinematics.isScriptDialogDim());
	}

	/** Measured on 1.29: the result dialogs both stop the game and switch the interface off; either alone darkens. */
	@Test
	void onlyTheResultDialogsLeaveTheWorldBright() {
		for (int i = 0; i < 4; i++) {
			final MeleeUI ui = MadeInterface.ui();
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "pauseSources", i & 1);
			TestObjects.set(ui, "war3MapViewer", viewer);
			TestObjects.set(ui, "userUIEnabled", (i & 2) == 0);
			assertEquals(i == 3, TestObjects.call(ui, "isStoppedForResult", new Class<?>[0]));
		}
	}

	@Test
	void theFirstButtonIsMarked() {
		try (InterfaceStage stage = new InterfaceStage(1280, 720, 1)) {
			final CScriptDialog dialog = stage.messages.createScriptDialog(null);
			for (int time = 0; time < 2; time++) {
				final List<Color> colors = new ArrayList<>();
				for (int i = 0; i < 3; i++) {
					final GlueTextButtonFrame button = stage.messages
							.createScriptDialogButton(dialog, "Button " + i, (char) 0).getButtonFrame();
					button.mouseEnter(null, null);
					button.mouseExit(null, null);
					colors.add(((StringFrame) button.getButtonText()).getColor());
				}
				final Color plain = new Color(0.99f, 0.827f, 0.0705f, 1);
				assertEquals(List.of(Color.WHITE, plain, plain), colors);
				stage.messages.clearDialog(dialog);
			}
		}
	}
}

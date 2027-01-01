package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraBlockers;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandButtonEffect;

class ScriptUiStateTest {
	@Test
	void everythingIsShownAndActiveUntilAScriptSaysOtherwise() {
		final ScriptUiState state = new ScriptUiState();
		assertTrue(state.isTerrainShown());
		assertTrue(state.isSkyBoxShown());
		assertTrue(state.isClientActive());
		assertTrue(state.isSelectionEnabled());
		assertFalse(state.isPauseThematicMusicOnFocusLost());
		assertNull(state.getMinimapTerrainTexture());
		assertTrue(state.getCommandButtonEffects().isEmpty());
	}

	@Test
	void theSwitchesKeepWhatWasSet() {
		final ScriptUiState state = new ScriptUiState();
		state.setTerrainShown(false);
		state.setSkyBoxShown(false);
		state.setClientActive(false);
		state.setSelectionEnabled(false);
		assertFalse(state.isTerrainShown());
		assertFalse(state.isSkyBoxShown());
		assertFalse(state.isClientActive());
		assertFalse(state.isSelectionEnabled());
	}

	@Test
	void theMusicIsHeldOnlyWhenTheMapAskedForItAndTheFocusIsLost() {
		final ScriptUiState state = new ScriptUiState();
		state.setClientActive(false);
		assertFalse(state.isMusicHeldByFocus());
		state.setPauseThematicMusicOnFocusLost(true);
		assertTrue(state.isMusicHeldByFocus());
		state.setClientActive(true);
		assertFalse(state.isMusicHeldByFocus());
	}

	@Test
	void aLoadedGameHasTheSwitchesOfTheSavedOne() {
		final ScriptUiState state = new ScriptUiState();
		state.getSwitches().selectionEnabled = false;
		state.getSwitches().minShadowPointLights = 3;
		state.getSwitches().cameraFocalDistance = 1200;
		state.getSwitches().depthOfFieldScale = 500;
		state.getSwitches().setCameraBlocker(new Rectangle(0, 0, 512, 512), true);
		state.setCursorEnabled(false);
		state.setSelectionEnabled(false);
		state.setSelectionCircleEnabled(false);
		state.setTargetIndicatorEnabled(false);
		state.setTerrainShown(false);
		state.setSkyBoxShown(false);
		state.setPauseThematicMusicOnFocusLost(true);
		state.setMinimapTerrainTexture("map.blp");
		state.addCommandButtonEffect(CommandButtonEffect.upgrade(7));
		final SavedInterfaceState saved = new SavedInterfaceState();
		state.capture(saved);
		final ScriptUiState loaded = new ScriptUiState();
		final List<CameraBlockers> toCamera = new ArrayList<>();
		loaded.setCameraBlockerRestore(toCamera::add);
		loaded.restore(saved);
		assertNotNull(toCamera.get(0));
		assertFalse(loaded.getSwitches().selectionEnabled);
		assertEquals(3, loaded.getMinShadowPointLights());
		assertEquals(1200, loaded.getCameraFocalDistance());
		assertEquals(500, loaded.getDepthOfFieldScale());
		assertFalse(loaded.isCursorEnabled());
		assertFalse(loaded.isSelectionEnabled());
		assertFalse(loaded.isSelectionCircleEnabled());
		assertFalse(loaded.isTargetIndicatorEnabled());
		assertFalse(loaded.isTerrainShown());
		assertFalse(loaded.isSkyBoxShown());
		assertTrue(loaded.isPauseThematicMusicOnFocusLost());
		assertEquals("map.blp", loaded.getMinimapTerrainTexture());
		assertEquals(state.getCommandButtonEffects(), loaded.getCommandButtonEffects());
	}

	/** A viewer without a map: a cinematic it did play would fail for want of a model. */
	private static War3MapViewer viewer(final ScriptUiState state) {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", state);
		TestObjects.set(viewer, "exitAfterCinematic", new ExitHold());
		return viewer;
	}

	@Test
	void cinematicsTheMapSwitchedOffAreNotPlayedInALoadedGameEither() {
		final ScriptUiState state = new ScriptUiState();
		viewer(state).setModelCinematicsEnabled(false);
		final SavedInterfaceState saved = new SavedInterfaceState();
		state.capture(saved);
		final ScriptUiState loaded = new ScriptUiState();
		loaded.restore(saved);
		assertFalse(loaded.getSwitches().modelCinematicsEnabled);
		final War3MapViewer viewer = viewer(loaded);
		viewer.playModelCinematicAtPosition("a.mdx", 0, 0, 0, 0);
		assertEquals(0, viewer.getModelCinematicShotCount());
		viewer.setModelCinematicsEnabled(true);
		assertThrows(NullPointerException.class, () -> viewer.playModelCinematicAtPosition("a.mdx", 0, 0, 0, 0));
	}
}

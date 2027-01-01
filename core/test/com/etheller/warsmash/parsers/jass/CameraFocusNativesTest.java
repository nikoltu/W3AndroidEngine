package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

class CameraFocusNativesTest {
	private final JassProgram program = new JassProgram();

	private void call(final String name, final double value) {
		this.program.getJassNativeManager().getUndeclaredNative(name).call(
				Collections.singletonList(RealJassValue.of(value)), this.program.getGlobalScope(),
				TriggerExecutionScope.EMPTY);
	}

	@Test
	void aScriptFocusesTheCameraAndTakesTheBlurAway() throws Exception {
		final ScriptUiState state = new ScriptUiState();
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", state);
		this.program.getGlobalScope().registerHandleType("location");
		final Constructor<?> constructor = CampaignNatives.class.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(this.program, viewer, null), "registerCamera", new Class<?>[0]);
		assertFalse(state.isCameraFocused());
		call("CameraSetFocalDistance", 1200);
		assertFalse(state.isCameraFocused());
		call("CameraSetDepthOfFieldScale", 500);
		assertTrue(state.isCameraFocused());
		assertEquals(1200, state.getCameraFocalDistance());
		assertEquals(500, state.getDepthOfFieldScale());
		assertEquals(1200, state.getSwitches().cameraFocalDistance);
		assertEquals(500, state.getSwitches().depthOfFieldScale);
		call("CameraSetFocalDistance", -1);
		assertFalse(state.isCameraFocused());
		call("CameraSetFocalDistance", 1200);
		call("CameraSetDepthOfFieldScale", 0);
		assertFalse(state.isCameraFocused());
	}
}

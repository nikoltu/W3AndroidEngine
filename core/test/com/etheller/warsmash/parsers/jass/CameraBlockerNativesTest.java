package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** A map script keeps the camera of the player out of an area, and still moves it there itself. */
class CameraBlockerNativesTest {
	private final JassProgram program = new JassProgram();
	private int tick;
	private GameCameraManager camera;

	@BeforeEach
	void makeNatives() {
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		this.camera = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		this.camera.target = new Vector3();
		TestObjects.set(this.camera, "position", new Vector3());
		this.camera.setStepClock(() -> this.tick, (x, y) -> 0);
		steps(1);
		for (final String type : new String[] { "location", "camerasetup" }) {
			this.program.getGlobalScope().registerHandleType(type);
		}
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(environment, "war3MapViewer", viewer);
		final WarsmashUI ui = (WarsmashUI) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> this.camera);
		TestObjects.set(environment, "meleeUI", ui);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(environment, "simulation", game);
		new CameraNatives(environment).register();
		TestObjects.set(viewer, "simulation", game);
		ReforgedMiscNatives.register(this.program, viewer, ui);
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			this.camera.syncToGameStep();
		}
	}

	private JassValue call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(StagedNatives.value(argument));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	@Test
	void aBlockerOfAScriptHoldsThePlayerBackButNotTheScript() {
		final Rectangle rect = new Rectangle(0, 0, 512, 512);
		call("AddCameraBlocker", rect);
		this.camera.jumpTo(100, 250);
		assertEquals(0, this.camera.target.x);
		call("SetCameraPosition", 256.0, 256.0);
		steps(3);
		assertEquals(256, this.camera.target.x);
		call("PanCameraTo", 200.0, 300.0);
		steps(20);
		assertEquals(200, this.camera.target.x);
		call("PanCameraToTimed", 300.0, 300.0, 0.5);
		steps(20);
		assertEquals(300, this.camera.target.x);
		call("EnableCameraBlocker", rect, false);
		this.camera.jumpTo(100, 250);
		assertEquals(100, this.camera.target.x);
		call("EnableCameraBlocker", rect, true);
		this.camera.jumpTo(90, 250);
		assertEquals(0, this.camera.target.x);
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.Iterator;
import java.util.List;
import java.util.function.LongSupplier;
import com.etheller.warsmash.viewer5.gl.GpuTimes;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.util.War3ID;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.lan.LanRejoin;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.FogStyle;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer.FastForwardListener;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer.UnitIndicator;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * The frame of a map viewer: simulation steps, fast forward, and drawing the world.
 */
final class MapViewerUpdate {
	/** The game work of a frame after which a game that fell behind makes no more extra steps. */
	static final long EXTRA_STEP_BUDGET_NANOS = 3_000_000L;

	private MapViewerUpdate() {
	}

	static void updateStackedSounds(final War3MapViewer viewer, final float deltaTime) {
		final Camera camera = viewer.worldScene.camera;
		float targetX = camera.location.x;
		float targetY = camera.location.y;
		final Vector3 forward = viewer.stackedSoundsForward.set(camera.directionZ).scl(-1);
		if (forward.z < -0.01f) {
			final float distance = (viewer.terrain.getGroundHeight(targetX, targetY) - camera.location.z) / forward.z;
			targetX += forward.x * distance;
			targetY += forward.y * distance;
		}
		viewer.stackedSounds.update(targetX, targetY, camera.directionX.x, camera.directionX.y, deltaTime,
				viewer.ownUnitLookup);
	}

	static boolean isOwnUnitIn(final War3MapViewer viewer, final float minX, final float minY, final float maxX,
			final float maxY) {
		for (final RenderUnit unit : viewer.units) {
			if ((unit.getX() >= minX) && (unit.getX() <= maxX) && (unit.getY() >= minY) && (unit.getY() <= maxY)
					&& unit.isAliveAndOf(viewer.localPlayerIndex)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Plays the game on to the step without drawing it, as a replay skips ahead or a player comes back to a network
	 * game: as many steps a frame as fit in {@link LanRejoin#FRAME_NANOS}, so the interface still answers. The skipped
	 * steps make no missiles, effects or sounds, only the last one does, with what still lasts of the steps before (a
	 * buff's art, a missile in the air); the game then goes on drawn, at its own speed. whenReached is told at the
	 * step, or where the game cannot go further (the end of a replay).
	 */
	static void fastForwardTo(final War3MapViewer viewer, final int tick, final FastForwardListener whenReached) {
		viewer.fastForwardTarget = tick;
		viewer.fastForwardReached = whenReached;
		viewer.fastForwardSteps = 0;
		viewer.fastForwardNanos = 0;
	}

	static void fastForwardSteps(final War3MapViewer viewer) {
		fastForwardSteps(viewer, System::nanoTime);
	}

	static void fastForwardSteps(final War3MapViewer viewer, final LongSupplier nanoClock) {
		final long frameStart = nanoClock.getAsLong();
		final long frameEnd = frameStart + LanRejoin.FRAME_NANOS;
		viewer.updateTime = 0;
		viewer.beginSimulationFrame();
		// with the thread on the skip makes its steps there one by one, the thread makes none of its own meanwhile
		viewer.beginFastForwardFrame();
		try {
			fastForwardFrame(viewer, nanoClock, frameStart, frameEnd);
		}
		finally {
			viewer.endFastForwardFrame();
		}
	}

	static void fastForwardFrame(final War3MapViewer viewer, final LongSupplier nanoClock, final long frameStart,
			final long frameEnd) {
		final boolean[] over = new boolean[1];
		viewer.skipPlays(viewer.simulation.getGameTurnTick());
		viewer.runSkippedSteps(() -> over[0] = skipSteps(viewer, nanoClock, frameEnd));
		viewer.sweepSkippedEffects();
		viewer.fastForwardNanos += nanoClock.getAsLong() - frameStart;
		if (over[0]) {
			final FastForwardListener reached = viewer.fastForwardReached;
			viewer.fastForwardTarget = -1;
			viewer.fastForwardReached = null;
			viewer.skipOver();
			if (reached != null) {
				reached.reached(viewer.fastForwardSteps, viewer.fastForwardNanos);
			}
		}
	}

	/**
	 * The steps of one frame of a skip, all on the thread that makes them.
	 *
	 * @return whether the skip is over: the step is reached, or the game cannot go on
	 */
	private static boolean skipSteps(final War3MapViewer viewer, final LongSupplier nanoClock, final long frameEnd) {
		boolean over = viewer.worldHidden;
		long stepStart = nanoClock.getAsLong();
		while (!over && (viewer.simulation.getGameTurnTick() < viewer.fastForwardTarget)) {
			if (viewer.gameEnded
					|| (viewer.gameTurnManager.getLatestCompletedTurn() < viewer.simulation.getGameTurnTick())) {
				over = true;
				break;
			}
			if ((viewer.simulation.getGameTurnTick() + 1) < viewer.fastForwardTarget) {
				viewer.beginSkippedSteps();
			}
			else {
				viewer.endSkippedSteps();
			}
			viewer.runSkippedStep();
			viewer.fastForwardSteps++;
			final long now = nanoClock.getAsLong();
			// no step is begun that would end past the frame's time, if it takes as long as this one
			if (viewer.isGamePausedOnSimulation() || (((now - frameEnd) + (now - stepStart)) >= 0)) {
				break;
			}
			stepStart = now;
		}
		over |= viewer.simulation.getGameTurnTick() >= viewer.fastForwardTarget;
		if (over || viewer.isGamePausedOnSimulation()) {
			// a pause shows the game as it stands
			viewer.endSkippedSteps();
		}
		return over;
	}

	/**
	 * Plays the first steps of the game while the loading screen is still up. The map's script starts in the first
	 * step and its first moments (the units it makes, their first orders and paths, the first fog update) are the
	 * slowest steps of the game, and played in its first frames they froze the picture.
	 *
	 * @return the number of steps played
	 */
	static int playOpeningSteps(final War3MapViewer viewer, final int count) {
		int played = 0;
		while ((played < count) && !viewer.gameEnded && !viewer.worldHidden && !viewer.isGamePausedOnSimulation()
				&& (viewer.gameTurnManager.getLatestCompletedTurn() >= viewer.simulation.getGameTurnTick())) {
			viewer.simulation.update();
			viewer.gameTurnManager.turnCompleted(viewer.simulation.getGameTurnTick());
			MapViewerSaves.runPendingSaveRequests(viewer);
			played++;
		}
		return played;
	}

	static void stepSimulationWithoutRender(final War3MapViewer viewer) {
		viewer.beginSimulationFrame();
		if (viewer.isSimulationThreaded()) {
			stepThreadedWithoutRender(viewer);
			return;
		}
		if (viewer.isGamePausedOnSimulation()) {
			MapViewerSaves.runPendingSaveRequests(viewer);
			viewer.runWhilePaused();
			return;
		}
		if (viewer.worldHidden || viewer.gameEnded) {
			return;
		}
		if (viewer.frameTimeDropped) {
			viewer.frameTimeDropped = false;
		}
		else {
			viewer.updateTime += Gdx.graphics.getRawDeltaTime() * viewer.timeScale;
		}
		final long simulationStart = System.nanoTime();
		while ((viewer.updateTime >= WarsmashConstants.SIMULATION_STEP_TIME) && !viewer.gameEnded
				&& !viewer.isGamePausedOnSimulation()
				&& (viewer.gameTurnManager.getLatestCompletedTurn() >= viewer.simulation.getGameTurnTick())
				&& !viewer.isGamePausedOnSimulation()) {
			viewer.updateTime -= WarsmashConstants.SIMULATION_STEP_TIME;
			viewer.runSimulationUpdate();
			viewer.runTurnCompleted();
			MapViewerSaves.runPendingSaveRequests(viewer);
			if (viewer.updateTime < WarsmashConstants.SIMULATION_STEP_TIME) {
				MapViewerSaves.prepareFirstSave(viewer);
			}
		}
		if (viewer.updateTime > (WarsmashConstants.SIMULATION_STEP_TIME * 3)) {
			viewer.gameTurnManager.framesSkipped(viewer.updateTime / WarsmashConstants.SIMULATION_STEP_TIME);
			viewer.updateTime = 0;
		}
		if (!viewer.gameEnded) {
			playExtraSteps(viewer, simulationStart);
		}
	}

	/**
	 * A game that fell behind the turns it was given plays a few more steps this frame, while the frame's game work
	 * stays short. The frame pace alone only keeps up with the host, so without them a game that once fell behind
	 * would apply every later command that much later. A step is never cut short, and a device too slow for the extra
	 * steps simply makes none (the game runs slower, as it does alone).
	 */
	static void playExtraSteps(final War3MapViewer viewer, final long simulationStart) {
		for (int extra = viewer.gameTurnManager.extraSteps(); extra > 0; extra--) {
			if (viewer.isGamePaused() || viewer.gameEnded) {
				return;
			}
			if ((System.nanoTime() - simulationStart) >= EXTRA_STEP_BUDGET_NANOS) {
				viewer.gameTurnManager.extraStepsLeftOut();
				return;
			}
			PerfStats.stepMark();
			if ((viewer.gameTurnManager.getLatestCompletedTurn() < viewer.simulation.getGameTurnTick())
					|| viewer.isGamePaused()) {
				return;
			}
			PerfStats.stepEnd(PerfStats.Step.TURN);
			viewer.playStep();
		}
	}

	/**
	 * A game not drawn, with the thread on: the frame's steps are made there and waited for, as there is nothing else
	 * to do meanwhile. A pause, a turn not there yet or the game's end stop them there, as the loop above does here.
	 */
	private static void stepThreadedWithoutRender(final War3MapViewer viewer) {
		if (viewer.isGamePausedOnSimulation() || viewer.worldHidden || viewer.gameEnded) {
			viewer.runGrantedSteps(0);
			return;
		}
		if (viewer.frameTimeDropped) {
			viewer.frameTimeDropped = false;
		}
		else {
			viewer.updateTime += Gdx.graphics.getRawDeltaTime() * viewer.timeScale;
		}
		final int due = (int) (viewer.updateTime / WarsmashConstants.SIMULATION_STEP_TIME);
		viewer.updateTime -= due * WarsmashConstants.SIMULATION_STEP_TIME;
		viewer.runGrantedSteps(due);
	}

	/**
	 * Points the world's scenes at the render scale's smaller target; the interface scenes keep the screen.
	 *
	 * @return the scale the world is drawn at, 1 when it is drawn on the screen
	 */
	private static float beginScaledWorld(final War3MapViewer viewer, final boolean allowed) {
		RenderScaler.forgetUnendedFrame();
		float scale = 1f;
		final boolean hdr = viewer.hdrWorld();
		final boolean occlusion = viewer.occludedWorld();
		final boolean focus = !viewer.worldHidden && viewer.focusedWorld();
		if (allowed && ((viewer.renderScale < 1f) || hdr || occlusion || focus)) {
			final Rectangle rect = viewer.worldScene.camera.rect;
			final int width = Math.max(Gdx.graphics.getBackBufferWidth(), (int) Math.ceil(rect.x + rect.width));
			final int height = Math.max(Gdx.graphics.getBackBufferHeight(), (int) Math.ceil(rect.y + rect.height));
			if (viewer.renderScaler.begin(width, height, viewer.renderScale, hdr, occlusion, focus)) {
				scale = viewer.renderScale;
			}
		}
		else if ((viewer.renderScale >= 1f) && !hdr && !occlusion && !focus) {
			viewer.renderScaler.dispose();
		}
		if (!viewer.renderScaler.canOcclude()) {
			GameOptions.get().noteRefused(GameOptions.Feature.AMBIENT_OCCLUSION);
		}
		if (!viewer.renderScaler.canFocus()) {
			GameOptions.get().noteRefused(GameOptions.Feature.DEPTH_OF_FIELD);
		}
		if (allowed) {
			viewer.reportHdr(hdr && viewer.renderScaler.isHdr());
		}
		viewer.worldScene.setRenderScale(scale);
		if (viewer.skyScene != null) {
			viewer.skyScene.setRenderScale(scale);
		}
		return scale;
	}

	static void renderSky(final War3MapViewer viewer) {
		final Camera camera = viewer.worldScene.camera;
		final Camera skyCamera = viewer.skyScene.camera;
		skyCamera.viewport(camera.rect, camera.getBelow());
		skyCamera.perspective(camera.getFov(), camera.getAspect(), 16f, War3MapViewer.SKY_FAR_PLANE);
		skyCamera.setLocation(camera.location);
		skyCamera.setRotation(camera.rotation);
		skyCamera.update();
		viewer.skyInstance.setLocation(camera.location);
		// The sky scene has no fog of its own; it takes the world fog only when the map draws fog over the sky.
		if (viewer.worldScene.fogSettings.drawOverSky) {
			viewer.skyScene.fogSettings.copyFrom(viewer.worldScene.fogSettings);
		}
		else if (viewer.skyScene.fogSettings.style != FogStyle.NONE) {
			viewer.skyScene.fogSettings.style = FogStyle.NONE;
		}
		viewer.skyScene.covered.set(viewer.worldScene.covered);
		viewer.skyScene.startFrame();
		viewer.skyScene.renderOpaque();
		viewer.skyScene.renderTranslucent();
		viewer.worldScene.clearDepth();
	}

	/**
	 * UnitAddIndicator: the unit pulses in the color for a moment.
	 */
	static void addIndicator(final War3MapViewer viewer, final CWidget widget, final int red, final int green, final int blue, final int alpha) {
		if (widget instanceof CUnit) {
			final RenderUnit peer = viewer.getRenderPeer((CUnit) widget);
			if (peer != null) {
				final UnitIndicator indicator = new UnitIndicator();
				indicator.unit = peer;
				indicator.color = new float[] { red / 255f, green / 255f, blue / 255f };
				indicator.strength = alpha / 255f;
				viewer.unitIndicators.add(indicator);
			}
		}
	}

	static void updateUnitIndicators(final War3MapViewer viewer, final float deltaTime) {
		if (viewer.unitIndicators.isEmpty()) {
			return;
		}
		for (final Iterator<UnitIndicator> iterator = viewer.unitIndicators.iterator(); iterator.hasNext();) {
			final UnitIndicator indicator = iterator.next();
			indicator.elapsed += deltaTime;
			final boolean over = indicator.elapsed >= War3MapViewer.UNIT_INDICATOR_SECONDS;
			if (over) {
				iterator.remove();
			}
			// Pulses around the color the game has for the unit, which can change meanwhile.
			final float[] original = vertexColorOf(viewer, indicator.unit.getSimulationUnit());
			if (original == null) {
				continue;
			}
			if (over) {
				indicator.unit.setVertexColoring(viewer, original[0], original[1], original[2], original[3]);
			}
			else {
				final float pulse = indicator.strength
						* (float) Math.abs(Math.sin((indicator.elapsed * Math.PI * 2) / War3MapViewer.UNIT_INDICATOR_PULSE_SECONDS));
				final float[] color = indicator.color;
				indicator.unit.setVertexColoring(viewer, original[0] + ((color[0] - original[0]) * pulse),
						original[1] + ((color[1] - original[1]) * pulse),
						original[2] + ((color[2] - original[2]) * pulse), original[3]);
			}
		}
	}

	/** The unit's color in the frame on screen, null while that does not have the unit. */
	private static float[] vertexColorOf(final War3MapViewer viewer, final CUnit unit) {
		final PresentationClock clock = viewer.getPresentation();
		if (clock == null) {
			final float[] shown = unit.getShownVertexColor();
			return shown != null ? shown : viewer.simulation.getUnitVertexColor(unit);
		}
		final SimFrame frame = clock.frameBefore();
		final int row = frame == null ? -1 : frame.units.indexOf(unit.getHandleId(), unit.getCreationSerial());
		if (row < 0) {
			return null;
		}
		final int color = frame.units.vertexColor[row];
		if (color == 0) {
			return viewer.simulation.getUnitData().getTintingColor(new War3ID(frame.units.typeId[row]));
		}
		return new float[] { ((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f,
				((color >>> 24) & 0xFF) / 255f };
	}

	private static void gpuPart(final War3MapViewer viewer, final GpuTimes.Part part) {
		if (viewer.gpuTimes != null) {
			viewer.gpuTimes.part(part);
		}
	}

	static void render(final War3MapViewer viewer) {
		if (viewer.anyReady) {
			final Scene worldScene = viewer.worldScene;

			PerfStats.mark();
			if (viewer.gpuTimes != null) {
				viewer.getGpuTimeLog().beginFrame(System.nanoTime());
			}
			final boolean fullScreenCinematic = (viewer.modelCinematic != null) && !viewer.modelCinematic.isInGame();
			if (viewer.modelCinematic != null) {
				if (viewer.modelCinematic.isDone()) {
					viewer.modelCinematicOver();
				}
				else {
					viewer.modelCinematic.placeWorldCamera();
				}
			}
			viewer.buffer.frame();
			viewer.emitterStream.setStill(viewer.isGamePaused());
			final boolean terrainShown = viewer.scriptUiState.isTerrainShown();
			worldScene.shadowReceiver = null;
			gpuPart(viewer, GpuTimes.Part.SUN_SHADOWS);
			final boolean unitShadows = !viewer.worldHidden && terrainShown
					&& viewer.dynamicShadowManager.renderUnitShadowMask(viewer.webGL, worldScene, viewer.terrain);
			gpuPart(viewer, GpuTimes.Part.POINT_SHADOWS);
			((W3xSceneLightManager) worldScene.getLightManager()).renderPointShadows(unitShadows);
			gpuPart(viewer, GpuTimes.Part.SKY);
			final float scale = beginScaledWorld(viewer, true);
			// Not before the shadows: a phone's chip would put the cleared screen away and fetch it again.
			if (!viewer.renderScaler.isActive()) {
				viewer.clearScreen();
			}
			worldScene.startFrame();
			if (!viewer.worldHidden && (viewer.skyInstance != null) && viewer.scriptUiState.isSkyBoxShown()) {
				renderSky(viewer);
			}
			// The score screen covers the game: only the interface scenes are drawn.
			PerfStats.end(PerfStats.Section.SHADOWS);
			gpuPart(viewer, GpuTimes.Part.GROUND);
			if (!viewer.worldHidden && terrainShown && (viewer.debugDepth > 1)) {
				viewer.terrain.renderGround(viewer.dynamicShadowManager);
			}
			PerfStats.end(PerfStats.Section.GROUND);
			if (!viewer.worldHidden && terrainShown && (viewer.debugDepth > 2)) {
				viewer.terrain.renderCliffs();
			}
			PerfStats.end(PerfStats.Section.CLIFFS);
			// The ground textures under the buildings are ground: the model shadows are laid over them as well.
			if (!viewer.worldHidden && terrainShown && (viewer.debugDepth > 4)) {
				viewer.terrain.renderUberSplats(false);
				// Before the model shadows, which are laid over all that is drawn by then.
				if ((viewer.gpuTimes != null) && GameOptions.get().isGroundGrass()) {
					viewer.gpuTimes.part(GpuTimes.Part.GRASS);
				}
				viewer.terrain.renderGrass();
			}
			PerfStats.end(PerfStats.Section.SPLATS);
			if (unitShadows) {
				gpuPart(viewer, GpuTimes.Part.SUN_SHADOWS);
				viewer.dynamicShadowManager.compositeUnitShadows(viewer.webGL);
			}
			PerfStats.end(PerfStats.Section.SHADOWS);
			gpuPart(viewer, GpuTimes.Part.MODELS);
			if (!viewer.worldHidden && (viewer.debugDepth > 3)) {
				worldScene.renderOpaque();
				if ((viewer.gpuTimes != null) && viewer.occludedWorld()) {
					viewer.gpuTimes.part(GpuTimes.Part.AMBIENT_OCCLUSION);
				}
				viewer.renderScaler.occlude(viewer.webGL, worldScene.camera, worldScene.fogSettings, scale);
			}
			PerfStats.end(PerfStats.Section.OPAQUE);
			final boolean waterShown = !viewer.worldHidden && terrainShown && (viewer.debugDepth > 5);
			gpuPart(viewer, GpuTimes.Part.MODELS);
			worldScene.renderUnderWater(waterShown);
			if (waterShown) {
				gpuPart(viewer, GpuTimes.Part.WATER);
				viewer.terrain.renderWater(viewer.dynamicShadowManager);
				viewer.terrain.renderWaterShadows();
			}
			PerfStats.end(PerfStats.Section.WATER);
			gpuPart(viewer, GpuTimes.Part.MODELS);
			if (!viewer.worldHidden && (viewer.debugDepth > 6)) {
				worldScene.sceneDepth = viewer.renderScaler.sceneDepth(worldScene.camera);
				worldScene.renderTranslucent();
				if (worldScene.sceneDepth != null) {
					worldScene.sceneDepth.end();
					worldScene.sceneDepth = null;
				}
			}
			PerfStats.end(PerfStats.Section.TRANSLUCENT);
			if (!viewer.worldHidden && terrainShown && (viewer.debugDepth > 7)) {
				gpuPart(viewer, GpuTimes.Part.GROUND);
				viewer.terrain.renderUberSplats(true);
			}
			PerfStats.end(PerfStats.Section.SPLATS);
			if (!viewer.worldHidden && viewer.focusedWorld()) {
				gpuPart(viewer, GpuTimes.Part.DEPTH_OF_FIELD);
				viewer.renderScaler.focus(viewer.webGL, worldScene.camera, scale,
						viewer.focalDistance(), viewer.focalBlur());
			}
			if (viewer.renderScaler.isActive()) {
				gpuPart(viewer, GpuTimes.Part.UPSCALING);
				viewer.renderScaler.leave();
				viewer.clearScreen();
				viewer.renderScaler.end(viewer.webGL, worldScene.camera.rect, scale);
			}
			final boolean smoothed = !viewer.worldHidden && GameOptions.get().isEdgeSmoothing();
			if (smoothed) {
				gpuPart(viewer, GpuTimes.Part.EDGE_SMOOTHING);
			}
			viewer.renderScaler.smoothEdges(viewer.webGL, worldScene.camera.rect, smoothed);
			if (!viewer.renderScaler.canSmoothEdges()) {
				GameOptions.get().noteRefused(GameOptions.Feature.EDGE_SMOOTHING);
			}
			gpuPart(viewer, GpuTimes.Part.INTERFACE);

			final List<Scene> scenes = viewer.scenes;
			viewer.scenePass++;
			try {
				for (int i = 0; i < scenes.size(); i++) {
					final Scene scene = scenes.get(i);
					if (!fullScreenCinematic && (scene != worldScene) && (scene != viewer.skyScene)) {
						scene.startFrame();
						PerfStats.count(PerfStats.Count.UI_SCENES, 1);
						PerfStats.count(PerfStats.Count.UI_INSTANCES, scene.instances.size());
						if (viewer.debugDepth > 8) {
							scene.renderOpaque();
						}
						if (viewer.debugDepth > 9) {
							scene.renderTranslucent();
						}
					}
				}
			}
			finally {
				viewer.scenePass--;
			}
			PerfStats.end(PerfStats.Section.INTERFACE);

			// glGetError waits for the GPU on phones, so it is only asked while debugging.
			if (WarsmashConstants.ENABLE_DEBUG) {
				final int glGetError = Gdx.gl.glGetError();
				if (glGetError != GL20.GL_NO_ERROR) {
					throw new IllegalStateException("GL ERROR: " + glGetError);
				}
			}
		}
	}

}

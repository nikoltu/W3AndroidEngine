package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.CameraNoiseState;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraBlocker;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraBlockers;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/**
 * What a script set in the interface as the script itself reads it back, at its own step and on its own thread; what
 * the interface goes by is in {@link ScriptUiState}. Part of a saved game.
 */
public final class ScriptSwitches {
	public boolean selectionEnabled = true;
	public boolean selectionCircleEnabled = true;
	public boolean targetIndicatorEnabled = true;
	public boolean cameraAllowsHotkeyTargetLock = true;
	public int minShadowPointLights;
	/** BlzSetHUDScale, in percent; the interface keeps the size the player chose. */
	@SavedDefault("100")
	public int hudScale = 100;
	/** The distance from the camera that is sharp, in units of the world; 0 for all of it. */
	@SavedDefault("0")
	public float cameraFocalDistance;
	/** How much the blur grows away from there; 0 for none. */
	@SavedDefault("0")
	public float depthOfFieldScale;
	/** BlzSetCinematicEnabledDE: whether model cinematics are played. */
	@SavedDefault("true")
	public boolean modelCinematicsEnabled = true;
	public final CameraNoiseState cameraNoise = new CameraNoiseState();
	/** Null until a script adds one. */
	@SavedDefault("null")
	private List<CameraBlocker> cameraBlockers;

	/** Adds the blocker of the rect, where the rect is now, or takes it away. */
	public void setCameraBlocker(final Rectangle rect, final boolean enabled) {
		if (this.cameraBlockers == null) {
			this.cameraBlockers = new ArrayList<>();
		}
		this.cameraBlockers.removeIf(blocker -> blocker.isOf(rect));
		if (enabled) {
			this.cameraBlockers.add(new CameraBlocker(rect));
		}
	}

	/** For the camera, which moves on another thread than the script; null when there are none. */
	public CameraBlockers copyCameraBlockers() {
		return (this.cameraBlockers == null) || this.cameraBlockers.isEmpty() ? null
				: new CameraBlockers(this.cameraBlockers);
	}
}

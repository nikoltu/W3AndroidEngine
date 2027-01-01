package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.viewer5.gl.DataTexture;

public interface W3xSceneLightManager {
	public DataTexture getUnitLightsTexture();

	public int getUnitLightCount();

	public DataTexture getTerrainLightsTexture();

	public int getTerrainLightCount();

	/** The shadows of the point lights the HD materials and the ground take in this frame; null when there are none. */
	public default PointShadowManager getPointShadows() {
		return null;
	}

	/** Compiles what the shadows of point lights are drawn with, while the loading screen is still up. */
	public default void preparePointShadows() {
	}

	/**
	 * Chooses the point lights that cast shadows in this frame and draws their maps, before the world is drawn.
	 *
	 * @param shown whether the frame shows the shadows of the sun, whose casters they have as well
	 */
	public default void renderPointShadows(final boolean shown) {
	}

	/** The environment map this scene's HD materials use in place of the one their model names; null keeps the model's. */
	public default com.badlogic.gdx.graphics.Texture getEnvironmentMap() {
		return null;
	}

	/** The surroundings the HD materials are lit by, turned to this scene's sun; null leaves it to the map alone. */
	public default HdEnvironmentMaps getSky() {
		return null;
	}

	/** The share of the environment map light the HD materials get in this scene. */
	public default float getHdIblScale() {
		return 1f;
	}

	/** Wrap of the diffuse light, gain, where the highlights start to be compressed, and a flat fill; none when null. */
	public default float[] getHdTone() {
		return null;
	}

	/** The share of the specular highlights (direct and environment map) the HD materials get in this scene. */
	public default float getHdSpecularScale() {
		return 1f;
	}
}

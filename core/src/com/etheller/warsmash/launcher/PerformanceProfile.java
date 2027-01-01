package com.etheller.warsmash.launcher;

import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;

/**
 * One choice that sets the graphics options which cost the most. It is told from the options themselves, so one changed
 * by hand, here or in the game's own menu, makes it {@link #CUSTOM}. The values are careful guesses, not measured.
 */
public enum PerformanceProfile {
	BATTERY("options_profile_battery", 70, 30, 0, 1, 1),
	/** What the game has while nothing was ever chosen. */
	BALANCED("options_profile_balanced", 100, 0, 2, 3, -1),
	QUALITY("options_profile_quality", 100, 0, 2, 3, 3),
	CUSTOM("options_profile_custom", 0, 0, 0, 0, 0);

	/** Which profile was chosen last, for a device whose defaults are already those of another. */
	private static final String KEY = "performanceProfile";
	private static final int BATTERY_TEXTURES = 512;
	/** Quality goes one step above the default of the device, and no further than this. */
	private static final int MOST_TEXTURES = 2048;

	/** The options each launcher keeps in a place of its own. */
	public interface Display {
		int renderScale();

		void setRenderScale(int percent);

		/** The texture size limit the player chose, 0 for none and -1 while they have not. */
		int textureSize();

		/** @param size the limit, or -1 to leave it to the default of the device again */
		void setTextureSize(int size);

		int defaultTextureSize();

		/** The largest limit the memory of the device allows, 0 for any. */
		int textureCap();
	}

	/** The name, as a string resource. */
	public final String label;
	private final int renderScale;
	private final int frameCap;
	private final int particles;
	private final int fire;
	/** A choice of {@link LauncherOptions#SHADOW_QUALITY}, or -1 for what the graphics have by themselves. */
	private final int shadows;

	PerformanceProfile(final String label, final int renderScale, final int frameCap, final int particles, final int fire,
			final int shadows) {
		this.label = label;
		this.renderScale = renderScale;
		this.frameCap = frameCap;
		this.particles = particles;
		this.fire = fire;
		this.shadows = shadows;
	}

	/** The profile the options make up. */
	public static PerformanceProfile current(final EngineSettings engine, final Display display) {
		final int chosen = engine.number(KEY, BALANCED.ordinal());
		if ((chosen >= 0) && (chosen < CUSTOM.ordinal()) && values()[chosen].holds(engine, display)) {
			return values()[chosen];
		}
		for (final PerformanceProfile profile : values()) {
			if ((profile != CUSTOM) && profile.holds(engine, display)) {
				return profile;
			}
		}
		return CUSTOM;
	}

	private boolean holds(final EngineSettings engine, final Display display) {
		final int stored = display.textureSize();
		return (display.renderScale() == this.renderScale)
				&& (GraphicsSettings.limitToCap(stored >= 0 ? stored : display.defaultTextureSize(),
						display.textureCap()) == textures(engine, display))
				&& (engine.number(LauncherOptions.KEY_FRAME_CAP, 0) == this.frameCap)
				&& (LauncherOptions.PARTICLES.value(engine) == this.particles)
				&& (LauncherOptions.FIRE_QUALITY.value(engine) == this.fire)
				&& (LauncherOptions.SHADOW_QUALITY.value(engine) == (this.shadows >= 0 ? this.shadows
						: LauncherOptions.shadowQualityDefault(engine)))
				&& !GraphicsSettings.hdr(engine.graphics(GraphicsSettings.KEY_HDR, ""));
	}

	/** Classic graphics keep their textures whole only while no size is stored, which is more than any step up. */
	private boolean leavesTextures(final EngineSettings engine) {
		return (this == BALANCED) || ((this == QUALITY) && (engine.graphicsSet() == GraphicsSet.CLASSIC));
	}

	private int textures(final EngineSettings engine, final Display display) {
		final int usual = display.defaultTextureSize();
		int size = usual;
		if (this == BATTERY) {
			size = GraphicsSettings.limitToCap(usual, BATTERY_TEXTURES);
		}
		else if (!leavesTextures(engine) && (usual > 0)) {
			size = Math.max(usual, Math.min(2 * usual, MOST_TEXTURES));
		}
		return GraphicsSettings.limitToCap(size, display.textureCap());
	}

	/** Sets the options; {@link #CUSTOM} leaves them as they are. */
	public void apply(final EngineSettings engine, final Display display) {
		if (this == CUSTOM) {
			return;
		}
		if (display.renderScale() != this.renderScale) {
			display.setRenderScale(this.renderScale);
		}
		final int textures = leavesTextures(engine) ? -1 : textures(engine, display);
		if (display.textureSize() != textures) {
			display.setTextureSize(textures);
		}
		if (GraphicsSettings.hdr(engine.graphics(GraphicsSettings.KEY_HDR, ""))) {
			engine.setGraphics(GraphicsSettings.KEY_HDR, "0");
		}
		set(engine, LauncherOptions.KEY_FRAME_CAP, 0, this.frameCap);
		set(engine, LauncherOptions.PARTICLES.key, LauncherOptions.PARTICLES.fallback, this.particles);
		set(engine, LauncherOptions.FIRE_QUALITY.key, LauncherOptions.FIRE_QUALITY.fallback, this.fire);
		if (this.shadows >= 0) {
			LauncherOptions.SHADOW_QUALITY.set(engine, this.shadows);
		}
		else {
			LauncherOptions.forgetShadowQuality(engine);
		}
		set(engine, KEY, -1, ordinal());
	}

	/** Each change writes the file, so what is so already is left alone. */
	private static void set(final EngineSettings engine, final String key, final int fallback, final int value) {
		if (engine.number(key, fallback) != value) {
			engine.setNumber(key, value);
		}
	}

	/** Sets again what goes with the graphics, which were just changed, when the player had chosen this profile. */
	public void graphicsChanged(final EngineSettings engine, final Display display) {
		if (engine.number(KEY, -1) == ordinal()) {
			apply(engine, display);
		}
	}
}

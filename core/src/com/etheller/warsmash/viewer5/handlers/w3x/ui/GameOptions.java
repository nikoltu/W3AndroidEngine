package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.launcher.OptionsFile;
import com.etheller.warsmash.util.DebugPaths;
import com.etheller.warsmash.util.DisplayRateHint;
import com.etheller.warsmash.util.FrameLimiter;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.PointShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;

/**
 * The player's Options menu settings, kept per profile. Nothing here may reach the simulation: players of one game can
 * differ in all of it. A missing setting keeps what the engine does without a settings file.
 */
public final class GameOptions {
	public static final int NEUTRAL_GAMMA = 50;
	public static final int NEUTRAL_SCROLL = 50;
	public static final int PARTICLES_LOW = 0;
	public static final int PARTICLES_MEDIUM = 1;
	public static final int PARTICLES_HIGH = 2;
	public static final int FIRE_OFF = 0;
	public static final int FIRE_LOW = 1;
	public static final int FIRE_MEDIUM = 2;
	public static final int FIRE_HIGH = 3;
	public static final int UNIT_SHADOWS_OFF = 0;
	public static final int UNIT_SHADOWS_BLOB = 1;
	public static final int UNIT_SHADOWS_FULL = 2;
	/** Bars only while the key that shows them is held. */
	public static final int HEALTH_BARS_ON_KEY = 0;
	/** Bars of the units that have lost life. */
	public static final int HEALTH_BARS_DAMAGED = 1;
	public static final int HEALTH_BARS_ALWAYS = 2;

	/** What the device may turn out not to be able to draw while the game runs. */
	public enum Feature {
		EDGE_SMOOTHING, WATER_DETAIL, GROUND_GRASS, AMBIENT_OCCLUSION, DEPTH_OF_FIELD, POINT_SHADOWS
	}

	private int startedUnitShadows = -1;
	private boolean startedReforged;
	/** What the player had where a measured run set something else, null for what was not set; null outside of one. */
	private Map<String, Integer> beforeMeasuring;
	/** One bit for each {@link Feature}. */
	private int refused;
	private static final String FILE_NAME = "Options.dat";
	private static final float[] PARTICLE_FACTORS = { 0.5f, 0.75f, 1.0f };
	/** The fire models a burning building shows at each Fire Quality; High shows all of them, as Warcraft III does. */
	private static final int[] FIRE_POINTS = { 0, 1, 2, Integer.MAX_VALUE };
	private static final float SLOWEST_SCROLL_FACTOR = 0.25f;
	private static final float FASTEST_SCROLL_FACTOR = 4f;
	private static GameOptions current;

	private final Map<String, Integer> values = new HashMap<>();
	private OptionsFile file;
	/** The settings as they were last read or given to be written. */
	private Map<String, Integer> given = new HashMap<>();

	private GameOptions() {
	}

	public static GameOptions get() {
		if (current == null) {
			current = new GameOptions();
			current.read();
		}
		return current;
	}

	/** The profile changed. */
	public static void reload() {
		current = null;
		get().apply();
	}

	private void read() {
		CSaveStorage.finishSmallWrites();
		this.file = new OptionsFile(CSaveStorage.profileFile(FILE_NAME).file());
		this.given = this.file.read();
		this.values.putAll(this.given);
		this.values.remove(LauncherOptions.KEY_OLD_GAMMA);
	}

	/** For a caller that may wait for the disk. */
	public boolean save() {
		CSaveStorage.finishSmallWrites();
		final Map<String, Integer> measured = this.beforeMeasuring == null ? null : exchange(this.beforeMeasuring);
		try {
			this.file.save(this.values);
			this.given = new HashMap<>(this.values);
			return true;
		}
		catch (final IOException e) {
			Log.error(e);
			return false;
		}
		finally {
			if (measured != null) {
				exchange(measured);
			}
		}
	}

	/** For the running game, whose picture would stand still for as long as the disk or another program takes. */
	public void saveInBackground() {
		final Map<String, Integer> measured = this.beforeMeasuring == null ? null : exchange(this.beforeMeasuring);
		final Map<String, Integer> now = new HashMap<>(this.values);
		if (measured != null) {
			exchange(measured);
		}
		final Map<String, Integer> changes = new HashMap<>(now);
		changes.entrySet().removeIf(entry -> entry.getValue().equals(this.given.get(entry.getKey())));
		for (final String key : this.given.keySet()) {
			if (!now.containsKey(key)) {
				changes.put(key, null);
			}
		}
		this.given = now;
		final OptionsFile target = this.file;
		CSaveStorage.writeSmallInBackground(() -> {
			try {
				target.change(changes);
			}
			catch (final IOException e) {
				Log.error("The options could not be written, they go along with the next change: " + e);
			}
		});
	}

	/** Makes the settings that live outside this class take effect; the rest are read where they are used. */
	public void apply() {
		final float sound = isSound() ? getSoundVolume() / 100f : 0;
		final float music = isMusic() ? getMusicVolume() / 100f : 0;
		CSoundMixer.setOptionScales(sound, music, isAmbientSounds() ? 1 : 0, isMovementSounds() ? 1 : 0,
				isUnitSounds() ? 1 : 0);
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = PARTICLE_FACTORS[getParticles()];
		WarsmashConstants.MODEL_DETAIL_FIRE_POINTS = FIRE_POINTS[getFireQuality()];
		if (DebugPaths.isAvailable() && (System.getProperty(DebugPaths.PROPERTY) == null)) {
			DebugPaths.setOn(isDebugPaths());
		}
		FrameLimiter.setMaxFps(getFrameCap());
		DisplayRateHint.Holder.frameCap(getFrameCap());
		if (isVSyncAdjustable()) {
			try {
				Gdx.graphics.setVSync(isVSync());
			}
			catch (final RuntimeException e) {
				// Some desktop drivers refuse the swap interval, and LWJGL reads the GL error flag here, so an error
				// an earlier GL call left behind surfaces here too; the map still runs.
				Log.error(e);
			}
		}
	}

	/** The refreshes a second of the screen when the frames wait for them, else 0. */
	public static int screenRate() {
		return isVSyncAdjustable() && !get().isVSync() ? 0 : Gdx.graphics.getDisplayMode().refreshRate;
	}

	public static boolean isVSyncAdjustable() {
		return Gdx.app.getType() == Application.ApplicationType.Desktop;
	}

	/** Changes options for a measured run: they take effect, and are never saved. */
	public void measure(final Consumer<GameOptions> change) {
		if (this.beforeMeasuring == null) {
			this.beforeMeasuring = new HashMap<>();
		}
		final Map<String, Integer> before = new HashMap<>(this.values);
		change.accept(this);
		final Set<String> keys = new HashSet<>(before.keySet());
		keys.addAll(this.values.keySet());
		for (final String key : keys) {
			if (!Objects.equals(before.get(key), this.values.get(key)) && !this.beforeMeasuring.containsKey(key)) {
				this.beforeMeasuring.put(key, before.get(key));
			}
		}
		apply();
	}

	public void endMeasuring() {
		if (this.beforeMeasuring != null) {
			exchange(this.beforeMeasuring);
			this.beforeMeasuring = null;
			apply();
		}
	}

	/** Puts in these values, null for none, and says what was there. */
	private Map<String, Integer> exchange(final Map<String, Integer> with) {
		final Map<String, Integer> was = new HashMap<>();
		for (final Map.Entry<String, Integer> one : with.entrySet()) {
			was.put(one.getKey(), one.getValue() == null ? this.values.remove(one.getKey())
					: this.values.put(one.getKey(), one.getValue()));
		}
		return was;
	}

	private int number(final String key, final int fallback, final int max) {
		final Integer value = this.values.get(key);
		return value == null ? fallback : Math.max(0, Math.min(max, value));
	}

	private boolean flag(final String key, final boolean fallback) {
		final Integer value = this.values.get(key);
		return value == null ? fallback : value != 0;
	}

	private void setFlag(final String key, final boolean value) {
		this.values.put(key, value ? 1 : 0);
	}

	public boolean isSound() {
		return flag("sound", true);
	}

	public void setSound(final boolean value) {
		setFlag("sound", value);
	}

	public int getSoundVolume() {
		return number("soundVolume", 100, 100);
	}

	public void setSoundVolume(final int value) {
		this.values.put("soundVolume", value);
	}

	public boolean isMusic() {
		return flag("music", true);
	}

	public void setMusic(final boolean value) {
		setFlag("music", value);
	}

	public int getMusicVolume() {
		// Warcraft III's own default: music at 40, sound effects at 100.
		return number("musicVolume", 40, 100);
	}

	public void setMusicVolume(final int value) {
		this.values.put("musicVolume", value);
	}

	public boolean isAmbientSounds() {
		return flag("ambientSounds", true);
	}

	public void setAmbientSounds(final boolean value) {
		setFlag("ambientSounds", value);
	}

	public boolean isMovementSounds() {
		return flag("movementSounds", true);
	}

	public void setMovementSounds(final boolean value) {
		setFlag("movementSounds", value);
	}

	public boolean isUnitSounds() {
		return flag("unitSounds", true);
	}

	public void setUnitSounds(final boolean value) {
		setFlag("unitSounds", value);
	}

	public boolean isSubtitles() {
		return flag("subtitles", true);
	}

	public void setSubtitles(final boolean value) {
		setFlag("subtitles", value);
	}

	/** Reforged's "Show Portraits in Cinematics", off by default; Classic cinematics always show the portrait. */
	public boolean isCinematicPortraits() {
		return flag("cinePortraits", false);
	}

	public void setCinematicPortraits(final boolean value) {
		setFlag("cinePortraits", value);
	}

	/** Heroes get the composed overhead bar; off gives them the plain bars of the earlier releases. */
	public boolean isNewHeroBars() {
		return flag("newHeroBars", true);
	}

	public void setNewHeroBars(final boolean value) {
		setFlag("newHeroBars", value);
	}

	/**
	 * The number of the player's workers under each gold mine they use. Until the player chooses, a game that looks as
	 * Reforged has it and one that looks as Classic has not.
	 */
	public boolean isGoldmineCounter() {
		return flag(LauncherOptions.KEY_GOLDMINE_COUNTER, this.startedReforged);
	}

	public void setGoldmineCounter(final boolean value) {
		setFlag(LauncherOptions.KEY_GOLDMINE_COUNTER, value);
	}

	/** The seconds left on a button that cools down. */
	public boolean isCooldownNumbers() {
		return flag(LauncherOptions.KEY_COOLDOWN_NUMBERS, true);
	}

	public void setCooldownNumbers(final boolean value) {
		setFlag(LauncherOptions.KEY_COOLDOWN_NUMBERS, value);
	}

	/** A pinch that gives the size of the ground itself and a wheel that glides to the next step. */
	public boolean isSmoothZoom() {
		return flag(LauncherOptions.KEY_SMOOTH_ZOOM, true);
	}

	public void setSmoothZoom(final boolean value) {
		setFlag(LauncherOptions.KEY_SMOOTH_ZOOM, value);
	}

	/** The numbers of the damage the player's units deal and take. Until the player chooses, only Hero Arena has them. */
	public boolean isDamageNumbers() {
		return flag(LauncherOptions.KEY_DAMAGE_NUMBERS, TouchInputRouter.isActive()
				&& (TouchInputRouter.installedRouter().touchLayout() == TouchLayout.HERO_ARENA));
	}

	public void setDamageNumbers(final boolean value) {
		setFlag(LauncherOptions.KEY_DAMAGE_NUMBERS, value);
	}

	/**
	 * What the heroes on the minimap are coloured by: {@link LauncherOptions#HERO_COLORS_OF_PLAYERS} or
	 * {@link LauncherOptions#HERO_COLORS_BY_SIDE}.
	 */
	public int getHeroMinimapColors() {
		return number(LauncherOptions.KEY_HERO_MINIMAP_COLORS, LauncherOptions.HERO_COLORS_OF_PLAYERS,
				LauncherOptions.HERO_COLORS_BY_SIDE);
	}

	public void setHeroMinimapColors(final int colors) {
		this.values.put(LauncherOptions.KEY_HERO_MINIMAP_COLORS, colors);
	}

	/** Whether the game on screen started with the Reforged or DE graphics. */
	public void noteStartedReforged(final boolean reforged) {
		this.startedReforged = reforged;
	}

	/** Whether the game on screen started with the graphics of a package (Reforged or DE), not with the Classic files. */
	boolean isStartedReforged() {
		return this.startedReforged;
	}

	public int getMouseScroll() {
		return number("mouseScroll", NEUTRAL_SCROLL, 100);
	}

	public void setMouseScroll(final int value) {
		this.values.put("mouseScroll", value);
	}

	public boolean isMouseScrollDisabled() {
		return flag("mouseScrollDisabled", false);
	}

	public void setMouseScrollDisabled(final boolean value) {
		setFlag("mouseScrollDisabled", value);
	}

	public int getKeyboardScroll() {
		return number("keyboardScroll", NEUTRAL_SCROLL, 100);
	}

	public void setKeyboardScroll(final int value) {
		this.values.put("keyboardScroll", value);
	}

	public float getMouseScrollFactor() {
		return scrollFactor(getMouseScroll());
	}

	public float getKeyboardScrollFactor() {
		return scrollFactor(getKeyboardScroll());
	}

	private static float scrollFactor(final int value) {
		if (value <= NEUTRAL_SCROLL) {
			return SLOWEST_SCROLL_FACTOR + (((1 - SLOWEST_SCROLL_FACTOR) * value) / NEUTRAL_SCROLL);
		}
		return 1 + (((FASTEST_SCROLL_FACTOR - 1) * (value - NEUTRAL_SCROLL)) / (100 - NEUTRAL_SCROLL));
	}

	public boolean isEnhancedTooltips() {
		return flag("enhancedTooltips", true);
	}

	public void setEnhancedTooltips(final boolean value) {
		setFlag("enhancedTooltips", value);
	}

	public boolean isAlwaysShowStatusBars() {
		return flag("statusBars", false);
	}

	public void setAlwaysShowStatusBars(final boolean value) {
		setFlag("statusBars", value);
	}

	/** One of the HEALTH_BARS constants; the launchers know only the switch that shows the bars always, so it decides. */
	public int getHealthBarMode() {
		return isAlwaysShowStatusBars() ? HEALTH_BARS_ALWAYS
				: flag("statusBarsDamaged", false) ? HEALTH_BARS_DAMAGED : HEALTH_BARS_ON_KEY;
	}

	public void setHealthBarMode(final int mode) {
		setAlwaysShowStatusBars(mode == HEALTH_BARS_ALWAYS);
		setFlag("statusBarsDamaged", mode == HEALTH_BARS_DAMAGED);
	}

	/** Whether the bars of all units include those of the player's own and allied units. */
	public boolean isAllyHealthBars() {
		return flag("statusBarsAllies", true);
	}

	public void setAllyHealthBars(final boolean value) {
		setFlag("statusBarsAllies", value);
	}

	/** Whether the bars of all units include those of enemy and neutral units. */
	public boolean isEnemyHealthBars() {
		return flag("statusBarsEnemies", true);
	}

	public void setEnemyHealthBars(final boolean value) {
		setFlag("statusBarsEnemies", value);
	}

	/** The life bar over a unit takes the colour its owner is shown with, not the colour of the life left. */
	public boolean isTeamColoredHealthBars() {
		return flag(LauncherOptions.KEY_TEAM_HEALTH_BARS, false);
	}

	public void setTeamColoredHealthBars(final boolean value) {
		setFlag(LauncherOptions.KEY_TEAM_HEALTH_BARS, value);
	}

	/** One of the HEALTH_BAR_COLORS constants of {@link LauncherOptions}; the older switch of the team colours decides. */
	public int getHealthBarColors() {
		return isTeamColoredHealthBars() ? LauncherOptions.HEALTH_BAR_COLORS_OF_TEAM
				: flag(LauncherOptions.KEY_SIDE_HEALTH_BARS, false) ? LauncherOptions.HEALTH_BAR_COLORS_BY_SIDE
						: LauncherOptions.HEALTH_BAR_COLORS_BY_LIFE;
	}

	public void setHealthBarColors(final int colors) {
		setTeamColoredHealthBars(colors == LauncherOptions.HEALTH_BAR_COLORS_OF_TEAM);
		setFlag(LauncherOptions.KEY_SIDE_HEALTH_BARS, colors == LauncherOptions.HEALTH_BAR_COLORS_BY_SIDE);
	}

	public boolean isFormationMovement() {
		return flag("formationMovement", true);
	}

	public void setFormationMovement(final boolean value) {
		setFlag("formationMovement", value);
	}

	/** Whether Alt held while ordering inverts the formation movement preference. */
	public boolean isFormationToggle() {
		return flag("formationToggle", true);
	}

	public void setFormationToggle(final boolean value) {
		setFlag("formationToggle", value);
	}

	public boolean isMinimapTerrain() {
		return flag("minimapTerrain", true);
	}

	public void setMinimapTerrain(final boolean value) {
		setFlag("minimapTerrain", value);
	}

	public boolean isMinimapCreeps() {
		return flag("minimapCreeps", true);
	}

	public void setMinimapCreeps(final boolean value) {
		setFlag("minimapCreeps", value);
	}

	/** The ally color mode of the minimap button and Alt-A; a new game starts in the last one the player chose. */
	public int getAllyFilter() {
		return number("allyFilter", 0, AllyColorFilter.MODE_COUNT - 1);
	}

	public void setAllyFilter(final int value) {
		this.values.put("allyFilter", value);
	}

	public int getGamma() {
		return number(LauncherOptions.KEY_BRIGHTNESS, NEUTRAL_GAMMA, 100);
	}

	public void setGamma(final int value) {
		this.values.put(LauncherOptions.KEY_BRIGHTNESS, value);
	}

	public int getParticles() {
		return number("particles", PARTICLES_HIGH, PARTICLES_HIGH);
	}

	public void setParticles(final int value) {
		this.values.put("particles", value);
	}

	public int getFireQuality() {
		return number(LauncherOptions.KEY_FIRE_QUALITY, FIRE_HIGH, FIRE_HIGH);
	}

	public void setFireQuality(final int value) {
		this.values.put(LauncherOptions.KEY_FIRE_QUALITY, value);
	}

	public boolean isUnitShadows() {
		// Earlier launchers set only the mode and left an older on/off at off: a chosen mode decides.
		final int mode = getUnitShadowMode();
		return mode >= 0 ? mode != UNIT_SHADOWS_OFF : flag("unitShadows", true);
	}

	public void setUnitShadows(final boolean value) {
		setFlag("unitShadows", value);
		if (!value) {
			this.values.put("unitShadowMode", UNIT_SHADOWS_OFF);
		}
		else if (getUnitShadowMode() == UNIT_SHADOWS_OFF) {
			this.values.remove("unitShadowMode");
		}
	}

	/** Sets the unit shadows to Off, Blob or Full; Off acts at once, the other two with the next game. */
	public void setUnitShadowMode(final int mode) {
		this.values.put("unitShadowMode", Math.max(UNIT_SHADOWS_OFF, Math.min(UNIT_SHADOWS_FULL, mode)));
		setFlag("unitShadows", mode != UNIT_SHADOWS_OFF);
	}

	/** The mode the game on screen started with, so that a player who never chose one sees what is drawn. */
	public void noteStartedUnitShadows(final int mode) {
		this.startedUnitShadows = mode;
	}

	public boolean isStartedWithUnitShadows() {
		return this.startedUnitShadows > UNIT_SHADOWS_OFF;
	}

	/** The mode to show: the chosen one, else the one the running game started with, else a blob when shadows are on. */
	public int shownUnitShadowMode() {
		final int chosen = getUnitShadowMode();
		if (chosen >= 0) {
			return chosen;
		}
		if (!isUnitShadows()) {
			return UNIT_SHADOWS_OFF;
		}
		return this.startedUnitShadows > UNIT_SHADOWS_OFF ? this.startedUnitShadows : UNIT_SHADOWS_BLOB;
	}

	/** The shadow quality to show (0 Off, 1 Low, 2 Medium, 3 High): the shown unit shadows, the models' own ones split by whether models take them. */
	public int shownShadowQuality() {
		final int mode = shownUnitShadowMode();
		return mode < UNIT_SHADOWS_FULL ? mode : isReceiveShadows() ? 3 : 2;
	}

	/**
	 * Sets the shadow quality as the launcher stores it: Off, and the step between Medium and High, act at once and the
	 * others with the next game.
	 */
	public void setShadowQuality(final int quality) {
		setUnitShadowMode(Math.min(UNIT_SHADOWS_FULL, quality));
		if (quality >= 2) {
			setFlag(LauncherOptions.KEY_RECEIVE_SHADOWS, quality == 3);
		}
	}

	/** Whether the models take the Full unit shadows of each other and of the scenery on themselves. */
	public boolean isReceiveShadows() {
		return flag(LauncherOptions.KEY_RECEIVE_SHADOWS,
				GraphicsSettings.receiveShadowsDefault(Gdx.app.getType() == Application.ApplicationType.Android));
	}

	/** One of the UNIT_SHADOWS constants, or -1 when the player has not chosen and the graphics decide. */
	public int getUnitShadowMode() {
		final Integer value = this.values.get("unitShadowMode");
		return value == null ? -1 : Math.max(UNIT_SHADOWS_OFF, Math.min(UNIT_SHADOWS_FULL, value));
	}

	public boolean isVSync() {
		return flag("vsync", true);
	}

	public void setVSync(final boolean value) {
		setFlag("vsync", value);
	}

	/** The most frames a second to draw, 0 for no cap: on a device that cannot turn vertical sync off, the way to spare it. */
	public int getFrameCap() {
		return number("frameCap", 0, 240);
	}

	public void setFrameCap(final int framesPerSecond) {
		this.values.put("frameCap", framesPerSecond);
	}

	/** Whether a device that is very hot draws the game smaller and less often until it has cooled. */
	public boolean isHeatRelief() {
		return flag("heatRelief", false);
	}

	public void setHeatRelief(final boolean value) {
		setFlag("heatRelief", value);
	}

	/** Whether a ring shows for a moment where a finger goes down. */
	public boolean isShowTouchPoint() {
		return flag("showTouchPoint", false);
	}

	public void setShowTouchPoint(final boolean value) {
		setFlag("showTouchPoint", value);
	}

	/** Whether the time of day stands beside the frame rate. */
	public boolean isShowClock() {
		return flag("showClock", false);
	}

	public void setShowClock(final boolean value) {
		setFlag("showClock", value);
	}

	/** Whether the player's actions per minute stand beside the frame rate. */
	public boolean isShowActions() {
		return flag("showApm", false);
	}

	public void setShowActions(final boolean value) {
		setFlag("showApm", value);
	}

	/** Whether the GPU has room for the textures of the waves; which graphics have them is up to the dialog. */
	public static boolean availableHdWaterDetail() {
		return (limit(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) >= TerrainShaders.WATER_PIXEL_TEXTURES)
				&& (limit(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) >= TerrainShaders.WATER_TEXTURES);
	}

	private static int limit(final int name) {
		final IntBuffer value = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
		Gdx.gl.glGetIntegerv(name, value);
		return value.get(0);
	}

	public boolean isHdWaterDetail() {
		return flag("hdWaterDetail", false);
	}

	public void setHdWaterDetail(final boolean value) {
		setFlag("hdWaterDetail", value);
	}

	/** Whether the feature behind the setting is part of this build; the setting is not offered before it is. */
	public static boolean availableGroundGrass() {
		return false;
	}

	public boolean isGroundGrass() {
		return flag("groundGrass", false);
	}

	public void setGroundGrass(final boolean value) {
		setFlag("groundGrass", value);
	}

	/** The device has failed to draw it; the setting stays as the player chose it, and cannot be changed in this run. */
	public void noteRefused(final Feature feature) {
		this.refused |= 1 << feature.ordinal();
	}

	public boolean isRefused(final Feature feature) {
		return (this.refused & (1 << feature.ordinal())) != 0;
	}

	/** Not on a phone, where its cost is not measured, but in the runs that do. */
	public static boolean offersAmbientOcclusion() {
		return (Gdx.app == null) || (Gdx.app.getType() != ApplicationType.Android) || (get().beforeMeasuring != null);
	}

	/** Nor once the device has failed to draw it in this run. */
	public static boolean availableAmbientOcclusion() {
		return offersAmbientOcclusion() && !get().isRefused(Feature.AMBIENT_OCCLUSION);
	}

	public boolean isAmbientOcclusion() {
		return flag("ambientOcclusion", false);
	}

	public void setAmbientOcclusion(final boolean value) {
		setFlag("ambientOcclusion", value);
	}

	/** Whether the feature behind the setting is part of this build; the setting is not offered before it is. */
	public static boolean availableDepthOfField() {
		return false;
	}

	public boolean isDepthOfField() {
		return flag("depthOfField", false);
	}

	public void setDepthOfField(final boolean value) {
		setFlag("depthOfField", value);
	}

	/** Whether the feature behind the setting is part of this build; the setting is not offered before it is. */
	public static boolean availableReforgedParticles() {
		return true;
	}

	public boolean isReforgedParticles() {
		return flag("reforgedParticles", false);
	}

	public void setReforgedParticles(final boolean value) {
		setFlag("reforgedParticles", value);
	}

	/** Whether the GPU has room for the shadows of a light beside the textures of the ground. */
	public static boolean availablePointShadows() {
		return (limit(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) > TerrainShaders.GROUND_PIXEL_TEXTURES)
				&& (limit(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) > PointShadowManager.FIRST_UNIT);
	}

	/** The lamps and fires of the game itself cast none, so only the scripts of maps ask for them so far. */
	public static boolean offersPointShadows() {
		return false;
	}

	/** Whether lights whose model says so cast shadows, also in a map whose script does not ask for it. */
	public boolean isPointShadows() {
		return flag("pointShadows", false);
	}

	public void setPointShadows(final boolean value) {
		setFlag("pointShadows", value);
	}

	/** Whether the edges of the world's picture are smoothed; the interface over it never is. */
	public boolean isEdgeSmoothing() {
		return flag("edgeSmoothing", false);
	}

	public void setEdgeSmoothing(final boolean value) {
		setFlag("edgeSmoothing", value);
	}

	/** Whether every recorded game leaves a replay of its own, not only the last one. */
	public boolean isKeepEveryReplay() {
		return flag("keepReplays", false);
	}

	public void setKeepEveryReplay(final boolean value) {
		setFlag("keepReplays", value);
	}

	/** What the game shows of its own speed: {@link LauncherOptions#PERF_OFF}, {@link LauncherOptions#PERF_FPS} or {@link LauncherOptions#PERF_FULL}. */
	public int getPerfIndicator() {
		return number(LauncherOptions.KEY_PERF_INDICATOR, LauncherOptions.PERF_FPS, LauncherOptions.PERF_FULL);
	}

	public void setPerfIndicator(final int mode) {
		this.values.put(LauncherOptions.KEY_PERF_INDICATOR, mode);
	}

	/** The debug view of paths, in test builds only; see {@link DebugPaths}. */
	public boolean isDebugPaths() {
		return flag("debugPaths", false);
	}

	public void setDebugPaths(final boolean value) {
		setFlag("debugPaths", value);
	}
}

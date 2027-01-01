package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.Locale;
import java.util.function.Consumer;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.gl.GpuTimes;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * Writes a line of the graphics card's times every few seconds of a game started with the system property
 * "warsmash.gputimes" or "warsmash.gputimes.switch" (on Android the intent extras of a test run). The second one holds
 * a {@link GraphicsSwitchPlan}, "all" for every feature in turn; a line never mixes frames from before and after one of its steps.
 */
public final class GpuTimeLog {
	public static final String PROPERTY = "warsmash.gputimes";
	public static final String SWITCH_PROPERTY = "warsmash.gputimes.switch";
	private static final String TAG = "GPUTIME";
	private static final long LINE_NANOS = 5_000_000_000L;

	private final War3MapViewer viewer;
	private final GpuTimes times = new GpuTimes();
	private final GraphicsSwitchPlan plan;
	private final Consumer<String> log;
	/** Null unless the plan asks for it. */
	private final FeatureComparison comparison;
	private final int pointShadowsBefore;
	private boolean begun;
	private long runStart;
	private long lineStart;

	GpuTimeLog(final War3MapViewer viewer, final String plan, final Consumer<String> log) {
		this.viewer = viewer;
		this.log = log;
		this.plan = new GraphicsSwitchPlan(plan, log);
		this.comparison = this.plan.getAllFrom() < 0 ? null
				: new FeatureComparison(this.plan, this.plan.getAllFrom(), log);
		this.pointShadowsBefore = GraphicsSwitchPlan.pointShadows(viewer).getOption();
	}

	/** Measures the game of this viewer if the run asks for it. */
	public static void startIfAsked(final War3MapViewer viewer) {
		final String plan = System.getProperty(SWITCH_PROPERTY);
		if ((System.getProperty(PROPERTY) != null) || (plan != null)) {
			viewer.measureGpu(new GpuTimeLog(viewer, plan, line -> Gdx.app.log(TAG, line)));
		}
	}

	GpuTimes getTimes() {
		return this.times;
	}

	/** Before anything of a frame is drawn. */
	void beginFrame(final long now) {
		if (!this.begun) {
			this.begun = true;
			this.runStart = now;
			this.lineStart = now;
		}
		final double second = (now - this.runStart) / 1e9;
		final boolean compares = (this.comparison != null) && this.comparison.isDue(second);
		if (compares || this.plan.isDue(second)) {
			this.times.endFrame();
			if (this.times.getFrames() > 0) {
				write(now, second);
			}
			this.plan.take(this.viewer, second, this.log);
			if (compares && this.comparison.change(this.viewer, second, this.times.isAvailable())) {
				giveBack();
			}
			this.times.restartWithoutWaiting();
			this.lineStart = now;
		}
		else if ((this.comparison != null) && this.comparison.isSettled(second)) {
			this.times.restartWithoutWaiting();
			this.lineStart = now;
		}
		else if ((now - this.lineStart) >= LINE_NANOS) {
			write(now, second);
			this.times.restart();
			this.lineStart = now;
		}
		this.times.beginFrame();
	}

	private void write(final long now, final double second) {
		if (this.comparison != null) {
			this.comparison.add(this.viewer, this.times.getTotalNanos(), this.times.getMeasured());
		}
		final StringBuilder line = new StringBuilder(1024);
		line.append(String.format(Locale.ROOT, "at=%.1f seconds=%.1f ", second, (now - this.lineStart) / 1e9));
		this.times.append(line);
		final int width = Gdx.graphics.getBackBufferWidth();
		final int height = Gdx.graphics.getBackBufferHeight();
		final float scale = this.viewer.renderScale;
		line.append(" width=").append(width).append(" height=").append(height).append(" world_width=")
				.append(Scene.scaled(this.viewer.worldScene.camera.rect.width, scale)).append(" world_height=")
				.append(Scene.scaled(this.viewer.worldScene.camera.rect.height, scale));
		final GameOptions options = GameOptions.get();
		add(line, "hd", this.viewer.isPackageInterface());
		add(line, "hdr", this.viewer.renderScaler.isHdr());
		line.append(" sw_scale=").append(Math.round(scale * 100));
		drawn(line, "ao", options.isAmbientOcclusion(), isDrawn(this.viewer, "ao"));
		drawn(line, "dof", options.isDepthOfField(), isDrawn(this.viewer, "dof"));
		add(line, "sw_edge", options.isEdgeSmoothing());
		drawn(line, "water", options.isHdWaterDetail(),
				GameOptions.availableHdWaterDetail() && this.viewer.isPackageInterface());
		add(line, "sw_grass", options.isGroundGrass());
		// what the game started with, not what the next one will
		add(line, "sw_hdparticles", this.viewer.getEffectFiles() != null);
		drawn(line, "pointshadows", GraphicsSwitchPlan.pointShadows(this.viewer).getOption() > 0,
				isDrawn(this.viewer, "pointshadows"));
		line.append(" sw_shadows=").append(!options.isUnitShadows() ? "off"
				: this.viewer.getDynamicShadowManager().isModelShadows() ? "full" : "blob");
		line.append(" sw_particles=").append(options.getParticles()).append(" sw_fire=")
				.append(options.getFireQuality()).append(" sw_fps=").append(options.getFrameCap());
		add(line, "sw_vsync", options.isVSync());
		this.log.accept(line.toString());
	}

	private static void add(final StringBuilder line, final String key, final boolean on) {
		line.append(' ').append(key).append('=').append(on ? "on" : "off");
	}

	/** An option can be on without anything to draw for it: in other graphics, or before a script asks for it. */
	private static void drawn(final StringBuilder line, final String key, final boolean on, final boolean drawn) {
		line.append(" sw_").append(key).append('=').append(!on ? "off" : drawn ? "on" : "on_not_drawn");
	}

	/** Whether the feature of this name is in the picture now. */
	static boolean isDrawn(final War3MapViewer viewer, final String name) {
		switch (name) {
		case "ao":
			return viewer.occludedWorld();
		case "dof":
			return viewer.focusedWorld();
		case "pointshadows":
			return GraphicsSwitchPlan.pointShadows(viewer).isActive();
		default:
			return true;
		}
	}

	private void giveBack() {
		this.plan.end(this.viewer);
		GraphicsSwitchPlan.pointShadows(this.viewer).setOption(this.pointShadowsBefore);
	}

	void dispose() {
		if (this.comparison != null) {
			this.comparison.report(this.times.isAvailable());
		}
		giveBack();
		this.times.dispose();
	}
}

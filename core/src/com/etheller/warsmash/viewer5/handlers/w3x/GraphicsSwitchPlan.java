package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * Changes graphics options of the video page at given seconds of a measured run, so that one run in the same place
 * shows both sides: {@code ao:on@20,ao:off@40}. None of it reaches the player's settings. The word "all", or "all@30"
 * for a later start, stands for a {@link FeatureComparison}.
 */
final class GraphicsSwitchPlan {
	private static final class Step {
		private final String text;
		private final String name;
		private final String value;
		private final double second;

		private Step(final String text, final String name, final String value, final double second) {
			this.text = text;
			this.name = name;
			this.value = value;
			this.second = second;
		}
	}

	private final List<Step> steps = new ArrayList<>();
	private int next;
	private boolean changed;
	private double allFrom = -1;

	/** @param log is told of the steps that say nothing that can be done */
	GraphicsSwitchPlan(final String plan, final Consumer<String> log) {
		if ((plan == null) || plan.trim().isEmpty()) {
			return;
		}
		for (final String part : plan.split(",")) {
			final String text = part.trim();
			if (text.equals("all")) {
				this.allFrom = FeatureComparison.USUAL_START;
				continue;
			}
			final int colon = text.indexOf(':');
			final int at = text.lastIndexOf('@');
			double second = -1;
			try {
				second = ((colon > 0) && (at > colon)) || text.startsWith("all@") ? Double.parseDouble(text.substring(at + 1)) : -1;
			}
			catch (final NumberFormatException e) {
				// refused below like a step without a time
			}
			if (!(second >= 0)) {
				log.accept(line(text, "unreadable"));
				continue;
			}
			if (colon < 0) {
				this.allFrom = second;
				continue;
			}
			this.steps.add(new Step(text, text.substring(0, colon), text.substring(colon + 1, at), second));
		}
		this.steps.sort((a, b) -> Double.compare(a.second, b.second));
	}

	/** The second at which every feature is to be compared, or a negative number. */
	double getAllFrom() {
		return this.allFrom;
	}

	boolean isDue(final double second) {
		return (this.next < this.steps.size()) && (this.steps.get(this.next).second <= second);
	}

	/** Takes the steps that are due. */
	void take(final War3MapViewer viewer, final double second, final Consumer<String> log) {
		while (isDue(second)) {
			final Step step = this.steps.get(this.next++);
			log.accept(line(step.text, change(viewer, step.name, step.value)));
		}
	}

	private static String line(final String text, final String refusal) {
		return "switch=" + text.replace(' ', '_') + (refusal == null ? " result=done" : " result=refused reason=" + refusal);
	}

	/** @return why not, or null when it is done */
	String change(final War3MapViewer viewer, final String name, final String value) {
		final boolean on = value.equals("on");
		final boolean onOff = on || value.equals("off");
		final boolean reforged = viewer.isPackageInterface();
		switch (name) {
		case "ao":
			return !onOff ? "unknown_value" : !reforged ? "needs_hd_graphics"
					: !viewer.renderScaler.canOcclude() ? "not_on_this_device"
							: set(options -> options.setAmbientOcclusion(on));
		case "dof":
			return !onOff ? "unknown_value" : !viewer.renderScaler.canFocus() ? "not_on_this_device"
					: focus(viewer, on);
		case "edge":
			return !onOff ? "unknown_value" : set(options -> options.setEdgeSmoothing(on));
		case "water":
			return !onOff ? "unknown_value" : !reforged ? "needs_hd_graphics"
					: !GameOptions.availableHdWaterDetail() ? "not_on_this_device" : set(options -> options.setHdWaterDetail(on));
		case "grass":
			// also while the build does not offer it to the player
			return !onOff ? "unknown_value" : !reforged ? "needs_hd_graphics" : set(options -> options.setGroundGrass(on));
		case "hdparticles":
			// the emitters of the effect files become part of a model as it is loaded
			return !onOff ? "unknown_value" : "next_game";
		case "pointshadows":
			return !onOff ? "unknown_value" : !viewer.isHdGraphics() ? "needs_hd_graphics"
					: !GameOptions.availablePointShadows() ? "not_on_this_device"
							: !viewer.isPreparingShadowMeshes() ? "needs_full_unit_shadows" : pointShadows(viewer, on);
		case "shadows":
			// the qualities, and shadows a game did not start with, come with the next game
			return !onOff || (on && !GameOptions.get().isStartedWithUnitShadows()) ? "next_game"
					: set(options -> options.setUnitShadows(on));
		case "window":
			return "next_game";
		case "scale":
			return number(value, 25, 100, percent -> viewer.setRenderScale(percent / 100f));
		case "particles":
			return number(value, GameOptions.PARTICLES_LOW, GameOptions.PARTICLES_HIGH,
					choice -> set(options -> options.setParticles(choice)));
		case "fire":
			return number(value, GameOptions.FIRE_OFF, GameOptions.FIRE_HIGH,
					choice -> set(options -> options.setFireQuality(choice)));
		case "fps":
			return number(value, 0, 240, choice -> set(options -> options.setFrameCap(choice)));
		case "vsync":
			return !onOff ? "unknown_value" : !GameOptions.isVSyncAdjustable() ? "not_on_this_device"
					: set(options -> options.setVSync(on));
		default:
			return "unknown_name";
		}
	}

	private String set(final Consumer<GameOptions> change) {
		this.changed = true;
		GameOptions.get().measure(change);
		return null;
	}

	/** Without the script that focuses the camera there would be nothing to measure. */
	private String focus(final War3MapViewer viewer, final boolean on) {
		viewer.measuredFocus = on;
		return set(options -> options.setDepthOfField(on));
	}

	private static String pointShadows(final War3MapViewer viewer, final boolean on) {
		pointShadows(viewer).setOption(on ? PointShadowManager.CHOSEN_LIGHTS : 0);
		return null;
	}

	static PointShadowManager pointShadows(final War3MapViewer viewer) {
		return ((W3xSceneWorldLightManager) viewer.worldScene.getLightManager()).pointShadows();
	}

	private static String number(final String value, final int least, final int most, final Consumer<Integer> change) {
		final int number;
		try {
			number = Integer.parseInt(value);
		}
		catch (final NumberFormatException e) {
			return "unknown_value";
		}
		if ((number < least) || (number > most)) {
			return "unknown_value";
		}
		change.accept(number);
		return null;
	}

	/** Gives the player's own options back. */
	void end(final War3MapViewer viewer) {
		if (this.changed) {
			this.changed = false;
			viewer.measuredFocus = false;
			GameOptions.get().endMeasuring();
		}
	}
}

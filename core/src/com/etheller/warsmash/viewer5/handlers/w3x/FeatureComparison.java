package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Turns each graphics feature off and on in turn, the others being off, and says at the end what each one costs. The
 * shadows of the units stay on for the others, as those of the point lights are drawn from the same models.
 */
final class FeatureComparison {
	/** The seconds of the run before the first feature, in which the map's start settles. */
	static final double USUAL_START = 10;
	private static final double PHASE_SECONDS = 10;
	/** What is drawn right after a change also compiles, loads and grows things, and is not counted. */
	private static final double SETTLE_SECONDS = 1;

	private static final class Feature {
		private final String name;
		private final boolean usuallyOn;
		private String refusal;
		private boolean finished;
		private boolean drawn;
		private final long[] nanos = new long[2];
		private final int[] frames = new int[2];
		private final int[] scales = new int[2];

		private Feature(final String name, final boolean usuallyOn) {
			this.name = name;
			this.usuallyOn = usuallyOn;
		}
	}

	private final GraphicsSwitchPlan switches;
	private final Consumer<String> log;
	private final List<Feature> features = new ArrayList<>();
	private double nextChange;
	private double settled;
	private boolean settling;
	private boolean begun;
	private boolean reported;
	private int feature = -1;
	private int side;

	FeatureComparison(final GraphicsSwitchPlan switches, final double start, final Consumer<String> log) {
		this.switches = switches;
		this.nextChange = start;
		this.log = log;
		for (final String name : new String[] { "ao", "dof", "edge", "water", "grass", "hdparticles", "pointshadows" }) {
			this.features.add(new Feature(name, false));
		}
		this.features.add(new Feature("shadows", true));
	}

	boolean isDue(final double second) {
		return !this.reported && (this.nextChange <= second);
	}

	/** Whether what was drawn since the last change was not to be counted, and what comes now is. */
	boolean isSettled(final double second) {
		if (!this.settling || (this.settled > second)) {
			return false;
		}
		this.settling = false;
		return true;
	}

	/** Takes what was measured since the last time, before the counting starts anew. */
	void add(final War3MapViewer viewer, final long nanos, final int frames) {
		if (!this.begun || this.reported || this.settling) {
			return;
		}
		final Feature now = this.features.get(this.feature);
		now.nanos[this.side] += nanos;
		now.frames[this.side] += frames;
		now.scales[this.side] = Math.round(viewer.getRenderScale() * 100);
	}

	/** @return whether that was the last change */
	boolean change(final War3MapViewer viewer, final double second, final boolean available) {
		if (!this.begun) {
			this.begun = true;
			for (final Feature one : this.features) {
				one.refusal = this.switches.change(viewer, one.name, one.usuallyOn ? "on" : "off");
			}
			next();
		}
		else if (this.side == 0) {
			this.side = 1;
		}
		else {
			final Feature last = this.features.get(this.feature);
			last.drawn = GpuTimeLog.isDrawn(viewer, last.name);
			last.finished = true;
			this.switches.change(viewer, last.name, last.usuallyOn ? "on" : "off");
			next();
		}
		if (this.feature == this.features.size()) {
			report(available);
			return true;
		}
		final String name = this.features.get(this.feature).name;
		final String value = this.side == 1 ? "on" : "off";
		this.switches.change(viewer, name, value);
		this.log.accept("compare=" + name + ":" + value);
		this.nextChange = second + PHASE_SECONDS;
		this.settled = second + SETTLE_SECONDS;
		this.settling = true;
		return false;
	}

	private void next() {
		this.side = 0;
		do {
			this.feature++;
		}
		while ((this.feature < this.features.size()) && (this.features.get(this.feature).refusal != null));
	}

	/** A line for each feature; of a run that ends early, for those that were compared. */
	void report(final boolean available) {
		if (!this.begun || this.reported) {
			return;
		}
		this.reported = true;
		for (final Feature one : this.features) {
			final StringBuilder line = new StringBuilder("feature=").append(one.name);
			if (one.refusal != null) {
				line.append(" result=refused reason=").append(one.refusal);
			}
			else if (!one.finished) {
				line.append(" result=not_finished");
			}
			else if ((one.frames[0] == 0) || (one.frames[1] == 0)) {
				line.append(" result=").append(available ? "nothing_measured" : "not_available");
			}
			else {
				final double off = one.nanos[0] / 1e6 / one.frames[0];
				final double on = one.nanos[1] / 1e6 / one.frames[1];
				line.append(String.format(Locale.ROOT, " result=done off_avg=%.3f on_avg=%.3f diff_ms=%.3f diff_pct=", off,
						on, on - off));
				line.append(off > 0 ? String.format(Locale.ROOT, "%.1f", ((on - off) * 100) / off) : "none");
				line.append(" frames_off=").append(one.frames[0]).append(" frames_on=").append(one.frames[1])
						.append(" scale_off=").append(one.scales[0]).append(" scale_on=").append(one.scales[1])
						.append(" drawn=").append(one.drawn ? "yes" : "no");
			}
			this.log.accept(line.toString());
		}
	}
}

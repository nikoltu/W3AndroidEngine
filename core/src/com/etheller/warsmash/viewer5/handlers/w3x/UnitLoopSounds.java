package com.etheller.warsmash.viewer5.handlers.w3x;

/** The lasting sounds the data gives a unit type, and how they fade. */
public final class UnitLoopSounds {
	final String movement;
	final String construction;
	final int fadeInRate;
	final int fadeOutRate;

	private UnitLoopSounds(final String movement, final String construction, final int fadeInRate,
			final int fadeOutRate) {
		this.movement = movement;
		this.construction = construction;
		this.fadeInRate = fadeInRate;
		this.fadeOutRate = fadeOutRate;
	}

	/** @return null for the types, most of them, that have neither sound */
	public static UnitLoopSounds of(final String movement, final String construction, final int fadeInRate,
			final int fadeOutRate) {
		final String moving = label(movement);
		final String building = label(construction);
		return (moving == null) && (building == null) ? null
				: new UnitLoopSounds(moving, building, fadeInRate, fadeOutRate);
	}

	static String label(final String value) {
		if (value == null) {
			return null;
		}
		final String label = value.trim();
		return label.isEmpty() || "_".equals(label) || "-".equals(label) ? null : label;
	}
}

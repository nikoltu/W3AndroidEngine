package com.etheller.warsmash.util;

/**
 * Degrees to radians and back for the simulation and the scripts. Not by {@link StrictMath}: older class libraries
 * divide by 180 and multiply by pi, those since Java 9 multiply by one factor, and for one angle in four the last bit
 * differs. A game between machines with different libraries would part.
 */
public final class Angles {
	private static final double RADIANS_PER_DEGREE = 0.017453292519943295;
	private static final double DEGREES_PER_RADIAN = 57.29577951308232;

	private Angles() {
	}

	public static double toRadians(final double degrees) {
		return degrees * RADIANS_PER_DEGREE;
	}

	public static double toDegrees(final double radians) {
		return radians * DEGREES_PER_RADIAN;
	}
}

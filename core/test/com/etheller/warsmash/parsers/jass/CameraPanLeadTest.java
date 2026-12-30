package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A map's camera that follows a unit by a pan of 0.25 s every 0.27 s. */
class CameraPanLeadTest {
	@Test
	void theCameraDoesNotStandStillBetweenThePans() {
		final double step = 0.05;
		final double speed = 255;
		double camera = 0;
		double target = 0;
		double rate = 0;
		int pan = 1;
		for (int tick = 1; tick < 2000; tick++) {
			final double time = tick * step;
			final double before = camera;
			camera = (target - camera) <= (rate * step) ? target : camera + (rate * step);
			if (tick > 100) {
				assertTrue((camera - before) > (0.7 * speed * step), "step " + tick + " moved " + (camera - before));
			}
			if ((pan * 0.27) <= (time + 1e-9)) {
				target = speed * time;
				rate = (target - camera) / (0.25 + CameraNatives.panLead(time - (pan * 0.27)));
				pan++;
			}
		}
	}
}

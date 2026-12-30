package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** Where a unit is drawn between the steps of the game. */
class StepTrackTest {
	private static final float STEP = 0.05f;

	/** Frames of uneven length, steps that come a frame early or late: the drawn unit goes as evenly as time does. */
	@Test
	void aWalkingUnitIsDrawnEvenly() {
		final Random random = new Random(3);
		final StepTrack track = new StepTrack();
		double time = 0;
		int tick = 0;
		float before = Float.NaN;
		for (int frame = 0; frame < 3000; frame++) {
			final float delta = 0.011f + (random.nextFloat() * 0.012f);
			time += delta;
			// as in the game loop: the units are placed before the steps that came due are made
			track.sample(tick, tick * 12.75f, 100);
			track.show(time / STEP);
			if (frame > 10) {
				assertEquals(255 * delta, track.getX() - before, 0.05f, "frame " + frame);
				assertEquals(100, track.getY());
			}
			before = track.getX();
			tick = (int) (time / STEP);
		}
	}

	@Test
	void aUnitThatStopsStandsAtItsPlace() {
		final StepTrack track = new StepTrack();
		for (int tick = 0; tick < 20; tick++) {
			track.sample(tick, Math.min(tick, 10) * 12.75f, 0);
			track.show(tick + 0.5);
			assertTrue(track.getX() <= 127.5f);
		}
		assertEquals(127.5f, track.getX());
	}

	@Test
	void aUnitPutElsewhereIsNotDrawnOnTheWay() {
		final StepTrack track = new StepTrack();
		track.sample(1, 0, 0);
		track.show(1.5);
		track.sample(2, 5000, 0);
		track.show(2);
		assertEquals(5000, track.getX());
	}

	/** The picture never goes back when the game drops time it could not keep up with. */
	@Test
	void thePictureNeverGoesBack() {
		final StepTrack track = new StepTrack();
		for (int tick = 0; tick < 5; tick++) {
			track.sample(tick, tick * 10, 0);
			track.show(tick + 1.2);
		}
		final float at = track.getX();
		track.show(4);
		assertEquals(at, track.getX());
	}
}

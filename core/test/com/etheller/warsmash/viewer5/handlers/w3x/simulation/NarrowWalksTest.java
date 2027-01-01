package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** Many units where there is little room: all of them come through, and in a time a player waits for. */
class NarrowWalksTest {
	private static final int STEPS_IN_SECOND = 20;

	private static void allThere(final String name, final int count, final int variant, final int seconds)
			throws IOException {
		final NarrowWalks walks = new NarrowWalks(name, count, variant);
		walks.run(seconds * STEPS_IN_SECOND);
		assertEquals(0, walks.notThere(), walks.row() + "\n" + walks.missing());
		assertEquals(0, walks.stillWalking(), walks.row());
	}

	@Test
	void twoGroupsThatMeetInACorridorGetPastEachOther() throws IOException {
		allThere("meet", 40, 0, 120);
		allThere("meetup", 40, 0, 150);
	}

	@Test
	void twoGroupsThatMeetAtAGapGetPastEachOther() throws IOException {
		allThere("meetgap", 40, 2, 100);
	}

	@Test
	void twoThatMakeRoomDoNotWaitForEachOtherForEver() throws IOException {
		allThere("meet", 24, 22, 100);
	}

	@Test
	void unitsThatMakeRoomDoNotGiveUpInTheGap() throws IOException {
		allThere("meetgap", 100, 25, 400);
	}

	@Test
	void everyWorkerOfThreePlayersGetsGoldFromOneMine() throws IOException {
		final MineCrowd crowd = new MineCrowd(40);
		final String row = crowd.run(1200);
		assertTrue(crowd.withoutTrip() == 0, row);
	}
}

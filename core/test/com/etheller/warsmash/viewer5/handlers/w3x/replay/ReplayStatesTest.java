package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** Where a watched replay can go back to: how many files that are, which go first, and that none stays behind. */
class ReplayStatesTest {
	private static final int INTERVAL = 100;
	private static final int SIZE = 1000;

	@TempDir
	Path dir;

	private FileHandle folder() {
		return new FileHandle(this.dir.resolve(CSaveStorage.REPLAY_STATES).toFile());
	}

	/** A replay watched from one step to another, whose saves are all of one size. */
	private static void watch(final ReplayStates states, final int from, final int to) {
		states.goOnFrom(from);
		for (int tick = from + 1; tick <= to; tick++) {
			if (states.isDue(tick)) {
				states.fileOf(tick).writeBytes(new byte[SIZE], false);
				states.add(tick, null);
				CSaveStorage.finishBackgroundWrites();
			}
		}
	}

	private static int tickBefore(final ReplayStates states, final int tick) {
		final ReplayStates.State state = states.nearest(tick);
		return state == null ? 0 : state.getTick();
	}

	@Test
	void theLastOneBeforeTheStepIsTaken() {
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE);
		watch(states, 0, 1050);
		assertNull(states.nearest(99));
		assertEquals(100, tickBefore(states, 100));
		assertEquals(300, tickBefore(states, 399));
		assertEquals(1000, tickBefore(states, 5000));
		assertEquals(states.fileOf(300), states.nearest(399).getFile());
	}

	@Test
	void theFilesKeepToTheirRoomAndGetFartherApartTheOlderTheyAre() {
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, 8 * SIZE);
		for (int to = 1000; to <= 6000; to += 1000) {
			watch(states, to - 1000, to);
			assertTrue(folder().list().length <= 8);
		}
		assertEquals(8, folder().list().length);
		assertEquals(6000, tickBefore(states, 6000));
		final List<Integer> kept = new ArrayList<>();
		for (int tick = 6000; tick > 0; tick = tickBefore(states, tick - 1)) {
			kept.add(0, tick);
		}
		assertEquals(Arrays.asList(1600, 3200, 4000, 4800, 5200, 5600, 5800, 6000), kept);
	}

	@Test
	void whatIsThereIsNotKeptAgain() {
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE);
		watch(states, 0, 1000);
		final int files = folder().list().length;
		watch(states, 500, 1000);
		watch(states, 0, 1040);
		assertEquals(files, folder().list().length);
	}

	@Test
	void anotherProgramsFilesAreRemovedAtTheStartAndTheOwnAtTheEnd() {
		folder().child("7300.w3z").writeBytes(new byte[SIZE], false);
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE);
		assertFalse(folder().exists());
		watch(states, 0, 300);
		assertTrue(folder().exists());
		states.removeAll();
		assertFalse(folder().exists());
		assertNull(states.nearest(300));
		assertFalse(states.isDue(10_000));
	}

	@Test
	void theNextOneMayBeAskedForBeforeTheLastOneIsWritten() {
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE);
		final CountDownLatch bothAsked = new CountDownLatch(1);
		CSaveStorage.runAfterBackgroundWrites(() -> {
			try {
				bothAsked.await();
			}
			catch (final InterruptedException e) {
				throw new IllegalStateException(e);
			}
		});
		for (final int tick : new int[] { 100, 200 }) {
			CSaveStorage.runAfterBackgroundWrites(() -> states.fileOf(tick).writeBytes(new byte[SIZE], false));
			states.add(tick, null);
		}
		bothAsked.countDown();
		CSaveStorage.finishBackgroundWrites();
		assertEquals(200, tickBefore(states, 250));
		assertEquals(100, tickBefore(states, 150));
		assertTrue(states.isDue(300));
	}

	private ReplayStates careful() {
		return new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE, 1000, 50, 30);
	}

	@Test
	void noneIsKeptWhileTheBeginningIsNearAndNobodyWentBack() {
		final ReplayStates states = careful();
		states.played(999);
		assertFalse(states.isDue(500));
		assertFalse(states.isDueWatched(500));
		assertFalse(states.isDueInPause(500));
		states.played(1);
		assertTrue(states.isDue(500));
		assertTrue(states.isDueWatched(500));
		assertTrue(states.isDueInPause(500));
		final ReplayStates gone = careful();
		gone.want();
		assertTrue(gone.isDue(INTERVAL));
		assertFalse(gone.isDue(INTERVAL - 1));
	}

	@Test
	void afterASlowOneTheNextWhileWatchedIsFartherAway() {
		final ReplayStates states = careful();
		states.want();
		states.took(50);
		states.fileOf(100).writeBytes(new byte[SIZE], false);
		states.add(100, null);
		CSaveStorage.finishBackgroundWrites();
		assertTrue(states.isDueWatched(200));
		states.took(51);
		assertFalse(states.isDueWatched(299));
		assertTrue(states.isDueWatched(300));
		assertFalse(states.isLate(329));
		assertTrue(states.isLate(330));
		states.took(120);
		assertFalse(states.isDueWatched(399));
		assertTrue(states.isDueWatched(400));
		states.took(100_000);
		assertTrue(states.isDueWatched(500));
		// a skip shows nothing, and a pause stands still
		assertTrue(states.isDue(200));
		assertTrue(states.isDueInPause(150));
		assertFalse(states.isDueInPause(149));
	}

	@Test
	void slowStepsAreNeverPlayedAgainForLong() {
		final ReplayStates states = careful();
		states.want();
		states.took(100_000);
		states.fileOf(100).writeBytes(new byte[SIZE], false);
		states.add(100, null);
		CSaveStorage.finishBackgroundWrites();
		states.stepped(999);
		assertFalse(states.isDueWatched(499));
		assertTrue(states.isDueWatched(500));
		states.stepped(1);
		assertFalse(states.isDueWatched(199));
		assertTrue(states.isDueWatched(200));
		assertFalse(states.isLate(229));
		assertTrue(states.isLate(230));
		states.goOnFrom(100);
		assertFalse(states.isDueWatched(499));
	}

	@Test
	void oneIsKeptShortlyBeforeThePlaceASkipGoesTo() {
		final ReplayStates states = careful();
		assertFalse(states.isDueInSkip(80, 90), "nobody asked");
		states.want();
		assertFalse(states.isDueInSkip(77, 90));
		assertTrue(states.isDueInSkip(78, 90));
		assertFalse(states.isDueInSkip(90, 90));
		assertFalse(states.isDueInSkip(20, 25), "the beginning is near");
		states.fileOf(78).writeBytes(new byte[SIZE], false);
		states.add(78, null);
		CSaveStorage.finishBackgroundWrites();
		assertFalse(states.isDueInSkip(79, 90));
		assertFalse(states.isDueInSkip(95, 100));
		assertTrue(states.isDueInSkip(138, 150));
		assertEquals(78, tickBefore(states, 85));
	}

	/** As on a full disk. */
	@Test
	void afterAFileThatCouldNotBeWrittenNoMoreAreTried() {
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE);
		watch(states, 0, 100);
		states.add(200, null);
		CSaveStorage.finishBackgroundWrites();
		assertFalse(states.isDue(300));
		assertEquals(100, tickBefore(states, 300));
	}

	@Test
	void theyAreNoSavesOfThePlayer() {
		final ReplayStates states = new ReplayStates(folder(), INTERVAL, Long.MAX_VALUE);
		assertTrue(CSaveStorage.isContinuation(states.fileOf(100)));
		assertFalse(CSaveStorage.isContinuation(new FileHandle("Save/Player/100.w3z")));
	}
}

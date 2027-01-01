package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;

/** A map that changes its boards in every step does not make the pictures wait for the steps. */
class BoardsWhileAStepRunsTest {
	private static final Duration SOON = Duration.ofSeconds(5);
	private final CountDownLatch stepBegun = new CountDownLatch(1);
	private final CountDownLatch stepMayEnd = new CountDownLatch(1);
	private final BoardsInCinematicsTest boards = new BoardsInCinematicsTest();
	private final MeleeUI ui = (MeleeUI) TestObjects.get(this.boards, "ui");
	private SimThread thread;

	@BeforeEach
	void startGame() throws ClassNotFoundException {
		this.thread = new SimThread(new SimThread.Stepper() {
			@Override
			public int step(final int pendingSteps) {
				BoardsWhileAStepRunsTest.this.stepBegun.countDown();
				try {
					BoardsWhileAStepRunsTest.this.stepMayEnd.await();
				}
				catch (final InterruptedException exc) {
					Thread.currentThread().interrupt();
				}
				return SimThread.STEPPED;
			}

			@Override
			public void idle() {
			}
		});
		final Object threads = TestObjects
				.allocate(Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSimThread"));
		TestObjects.set(threads, "free", this.thread);
		TestObjects.set(threads, "thread", this.thread);
		TestObjects.set(this.ui.war3MapViewer, "simThread", threads);
		TestObjects.set(TestObjects.get(this.ui, "cinematics"), "interfaceShown", true);
	}

	@AfterEach
	void endGame() {
		this.stepMayEnd.countDown();
		this.thread.shutdown(5000);
		SimThreadGuard.reset();
	}

	private void beginStep() throws InterruptedException {
		this.thread.start();
		this.thread.grant(1, 1);
		this.stepBegun.await();
	}

	private void endStep() {
		this.stepMayEnd.countDown();
		this.thread.awaitGranted();
	}

	@Test
	void theMultiboardIsReadAfterTheStep() throws Exception {
		final CMultiboard board = new CMultiboard();
		board.setDisplayed(true);
		final MeleeUIMultiboard multiboard = (MeleeUIMultiboard) TestObjects.get(this.ui, "multiboard");
		multiboard.update(board);
		final int before = (Integer) TestObjects.get(multiboard, "shownVersion");
		assertEquals(board.getVersion(), before);
		beginStep();
		board.setTitle("changed");
		assertTimeoutPreemptively(SOON, () -> multiboard.update(board));
		assertEquals(before, TestObjects.get(multiboard, "shownVersion"));
		endStep();
		// the thread may still be putting the step away at the first pictures
		for (int picture = 0; picture < 5; picture++) {
			multiboard.update(board);
		}
		assertEquals(board.getVersion(), TestObjects.get(multiboard, "shownVersion"));
		assertNotEquals(before, board.getVersion());
	}

	@Test
	void theLeaderboardIsReadAfterTheStep() throws Exception {
		final CLeaderboard board = TestObjects.allocate(CLeaderboard.class);
		TestObjects.set(board, "version", 7);
		final MeleeUIMessages messages = (MeleeUIMessages) TestObjects.get(this.ui, "messages");
		TestObjects.set(messages, "leaderboardFrame", null);
		TestObjects.set(messages, "shownLeaderboard", board);
		beginStep();
		assertTimeoutPreemptively(SOON, messages::updateLeaderboard);
		assertEquals(-1, TestObjects.get(messages, "leaderboardVersion"));
		endStep();
		for (int picture = 0; picture < 5; picture++) {
			messages.updateLeaderboard();
		}
		assertEquals(7, TestObjects.get(messages, "leaderboardVersion"));
	}

	/** Steps without a pause between them do not keep a board from being read for ever. */
	@Test
	void oneOfAFewPicturesWaitsForTheStep() throws Exception {
		final CLeaderboard board = TestObjects.allocate(CLeaderboard.class);
		TestObjects.set(board, "version", 7);
		final MeleeUIMessages messages = (MeleeUIMessages) TestObjects.get(this.ui, "messages");
		TestObjects.set(messages, "leaderboardFrame", null);
		TestObjects.set(messages, "shownLeaderboard", board);
		beginStep();
		assertTimeoutPreemptively(SOON, () -> {
			for (int picture = 0; picture < 5; picture++) {
				messages.updateLeaderboard();
			}
		});
		assertEquals(-1, TestObjects.get(messages, "leaderboardVersion"));
		final Thread end = new Thread(() -> {
			try {
				Thread.sleep(200);
			}
			catch (final InterruptedException exc) {
				Thread.currentThread().interrupt();
			}
			this.stepMayEnd.countDown();
		});
		end.start();
		messages.updateLeaderboard();
		end.join();
		assertEquals(7, TestObjects.get(messages, "leaderboardVersion"));
	}
}

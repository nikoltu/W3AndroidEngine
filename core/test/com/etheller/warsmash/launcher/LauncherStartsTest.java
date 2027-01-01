package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which starts of the launcher bring the plain page; every run of the program has an object of its own. */
class LauncherStartsTest {
	@TempDir
	File temp;

	private LauncherStarts program() {
		return new LauncherStarts(new File(this.temp, "files/launcher-crashes"));
	}

	private void crashAtStart() {
		final LauncherStarts starts = program();
		starts.launcherStarts();
		starts.crashed();
	}

	private boolean due() {
		return program().isPlainPageDue();
	}

	@Test
	void theThirdStartAfterTwoCrashesShowsThePlainPage() {
		assertFalse(due());
		crashAtStart();
		assertFalse(due());
		crashAtStart();
		assertTrue(due());
		// Closed there, it comes again.
		assertTrue(due());
	}

	@Test
	void aStartThatShowsAPageEndsTheRow() {
		crashAtStart();
		final LauncherStarts starts = program();
		starts.launcherStarts();
		starts.pageShown();
		crashAtStart();
		assertFalse(due());
	}

	@Test
	void aCrashAfterThePageIsNone() {
		for (int i = 0; i < 3; i++) {
			final LauncherStarts starts = program();
			starts.launcherStarts();
			starts.pageShown();
			starts.crashed();
		}
		assertFalse(due());
	}

	@Test
	void aGameThatCrashesIsNone() {
		for (int i = 0; i < 3; i++) {
			// Started without the launcher.
			program().crashed();
			// Started by the launcher's window before a page of it showed.
			final LauncherStarts starts = program();
			starts.launcherStarts();
			starts.launcherLeft();
			starts.crashed();
		}
		assertFalse(due());
	}

	@Test
	void aStartThatWasClosedOrKilledIsNone() {
		crashAtStart();
		for (int i = 0; i < 3; i++) {
			// Killed by the system: nothing of the program runs any more.
			program().launcherStarts();
			final LauncherStarts closed = program();
			closed.launcherStarts();
			closed.launcherLeft();
		}
		assertFalse(due());
	}

	@Test
	void twoFailedThreadsOfOneStartAreOneCrash() {
		final LauncherStarts starts = program();
		starts.launcherStarts();
		starts.crashed();
		starts.crashed();
		assertFalse(due());
	}

	@Test
	void theLauncherStartedFromThePlainPageCountsOn() {
		crashAtStart();
		crashAtStart();
		final LauncherStarts again = program();
		again.plainPageAnswered();
		assertFalse(again.isPlainPageDue());
		again.launcherStarts();
		again.crashed();
		assertTrue(due());
		final LauncherStarts works = program();
		works.plainPageAnswered();
		works.launcherStarts();
		works.pageShown();
		assertFalse(due());
	}
}

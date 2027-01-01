package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ProgramEndTest {
	@Test
	void aGameTakenOffTheScreenForMemoryIsSaidToHaveRunOutOfIt() {
		assertEquals(ProgramEnd.OUT_OF_MEMORY, ProgramEnd.of(ProgramEnd.REASON_LOW_MEMORY, 0, true, true));
		assertEquals(ProgramEnd.OUT_OF_MEMORY, ProgramEnd.of(ProgramEnd.REASON_SIGNALED, 9, true, false));
	}

	@Test
	void aGameInTheBackgroundIsTakenWithoutAWord() {
		assertEquals(ProgramEnd.STOPPED, ProgramEnd.of(ProgramEnd.REASON_LOW_MEMORY, 0, false, true));
		assertEquals(ProgramEnd.STOPPED, ProgramEnd.of(ProgramEnd.REASON_SIGNALED, 9, false, false));
	}

	@Test
	void aSignalIsNotTakenForMemoryWhereTheDeviceWouldHaveSaidSo() {
		assertEquals(ProgramEnd.STOPPED, ProgramEnd.of(ProgramEnd.REASON_SIGNALED, 9, true, true));
		assertEquals(ProgramEnd.STOPPED, ProgramEnd.of(ProgramEnd.REASON_SIGNALED, 15, true, false));
	}

	@Test
	void errorsAreCrashesWhereverTheProgramWas() {
		for (final int reason : new int[] { ProgramEnd.REASON_CRASH, ProgramEnd.REASON_CRASH_NATIVE,
				ProgramEnd.REASON_ANR, ProgramEnd.REASON_INITIALIZATION_FAILURE }) {
			assertEquals(ProgramEnd.CRASHED, ProgramEnd.of(reason, 0, true, true));
			assertEquals(ProgramEnd.CRASHED, ProgramEnd.of(reason, 0, false, true));
		}
		// a player who stopped it (10, 11)
		assertEquals(ProgramEnd.STOPPED, ProgramEnd.of(10, 0, true, true));
	}
}

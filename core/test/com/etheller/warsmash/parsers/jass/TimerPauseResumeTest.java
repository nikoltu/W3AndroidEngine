package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/** When the timers of a script expire, and what they read, when they are paused, resumed and started again. */
class TimerPauseResumeTest {
	private static final double TOLERANCE = 0.03;

	private static final String BASE = String.join("\n", //
			"native CreateTimer takes nothing returns timer", //
			"native DestroyTimer takes timer t returns nothing", //
			"native TimerStart takes timer t, real timeout, boolean periodic, code c returns nothing", //
			"native PauseTimer takes timer t returns nothing", //
			"native ResumeTimer takes timer t returns nothing", //
			"native GetExpiredTimer takes nothing returns timer", //
			"native TimerGetElapsed takes timer t returns real", //
			"native TimerGetRemaining takes timer t returns real", //
			"native TimerGetTimeout takes timer t returns real", //
			"globals", //
			"    timer clock = null", //
			"    timer other = null", //
			"    integer fires = 0", //
			"endglobals", //
			"function Read takes nothing returns nothing", //
			"    call Length(\"elapsed\", TimerGetElapsed(clock))", //
			"    call Length(\"remaining\", TimerGetRemaining(clock))", //
			"    call Length(\"timeout\", TimerGetTimeout(clock))", //
			"endfunction", //
			"function Pause takes nothing returns nothing", //
			"    call PauseTimer(clock)", //
			"endfunction", //
			"function Resume takes nothing returns nothing", //
			"    call ResumeTimer(clock)", //
			"    call Read()", //
			"endfunction", //
			"function PauseAndResume takes nothing returns nothing", //
			"    call PauseTimer(clock)", //
			"    call Resume()", //
			"endfunction", //
			"function Fire takes nothing returns nothing", //
			"    set fires = fires + 1", //
			"    call Mark(\"fire\")", //
			"endfunction", //
			"function At takes real time, code c returns nothing", //
			"    call TimerStart(CreateTimer(), time, false, c)", //
			"endfunction", //
			"");

	private static TimedScript play(final double seconds, final String functions, final String... main)
			throws Exception {
		return new TimedScript(BASE, functions, "function main takes nothing returns nothing",
				"set clock = CreateTimer()", String.join("\n", main), "endfunction").run(seconds);
	}

	private static void assertNoted(final TimedScript script, final String name, final double... expected) {
		assertArrayEquals(expected, script.noted(name), TOLERANCE, name);
	}

	@Test
	void anExpiredTimerFiresAtOnceWhenResumedAndOnceMoreAfterItsLength() throws Exception {
		final TimedScript script = play(6, "", "call TimerStart(clock, 0.5, false, function Fire)",
				"call At(2, function Resume)");
		assertNoted(script, "fire", 0.5, 2, 2.5);
		assertNoted(script, "remaining", 0);
		assertNoted(script, "elapsed", 0);
	}

	@Test
	void aTimerResumedInItsOwnCallbackFiresAtOnceAndOnceMore() throws Exception {
		final TimedScript script = play(5, String.join("\n", "function Again takes nothing returns nothing",
				"call Fire()", "if fires == 1 then", "call ResumeTimer(GetExpiredTimer())", "endif", "endfunction"),
				"call TimerStart(clock, 0.8, false, function Again)");
		assertNoted(script, "fire", 0.8, 0.8, 1.6);
	}

	@Test
	void anExpiredTimerWithoutACallbackReadsNothingWhenResumed() throws Exception {
		final TimedScript script = play(3, "", "call TimerStart(clock, 0.6, false, null)",
				"call At(2, function Resume)");
		assertNoted(script, "remaining", 0);
		assertNoted(script, "elapsed", 0);
	}

	@Test
	void aOneShotTimerPausedOnTheWayFiresTwiceOnceResumed() throws Exception {
		final TimedScript script = play(8, "", "call TimerStart(clock, 1, false, function Fire)",
				"call At(0.3, function Pause)", "call At(1.4, function Resume)");
		assertNoted(script, "fire", 2.1, 3.1);
	}

	@Test
	void aOneShotTimerPausedAndResumedAtOnceKeepsItsTimeAndFiresTwice() throws Exception {
		final TimedScript script = play(6, "", "call TimerStart(clock, 1.2, false, function Fire)",
				"call At(0.3, function PauseAndResume)");
		assertNoted(script, "remaining", 0.9);
		assertNoted(script, "fire", 1.2, 2.4);
	}

	@Test
	void aPausedPeriodicTimerReadsWhereItStopped() throws Exception {
		final TimedScript script = play(4, "", "call TimerStart(clock, 1, true, function Fire)",
				"call At(0.4, function Pause)", "call At(0.4, function Read)", "call At(3, function Read)");
		assertNoted(script, "elapsed", 0.4, 0.4);
		assertNoted(script, "remaining", 0.6, 0.6);
		assertNoted(script, "timeout", 1, 1);
		assertNoted(script, "fire");
	}

	@Test
	void anExpiredTimerReadsItsWholeLengthAsElapsed() throws Exception {
		final TimedScript script = play(3, "", "call TimerStart(clock, 1, false, function Fire)",
				"call At(2.5, function Read)");
		assertNoted(script, "elapsed", 1);
		assertNoted(script, "remaining", 0);
	}

	@Test
	void aPeriodicTimerThatDestroysItselfFiresNoMore() throws Exception {
		final TimedScript script = play(4, String.join("\n", "function Ends takes nothing returns nothing",
				"call Fire()", "if fires == 2 then", "call DestroyTimer(GetExpiredTimer())", "endif", "endfunction"),
				"call TimerStart(clock, 0.5, true, function Ends)");
		assertNoted(script, "fire", 0.5, 1);
	}

	@Test
	void aTimerPausedByAnEarlierOneDueAtTheSameTimeDoesNotFire() throws Exception {
		final TimedScript script = play(4,
				String.join("\n", "function Stops takes nothing returns nothing", "set fires = fires + 1",
						"if fires == 2 then", "call PauseTimer(other)", "endif", "endfunction",
						"function Second takes nothing returns nothing", "call Mark(\"other\")", "endfunction"),
				"set other = CreateTimer()", "call TimerStart(clock, 0.5, true, function Stops)",
				"call TimerStart(other, 0.5, true, function Second)");
		assertNoted(script, "other", 0.5);
	}

	@Test
	void aPeriodicTimerStartedAgainAsAOneShotFiresOnceMore() throws Exception {
		final TimedScript script = play(6,
				String.join("\n", "function Changes takes nothing returns nothing", "call Fire()", "if fires == 2 then",
						"call TimerStart(GetExpiredTimer(), 1, false, function Fire)", "endif", "endfunction"),
				"call TimerStart(clock, 0.5, true, function Changes)");
		assertNoted(script, "fire", 0.5, 1, 2);
	}

	/** A real of a script goes past the range of a float, where a timer's length is infinite. */
	@Test
	void aPeriodicTimerOfAnEndlessLengthNeverFires() {
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(30), () -> {
			final TimedScript script = play(1, "",
					"call TimerStart(clock, 1000000000.0 * 1000000000.0 * 1000000000.0 * 1000000000.0 * 500.0, true, function Fire)");
			assertArrayEquals(new double[0], script.noted("fire"));
		});
	}
}

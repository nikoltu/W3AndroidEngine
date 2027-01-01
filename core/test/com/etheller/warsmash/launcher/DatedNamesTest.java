package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class DatedNamesTest {
	@Test
	void filesOfATimeToComeAreOlderThanThoseMadeSinceTheClockWasSetBack() {
		final long now = 1_000_000_000L;
		final List<Long> expected = Arrays.asList(now + 1500, now, now - 5, 3L, now + 900_000, now + 800_000);
		final List<Long> times = new ArrayList<>(expected);
		Collections.sort(times);
		times.sort((a, b) -> DatedNames.newerFirst(a, b, now));
		assertEquals(expected, times);
	}
}

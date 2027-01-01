package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class ListedPathsTest {
	/** "a_" and "b@" have one hash, so that only the order they come in parts the two names; of "c" and "C" one stays. */
	@Test
	void theOrderOfTheListDoesNotShow() {
		final List<String> listed = new ArrayList<>(
				Arrays.asList("Scripts/a_.j", "Scripts/b@.j", "scripts/c.j", "Scripts/C.j"));
		final String expected = ListedPaths.byLowerCase(listed).toString();
		Collections.reverse(listed);
		assertEquals(expected, ListedPaths.byLowerCase(listed).toString());
		assertEquals("scripts/c.j", ListedPaths.byLowerCase(listed).get("scripts/c.j"));
	}
}

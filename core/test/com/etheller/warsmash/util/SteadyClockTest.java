package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** The device's clock may jump an hour or a year while a game runs: nothing the game times may hang on it. */
class SteadyClockTest {
	private static final Pattern DEVICE_CLOCK = Pattern.compile("currentTimeMillis|TimeUtils\\.millis\\(|Instant\\.now");
	/** These want the day: for a name, for a file's age, for the start of the game, for the log. */
	private static final Set<String> TIME_OF_DAY = new TreeSet<>(Arrays.asList("CGameStartTime.java", "GameReplays.java",
			"MenuMapStart.java", "MenuUI.java", "PerfIndicator.java"));
	private static final String[] TIMED = { "viewer5", "movie", "parsers/fdf", "parsers/jass",
			"WarsmashGdxMapScreen.java", "WarsmashGdxMultiScreenGame.java" };

	@Test
	void theGameIsNotTimedByTheClockOfTheDevice() throws IOException {
		final List<String> found = new ArrayList<>();
		for (final String timed : TIMED) {
			final List<Path> files;
			try (Stream<Path> all = Files.walk(Paths.get("src/com/etheller/warsmash", timed))) {
				files = all.filter(file -> file.toString().endsWith(".java")).collect(Collectors.toList());
			}
			assertTrue(!files.isEmpty(), timed);
			for (final Path file : files) {
				final String name = file.getFileName().toString();
				if (TIME_OF_DAY.contains(name)) {
					continue;
				}
				for (final String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\n")) {
					if (DEVICE_CLOCK.matcher(line).find() && !line.contains("setLastModified(")) {
						found.add(name + ": " + line.trim());
					}
				}
			}
		}
		assertEquals(List.of(), found);
	}

	@Test
	void itGoesForwardAtThePaceOfTime() throws InterruptedException {
		final long start = SteadyClock.millis();
		final long nanos = System.nanoTime();
		Thread.sleep(30);
		final long passed = (System.nanoTime() - nanos) / 1_000_000L;
		assertTrue(Math.abs((SteadyClock.millis() - start) - passed) <= 5);
	}
}

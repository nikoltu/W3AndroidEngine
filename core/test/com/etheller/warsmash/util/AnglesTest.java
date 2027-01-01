package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** Players of one game turn degrees into the same radians, whichever class library their machines have. */
class AnglesTest {
	private static final Path SOURCE = Path.of("src/com/etheller/warsmash");
	private static final List<String> GAME = List.of("viewer5/handlers/w3x/simulation", "parsers/jass", "parsers/lua");
	/** These make the units, items and destructables of the game, and pictures. */
	private static final List<String> MAKERS = List.of("viewer5/handlers/w3x/MapViewerUnits.java",
			"viewer5/handlers/w3x/MapViewerSimWorld.java", "viewer5/handlers/w3x/MapViewerDoodads.java");
	private static final Pattern CONVERSION = Pattern.compile("\\b(Strict)?Math\\s*\\.\\s*to(Radians|Degrees)\\b");
	private static final Pattern ROUGH = Pattern
			.compile("\\bMath\\s*\\.\\s*(sin|cos|tan|atan2?|asin|acos|pow|exp|log|log10|cbrt|hypot)\\b");

	/** So a game or a replay from a computer goes on as before. */
	@Test
	void anglesAreThoseOfTheDesktop() {
		for (int i = -72_000; i <= 72_000; i++) {
			final double degrees = i / 100.0;
			assertEquals(StrictMath.toRadians(degrees), Angles.toRadians(degrees), "" + degrees);
			assertEquals(StrictMath.toDegrees(degrees / 100), Angles.toDegrees(degrees / 100), "" + (degrees / 100));
		}
	}

	@Test
	void theGameWorksOutNoAngleByWhatDiffersBetweenMachines() throws IOException {
		final List<String> found = new ArrayList<>();
		find(GAME, CONVERSION, found);
		find(MAKERS, CONVERSION, found);
		find(GAME, ROUGH, found);
		assertEquals(List.of(), found);
	}

	private static void find(final List<String> places, final Pattern unwanted, final List<String> found)
			throws IOException {
		for (final String place : places) {
			final List<Path> files;
			try (Stream<Path> all = Files.walk(SOURCE.resolve(place))) {
				files = all.filter(file -> file.toString().endsWith(".java")).sorted().collect(Collectors.toList());
			}
			assertFalse(files.isEmpty(), place);
			for (final Path file : files) {
				final String[] lines = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\n");
				for (int i = 0; i < lines.length; i++) {
					if (unwanted.matcher(lines[i]).find()) {
						found.add(file.getFileName() + ":" + (i + 1));
					}
				}
			}
		}
	}
}

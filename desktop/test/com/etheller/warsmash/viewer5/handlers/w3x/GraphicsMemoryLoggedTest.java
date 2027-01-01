package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/** The log of a map tells once what the map takes of the graphics memory. */
class GraphicsMemoryLoggedTest {
	private static final float FRAME = 0.03f;

	@Test
	void theLogTellsTheGraphicsMemoryOnceForEachMap() throws Exception {
		DrawnGame.installBackend();
		final DrawnGame game = new DrawnGame(new String(
				Files.readAllBytes(
						Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/remembered-buildings.j")),
				StandardCharsets.UTF_8).replace("\r\n", "\n"));
		final PrintStream before = System.out;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		System.setOut(new PrintStream(log, true, "UTF-8"));
		try {
			game.frames(2600, FRAME);
		}
		finally {
			System.setOut(before);
			game.dispose();
		}
		final List<String> lines = log.toString("UTF-8").lines().filter(line -> line.contains("Graphics memory"))
				.collect(Collectors.toList());
		assertEquals(1, lines.size(), lines.toString());
		assertTrue(lines.get(0).matches(".*model textures (?!0\\.0)\\S+ MB in [1-9]\\d* .*ground (?!0\\.0)\\S+ MB.*"), lines.get(0));
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.ref.SoftReference;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassParseCache;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** A map that is played again runs on the script its last game compiled, and goes as it went then. */
class SecondGameScriptTest {
	@BeforeEach
	void nothingKept() {
		KeptBetweenGames.release();
		JassParseCache.takeCompiled("none");
	}

	private static Object kept() throws Exception {
		final Field field = KeptBetweenGames.class.getDeclaredField("things");
		field.setAccessible(true);
		final Map<?, ?> things = (Map<?, ?>) ((SoftReference<?>) field.get(null)).get();
		final Object kept = things == null ? null : things.get("compiled scripts");
		return kept == null ? null : TestObjects.get(kept, "thing");
	}

	private static List<Integer> play(final String script) throws Exception {
		final DrawnGame game = new DrawnGame(script);
		final List<Integer> checksums = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			game.frames(40, 0.15f);
			checksums.add(SimulationChecksum.compute(game.viewer.simulation));
		}
		game.dispose();
		return checksums;
	}

	@Test
	void theNextGameTakesTheScriptOfTheLastAndGoesTheSame() throws Exception {
		final String script = new String(
				Files.readAllBytes(Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j")),
				StandardCharsets.UTF_8);
		assertNull(kept());
		final List<Integer> first = play(script);
		final Object compiled = kept();
		assertNotNull(compiled);
		assertEquals(first, play(script));
		assertSame(compiled, kept(), "compiled again");
		play(script + "\nfunction Another takes nothing returns nothing\nendfunction\n");
		assertNotNull(kept());
		assertNotSame(compiled, kept(), "another script of the same map");
		KeptBetweenGames.release();
		assertNull(kept(), "short of memory");
		assertEquals(first, play(script));
	}
}

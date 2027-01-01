package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.ExecutedCode;

/** What the loading of a map and the pictures of a game spend their time in is compiled when the Android app is installed. */
class PicturesCompiledAheadTest {
	/** Of all a part executes; a method not compiled takes some fifteen times as long. */
	private static final double MUCH = 0.004;
	/** The libraries of the tests and the driver that draws nothing. */
	private static final String[] NOT_IN_THE_APP = { "org/junit/", "org/opentest4j/", "org/lwjgl/",
			"com/etheller/warsmash/desktop/", "com/badlogic/gdx/backends/lwjgl/" };

	@Test
	void whatLoadingAndDrawingUseMuchIsInTheProfile() throws Exception {
		final List<ExecutedCode.Section> sections = ExecutedCode.run(Scenes.class, List.of());
		assertEquals(4, sections.size());
		assertEquals("", String.join("\n", ExecutedCode.notCompiledAhead(sections, MUCH, NOT_IN_THE_APP)));
	}

	/** Played in the Java that counts. */
	static final class Scenes {
		public static void main(final String[] args) throws Exception {
			final MadeUpData data = new LargeGame(1500, 800, 6000, 129).make();
			ExecutedCode.forget();
			final DrawnGame large = new DrawnGame(data, null, false, made -> {
			});
			ExecutedCode.section("loading a map");
			large.frames(60, 0.05f);
			ExecutedCode.section("pictures of a large map");
			large.dispose();
			final DrawnGame game = new DrawnGame(
					Files.readString(Path.of("test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j")));
			ExecutedCode.forget();
			game.frames(300, 0.05f);
			ExecutedCode.section("pictures of effects and units");
			game.dispose();
			final TownFrameTest town = new TownFrameTest();
			town.aFight();
			ExecutedCode.forget();
			town.housesSideBySideAreDrawnTogether();
			ExecutedCode.section("pictures of a town with shadows");
			town.restore();
			System.exit(0);
		}
	}
}

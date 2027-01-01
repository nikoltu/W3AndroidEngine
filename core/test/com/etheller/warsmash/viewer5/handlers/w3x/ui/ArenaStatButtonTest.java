package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.testing.TestObjects;

/** The Attribute Bonus button goes where the player puts the block of round buttons, at the block's size. */
class ArenaStatButtonTest {
	static {
		GdxNativesLoader.load();
	}

	@Test
	void theStatButtonBelongsToTheRoundButtons() throws IOException {
		for (final int[] size : new int[][] { { 2400, 1080 }, { 2560, 1600 } }) {
			try (HudStage hud = new HudStage(size[0], size[1], 100, HudStage.Data.WIDE, true, 3)) {
				final HeroArenaHud console = (HeroArenaHud) TestObjects.get(hud.stage.ui, "arenaHud");
				final ArenaHudLayout layout = console.hudLayout();
				final float[] block = new float[4];
				console.editorBlockUsual(block);
				final float[] attack = layout.attack.clone();
				final float[] usual = layout.attribute.clone();
				final String at = " at " + size[0] + "x" + size[1];

				for (final float scale : new float[] { 0.8f, 1.2f }) {
					final TouchHudLayout moved = new TouchHudLayout();
					moved.set(Element.ABILITIES, -0.1f, 0.05f, scale);
					TouchHudLayout.install(moved);
					console.editorBlockUsual(block);
					final float drawn = layout.blockScale;
					assertNotEquals(1f, drawn, 0.05f, "the block is resized" + at);
					assertEquals(usual[2] * drawn, layout.attribute[2], 0.01f, "size" + at);
					assertEquals((usual[0] - attack[0]) * drawn, layout.attribute[0] - layout.attack[0], 0.01f,
							"x from Attack" + at);
					assertEquals((usual[1] - attack[1]) * drawn, layout.attribute[1] - layout.attack[1], 0.01f,
							"y from Attack" + at);
				}

				TouchHudLayout.install(new TouchHudLayout());
				console.editorBlockUsual(block);
				assertArrayEquals(usual, layout.attribute, 0.01f, "where it was with nothing changed" + at);
			}
		}
	}
}

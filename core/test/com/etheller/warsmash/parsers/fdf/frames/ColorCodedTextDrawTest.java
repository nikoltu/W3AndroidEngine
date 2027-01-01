package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.etheller.warsmash.testing.TestObjects;

/** A floating text drawn frame after frame: its letters are laid out once, and look as if they were each time. */
class ColorCodedTextDrawTest {
	private static final class CornerBatch extends SpriteBatch {
		private float[] corners;

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
			final int before = this.corners.length;
			this.corners = Arrays.copyOf(this.corners, before + count);
			System.arraycopy(vertices, offset, this.corners, before, count);
		}
	}

	private final CornerBatch batch = TestObjects.allocate(CornerBatch.class);
	private final LetterFont letters = new LetterFont();
	private final BitmapFont font = this.letters.font();
	private final ColorCodedText text = new ColorCodedText();

	private float[] drawn(final Runnable drawing) {
		this.batch.corners = new float[0];
		drawing.run();
		return this.batch.corners;
	}

	private float[] plain(final String shown, final float x, final float y, final Color color) {
		return drawn(() -> {
			this.font.setColor(color);
			this.font.draw(this.batch, shown, x, y);
		});
	}

	private static float[] joined(final float[] first, final float[] second) {
		final float[] all = Arrays.copyOf(first, first.length + second.length);
		System.arraycopy(second, 0, all, first.length, second.length);
		return all;
	}

	@Test
	void theShadowAndTheTextTakeTheirOwnColorAndPlaceEveryTime() {
		this.text.set("+12|cffff0000 gold", this.font, new GlyphLayout(), LetterFont.LINE, 0);
		for (int frame = 0; frame < 4; frame++) {
			final float x = 100 + (frame * 3);
			final float y = 50 + (frame * 7);
			final Color shadow = new Color(0, 0, 0, 1 - (frame / 5f));
			final Color base = new Color(1, 0.8f, 0.1f, 1 - (frame / 5f));
			final Color red = new Color(1, 0, 0, base.a);
			assertArrayEquals(joined(plain("+12", x, y, shadow), plain(" gold", x + 30, y, shadow)),
					drawn(() -> this.text.drawInColor(this.batch, x, y, shadow)), "shadow " + frame);
			assertArrayEquals(joined(plain("+12", x, y, base), plain(" gold", x + 30, y, red)),
					drawn(() -> this.text.draw(this.batch, x, y, base)), "text " + frame);
		}
	}

	@Test
	void theLettersAreLaidOutOnceUntilTheTextChanges() {
		this.text.set("+12", this.font, new GlyphLayout(), LetterFont.LINE, 0);
		this.batch.corners = new float[0];
		this.text.draw(this.batch, 0, 0, Color.GOLD);
		final int asked = this.letters.asked;
		this.text.drawInColor(this.batch, 5, 5, Color.BLACK);
		this.text.draw(this.batch, 6, 6, Color.GOLD);
		assertEquals(asked, this.letters.asked);
		this.text.set("+345", this.font, new GlyphLayout(), LetterFont.LINE, 0);
		assertArrayEquals(plain("+345", 1, 2, Color.GOLD), drawn(() -> this.text.draw(this.batch, 1, 2, Color.GOLD)));
		assertTrue(this.batch.corners.length > 0);
	}
}

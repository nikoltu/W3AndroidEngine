package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/** What lies in a shown frame is drawn without asking every frame around it again whether it is shown. */
class NestedFramesDrawnTest {
	private static final int DEPTH = 30;

	private int asked;
	private int drawn;

	private final class Nested extends SimpleFrame {
		private Nested(final UIFrame parent) {
			super("Nested", parent);
		}

		@Override
		public boolean isVisible() {
			NestedFramesDrawnTest.this.asked++;
			return super.isVisible();
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont,
				final GlyphLayout glyphLayout) {
			NestedFramesDrawnTest.this.drawn++;
			super.internalRender(batch, baseFont, glyphLayout);
		}
	}

	private int drawnOf(final UIFrame frame) {
		this.drawn = 0;
		frame.render(null, null, null);
		return this.drawn;
	}

	@Test
	void eachFrameIsAskedOnce() {
		final Nested[] frames = new Nested[DEPTH];
		for (int i = 0; i < DEPTH; i++) {
			frames[i] = new Nested(i == 0 ? null : frames[i - 1]);
			if (i > 0) {
				frames[i - 1].add(frames[i]);
			}
		}
		for (final boolean layers : new boolean[] { false, true }) {
			for (final Nested frame : frames) {
				frame.setChildrenInLayers(layers);
			}
			this.asked = 0;
			assertEquals(DEPTH, drawnOf(frames[0]));
			assertTrue(this.asked <= (2 * DEPTH), this.asked + " questions");
		}
		frames[10].setScriptHidden(true);
		assertEquals(10, drawnOf(frames[0]));
		assertEquals(0, drawnOf(frames[20]));
	}

	@Test
	void aFrameHeldBesideItsOwnerIsHiddenWithIt() {
		final Nested holder = new Nested(null);
		final Nested owner = new Nested(holder);
		final Nested held = new Nested(owner);
		holder.add(owner);
		holder.add(held);
		assertEquals(3, drawnOf(holder));
		owner.setVisible(false);
		assertEquals(1, drawnOf(holder));
	}
}

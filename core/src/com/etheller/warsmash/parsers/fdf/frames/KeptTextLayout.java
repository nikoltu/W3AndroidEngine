package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.BitmapFontCache;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;

/** Text as its font laid it out, kept until the text, the font, its sizes or its color change. */
public final class KeptTextLayout {
	private final GlyphLayout layout = new GlyphLayout();
	private String text;
	private BitmapFont font;
	private float scaleX;
	private float scaleY;
	private float lineHeight;
	private int color;
	/** The letters in their places, null until they are drawn. */
	private BitmapFontCache letters;
	private boolean lettersPlaced;
	private float placedX;
	private float placedY;

	/** The text in the color the font has now. */
	public GlyphLayout of(final BitmapFont font, final String text) {
		final float scaleX = font.getScaleX();
		final float scaleY = font.getScaleY();
		final float lineHeight = font.getLineHeight();
		final int color = font.getColor().toIntBits();
		if ((this.font != font) || !text.equals(this.text) || (this.scaleX != scaleX) || (this.scaleY != scaleY)
				|| (this.lineHeight != lineHeight) || (this.color != color)) {
			this.layout.setText(font, text);
			this.text = text;
			this.font = font;
			this.scaleX = scaleX;
			this.scaleY = scaleY;
			this.lineHeight = lineHeight;
			this.color = color;
			this.lettersPlaced = false;
		}
		return this.layout;
	}

	/** Draws the text in the color the font has now, with its top left corner at the point. */
	public void draw(final Batch batch, final BitmapFont font, final String text, final float x, final float y) {
		of(font, text);
		if (!this.lettersPlaced || (this.placedX != x) || (this.placedY != y)) {
			if ((this.letters == null) || (this.letters.getFont() != font)) {
				this.letters = new BitmapFontCache(font, font.usesIntegerPositions());
			}
			this.letters.clear();
			this.letters.addText(this.layout, x, y);
			this.lettersPlaced = true;
			this.placedX = x;
			this.placedY = y;
		}
		this.letters.draw(batch);
	}
}

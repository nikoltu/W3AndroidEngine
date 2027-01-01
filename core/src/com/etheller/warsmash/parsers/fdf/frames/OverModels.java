package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;

/**
 * The children of a map's frames with a model. The models are drawn after the rest of the interface, so while that is
 * drawn the children wait here, with the place, scale and opacity the frames above them gave the batch.
 */
public final class OverModels {
	/** Kept from one picture to the next; only the first {@link #waiting} hold a frame. */
	private final List<Held> held = new ArrayList<>();
	private int waiting;
	private boolean holding;
	private final Matrix4 outer = new Matrix4();

	/** The frames drawn from here on wait. */
	public void start() {
		forget();
		this.holding = true;
	}

	/** @return false when the models are drawn already and the children are to be drawn at once */
	boolean hold(final SpriteFrame frame, final SpriteBatch batch, final BitmapFont baseFont) {
		if (!this.holding) {
			return false;
		}
		if (this.waiting == this.held.size()) {
			this.held.add(new Held());
		}
		final Held one = this.held.get(this.waiting++);
		one.frame = frame;
		one.baseFont = baseFont;
		one.transform.set(batch.getTransformMatrix());
		one.alpha = batch instanceof FadingSpriteBatch ? ((FadingSpriteBatch) batch).getAlphaScale() : 1f;
		final FieldSpace space = frame.fieldSpace();
		one.onField = (space != null) && space.drawing;
		return true;
	}

	/** Draws the children that wait, in the order their frames came. */
	public void render(final SpriteBatch batch, final GlyphLayout glyphLayout, final FieldSpace space) {
		this.holding = false;
		if (this.waiting == 0) {
			return;
		}
		this.outer.set(batch.getTransformMatrix());
		final FadingSpriteBatch fadingBatch = batch instanceof FadingSpriteBatch ? (FadingSpriteBatch) batch : null;
		final float outerAlpha = fadingBatch == null ? 1f : fadingBatch.getAlphaScale();
		for (int i = 0; i < this.waiting; i++) {
			final Held one = this.held.get(i);
			batch.setTransformMatrix(one.transform);
			if (fadingBatch != null) {
				fadingBatch.setAlphaScale(one.alpha);
			}
			if (space != null) {
				space.drawing = one.onField;
			}
			one.frame.internalRender(batch, one.baseFont, glyphLayout);
		}
		if (space != null) {
			space.drawing = false;
		}
		if (fadingBatch != null) {
			fadingBatch.setAlphaScale(outerAlpha);
		}
		batch.setTransformMatrix(this.outer);
		forget();
	}

	private void forget() {
		for (int i = 0; i < this.waiting; i++) {
			this.held.get(i).frame = null;
			this.held.get(i).baseFont = null;
		}
		this.waiting = 0;
	}

	private static final class Held {
		private SpriteFrame frame;
		private BitmapFont baseFont;
		private final Matrix4 transform = new Matrix4();
		private float alpha;
		private boolean onField;
	}
}

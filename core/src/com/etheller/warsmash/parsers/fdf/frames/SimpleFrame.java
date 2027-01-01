package com.etheller.warsmash.parsers.fdf.frames;

import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;

public class SimpleFrame extends AbstractUIFrame {
	private boolean childrenInLayers;

	public SimpleFrame(final String name, final UIFrame parent) {
		super(name, parent);
	}

	/**
	 * The layers of the children next to each other that are {@link LayeredFrame}s are drawn together: a picture or font
	 * they share is then bound once and not for each. Where that could be seen, they are drawn one after the other all
	 * the same.
	 */
	public void setChildrenInLayers(final boolean childrenInLayers) {
		this.childrenInLayers = childrenInLayers;
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (!this.childrenInLayers || !canShareLayers()) {
			super.internalRender(batch, baseFont, glyphLayout);
			return;
		}
		final List<UIFrame> children = getChildFrames();
		int next = 0;
		while (next < children.size()) {
			final int first = next;
			int layers = 0;
			while ((next < children.size()) && ((children.get(next) instanceof LayeredFrame) || drawsNothing(children.get(next)))) {
				if (children.get(next) instanceof LayeredFrame) {
					layers = Math.max(layers, ((LayeredFrame) children.get(next)).getLayerCount());
				}
				next++;
			}
			for (int layer = 0; layer < layers; layer++) {
				for (int i = first; i < next; i++) {
					if (children.get(i) instanceof LayeredFrame) {
						final LayeredFrame child = (LayeredFrame) children.get(i);
						child.setDrawnLayer(layer);
						renderChild(children.get(i), batch, baseFont, glyphLayout);
						child.setDrawnLayer(LayeredFrame.ALL_LAYERS);
					}
				}
			}
			if (next < children.size()) {
				renderChild(children.get(next++), batch, baseFont, glyphLayout);
			}
		}
	}

	/** A hidden frame, or a model, which is part of the scene and not of what is drawn here. */
	private static boolean drawsNothing(final UIFrame frame) {
		return !frame.isVisible()
				|| ((frame instanceof SpriteFrame) && ((SpriteFrame) frame).getChildFrames().isEmpty());
	}

	/** @return false when a shown child with layers lies over another one or has a transform of its own */
	private boolean canShareLayers() {
		final List<UIFrame> children = getChildFrames();
		for (int i = 0; i < children.size(); i++) {
			final UIFrame child = children.get(i);
			if (!(child instanceof LayeredFrame) || !child.isVisible()) {
				continue;
			}
			if (!(child instanceof AbstractRenderableFrame) || (((AbstractRenderableFrame) child).getRenderScale() != 1f)) {
				return false;
			}
			final Rectangle drawn = ((LayeredFrame) child).getDrawnBounds();
			for (int k = 0; k < i; k++) {
				final UIFrame other = children.get(k);
				if ((other instanceof LayeredFrame) && other.isVisible()
						&& drawn.overlaps(((LayeredFrame) other).getDrawnBounds())) {
					return false;
				}
			}
		}
		return true;
	}
}

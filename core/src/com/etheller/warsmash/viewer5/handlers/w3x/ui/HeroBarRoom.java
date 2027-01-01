package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;

/**
 * Keeps the bar of the teams' heroes off what the map gives the player to choose from: where a button of the map, or
 * the panel such buttons stand on, would lie under it, the bar first goes back from the larger interface to its usual
 * size, and where that is not enough it stays away until the map has closed it. Texts and bars of the map that nobody
 * can press do not take it away.
 */
final class HeroBarRoom {
	/** The frames between two looks: a map may have thousands of frames. */
	private static final int LOOK_EVERY = 8;
	/** What is this much of a 4:3 screen in both directions catches the clicks of a whole screen: it is no window. */
	private static final float WHOLE_SCREEN = 0.9f;

	private final Rectangle bounds = new Rectangle();
	private HeroArenaBar bar;
	private FrameEventSink maps;
	private float wholeWidth;
	private float wholeHeight;
	private boolean found;
	private int untilLook;

	void update(final HeroArenaBar heroes, final HeroArenaRoster roster, final AbstractUIFrame root,
			final FrameEventSink frames, final float shownWidth, final float shownHeight) {
		if (--this.untilLook > 0) {
			return;
		}
		this.untilLook = LOOK_EVERY;
		if ((frames == null) || !frames.hasFramesOfScript()) {
			heroes.fit(roster, HeroArenaBar.Room.ALL);
			return;
		}
		this.bar = heroes;
		this.maps = frames;
		this.wholeWidth = Math.min(shownWidth, shownHeight * (4 / 3f)) * WHOLE_SCREEN;
		this.wholeHeight = shownHeight * WHOLE_SCREEN;
		for (final HeroArenaBar.Room room : HeroArenaBar.Room.VALUES) {
			heroes.fit(roster, room);
			if (heroes.isAway()) {
				return;
			}
			this.found = false;
			look(root);
			if (!this.found) {
				return;
			}
		}
	}

	/** @return whether the map lets the player press the frame or something in it */
	private boolean look(final UIFrame frame) {
		if (!frame.isVisible()) {
			return false;
		}
		boolean pressed = frame instanceof ClickableFrame;
		if (frame instanceof AbstractUIFrame) {
			final List<UIFrame> children = ((AbstractUIFrame) frame).getChildFrames();
			for (int i = 0; (i < children.size()) && !this.found; i++) {
				final UIFrame child = children.get(i);
				if ((child instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) child).isHiddenByAncestor()
						|| ((AbstractRenderableFrame) child).isTransparent())) {
					continue;
				}
				pressed |= look(child);
			}
		}
		if (this.found || !pressed || !(frame instanceof AbstractRenderableFrame)) {
			return pressed;
		}
		((AbstractRenderableFrame) frame).getHudBounds(this.bounds);
		final boolean window = (this.bounds.width < this.wholeWidth) || (this.bounds.height < this.wholeHeight);
		if (window && this.bar.covers(this.bounds) && this.maps.isOfScript(frame)) {
			this.found = true;
		}
		return true;
	}
}

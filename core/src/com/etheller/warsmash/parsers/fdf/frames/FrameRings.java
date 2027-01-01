package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the points by which the place of a frame goes by itself, alone or through others: every layout would move such
 * frames further. It goes by the sides and not by the whole frames: a window whose corner follows the end of a text that
 * hangs from the window's other corner is no ring.
 */
public final class FrameRings {
	static final int LEFT = 0;
	static final int RIGHT = 1;
	static final int BOTTOM = 2;
	static final int TOP = 3;
	private static final int SIDES = 4;
	private static final byte OPEN = 1;
	private static final byte DONE = 2;

	/** A point of a frame that is a part of a ring. */
	public static final class Link {
		public final AbstractRenderableFrame frame;
		public final SetPoint point;

		private Link(final AbstractRenderableFrame frame, final SetPoint point) {
			this.frame = frame;
			this.point = point;
		}
	}

	private final Map<UIFrame, byte[]> states = new IdentityHashMap<>();
	private final List<Link> path = new ArrayList<>();
	private final Map<UIFrame, int[]> depths = new IdentityHashMap<>();
	private List<Link> ring;

	private FrameRings() {
	}

	/**
	 * @param preferred the frames to take the point of, if they have one in the ring
	 * @return a point without which one ring fewer places these frames; null when there is none
	 */
	public static Link find(final Collection<UIFrame> frames, final Collection<UIFrame> preferred) {
		final FrameRings rings = new FrameRings();
		for (final UIFrame frame : frames) {
			for (int side = 0; (side < SIDES) && (rings.ring == null); side++) {
				rings.visit(frame, side);
			}
		}
		if (rings.ring == null) {
			return null;
		}
		Link found = null;
		for (final Link link : rings.ring) {
			if (link != null) {
				if (preferred.contains(link.frame)) {
					return link;
				}
				found = found == null ? link : found;
			}
		}
		return found;
	}

	private void visit(final UIFrame frame, final int side) {
		if (!(frame instanceof AbstractRenderableFrame) || (this.ring != null)) {
			return;
		}
		final byte[] state = this.states.computeIfAbsent(frame, key -> new byte[SIDES]);
		if (state[side] == DONE) {
			return;
		}
		final int[] depth = this.depths.computeIfAbsent(frame, key -> new int[SIDES]);
		if (state[side] == OPEN) {
			this.ring = new ArrayList<>(this.path.subList(depth[side], this.path.size()));
			return;
		}
		state[side] = OPEN;
		depth[side] = this.path.size();
		((AbstractRenderableFrame) frame).sideGoesBy(side, this);
		state[side] = DONE;
	}

	/** The side goes by another side, by a point of the frame or, when null, without one. */
	void goesBy(final AbstractRenderableFrame frame, final SetPoint point, final UIFrame other, final int side) {
		this.path.add(point == null ? null : new Link(frame, point));
		visit(other, side);
		this.path.remove(this.path.size() - 1);
	}
}

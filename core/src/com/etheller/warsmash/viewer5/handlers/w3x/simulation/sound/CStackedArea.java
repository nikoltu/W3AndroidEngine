package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import java.util.Iterator;
import java.util.List;

/** Where a stacked sound was registered to be heard: the place the sound had then, or everywhere. */
public final class CStackedArea {
	final boolean positioned;
	final float x;
	final float y;
	final float halfWidth;
	final float halfHeight;

	CStackedArea(final boolean positioned, final float x, final float y, final float halfWidth,
			final float halfHeight) {
		this.positioned = positioned;
		this.x = x;
		this.y = y;
		this.halfWidth = halfWidth;
		this.halfHeight = halfHeight;
	}

	static CStackedArea of(final CSoundParameters parameters, final boolean byPosition, final float width,
			final float height) {
		if (!byPosition) {
			return new CStackedArea(false, 0, 0, 0, 0);
		}
		return new CStackedArea(true, parameters.x, parameters.y, width / 2, height / 2);
	}

	/** Takes away one area that is the same as the given one. */
	static void remove(final List<CStackedArea> areas, final CStackedArea removed) {
		final Iterator<CStackedArea> iterator = areas.iterator();
		while (iterator.hasNext()) {
			if (iterator.next().sameAs(removed)) {
				iterator.remove();
				return;
			}
		}
	}

	private boolean sameAs(final CStackedArea other) {
		return (this.positioned == other.positioned) && (this.x == other.x) && (this.y == other.y)
				&& (this.halfWidth == other.halfWidth) && (this.halfHeight == other.halfHeight);
	}
}

package com.etheller.warsmash.testing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;

/**
 * What a batch was told to draw. Two of these look the same on the screen when they hold the same quads and every two
 * that lie over each other come in the same order; the order of the others cannot be seen.
 */
public final class DrawnPicture {
	private static final int QUAD = 20;

	private final List<String> quads = new ArrayList<>();
	private final List<Rectangle> places = new ArrayList<>();

	/** A quad as a batch takes it: four corners of x, y, color, u and v. */
	public void quads(final Texture texture, final float[] vertices, final int offset, final int count) {
		for (int at = offset; at < (offset + count); at += QUAD) {
			final float[] quad = Arrays.copyOfRange(vertices, at, at + QUAD);
			float left = quad[0];
			float right = quad[0];
			float bottom = quad[1];
			float top = quad[1];
			for (int i = 5; i < QUAD; i += 5) {
				left = Math.min(left, quad[i]);
				right = Math.max(right, quad[i]);
				bottom = Math.min(bottom, quad[i + 1]);
				top = Math.max(top, quad[i + 1]);
			}
			add(System.identityHashCode(texture) + Arrays.toString(quad), left, bottom, right - left, top - bottom);
		}
	}

	public void rectangle(final Texture texture, final float x, final float y, final float width, final float height,
			final float color, final float u, final float v, final float u2, final float v2) {
		add(System.identityHashCode(texture)
				+ Arrays.toString(new float[] { x, y, width, height, color, u, v, u2, v2 }), x, y, width, height);
	}

	private void add(final String quad, final float x, final float y, final float width, final float height) {
		if ((width > 0) && (height > 0)) {
			this.quads.add(quad);
			this.places.add(new Rectangle(x, y, width, height));
		}
	}

	public int size() {
		return this.quads.size();
	}

	/** @return what of the other picture looks different, null for nothing */
	public String difference(final DrawnPicture other) {
		final Map<String, Deque<Integer>> there = new HashMap<>();
		for (int i = 0; i < other.quads.size(); i++) {
			there.computeIfAbsent(other.quads.get(i), key -> new ArrayDeque<>()).add(i);
		}
		if (this.quads.size() != other.quads.size()) {
			return this.quads.size() + " quads and " + other.quads.size();
		}
		final int[] places = new int[this.quads.size()];
		for (int i = 0; i < places.length; i++) {
			final Deque<Integer> same = there.get(this.quads.get(i));
			if ((same == null) || same.isEmpty()) {
				return "only one has " + this.quads.get(i);
			}
			places[i] = same.poll();
		}
		for (int i = 0; i < places.length; i++) {
			for (int k = 0; k < i; k++) {
				if ((places[k] > places[i]) && this.places.get(k).overlaps(this.places.get(i))) {
					return "the other way round: " + this.quads.get(k) + " and " + this.quads.get(i);
				}
			}
		}
		return null;
	}
}

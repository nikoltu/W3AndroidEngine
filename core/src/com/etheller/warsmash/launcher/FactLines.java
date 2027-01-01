package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * The values of a list of facts, one under the other, each on as many lines as it needs. A value can become another
 * text later, which moves the ones under it.
 */
public final class FactLines {
	/** A further line of a value in parts of its letters' size. */
	private static final float LINE = 1.2f;
	/** What is left free beside a value of several lines. */
	private static final float SPARE = 8;

	/** A text broken at its spaces into lines, drawn smaller when one of its words is wider than the room. */
	public static final class Broken {
		public final float size;
		public final List<String> lines = new ArrayList<>();

		public Broken(final QuestionLayout.Measure measure, final String text, final float size, final float room) {
			final String[] words = text.split(" ");
			float widest = 0;
			for (final String word : words) {
				widest = Math.max(widest, measure.width(word, size));
			}
			this.size = widest > room ? (size * room) / widest : size;
			String current = "";
			for (final String word : words) {
				final String next = current.isEmpty() ? word : current + " " + word;
				if (!current.isEmpty() && (measure.width(next, this.size) > room)) {
					this.lines.add(current);
					current = word;
				}
				else {
					current = next;
				}
			}
			this.lines.add(current);
		}
	}

	private final QuestionLayout.Measure measure;
	private final float size;
	private final float room;
	private final float rowH;
	/** The lines of each value, null for one on a single line at its full size. */
	private final Broken[] broken;

	/**
	 * @param room the width of a value
	 * @param rowH the height of a value of one line
	 */
	public FactLines(final QuestionLayout.Measure measure, final String[] values, final float size, final float room,
			final float rowH) {
		this.measure = measure;
		this.size = size;
		this.room = room;
		this.rowH = rowH;
		this.broken = new Broken[values.length];
		for (int i = 0; i < values.length; i++) {
			set(i, values[i]);
		}
	}

	/** Another text for a value; a path stays on one line. */
	public void set(final int index, final String value) {
		this.broken[index] = value.startsWith("/") || (this.measure.width(value, this.size) <= this.room) ? null
				: new Broken(this.measure, value, this.size, this.room - SPARE);
	}

	/** The lines of a value, or null for one that is shown as it is. */
	public Broken broken(final int index) {
		return this.broken[index];
	}

	public float height(final int index) {
		return this.rowH + (this.broken[index] == null ? 0 : (this.broken[index].lines.size() - 1) * this.size * LINE);
	}

	/** Where a value begins; with the number of values, the height of them all. */
	public float top(final int index) {
		float top = 0;
		for (int i = 0; i < index; i++) {
			top += height(i);
		}
		return top;
	}
}

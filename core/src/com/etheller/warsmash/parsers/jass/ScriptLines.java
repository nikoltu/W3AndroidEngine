package com.etheller.warsmash.parsers.jass;

/**
 * The words each line of a script starts with, which say what it declares: as many as follow each other with nothing
 * but blanks between. The scripts of the game are looked through at each start of a map, when a regular expression has
 * not been compiled yet and takes longer than reading them.
 */
final class ScriptLines {
	private static final int MOST_WORDS = 4;

	private final String text;
	private final int[] starts = new int[MOST_WORDS];
	private final int[] ends = new int[MOST_WORDS];
	private int words;
	private int next;

	ScriptLines(final String text) {
		this.text = text;
	}

	/** Goes to the next line that starts with two words or more. */
	boolean next() {
		final int length = this.text.length();
		while (this.next < length) {
			readWords();
			int end = this.next;
			while ((end < length) && (this.text.charAt(end) != '\n') && (this.text.charAt(end) != '\r')) {
				end++;
			}
			this.next = end + 1;
			if (this.words > 1) {
				return true;
			}
		}
		return false;
	}

	private void readWords() {
		this.words = 0;
		while (this.words < MOST_WORDS) {
			final int before = this.next;
			while ((this.next < this.text.length())
					&& ((this.text.charAt(this.next) == ' ') || (this.text.charAt(this.next) == '\t'))) {
				this.next++;
			}
			if ((this.words > 0) && (this.next == before)) {
				return;
			}
			final int start = this.next;
			while ((this.next < this.text.length()) && isWordLetter(this.text.charAt(this.next))) {
				this.next++;
			}
			if (this.next == start) {
				return;
			}
			this.starts[this.words] = start;
			this.ends[this.words++] = this.next;
		}
	}

	private static boolean isWordLetter(final char c) {
		return ((c >= 'a') && (c <= 'z')) || ((c >= 'A') && (c <= 'Z')) || (c == '_') || ((c >= '0') && (c <= '9'));
	}

	int count() {
		return this.words;
	}

	String word(final int index) {
		return this.text.substring(this.starts[index], this.ends[index]);
	}

	boolean is(final int index, final String word) {
		return (index < this.words) && ((this.ends[index] - this.starts[index]) == word.length())
				&& this.text.startsWith(word, this.starts[index]);
	}

	/** @return the place of what comes after the word "constant", if the line has it */
	int afterConstant() {
		return is(0, "constant") ? 1 : 0;
	}
}

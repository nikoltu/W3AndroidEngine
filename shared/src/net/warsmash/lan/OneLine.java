package net.warsmash.lan;

/** What a player writes for others to read stays in its line: a break in it would begin one that seems another's. */
public final class OneLine {
	private OneLine() {
	}

	/** The text with a space for each line break, be it a character or the game's "|n"; "||" is one bar, not half a break. */
	public static String of(final String text) {
		StringBuilder line = null;
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			final char next = c == '|' && i + 1 < text.length() ? text.charAt(i + 1) : 0;
			final boolean breaks = next == 'n' || next == 'N' || c < ' ' || c == 0x7F || c == 0x85 || c == 0x2028
					|| c == 0x2029;
			if (breaks && line == null) {
				line = new StringBuilder(text.length()).append(text, 0, i);
			}
			if (line != null) {
				line.append(breaks ? ' ' : c);
				if (next == '|') {
					line.append(next);
				}
			}
			i += next == '|' || next == 'n' || next == 'N' ? 1 : 0;
		}
		return line == null ? text : line.toString();
	}
}

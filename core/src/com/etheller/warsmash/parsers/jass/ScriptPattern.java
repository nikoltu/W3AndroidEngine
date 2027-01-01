package com.etheller.warsmash.parsers.jass;

import java.util.regex.Pattern;

/**
 * The regular expressions of a map's script. On Android letters, digits and blanks of every alphabet are in \w, \d, \s
 * and \p{Alpha}, and (?i) knows the cases of every alphabet; in Java on a PC only those of ASCII, and \b changed between
 * its versions. Here all of them are written out as ASCII, so that an expression finds the same on every device. What
 * cannot be written out stays the device's own, see {@link #isOfTheDevice}.
 */
final class ScriptPattern {
	private static final String WORD = "a-zA-Z0-9_";
	private static final String SPACE = " \\t\\n\\x0B\\f\\r";
	private static final String BOUNDARY = "(?:(?<=[" + WORD + "])(?![" + WORD + "])|(?<![" + WORD + "])(?=[" + WORD
			+ "]))";
	private static final String NO_BOUNDARY = "(?:(?<=[" + WORD + "])(?=[" + WORD + "])|(?<![" + WORD + "])(?![" + WORD
			+ "]))";
	/** ICU also ends a line at \x0B and \f. */
	private static final String ANY_BUT_LINE_END = "[^\\n\\r\\x85\\u2028\\u2029]";

	private final String expression;
	private final StringBuilder text = new StringBuilder();
	private int at;
	private boolean anyCase;
	private boolean dotAll;
	private boolean ofTheDevice;

	private ScriptPattern(final String expression) {
		this.expression = expression;
	}

	static Pattern compile(final String expression) {
		return Pattern.compile(written(expression));
	}

	static String written(final String expression) {
		final ScriptPattern pattern = new ScriptPattern(expression);
		pattern.write();
		return pattern.text.toString();
	}

	/** Whether the expression asks for something that is not the same on every device and cannot be written out. */
	static boolean isOfTheDevice(final String expression) {
		final ScriptPattern pattern = new ScriptPattern(expression);
		pattern.write();
		return pattern.ofTheDevice;
	}

	private void write() {
		while (this.at < this.expression.length()) {
			writeGroup();
			if (this.at < this.expression.length()) {
				// a closing parenthesis too many, which the compiler refuses
				this.text.append(this.expression.charAt(this.at++));
			}
		}
	}

	/** Up to the group's closing parenthesis; the flags set in a group end with it. */
	private void writeGroup() {
		final boolean anyCaseBefore = this.anyCase;
		final boolean dotAllBefore = this.dotAll;
		while (this.at < this.expression.length()) {
			final char c = this.expression.charAt(this.at);
			if (c == ')') {
				break;
			}
			this.at++;
			switch (c) {
			case '(':
				writeOpened();
				break;
			case '[':
				writeClass();
				break;
			case '\\':
				writeEscape(false);
				break;
			case '.':
				this.text.append(this.dotAll ? "." : ANY_BUT_LINE_END);
				break;
			default:
				writeCharacter(c);
				break;
			}
		}
		this.anyCase = anyCaseBefore;
		this.dotAll = dotAllBefore;
	}

	private void writeOpened() {
		final int flags = this.at + 1;
		int end = flags;
		while ((end < this.expression.length()) && isFlag(this.expression.charAt(end))) {
			end++;
		}
		final boolean flagged = this.expression.startsWith("?", this.at) && (end > flags)
				&& (end < this.expression.length())
				&& ((this.expression.charAt(end) == ')') || (this.expression.charAt(end) == ':'));
		final boolean anyCaseBefore = this.anyCase;
		final boolean dotAllBefore = this.dotAll;
		if (flagged) {
			final String others = takeFlags(this.expression.substring(flags, end));
			this.at = end + 1;
			if (this.expression.charAt(end) == ')') {
				// from here to the end of the group around it
				// never empty: what follows may be a number of times, which is not meant for what came before
				this.text.append("(?").append(others.isEmpty() ? ":" : others).append(')');
				return;
			}
			this.text.append("(?").append(others).append(':');
		}
		else {
			this.text.append('(');
			if (this.expression.startsWith("?<", this.at)) {
				// the name of a group is no text to find
				final int name = this.expression.indexOf('>', this.at);
				if ((name > 0) && !this.expression.startsWith("?<=", this.at) && !this.expression.startsWith("?<!", this.at)) {
					this.text.append(this.expression, this.at, name + 1);
					this.at = name + 1;
				}
			}
		}
		writeGroup();
		if (this.at < this.expression.length()) {
			this.text.append(')');
			this.at++;
		}
		this.anyCase = anyCaseBefore;
		this.dotAll = dotAllBefore;
	}

	private static boolean isFlag(final char c) {
		return (c == '-') || ((c >= 'a') && (c <= 'z')) || (c == 'U');
	}

	/** Takes those that are written out. @return the others */
	private String takeFlags(final String flags) {
		final StringBuilder on = new StringBuilder();
		final StringBuilder off = new StringBuilder();
		boolean set = true;
		for (int i = 0; i < flags.length(); i++) {
			final char flag = flags.charAt(i);
			if (flag == '-') {
				set = false;
			}
			else if (flag == 'i') {
				this.anyCase = set;
			}
			else {
				if (flag == 's') {
					this.dotAll = set;
				}
				else if (flag != 'm') {
					this.ofTheDevice = true;
				}
				(set ? on : off).append(flag);
			}
		}
		return on + (off.length() == 0 ? "" : "-" + off);
	}

	private void writeCharacter(final int c) {
		if (this.anyCase && isLetter(c)) {
			this.text.append('[').append((char) c).append((char) (c ^ 0x20)).append(']');
		}
		else {
			this.text.appendCodePoint(c);
		}
	}

	private static boolean isLetter(final int c) {
		return ((c >= 'a') && (c <= 'z')) || ((c >= 'A') && (c <= 'Z'));
	}

	/** After the opening bracket. */
	private void writeClass() {
		this.text.append('[');
		if (this.expression.startsWith("^", this.at)) {
			this.text.append('^');
			this.at++;
		}
		for (boolean first = true; this.at < this.expression.length(); first = false) {
			final char c = this.expression.charAt(this.at);
			if ((c == ']') && !first) {
				this.text.append(']');
				this.at++;
				return;
			}
			if (c == '[') {
				this.at++;
				writeClass();
			}
			else if (this.expression.startsWith("&&", this.at)) {
				this.text.append("&&");
				this.at += 2;
			}
			else {
				writeRange();
			}
		}
	}

	/** One character of a class, one of the named classes, or all from one character to another. */
	private void writeRange() {
		final int from = takeCharacter();
		if (from < 0) {
			this.at++;
			writeEscape(true);
			return;
		}
		int to = from;
		if (this.expression.startsWith("-", this.at) && ((this.at + 1) < this.expression.length())
				&& (this.expression.charAt(this.at + 1) != ']') && (this.expression.charAt(this.at + 1) != '[')) {
			final int dash = this.at++;
			to = takeCharacter();
			if (to < 0) {
				this.at = dash;
				to = from;
			}
		}
		appendRange(from, to);
		if (this.anyCase) {
			appendOtherCase(Math.max(from, 'a'), Math.min(to, 'z'));
			appendOtherCase(Math.max(from, 'A'), Math.min(to, 'Z'));
		}
	}

	private void appendOtherCase(final int from, final int to) {
		if (from <= to) {
			appendRange(from ^ 0x20, to ^ 0x20);
		}
	}

	private void appendRange(final int from, final int to) {
		appendInClass(from);
		if (to != from) {
			this.text.append('-');
			appendInClass(to);
		}
	}

	private void appendInClass(final int c) {
		if ((c > ' ') && (c < 0x7F) && !isLetter(c) && ((c < '0') || (c > '9'))) {
			this.text.append('\\');
		}
		this.text.appendCodePoint(c);
	}

	/** The character that stands here, plain or by its number, or -1 when something else does. */
	private int takeCharacter() {
		final int c = this.expression.codePointAt(this.at);
		if (c != '\\') {
			this.at += Character.charCount(c);
			return c;
		}
		if ((this.at + 1) >= this.expression.length()) {
			return -1;
		}
		final char escaped = this.expression.charAt(this.at + 1);
		if ((escaped == 'x') || (escaped == 'u')) {
			final int digits = this.at + 2;
			final int close = this.expression.indexOf('}', digits);
			final boolean braced = (escaped == 'x') && this.expression.startsWith("{", digits) && (close > 0);
			final int from = braced ? digits + 1 : digits;
			final int to = braced ? close : digits + (escaped == 'x' ? 2 : 4);
			final int value = hexadecimal(from, to);
			// half a character stands with its other half
			if ((value >= 0) && ((value < Character.MIN_SURROGATE) || (value > Character.MAX_SURROGATE))) {
				this.at = braced ? to + 1 : to;
				return value;
			}
			return -1;
		}
		if (isLetter(escaped) || ((escaped >= '0') && (escaped <= '9'))) {
			return -1;
		}
		this.at += 2;
		return escaped;
	}

	private int hexadecimal(final int from, final int to) {
		if ((to > this.expression.length()) || (from >= to) || ((to - from) > 6)) {
			return -1;
		}
		int value = 0;
		for (int i = from; i < to; i++) {
			final int digit = "0123456789abcdef".indexOf(this.expression.charAt(i) | 0x20);
			if (digit < 0) {
				return -1;
			}
			value = (value * 16) + digit;
		}
		return value <= Character.MAX_CODE_POINT ? value : -1;
	}

	/** After the backslash. */
	private void writeEscape(final boolean inClass) {
		if (this.at >= this.expression.length()) {
			this.text.append('\\');
			return;
		}
		this.at--;
		final int c = takeCharacter();
		if (c >= 0) {
			if (this.anyCase && isLetter(c)) {
				writeCharacter(c);
			}
			else {
				appendInClass(c);
			}
			return;
		}
		this.at++;
		final char escaped = this.expression.charAt(this.at++);
		switch (escaped) {
		case 'Q':
			writeQuoted(inClass);
			break;
		case 'w':
			this.text.append("[" + WORD + "]");
			break;
		case 'W':
			this.text.append("[^" + WORD + "]");
			break;
		case 'd':
			this.text.append("[0-9]");
			break;
		case 'D':
			this.text.append("[^0-9]");
			break;
		case 's':
			this.text.append("[" + SPACE + "]");
			break;
		case 'S':
			this.text.append("[^" + SPACE + "]");
			break;
		case 'b':
			this.text.append(inClass ? "\\b" : BOUNDARY);
			break;
		case 'B':
			this.text.append(inClass ? "\\B" : NO_BOUNDARY);
			break;
		case 'p':
		case 'P':
			writeProperty(escaped);
			break;
		default:
			if (((escaped >= '1') && (escaped <= '9')) || (escaped == 'k')) {
				writeFoundAgain(escaped);
				break;
			}
			this.ofTheDevice |= "XNR".indexOf(escaped) >= 0;
			this.text.append('\\').append(escaped);
			break;
		}
	}

	private void writeQuoted(final boolean inClass) {
		final int end = this.expression.indexOf("\\E", this.at);
		final int to = end < 0 ? this.expression.length() : end;
		while (this.at < to) {
			final int c = this.expression.codePointAt(this.at);
			this.at += Character.charCount(c);
			if (!inClass && this.anyCase && isLetter(c)) {
				writeCharacter(c);
				continue;
			}
			appendInClass(c);
			if (this.anyCase && isLetter(c)) {
				appendInClass(c ^ 0x20);
			}
		}
		this.at = end < 0 ? to : to + 2;
	}

	/** What a group found, which only the device can compare in any case. */
	private void writeFoundAgain(final char escaped) {
		final int start = this.at - 2;
		if (escaped == 'k') {
			final int name = this.expression.indexOf('>', this.at);
			this.at = name < 0 ? this.at : name + 1;
		}
		else {
			while ((this.at < this.expression.length()) && (this.expression.charAt(this.at) >= '0')
					&& (this.expression.charAt(this.at) <= '9')) {
				this.at++;
			}
		}
		final String again = this.expression.substring(start, this.at);
		this.ofTheDevice |= this.anyCase;
		this.text.append(this.anyCase ? "(?i:" + again + ")" : again);
	}

	private void writeProperty(final char escaped) {
		final int start = this.at;
		final int close = this.expression.startsWith("{", start) ? this.expression.indexOf('}', start) : -1;
		this.at = close < 0 ? Math.min(start + 1, this.expression.length()) : close + 1;
		final String members = close < 0 ? null : members(this.expression.substring(start + 1, close));
		if (members != null) {
			this.text.append(escaped == 'p' ? "[" : "[^").append(members).append(']');
			return;
		}
		// By the version of Unicode the device has, and in any case by its own rules.
		this.ofTheDevice = true;
		final String property = "\\" + escaped + this.expression.substring(start, this.at);
		this.text.append(property);
	}

	private String members(final String name) {
		switch (name) {
		case "Lower":
			return this.anyCase ? "a-zA-Z" : "a-z";
		case "Upper":
			return this.anyCase ? "a-zA-Z" : "A-Z";
		case "ASCII":
			return "\\x00-\\x7F";
		case "Alpha":
			return "a-zA-Z";
		case "Digit":
			return "0-9";
		case "Alnum":
			return "a-zA-Z0-9";
		case "Punct":
			return "!-/:-@\\[-`{-~";
		case "Graph":
			return "!-~";
		case "Print":
			return "\\x20-~";
		case "Blank":
			return " \\t";
		case "Cntrl":
			return "\\x00-\\x1F\\x7F";
		case "XDigit":
			return "0-9a-fA-F";
		case "Space":
			return SPACE;
		default:
			return null;
		}
	}
}

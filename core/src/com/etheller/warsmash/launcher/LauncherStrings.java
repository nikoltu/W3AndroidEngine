package com.etheller.warsmash.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The launcher's own texts outside Android: the Android string resources file read as it is, so that both launchers
 * say the same.
 */
public final class LauncherStrings {
	private static final Pattern STRING = Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>",
			Pattern.DOTALL);
	private final Map<String, String> strings = new HashMap<>();

	public LauncherStrings(final InputStream resources) throws IOException {
		final String xml = new String(LauncherImages.bytes(resources), StandardCharsets.UTF_8);
		final Matcher matcher = STRING.matcher(xml);
		while (matcher.find()) {
			this.strings.put(matcher.group(1), unescape(matcher.group(2)));
		}
	}

	/** The texts of a translation over these; a name it leaves out keeps its text. */
	public void overlay(final InputStream translation) throws IOException {
		final String xml = new String(LauncherImages.bytes(translation), StandardCharsets.UTF_8);
		final Matcher matcher = STRING.matcher(xml);
		while (matcher.find()) {
			this.strings.put(matcher.group(1), unescape(matcher.group(2)));
		}
	}

	private static String unescape(final String value) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < value.length(); i++) {
			final char c = value.charAt(i);
			if ((c == '\\') &&((i + 1) < value.length())) {
				final char next = value.charAt(++i);
				text.append(next == 'n' ? '\n' : next == 't' ? '\t' : next);
			}
			else {
				text.append(c);
			}
		}
		return text.toString().replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
				.replace("&apos;", "'").replace("&amp;", "&");
	}

	/** The text by its resource name; the name itself when it is missing. */
	public String get(final String name) {
		final String value = this.strings.get(name);
		return value != null ? value : name;
	}

	/** A size in bytes as people read it: 850 MB, 1.9 GB. */
	public static String size(final long bytes) {
		if (bytes < 1000) {
			return bytes + " " + units()[0];
		}
		final String[] units = units();
		double value = bytes / 1000.0;
		int unit = 1;
		while ((value >= 1000) && (unit < (units.length - 1))) {
			value /= 1000;
			unit++;
		}
		return LauncherNumbers.decimals(value, value < 10 ? 1 : 0) + " " + units[unit];
	}

	private static String[] units() {
		switch (LauncherLanguage.current()) {
		case "frFR":
			return new String[] { "o", "ko", "Mo", "Go", "To" };
		case "ruRU":
			return new String[] { "Б", "кБ", "МБ", "ГБ", "ТБ" };
		default:
			return new String[] { "B", "kB", "MB", "GB", "TB" };
		}
	}

	/** A text with its %1$s / %1$d arguments filled in. */
	public String get(final String name, final Object... arguments) {
		final String text = get(name);
		final String filled = filled(text, arguments);
		return filled != null ? filled : String.format(Locale.ROOT, text, arguments);
	}

	/**
	 * The pages ask for their texts with every frame, for which a format is too dear: %1$s, %1$d and %% are filled in
	 * here. Null when the text holds anything else.
	 */
	private static String filled(final String text, final Object[] arguments) {
		final StringBuilder filled = new StringBuilder(text.length() + 16);
		int from = 0;
		for (int at = text.indexOf('%'); at >= 0; at = text.indexOf('%', from)) {
			filled.append(text, from, at);
			if (text.startsWith("%%", at)) {
				filled.append('%');
				from = at + 2;
				continue;
			}
			if (((at + 3) >= text.length()) || (text.charAt(at + 2) != '$')) {
				return null;
			}
			final int number = text.charAt(at + 1) - '1';
			if ((number < 0) || (number >= arguments.length)) {
				return null;
			}
			final Object argument = arguments[number];
			final boolean whole = (argument instanceof Integer) || (argument instanceof Long);
			final char kind = text.charAt(at + 3);
			if (!((kind == 'd') && whole) && !((kind == 's') && (whole || (argument instanceof String)))) {
				return null;
			}
			filled.append(argument);
			from = at + 4;
		}
		return filled.append(text, from, text.length()).toString();
	}
}

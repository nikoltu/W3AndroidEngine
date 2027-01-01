package com.etheller.warsmash.lan;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Tells two files of {@link LanStateDumps} apart, object by object and value by value. From a command line: the two
 * files as arguments; they have to be of one step.
 */
final class StateDumpDiff {
	/** The part of the state, the line's own sum, and what the object is called: its kind and its number or name. */
	private static final Pattern OBJECT = Pattern.compile("([a-z]+) [0-9a-f]{8} ((\\S+) (\\S+))(?: (.*))?");
	private static final Pattern VALUE = Pattern.compile("(\\S+?)=(.*?)(?=\\s\\S+?=|$)");

	private StateDumpDiff() {
	}

	public static void main(final String[] files) throws IOException {
		compare(new File(files[0]), new File(files[1])).forEach(System.out::println);
	}

	/** A line for each value that is another one, such as "units: unit 1048588 (type x001, owner 1) life: 900.0 / 17.0". */
	static List<String> compare(final File one, final File other) throws IOException {
		final Map<String, String> first = read(one);
		final Map<String, String> second = read(other);
		final Set<String> objects = new LinkedHashSet<>(first.keySet());
		objects.addAll(second.keySet());
		final List<String> differences = new ArrayList<>();
		for (final String object : objects) {
			final String a = first.get(object);
			final String b = second.get(object);
			if ((a == null) || (b == null)) {
				differences.add(object + about(a == null ? b : a) + " is only in the " + (a == null ? "second" : "first"));
				continue;
			}
			if (a.equals(b)) {
				continue;
			}
			final Map<String, String> values = values(a);
			final Map<String, String> others = values(b);
			final Set<String> names = new LinkedHashSet<>(values.keySet());
			names.addAll(others.keySet());
			for (final String name : names) {
				final String value = values.get(name);
				final String its = others.get(name);
				if ((value == null) || !value.equals(its)) {
					differences.add(object + about(a) + " " + name + ": " + shown(value) + " / " + shown(its));
				}
			}
		}
		return differences;
	}

	private static String about(final String line) {
		final Map<String, String> values = values(line);
		return !values.containsKey("type") ? ""
				: " (type " + values.get("type") + (values.containsKey("owner") ? ", owner " + values.get("owner") : "") + ")";
	}

	private static String shown(final String value) {
		return value == null ? "none" : value;
	}

	private static Map<String, String> values(final String line) {
		final Map<String, String> values = new LinkedHashMap<>();
		final Matcher value = VALUE.matcher(line);
		while (value.find()) {
			values.put(value.group(1), value.group(2));
		}
		return values;
	}

	private static Map<String, String> read(final File file) throws IOException {
		final Map<String, String> objects = new LinkedHashMap<>();
		try (BufferedReader in = new BufferedReader(
				new InputStreamReader(new GZIPInputStream(new FileInputStream(file)), StandardCharsets.UTF_8))) {
			String last = null;
			for (String line; (line = in.readLine()) != null;) {
				if (line.startsWith("# ")) {
					continue;
				}
				final Matcher object = OBJECT.matcher(line);
				if (object.matches()) {
					final String name = object.group(1) + ": " + object.group(2);
					last = name;
					for (int n = 2; objects.containsKey(last); n++) {
						last = name + " #" + n;
					}
					objects.put(last, object.group(5) == null ? "" : object.group(5));
				}
				else if (last != null) {
					// a text of the script with more than one line
					objects.put(last, objects.get(last) + " | " + line);
				}
			}
		}
		return objects;
	}
}

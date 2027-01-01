package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** The names the code asks a text by and the names in the tables of the languages are the same ones. */
class TextKeysTest {
	private static final String RESOURCES = "../android/res/";
	private static final String[] CODE = { "src", "../android/src", "../desktop/src" };
	/** The calls whose first argument names a text of strings.xml. */
	private static final Pattern ASKED = Pattern.compile("(?<![\\w.])(?:(?:this|this\\.screen|this\\.s)\\.)?(?:s|fmt|t)\\("
			+ "|\\bLauncherText\\.(?:get|inGame|counted)\\(|\\b(?:strings|texts|words)\\.get\\(");
	private static final Pattern RESOURCE = Pattern.compile("(?<!android\\.)\\bR\\.string\\.(\\w+)");
	private static final Pattern LITERAL = Pattern.compile("\"((?:[^\"\\\\\\n]|\\\\.)*)\"");
	private static final Pattern ENTRY = Pattern.compile("<string name=\"(\\w+)\"[^>]*>(.*?)</string>", Pattern.DOTALL);
	/** Names of the game that no language translates: translatable="false" in the English table. */
	private static final Set<String> KEPT = new TreeSet<>(Arrays.asList("glue_definitive", "launcher_forsaken"));
	private static final Pattern PLACE = Pattern.compile("%(?:\\d\\$)?[-.0-9]*[a-zA-Z]|%%");
	/** The names put together from a beginning and a word: of the game's own strings, settings and hotkeys. */
	private static final String[] BEGINNINGS = { "glue_", "options_layout_", "options_arena_", "controls_" };
	private static final Pattern SMASH_KEY = Pattern.compile("(?m)^\\s+([A-Z][A-Z0-9_]*)\\s+\"");
	private static final Pattern SMASH_LANGUAGE = Pattern
			.compile(".*_(DEDE|ESES|ESMX|FRFR|ITIT|KOKR|PLPL|PTBR|RURU|ZHCN|ZHTW)");

	private static String read(final Path file) throws IOException {
		return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
	}

	private static List<Path> code() throws IOException {
		final List<Path> found = new java.util.ArrayList<>();
		for (final String root : CODE) {
			try (Stream<Path> files = Files.walk(new File(root).toPath())) {
				found.addAll(files.filter(path -> path.toString().endsWith(".java")).collect(Collectors.toList()));
			}
		}
		assertTrue(found.size() > 1000, "only " + found.size() + " source files");
		return found;
	}

	private static Map<String, String> table(final String language) throws IOException {
		final Map<String, String> table = new TreeMap<>();
		for (final File file : new File(RESOURCES + LauncherLanguage.folder(language)).listFiles()) {
			if (file.getName().startsWith("strings")) {
				final Matcher entry = ENTRY.matcher(read(file.toPath()));
				while (entry.find()) {
					assertEquals(null, table.put(entry.group(1), entry.group(2)), "twice in " + language + ": " + entry.group(1));
				}
			}
		}
		return table;
	}

	/** The strings in the first argument of the call whose parenthesis opens before {@code from}. */
	static List<String> firstArgument(final String source, final int from) {
		int depth = 0;
		int end = from;
		boolean quoted = false;
		for (; end < source.length(); end++) {
			final char c = source.charAt(end);
			if (quoted) {
				if (c == '\\') {
					end++;
				}
				quoted = c != '"';
			}
			else if (c == '"') {
				quoted = true;
			}
			else if (c == '(') {
				depth++;
			}
			else if ((c == ')') || (c == ',')) {
				if (depth == 0) {
					break;
				}
				depth -= c == ')' ? 1 : 0;
			}
		}
		final String argument = source.substring(from, Math.min(end, source.length()));
		// What is compared or joined is no name of a text.
		if (argument.contains("+") || argument.contains("equals(") || argument.contains("(\"")) {
			return Collections.emptyList();
		}
		final List<String> names = new java.util.ArrayList<>();
		final Matcher literal = LITERAL.matcher(argument);
		while (literal.find()) {
			names.add(literal.group(1));
		}
		return names;
	}

	private static List<String> places(final String text) {
		final List<String> places = new java.util.ArrayList<>();
		final Matcher place = PLACE.matcher(text);
		while (place.find()) {
			places.add(place.group());
		}
		Collections.sort(places);
		return places;
	}

	@Test
	void theFirstArgumentIsReadUpToItsEnd() {
		final String call = "s(one ? \"a_b\" : other(1, 2) ? \"c, d\" : \"e\", \"not this\")";
		assertEquals(Arrays.asList("a_b", "c, d", "e"), firstArgument(call, 2));
		assertEquals(Collections.emptyList(), firstArgument("s(\"glue_\" + key)", 2));
	}

	@Test
	void everyTextTheCodeNamesIsInEveryLanguageWithTheSamePlaces() throws IOException {
		final Set<String> asked = new TreeSet<>();
		for (final Path file : code()) {
			final String source = read(file);
			final Matcher resource = RESOURCE.matcher(source);
			while (resource.find()) {
				asked.add(resource.group(1));
			}
			final String path = file.toString().replace('\\', '/');
			if (!path.contains("/launcher/") && !path.contains("/w3x/ui/") && !path.contains("/lan/")
					&& !path.contains("/android/") && !source.contains("LauncherText")) {
				continue;
			}
			final Matcher call = ASKED.matcher(source);
			while (call.find()) {
				for (final String name : firstArgument(source, call.end())) {
					if (name.matches("[a-z][a-z0-9]*(_[a-z0-9]+)+")) {
						asked.add(name);
						if (call.group().contains("counted")) {
							asked.add(name + "_one");
						}
					}
				}
			}
		}
		assertTrue(asked.size() > 800, "found only " + asked.size());
		final Map<String, String> english = table(LauncherLanguage.ENGLISH);
		final Set<String> wrong = new TreeSet<>();
		for (final String name : asked) {
			if (!english.containsKey(name)) {
				wrong.add(name + " is not in the English table");
			}
		}
		for (final String language : LauncherLanguage.codes()) {
			final Map<String, String> table = table(language);
			for (final Map.Entry<String, String> entry : english.entrySet()) {
				final String text = table.get(entry.getKey());
				if (text == null) {
					if (KEPT.contains(entry.getKey())) {
						continue;
					}
					wrong.add(entry.getKey() + " is missing in " + language);
				}
				else if (!places(entry.getValue()).equals(places(text))) {
					wrong.add(entry.getKey() + " has other places in " + language);
				}
			}
			for (final String name : table.keySet()) {
				if (!english.containsKey(name)) {
					wrong.add(name + " of " + language + " is not in the English table");
				}
			}
		}
		assertEquals(Collections.emptySet(), wrong);
	}

	@Test
	void noTextIsLeftThatTheCodeNeverNames() throws IOException {
		final Set<String> named = new TreeSet<>();
		final Set<String> words = new TreeSet<>();
		for (final Path file : code()) {
			final String source = read(file);
			final Matcher resource = RESOURCE.matcher(source);
			while (resource.find()) {
				named.add(resource.group(1));
			}
			final Matcher literal = LITERAL.matcher(source);
			while (literal.find()) {
				named.add(literal.group(1));
			}
			// A setting's constant is the word its text is named by.
			words.addAll(Arrays.asList(source.split("\\W+")));
		}
		try (Stream<Path> files = Files.walk(new File("../android").toPath())) {
			for (final Path file : files.filter(path -> path.toString().endsWith(".xml")
					&& !path.toString().replace('\\', '/').contains("/build/")).collect(Collectors.toList())) {
				final Matcher used = Pattern.compile("@string/(\\w+)").matcher(read(file));
				while (used.find()) {
					named.add(used.group(1));
				}
			}
		}
		final Set<String> unused = new TreeSet<>();
		for (final String name : table(LauncherLanguage.ENGLISH).keySet()) {
			if (named.contains(name) || (name.endsWith("_one") && named.contains(name.substring(0, name.length() - 4)))) {
				continue;
			}
			boolean found = false;
			for (final String beginning : BEGINNINGS) {
				if (name.startsWith(beginning)) {
					final String rest = name.substring(beginning.length()).replaceAll("_tip$", "");
					found |= words.contains(rest) || words.contains(rest.toUpperCase(Locale.ROOT));
				}
			}
			if (!found) {
				unused.add(name);
			}
		}
		final Matcher smash = SMASH_KEY.matcher(read(new File("../resources/UI/FrameDef/SmashUI/SmashStrings.fdf").toPath()));
		while (smash.find()) {
			final String key = smash.group(1);
			if (!SMASH_LANGUAGE.matcher(key).matches() && !named.contains(key) && !key.startsWith("SMASH_LAYOUT_")) {
				unused.add(key);
			}
		}
		assertEquals(Collections.emptySet(), unused);
	}

	/** The table's plain key is its English text: only smashString finds the one of the game's language. */
	@Test
	void ourOwnTextsInTheGameAreReadByTheirLanguage() throws IOException {
		final Set<String> keys = new TreeSet<>();
		final Matcher smash = SMASH_KEY.matcher(read(new File("../resources/UI/FrameDef/SmashUI/SmashStrings.fdf").toPath()));
		while (smash.find()) {
			keys.add(smash.group(1));
		}
		assertTrue(keys.size() > 500, "found only " + keys.size());
		final Pattern read = Pattern.compile("\\b(getDecoratedString|setDecoratedText|decorated|showError)\\(([^;]*);");
		final Set<String> wrong = new TreeSet<>();
		for (final Path file : code()) {
			final Matcher call = read.matcher(read(file));
			while (call.find()) {
				final Matcher literal = LITERAL.matcher(call.group(2));
				while (literal.find()) {
					if (keys.contains(literal.group(1)) && !call.group(2).contains("smashString(")) {
						wrong.add(file.getFileName() + ": " + literal.group(1));
					}
				}
				if (call.group(2).contains("reasonKey(")) {
					wrong.add(file.getFileName() + ": the reason of a save");
				}
			}
		}
		assertEquals(Collections.emptySet(), wrong);
	}
}

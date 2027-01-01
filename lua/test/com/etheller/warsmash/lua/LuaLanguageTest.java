package com.etheller.warsmash.lua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A script gives the same under every language of the device: Java hands it to the C library when it starts. */
class LuaLanguageTest {
	private static final String SCRIPT = "local t = {'a', 'B', 'Z', 'z', '\\195\\164', '_', '-x', 'x', 'aB', 'Ab', 'I', 'i', 'a\\0b', 'a\\0a'}\n"
			+ "table.sort(t)\n"
			+ "local high = {}\n"
			+ "for _, class in ipairs({'a', 'c', 'g', 'l', 'p', 's', 'u', 'w', 'x'}) do\n"
			+ "  local n = 0\n"
			+ "  for c = 0, 255 do if string.find(string.char(c), '%' .. class) then n = n * 31 % 65521 + c end end\n"
			+ "  high[#high + 1] = class .. n\n"
			+ "end\n"
			+ "local line = table.concat({table.concat(t, ' '), table.concat(high, ' '),\n"
			+ "  string.format('%.2f %g %e %10.3f %q', 1.5, 2.25, 3.5, -0.0625, 0.1), tostring(1.5), tostring(3.0),\n"
			+ "  tostring(tonumber('1,5')), tostring(tonumber('1.5')), tostring('1.5' + 1), tostring(tonumber('iI', 36)),\n"
			+ "  tostring(tonumber('\\228', 36)), string.upper('\\228i\\253'), string.lower('I\\196\\221')}, '|')\n"
			+ "result = string.gsub(line, '[^\\32-\\126]', function(c) return '<' .. string.byte(c) .. '>' end)";

	/** What the test starts as a program of its own, in another language. */
	public static final class Child {
		public static void main(final String[] args) {
			System.out.println("RESULT " + run());
		}
	}

	private static String run() {
		try (LuaState lua = new LuaState()) {
			lua.run(SCRIPT, "=language");
			lua.getGlobal("result");
			return lua.toStringValue(-1);
		}
	}

	@Test
	void theAnswersAreThoseOfTheCLocale() {
		final String[] parts = run().split("\\|");
		assertEquals("-x Ab B I Z _ a a<0>a a<0>b aB i x z <195><164>", parts[0]);
		assertEquals("1.50 2.25 3.500000e+00     -0.062 0x1.99999ap-4", parts[2]);
		assertEquals("1.5 3.0 nil 1.5 2.5 666 nil <228>I<253> i<196><221>",
				String.join(" ", java.util.Arrays.copyOfRange(parts, 3, parts.length)));
	}

	@Test
	void aScriptGivesTheSameUnderEveryLanguage(@TempDir final Path folder) throws Exception {
		final String expected = run();
		int tried = 0;
		for (final String[] language : new String[][] { { "de_DE", "UTF-8", "utf8" }, { "tr_TR", "UTF-8", "utf8" },
				{ "tr_TR", "ISO-8859-9", "iso88599" }, { "de_DE", "ISO-8859-1", "iso88591" } }) {
			final Path made = folder.resolve(language[0] + "." + language[2]);
			if (!makeLocale(language[0], language[1], made)) {
				continue;
			}
			tried++;
			assertEquals(expected, child(folder, language[0] + "." + language[1]), made.getFileName().toString());
		}
		assumeTrue(tried > 0, "no localedef to make a language with");
	}

	private static boolean makeLocale(final String language, final String charset, final Path to) throws Exception {
		try {
			new ProcessBuilder("localedef", "-i", language, "-f", charset, to.toString())
					.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
		}
		catch (final IOException e) {
			return false;
		}
		return Files.isDirectory(to);
	}

	private static String child(final Path locales, final String language) throws Exception {
		final List<String> command = new ArrayList<>(List.of(
				System.getProperty("java.home") + File.separator + "bin" + File.separator + "java", "-cp",
				System.getProperty("java.class.path"),
				"-Dwarsmash.lua.native=" + System.getProperty("warsmash.lua.native"), Child.class.getName()));
		final ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
		builder.environment().put("LOCPATH", locales.toString());
		builder.environment().put("LC_ALL", language);
		final Process process = builder.start();
		final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		assertEquals(0, process.waitFor(), output);
		final int at = output.indexOf("RESULT ");
		assertTrue(at >= 0, output);
		return output.substring(at + 7).trim();
	}

	/** C calls whose answer depends on the language, the clock or the library of the device. */
	private static final Pattern FORBIDDEN = Pattern.compile("\\b(strcoll|strxfrm|localeconv|setlocale|isalpha|isupper"
			+ "|islower|isspace|isalnum|ispunct|iscntrl|isgraph|isxdigit|isdigit|toupper|tolower|strtod|strtof|strtold|atof"
			+ "|sprintf|rand|srand|random|srandom|l_rand|l_srand|time|clock|localtime|localtime_r|l_localtime|mktime|strftime"
			+ "|qsort|fma|fmaf)\\s*\\(");
	/** The one file that asks for the C locale by name, and headers' definitions this build does not use. */
	private static final List<String> OWN = List.of("wclocale.c", "luaconf.h", "lctype.h", "lprefix.h");

	@Test
	void noSourceOfTheLibraryAsksForWhatDiffersBetweenDevices() throws IOException {
		final List<String> found = new ArrayList<>();
		int files = 0;
		for (final String part : new String[] { "native/lua-5.3.6", "native/bridge" }) {
			final List<Path> sources;
			try (Stream<Path> listed = Files.list(Path.of(part))) {
				sources = listed.filter(file -> file.toString().matches(".*\\.[ch]")).sorted().collect(Collectors.toList());
			}
			for (final Path source : sources) {
				if (OWN.contains(source.getFileName().toString())) {
					continue;
				}
				files++;
				final String text = Files.readString(source, StandardCharsets.ISO_8859_1)
						.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)^#define .*", "").replaceAll("\"(?:[^\"\\\\\n]|\\\\.)*\"", "\"\"");
				final Matcher matcher = FORBIDDEN.matcher(text);
				while (matcher.find()) {
					found.add(source.getFileName() + ": " + matcher.group(1));
				}
			}
		}
		assertTrue(files > 40, "files " + files);
		assertEquals(List.of(), found);
	}
}

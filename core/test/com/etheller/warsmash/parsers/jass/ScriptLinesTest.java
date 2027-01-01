package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** What scripts declare, found line by line as the expressions say that stand here. */
class ScriptLinesTest {
	private static final Pattern DECLARATION = Pattern
			.compile("(?m)^[ \\t]*(?:constant[ \\t]+)?(native|type)[ \\t]+(\\w+)");
	private static final Pattern VARIABLE = Pattern.compile("(?m)^[ \\t]*(?:constant[ \\t]+)?(\\w+)[ \\t]+(\\w+)");
	private static final String[] WORDS = { "constant", "native", "type", "integer", "X1", "_y", "constantly", "12", "//",
			"/", "=", "takes", "(", "\"s\"" };
	private static final String[] GAPS = { " ", "\t", "  ", "\n", "\r\n", "\r", "\n\n", "", " \t" };

	@Test
	void theWordsAreThoseTheExpressionsFind() {
		final Random random = new Random(7);
		for (int n = 0; n < 20000; n++) {
			final StringBuilder text = new StringBuilder();
			for (int word = random.nextInt(14); word >= 0; word--) {
				text.append(GAPS[random.nextInt(GAPS.length)]).append(WORDS[random.nextInt(WORDS.length)]);
			}
			final List<String> variables = new ArrayList<>();
			final List<String> declarations = new ArrayList<>();
			final ScriptLines lines = new ScriptLines(text.toString());
			while (lines.next()) {
				variables.add(lines.word((lines.count() > 2) && lines.is(0, "constant") ? 2 : 1));
				final int word = lines.afterConstant();
				if ((lines.is(word, "native") || lines.is(word, "type")) && (lines.count() > word + 1)) {
					declarations.add(lines.word(word + 1));
				}
			}
			final String script = text.toString().replaceAll("//[^\\r\\n]*", "");
			assertEquals(found(VARIABLE, script), variables, script);
			assertEquals(found(DECLARATION, script), declarations, script);
		}
	}

	private static List<String> found(final Pattern pattern, final String script) {
		final List<String> names = new ArrayList<>();
		final Matcher matcher = pattern.matcher(script);
		while (matcher.find()) {
			names.add(matcher.group(2));
		}
		return names;
	}

	/** A start of a map asks this of a script of half a megabyte, mostly when the code for it has not run before. */
	@Test
	void whatIsMissingIsFoundWithoutCopiesOfTheScript() {
		final StringBuilder blizzard = new StringBuilder();
		for (int i = 0; i < 4000; i++) {
			blizzard.append("//=====================================================================\n")
					.append("function Step").append(i).append("BJ takes integer count returns integer\n")
					.append("    return count + 1\nendfunction\n");
		}
		final String script = blizzard + BlizzardSupplement.missingFrom("", "");
		BlizzardSupplement.missingFrom("", script);
		final long before = ScriptCostTest.allocatedBytes();
		BlizzardSupplement.missingFrom("", script);
		final long allocated = ScriptCostTest.allocatedBytes() - before;
		assertTrue(allocated < 5 * script.length(), allocated + " bytes for " + script.length() + " letters");
	}

	@Test
	void theFieldsOfSpellsAMapNamesAreDeclared() {
		final String script = "set a = ABILITY_RLF_DAMAGE_HBZ2\nset b = MY_ABILITY_RLF_DAMAGE_HBZ3\n"
				+ "set c = ABILITY_ABILITY_RLF_X_AAA1 + ABILITY_ILF_NUMBER_OF_IMAGES_OMI1+ABILITY_ILF_Y_BBB22";
		final StringBuilder expected = new StringBuilder();
		final Matcher matcher = Pattern.compile("\\bABILITY_([IRBS])LF_[A-Z0-9_]*_([A-Z])([A-Z0-9]{3})\\b").matcher(script);
		while (matcher.find()) {
			if (!CommonConstants.names().contains(matcher.group())) {
				expected.append(matcher.group()).append(' ');
			}
		}
		assertEquals(expected.toString().trim(), String.join(" ", CommonConstants.spellFields(script).keySet()));
		assertTrue(expected.length() > 0);
	}
}

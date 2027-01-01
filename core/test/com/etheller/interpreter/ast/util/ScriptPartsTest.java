package com.etheller.interpreter.ast.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;

/** A script read in parts is the script read at once: the same blocks with the same lines, or not in parts at all. */
class ScriptPartsTest {
	private static final String[] LINES = { "    set s = \"an open\\\" quote // no comment\"",
			"    set s = \"first", "endfunction", "function X takes\"", "    // endfunction \" ' in a comment",
			"    call Say('\\'')", "    call Say('\"')", "    call Say('hfoo') // it's", "    set i = i / 2",
			"\t  set s = \"t\\\\\"", "", "    set s = \"\u017eodis \u20ac\"", "    if i > 3 then", "        set i = -i", "    endif" };

	/** With strings over lines, quotes in comments and every end of a line. */
	private static byte[] script(final long seed, final int functions) {
		final Random random = new Random(seed);
		final String[] ends = { "\n", "\r\n", "\r" };
		final StringBuilder text = new StringBuilder("globals\n    string s = \"endfunction\"\n    integer i = 0\nendglobals\n");
		for (int n = 0; n < functions; n++) {
			text.append("function F").append(n).append(" takes nothing returns nothing").append(ends[random.nextInt(3)]);
			for (int line = 0; line < 6; line++) {
				final int which = random.nextInt(LINES.length);
				if ((which == 1) || (which == 2) || (which == 3)) {
					for (int part = 1; part <= 3; part++) {
						text.append(LINES[part]).append(ends[random.nextInt(3)]);
					}
				}
				else if (which >= 12) {
					for (int part = 12; part <= 14; part++) {
						text.append(LINES[part]).append(ends[random.nextInt(3)]);
					}
				}
				else {
					text.append(LINES[which]).append(ends[random.nextInt(3)]);
				}
			}
			text.append(random.nextBoolean() ? "  endfunction // of it" : "endfunction").append(ends[random.nextInt(3)]);
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** All that the blocks hold, by their fields. */
	private static void write(final Object value, final StringBuilder out) throws IllegalAccessException {
		if ((value == null) || (value instanceof Number) || (value instanceof String) || (value instanceof Boolean)
				|| (value instanceof Enum)) {
			out.append(value).append(' ');
			return;
		}
		if (value instanceof Collection) {
			out.append('[');
			for (final Object element : (Collection<?>) value) {
				write(element, out);
			}
			out.append(']');
			return;
		}
		out.append(value.getClass().getSimpleName()).append('(');
		for (Class<?> type = value.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers())) {
					field.setAccessible(true);
					write(field.get(value), out);
				}
			}
		}
		out.append(')');
	}

	private static String written(final List<JassDefinitionBlock> blocks) throws IllegalAccessException {
		final StringBuilder out = new StringBuilder();
		for (final JassDefinitionBlock block : blocks) {
			write(block, out);
			out.append('\n');
		}
		return out.toString();
	}

	@Test
	void thePartsGiveWhatTheWholeGives() throws Exception {
		for (int seed = 0; seed < 40; seed++) {
			final byte[] script = script(seed, 30 + seed);
			final String whole = written(JassParseCache.parseAtOnce("map.j", script));
			assertTrue(whole.contains("DebuggingJassStatement"), whole);
			for (int parts = 2; parts <= 4; parts++) {
				assertEquals(parts, ScriptParts.starts(script, parts).size());
				final List<JassDefinitionBlock> blocks = ScriptParts.parse("map.j", script, parts);
				assertNotNull(blocks, "seed " + seed + " in " + parts);
				assertEquals(whole, written(blocks), "seed " + seed + " in " + parts);
			}
		}
	}

	@Test
	void aByteThatIsNoTextIsReadAsInTheWhole() throws Exception {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		bytes.write(script(1, 20));
		bytes.write("function Old takes nothing returns nothing\nset s = \"".getBytes(StandardCharsets.UTF_8));
		bytes.write(0xFC);
		bytes.write("\"\nendfunction\n".getBytes(StandardCharsets.UTF_8));
		final byte[] script = bytes.toByteArray();
		assertEquals(written(JassParseCache.parseAtOnce("map.j", script)), written(ScriptParts.parse("map.j", script, 3)));
	}

	@Test
	void aScriptOutOfTheOrdinaryIsReadAtOnce() {
		final String functions = new String(script(2, 20), StandardCharsets.UTF_8);
		for (final String other : new String[] { "library Lib\n", " scope A\n", "/* a comment */", "// a \u2028 line\n",
				"//\f\n", "//\u0085\n" }) {
			assertNull(ScriptParts.starts((functions + other).getBytes(StandardCharsets.UTF_8), 2), other);
		}
		// one that does not read says so when it is read at once
		assertNull(ScriptParts.parse("map.j",
				(functions + "function Broken takes\n").getBytes(StandardCharsets.UTF_8), 2));
	}
}

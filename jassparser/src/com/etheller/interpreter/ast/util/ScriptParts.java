package com.etheller.interpreter.ast.util;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Reads a big script on several threads, each a run of whole functions. What the parts give in their order is what the
 * script gives read at once. Where something is out of the ordinary the script is not parted, and where a part does not
 * read, the caller reads the script at once, for the error it then gives.
 */
final class ScriptParts {
	/** Below this a thread costs more than it saves. */
	private static final int LEAST_PART = 96 * 1024;
	private static final int MOST_PARTS = 4;
	private static final String END = "endfunction";

	private ScriptParts() {
	}

	/**
	 * Only on Android, where the parser is compiled before the app runs: another Java VM counts what it does until it has
	 * compiled it, and threads that count the same take longer than one alone, which a first map of 1 MB was seen to.
	 *
	 * @return the blocks of the script, or null if it is to be read at once
	 */
	static List<JassDefinitionBlock> parse(final String path, final byte[] script) {
		if (!"Dalvik".equals(System.getProperty("java.vm.name"))) {
			return null;
		}
		return parse(path, script, Math.min(Math.min(MOST_PARTS, Runtime.getRuntime().availableProcessors()),
				script.length / LEAST_PART));
	}

	static List<JassDefinitionBlock> parse(final String path, final byte[] script, final int partCount) {
		final List<int[]> starts = partCount < 2 ? null : starts(script, partCount);
		if ((starts == null) || (starts.size() < 2)) {
			return null;
		}
		final Part[] parts = new Part[starts.size()];
		final Thread[] threads = new Thread[parts.length];
		for (int i = 0; i < parts.length; i++) {
			final int end = (i + 1) < parts.length ? starts.get(i + 1)[0] : script.length;
			parts[i] = new Part(path, script, starts.get(i)[0], end, starts.get(i)[1]);
			if (i > 0) {
				threads[i] = new Thread(parts[i], "script-part");
				threads[i].setDaemon(true);
				threads[i].start();
			}
		}
		parts[0].run();
		boolean interrupted = false;
		for (int i = 1; i < parts.length; i++) {
			while (threads[i].isAlive()) {
				try {
					threads[i].join();
				}
				catch (final InterruptedException e) {
					interrupted = true;
				}
			}
		}
		if (interrupted) {
			Thread.currentThread().interrupt();
		}
		final List<JassDefinitionBlock> blocks = new ArrayList<>();
		for (final Part part : parts) {
			if (part.failed) {
				return null;
			}
			blocks.addAll(part.blocks);
		}
		return blocks;
	}

	private static final class Part implements Runnable {
		private final String path;
		private final byte[] script;
		private final int start;
		private final int end;
		private final int linesBefore;
		private final List<JassDefinitionBlock> blocks = new ArrayList<>();
		private boolean failed = true;

		Part(final String path, final byte[] script, final int start, final int end, final int linesBefore) {
			this.path = path;
			this.script = script;
			this.start = start;
			this.end = end;
			this.linesBefore = linesBefore;
		}

		@Override
		public void run() {
			final JassProgram collector = new JassProgram() {
				@Override
				public void addAll(final List<JassDefinitionBlock> parsed) {
					Part.this.blocks.addAll(parsed);
				}
			};
			try (Reader reader = JassStrings.readerOf(this.script, this.start, this.end)) {
				new SmashJassParser(reader).scanAndParse(this.path, collector, this.linesBefore);
				this.failed = false;
			}
			catch (final IOException | RuntimeException | OutOfMemoryError e) {
				// Reading the script at once says what is wrong with it.
				this.blocks.clear();
			}
		}
	}

	/**
	 * Where the parts start, each after the end of a function, and the lines before them, counted as the lexer does.
	 *
	 * @return null for a script with something that the lexer takes in a way this does not follow
	 */
	static List<int[]> starts(final byte[] script, final int partCount) {
		final List<int[]> starts = new ArrayList<>(partCount);
		starts.add(new int[2]);
		final int size = script.length / partCount;
		final int length = script.length;
		int lines = 0;
		int i = 0;
		boolean lineStart = true;
		boolean functionEnds = false;
		while (i < length) {
			if (lineStart) {
				lineStart = false;
				while ((i < length) && ((script[i] == ' ') || (script[i] == '\t'))) {
					i++;
				}
				functionEnds = isWord(script, i, END);
				if (startsHolder(script, i)) {
					return null;
				}
				if (i == length) {
					break;
				}
			}
			final byte c = script[i++];
			if ((c == '\n') || (c == '\r')) {
				if ((c == '\r') && (i < length) && (script[i] == '\n')) {
					i++;
				}
				lines++;
				lineStart = true;
				if (functionEnds && (i >= (starts.size() * (long) size)) && (starts.size() < partCount) && (i < length)) {
					starts.add(new int[] { i, lines });
				}
			}
			else if ((c == '/') && (i < length) && (script[i] == '*')) {
				return null;
			}
			else if ((c == '/') && (i < length) && (script[i] == '/')) {
				while ((i < length) && (script[i] != '\n') && (script[i] != '\r')) {
					if (isOtherLineEnd(script, i)) {
						return null;
					}
					i++;
				}
			}
			else if ((c == '"') || (c == '\'')) {
				final int start = i;
				while ((i < length) && (script[i] != c)) {
					if (isOtherLineEnd(script, i)) {
						return null;
					}
					if ((script[i] == '\n') || ((script[i] == '\r') && ((i + 1 == length) || (script[i + 1] != '\n')))) {
						lines++;
					}
					// a rawcode has no escape but its last one
					i += (c == '"') && (script[i] == '\\') && (i + 1 < length) && (script[i + 1] != '\n')
							&& (script[i + 1] != '\r') && !isOtherLineEnd(script, i + 1) ? 2 : 1;
				}
				i++;
				if ((c == '\'') && (i == start + 2) && (script[start] == '\\') && (i < length) && (script[i] == '\'')) {
					i++;
				}
			}
			else if (isOtherLineEnd(script, i - 1)) {
				return null;
			}
		}
		return starts;
	}

	/** The characters beside \n and \r that end a line for the lexer. */
	private static boolean isOtherLineEnd(final byte[] script, final int i) {
		switch (script[i]) {
		case 0x0B:
		case 0x0C:
			return true;
		case (byte) 0xC2:
			return (i + 1 < script.length) && (script[i + 1] == (byte) 0x85);
		case (byte) 0xE2:
			return (i + 2 < script.length) && (script[i + 1] == (byte) 0x80)
					&& ((script[i + 2] == (byte) 0xA8) || (script[i + 2] == (byte) 0xA9));
		default:
			return false;
		}
	}

	/** Whether the line starts something that can hold functions. */
	private static boolean startsHolder(final byte[] script, final int at) {
		return startsWith(script, at, "library") || startsWith(script, at, "scope") || startsWith(script, at, "struct")
				|| startsWith(script, at, "module") || startsWith(script, at, "interface")
				|| startsWith(script, at, "private") || startsWith(script, at, "public");
	}

	private static boolean startsWith(final byte[] script, final int at, final String word) {
		if (at + word.length() > script.length) {
			return false;
		}
		for (int i = 0; i < word.length(); i++) {
			if (script[at + i] != word.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isWord(final byte[] script, final int at, final String word) {
		if (!startsWith(script, at, word)) {
			return false;
		}
		final int end = at + word.length();
		return (end == script.length) || !(Character.isLetterOrDigit(script[end]) || (script[end] == '_'));
	}
}

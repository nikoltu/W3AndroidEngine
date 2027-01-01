package com.etheller.warsmash.parsers.fdf;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.ref.SoftReference;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;

import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.fdfparser.FDFErrorStrategy;
import com.etheller.warsmash.fdfparser.FDFLexer;
import com.etheller.warsmash.fdfparser.FDFParser;
import com.etheller.warsmash.fdfparser.FDFParserBuilder;
import com.etheller.warsmash.util.Log;

public class DataSourceFDFParserBuilder implements FDFParserBuilder {
	/** Many times what any interface has; the parser and the frames made from a file go one call deeper per level. */
	private static final int MAX_NESTED_FRAMES = 100;

	/**
	 * Parse trees by path. The menu and the game read the same interface files, and the visitors only read a tree.
	 * A tree stands for the bytes it was parsed from, so a file another source replaced is parsed again.
	 */
	private static final Map<String, SoftReference<ParsedFile>> PARSED = new ConcurrentHashMap<>();

	/** Lets go of the parse trees, which are parsed again from the files when an interface asks for them. */
	public static void releaseParsed() {
		PARSED.clear();
	}

	private final DataSource dataSource;

	private static final class ParsedFile {
		private final byte[] content;
		private final FDFParser.ProgramContext program;

		private ParsedFile(final byte[] content, final FDFParser.ProgramContext program) {
			this.content = content;
			this.program = program;
		}
	}

	public DataSourceFDFParserBuilder(final DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@Override
	public FDFParser.ProgramContext buildProgram(final String written) {
		final String found = AssetPathFallback.findExact(this.dataSource, written);
		final String path = found == null ? written : found;
		final byte[] content;
		try (InputStream stream = this.dataSource.getResourceAsStream(path)) {
			if (stream == null) {
				throw new FileNotFoundException(path);
			}
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final byte[] chunk = new byte[8192];
			int read;
			while ((read = stream.read(chunk)) != -1) {
				bytes.write(chunk, 0, read);
			}
			content = bytes.toByteArray();
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
		final SoftReference<ParsedFile> reference = PARSED.get(path);
		final ParsedFile known = reference == null ? null : reference.get();
		if ((known != null) && Arrays.equals(known.content, content)) {
			return known.program;
		}
		final FDFParser.ProgramContext program = wholeProgram(path, build(path, new ByteArrayInputStream(content)));
		PARSED.put(path, new SoftReference<>(new ParsedFile(content, program)));
		return program;
	}

	/**
	 * What cannot begin a definition (a brace too many, a word in the wrong case) ends the grammar's program. It is
	 * passed over, with the braces it opens, and the definitions after it are read too.
	 */
	private static FDFParser.ProgramContext wholeProgram(final String path, final FDFParser parser) {
		final CommonTokenStream tokens = (CommonTokenStream) parser.getTokenStream();
		checkNesting(tokens);
		final FDFParser.ProgramContext program = parser.program();
		while (tokens.LA(1) != Token.EOF) {
			final Token stray = tokens.LT(1);
			Log.warn(path + ":" + stray.getLine() + ": \"" + stray.getText() + "\" begins no definition; passed over");
			passOver(tokens);
			for (final FDFParser.StatementContext statement : parser.program().statement()) {
				program.addAnyChild(statement);
			}
		}
		return program;
	}

	private static void checkNesting(final CommonTokenStream tokens) {
		tokens.fill();
		int open = 0;
		for (final Token token : tokens.getTokens()) {
			if (token.getType() == FDFParser.OPEN_CURLY) {
				open++;
				if (open > MAX_NESTED_FRAMES) {
					throw new IllegalArgumentException("line " + token.getLine() + ": nested too deeply");
				}
			}
			else if ((token.getType() == FDFParser.CLOSE_CURLY) && (open > 0)) {
				open--;
			}
		}
	}

	/** Up to the next word that can begin a definition outside the braces opened on the way. */
	private static void passOver(final TokenStream tokens) {
		int open = 0;
		do {
			final int type = tokens.LA(1);
			if (type == FDFParser.OPEN_CURLY) {
				open++;
			}
			else if ((type == FDFParser.CLOSE_CURLY) && (open > 0)) {
				open--;
			}
			tokens.consume();
		}
		while ((tokens.LA(1) != Token.EOF) && ((open > 0) || !beginsDefinition(tokens.LA(1))));
	}

	private static boolean beginsDefinition(final int type) {
		switch (type) {
		case FDFParser.STRING_LIST:
		case FDFParser.INCLUDE_FILE:
		case FDFParser.FRAME:
		case FDFParser.STRING:
		case FDFParser.TEXTURE:
		case FDFParser.LAYER:
			return true;
		default:
			return false;
		}
	}

	@Override
	public FDFParser build(final String path) {
		try {
			return build(path, this.dataSource.getResourceAsStream(path));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * The game reads a number written as ".15" or "-.5"; the grammar wants a digit first, so one is put in front of
	 * every such number outside strings and comments.
	 */
	static String withLeadingZeros(final String text) {
		if (text.indexOf('.') < 0) {
			return text;
		}
		final StringBuilder out = new StringBuilder(text.length() + 16);
		final int length = text.length();
		int i = 0;
		while (i < length) {
			final char c = text.charAt(i);
			if (c == '"') {
				int end = text.indexOf('"', i + 1);
				end = end < 0 ? length : end + 1;
				out.append(text, i, end);
				i = end;
			}
			else if ((c == '/') && (i + 1 < length) && (text.charAt(i + 1) == '/')) {
				int end = text.indexOf('\n', i);
				end = end < 0 ? length : end;
				out.append(text, i, end);
				i = end;
			}
			else if ((c == '/') && (i + 1 < length) && (text.charAt(i + 1) == '*')) {
				int end = text.indexOf("*/", i + 2);
				end = end < 0 ? length : end + 2;
				out.append(text, i, end);
				i = end;
			}
			else if ((c == '.') && (i + 1 < length) && Character.isDigit(text.charAt(i + 1))
					&& ((i == 0) || !(Character.isLetterOrDigit(text.charAt(i - 1)) || (text.charAt(i - 1) == '_')))) {
				out.append('0').append(c);
				i++;
			}
			else {
				out.append(c);
				i++;
			}
		}
		return out.toString();
	}

	private FDFParser build(final String path, final InputStream input) {
		FDFLexer lexer;
		try {
			lexer = new FDFLexer(CharStreams.fromString(withLeadingZeros(CharStreams.fromStream(input).toString())));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		final FDFParser fdfParser = new FDFParser(new CommonTokenStream(lexer));
		final BaseErrorListener errorListener = new BaseErrorListener() {
			@Override
			public void syntaxError(final Recognizer<?, ?> recognizer, final Object offendingSymbol, final int line,
					final int charPositionInLine, final String msg, final RecognitionException e) {
				String sourceName = path;
				if (!sourceName.isEmpty()) {
					sourceName = String.format(Locale.ROOT, "%s:%d:%d: ", sourceName, line, charPositionInLine);
				}

				Log.warn(sourceName + "line " + line + ":" + charPositionInLine + " " + msg);
			}
		};
		fdfParser.setErrorHandler(new FDFErrorStrategy());
		fdfParser.addErrorListener(errorListener);
		return fdfParser;
	}
}
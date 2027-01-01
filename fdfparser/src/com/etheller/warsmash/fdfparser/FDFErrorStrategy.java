package com.etheller.warsmash.fdfparser;

import org.antlr.v4.runtime.DefaultErrorStrategy;
import org.antlr.v4.runtime.NoViableAltException;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.misc.IntervalSet;

/**
 * A field of a frame that does not follow the grammar costs its own line, with the braces it opens, and not the fields
 * after it.
 */
public class FDFErrorStrategy extends DefaultErrorStrategy {
	@Override
	public void recover(final Parser recognizer, final RecognitionException e) {
		final ParserRuleContext context = recognizer.getContext();
		final boolean inField = (context instanceof FDFParser.Frame_elementContext)
				|| (context instanceof FDFParser.String_list_entryContext)
				|| ((context instanceof FDFParser.FrameContext) && (e instanceof NoViableAltException)
						&& (context.getParent() instanceof FDFParser.Frame_elementContext));
		final TokenStream tokens = recognizer.getInputStream();
		final int from = tokens.index();
		if (inField) {
			passOverLine(tokens, context.getStart().getLine());
		}
		if (tokens.index() == from) {
			super.recover(recognizer, e);
		}
	}

	/** Of a field that is cut short the next line is no part, and a comma is not worth leaving a number out for. */
	@Override
	protected Token singleTokenDeletion(final Parser recognizer) {
		final TokenStream tokens = recognizer.getInputStream();
		final Token before = tokens.LT(-1);
		if (((before != null) && (before.getLine() != tokens.LT(1).getLine()))
				|| recognizer.getExpectedTokens().equals(IntervalSet.of(FDFParser.COMMA))) {
			return null;
		}
		return super.singleTokenDeletion(recognizer);
	}

	@Override
	protected void consumeUntil(final Parser recognizer, final IntervalSet set) {
		final ParserRuleContext context = recognizer.getContext();
		final boolean inBraces = (context instanceof FDFParser.FrameContext)
				&& (context.getToken(FDFParser.OPEN_CURLY, 0) != null);
		final TokenStream tokens = recognizer.getInputStream();
		for (int type = tokens.LA(1); (type != Token.EOF) && !set.contains(type); type = tokens.LA(1)) {
			if (inBraces && (type == FDFParser.OPEN_CURLY)) {
				passOverBraces(tokens);
			}
			else {
				tokens.consume();
			}
		}
	}

	private static void passOverLine(final TokenStream tokens, final int line) {
		for (int type = tokens.LA(1); (type != Token.EOF) && (type != FDFParser.CLOSE_CURLY); type = tokens.LA(1)) {
			if (type == FDFParser.OPEN_CURLY) {
				passOverBraces(tokens);
			}
			else if (tokens.LT(1).getLine() == line) {
				tokens.consume();
			}
			else {
				return;
			}
		}
	}

	private static void passOverBraces(final TokenStream tokens) {
		int open = 0;
		do {
			final int type = tokens.LA(1);
			open += type == FDFParser.OPEN_CURLY ? 1 : type == FDFParser.CLOSE_CURLY ? -1 : 0;
			tokens.consume();
		}
		while ((open > 0) && (tokens.LA(1) != Token.EOF));
	}
}

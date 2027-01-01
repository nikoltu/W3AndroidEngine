package com.etheller.interpreter.ast.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.debug.DebuggingJassStatement;
import com.etheller.interpreter.ast.definition.JassFunctionDefinitionBlock;
import com.etheller.interpreter.ast.expression.ArithmeticJassExpression;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.statement.JassReturnStatement;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

/**
 * The game takes the lobby's parse of a script whose bytes did not change, and runs it as its own.
 */
class JassParseCacheTest {
	private static final String SCRIPT = String.join("\n", //
			"globals", //
			"    integer g = 3", //
			"endglobals", //
			"function Twice takes integer x returns integer", //
			"    set g = g + 1", //
			"    return x * 2 + g", //
			"endfunction", //
			"");

	private static JassProgram load(final String path, final String source, final boolean keep) throws Exception {
		final JassProgram program = new JassProgram();
		JassParseCache.parse(path, new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)), program, keep);
		return program;
	}

	private static int run(final JassProgram program) {
		program.initialize();
		return program.getGlobalScope()
				.runThreadUntilCompletionAndReadReturnValue(
						program.getGlobalScope().createThreadCapturingReturnValue(
								program.getGlobalScope().getUserFunctionInstructionPtr("Twice"),
								Collections.singletonList(
										com.etheller.interpreter.ast.value.IntegerJassValue.of(5)),
								TriggerExecutionScope.EMPTY),
						"test", null)
				.visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void sameBytesShareTheParseAndRunAlike() throws Exception {
		final JassProgram lobby = load("cache-test-same.j", SCRIPT, true);
		final Object lobbyFirst = lobby.everythingElse.get(0);
		final JassProgram game = load("cache-test-same.j", SCRIPT, false);
		assertSame(lobbyFirst, game.everythingElse.get(0));
		assertEquals(14, run(lobby));
		assertEquals(14, run(game));
		// The game took it out: a later load parses again.
		final JassProgram again = load("cache-test-same.j", SCRIPT, false);
		assertNotSame(lobbyFirst, again.everythingElse.get(0));
		assertEquals(14, run(again));
	}

	@Test
	void changedBytesAreParsedAgain() throws Exception {
		final JassProgram lobby = load("cache-test-changed.j", SCRIPT, true);
		final JassProgram game = load("cache-test-changed.j", SCRIPT.replace("g = 3", "g = 4"), false);
		assertNotSame(lobby.everythingElse.get(0), game.everythingElse.get(0));
		assertEquals(14, run(lobby));
		assertEquals(15, run(game));
	}

	/** The parse of a big script is mostly these, and all of it is held until the last function is compiled. */
	@Test
	void whatComesAgainInAScriptIsHeldOnce() throws Exception {
		final JassProgram program = load("cache-test-again.j", String.join("\n", //
				"function A takes integer x returns integer", "    return x + 70000", "endfunction", //
				"function B takes integer x returns integer", "    return x + 70000", "endfunction", ""), false);
		final JassFunctionDefinitionBlock first = (JassFunctionDefinitionBlock) program.everythingElse.get(0);
		final JassFunctionDefinitionBlock second = (JassFunctionDefinitionBlock) program.everythingElse.get(1);
		assertSame(first.getReturnType(), second.getReturnType());
		assertSame(first.getReturnType(), first.getParameterDefinitions().get(0).getTypeToken());
		assertSame(first.getQualifiers(), second.getQualifiers());
		final ArithmeticJassExpression sum = returned(first);
		final ArithmeticJassExpression other = returned(second);
		assertSame(sum.getLeftExpression(), other.getLeftExpression());
		assertSame(sum.getRightExpression(), other.getRightExpression());
	}

	private static ArithmeticJassExpression returned(final JassFunctionDefinitionBlock function) {
		final DebuggingJassStatement line = (DebuggingJassStatement) function.getStatements().get(0);
		return (ArithmeticJassExpression) ((JassReturnStatement) line.getDelegate()).getExpression();
	}
}

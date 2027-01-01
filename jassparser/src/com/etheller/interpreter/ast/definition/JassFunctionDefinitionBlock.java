package com.etheller.interpreter.ast.definition;

import java.util.EnumSet;
import java.util.List;

import com.etheller.interpreter.ast.function.UserJassFunction;
import com.etheller.interpreter.ast.qualifier.JassQualifier;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.Scope;
import com.etheller.interpreter.ast.statement.JassStatement;
import com.etheller.interpreter.ast.type.JassTypeToken;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.util.ScriptCompileException;
import com.etheller.interpreter.ast.util.ScriptNesting;
import com.etheller.warsmash.util.Log;

public class JassFunctionDefinitionBlock extends JassCodeDefinitionBlock implements JassDefinitionBlock {
	private final int nesting;

	public JassFunctionDefinitionBlock(final int lineNo, final String sourceFile,
			final EnumSet<JassQualifier> qualifiers, final String name, final List<JassStatement> statements,
			final List<JassParameterDefinition> parameterDefinitions, final JassTypeToken returnType, final int nesting) {
		super(lineNo, sourceFile, qualifiers, name, statements, parameterDefinitions, returnType);
		this.nesting = nesting;
	}

	/** How deep the statements lie in one another, for {@link ScriptNesting#run}. */
	public int getNesting() {
		return this.nesting;
	}

	@Override
	public void define(final Scope scope, final JassProgram jassProgram) {
		try {
			ScriptNesting.run(this.nesting,
					() -> scope.defineFunction(getLineNo(), getSourceFile(), getName(), createCode(scope), scope));
		}
		catch (final RuntimeException | StackOverflowError exc) {
			throw ScriptCompileException.at(getSourceFile(), getLineNo(), exc);
		}
		if (JassSettings.LOG_FUNCTION_DEFINITIONS) {
			Log.info("Defining jass user function: " + this.getName());
		}
	}

	public JassFunctionDefinitionBlock withoutStatements() {
		return new JassFunctionDefinitionBlock(getLineNo(), getSourceFile(), getQualifiers(), getName(), null,
				getParameterDefinitions(), getReturnType(), 0);
	}

	/** Makes the function known to the scope, whose instructions come from elsewhere. */
	public void declare(final Scope scope, final GlobalScope globalScope) {
		globalScope.declareFunction(getName(), createCode(scope));
	}

	private UserJassFunction createCode(final Scope globalScope) {
		return new UserJassFunction(getQualifiers(), getStatements(),
				JassParameterDefinition.resolve(getParameterDefinitions(), globalScope),
				getReturnType().resolve(globalScope));
	}
}

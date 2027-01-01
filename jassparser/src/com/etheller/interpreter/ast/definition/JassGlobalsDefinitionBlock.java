package com.etheller.interpreter.ast.definition;

import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.debug.DebuggingJassStatement;
import com.etheller.interpreter.ast.scope.Scope;
import com.etheller.interpreter.ast.statement.JassGlobalDefinitionStatement;
import com.etheller.interpreter.ast.statement.JassGlobalStatement;
import com.etheller.interpreter.ast.statement.JassStatement;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.util.ScriptCompileException;
import com.etheller.interpreter.ast.util.ScriptNesting;

public class JassGlobalsDefinitionBlock implements JassDefinitionBlock {
	private final int lineNo;
	private final String file;
	private final List<JassStatement> globalStatements;
	private final int nesting;

	public JassGlobalsDefinitionBlock(final int lineNo, final String file, final List<JassStatement> globalStatements,
			final int nesting) {
		this.lineNo = lineNo;
		this.file = file;
		this.globalStatements = globalStatements;
		this.nesting = nesting;
	}

	public List<JassStatement> getGlobalStatements() {
		return this.globalStatements;
	}

	public JassGlobalsDefinitionBlock withoutValues() {
		final List<JassStatement> declarations = new ArrayList<>(this.globalStatements.size());
		for (JassStatement statement : this.globalStatements) {
			if (statement instanceof DebuggingJassStatement) {
				statement = ((DebuggingJassStatement) statement).getDelegate();
			}
			if (statement instanceof JassGlobalDefinitionStatement) {
				declarations.add(((JassGlobalDefinitionStatement) statement).withoutValue());
			}
			else if (statement != null) {
				declarations.add(statement);
			}
		}
		return new JassGlobalsDefinitionBlock(this.lineNo, this.file, declarations, 0);
	}

	/** Makes the globals of a block {@link #withoutValues()}; the instructions that set them come from elsewhere. */
	public void declare(final Scope scope) {
		for (final JassStatement statement : this.globalStatements) {
			if (statement instanceof JassGlobalDefinitionStatement) {
				((JassGlobalDefinitionStatement) statement).declare(scope);
			}
			else {
				((JassGlobalStatement) statement).declare(scope);
			}
		}
	}

	@Override
	public void define(final Scope scope, final JassProgram jassProgram) {
		try {
			ScriptNesting.run(this.nesting,
					() -> scope.defineGlobals(this.lineNo, this.file, this.globalStatements, scope));
		}
		catch (final RuntimeException | StackOverflowError exc) {
			throw ScriptCompileException.at(this.file, this.lineNo, exc);
		}
	}

}

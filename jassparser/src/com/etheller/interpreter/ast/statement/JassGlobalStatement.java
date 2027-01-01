package com.etheller.interpreter.ast.statement;

import java.util.EnumSet;

import com.etheller.interpreter.ast.qualifier.JassQualifier;
import com.etheller.interpreter.ast.scope.Scope;
import com.etheller.interpreter.ast.type.JassTypeToken;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.visitor.ArrayPrimitiveTypeVisitor;

public class JassGlobalStatement implements JassStatement {
	private final String identifier;
	private final JassTypeToken type;
	private final EnumSet<JassQualifier> qualifiers;
	private final int lineNo;

	public JassGlobalStatement(final int lineNo, final EnumSet<JassQualifier> qualifiers, final String identifier,
			final JassTypeToken type) {
		this.lineNo = lineNo;
		this.qualifiers = qualifiers;
		this.identifier = identifier;
		this.type = type;
	}

	/** Makes the global in the scope, with no value set yet. */
	public void declare(final Scope scope) {
		final JassType resolvedType = this.type.resolve(scope);
		if (resolvedType.visit(ArrayPrimitiveTypeVisitor.getInstance()) != null) {
			scope.createGlobalArray(this.qualifiers, this.identifier, resolvedType);
		}
		else {
			scope.createGlobal(this.qualifiers, this.identifier, resolvedType);
			scope.getAssignableGlobalById(scope.getGlobalId(this.identifier)).markUninitialized();
		}
	}

	@Override
	public <T> T accept(final JassStatementVisitor<T> visitor) {
		return visitor.visit(this);
	}

	public EnumSet<JassQualifier> getQualifiers() {
		return this.qualifiers;
	}

	public String getIdentifier() {
		return this.identifier;
	}

	public int getLineNo() {
		return this.lineNo;
	}

	public JassTypeToken getType() {
		return this.type;
	}

}

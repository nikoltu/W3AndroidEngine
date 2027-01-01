package com.etheller.interpreter.ast.function;

import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;

public class JassParameter {
	private final JassType type;
	private final String identifier;

	public JassParameter(final JassType type, final String identifier) {
		this.type = type;
		this.identifier = identifier;
	}

	public String getIdentifier() {
		return this.identifier;
	}

	public JassType getType() {
		return this.type;
	}

	public boolean matchesType(final JassValue value) {
		if (value == null) {
			return (this.type == JassType.NOTHING) || this.type.isNullable();
		}
		// The usual cases, for every argument of every native call.
		if (value instanceof HandleJassValue) {
			if (((HandleJassValue) value).getType() == this.type) {
				return true;
			}
		}
		else if (((this.type == JassType.INTEGER) && (value instanceof IntegerJassValue))
				|| ((this.type == JassType.REAL) && (value instanceof RealJassValue))) {
			return true;
		}
		final JassType valueType = value.visit(JassTypeGettingValueVisitor.getInstance());
		return this.type.isAssignableFrom(valueType);
	}
}

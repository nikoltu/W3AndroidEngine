package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;
import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.interpreter.ast.value.JassValue;

public class GlobalAssignmentInstruction implements JassInstruction {
	private final int globalId;

	public GlobalAssignmentInstruction(final int globalId) {
		this.globalId = globalId;
	}

	public int getGlobalId() {
		return this.globalId;
	}

	@Override
	public void run(final JassThread thread) {
		run(thread, thread.stackFrame.pop());
	}

	void run(final JassThread thread, final JassValue value) {
		final GlobalScopeAssignable global = thread.globalScope.getAssignableGlobalById(this.globalId);
		HandleReferences.replace(global.getValue(), value);
		global.setValue(value);
	}

	@Override
	public int opCost() {
		return 1;
	}
}

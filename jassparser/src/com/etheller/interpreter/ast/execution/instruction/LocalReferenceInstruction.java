package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.value.JassValue;

public class LocalReferenceInstruction implements JassInstruction {
	private final int localId;

	public LocalReferenceInstruction(final int localId) {
		this.localId = localId;
	}

	/** The local's value; for one without a value null, and the thread is halted. */
	JassValue read(final JassThread thread) {
		if (thread.stackFrame.isUninitialized(this.localId)) {
			thread.logUnsetLocalStop(this.localId);
			thread.halt();
			return null;
		}
		return thread.stackFrame.contents.get(this.localId);
	}

	int getLocalId() {
		return this.localId;
	}

	@Override
	public void run(final JassThread thread) {
		if (thread.stackFrame.isUninitialized(this.localId)) {
			// The original game silently stops a thread that reads a variable with no value; the game goes on.
			thread.logUnsetLocalStop(this.localId);
			thread.halt();
			return;
		}
		thread.stackFrame.push(thread.stackFrame.contents.get(this.localId));
	}

	@Override
	public int opCost() {
		return 1;
	}
}

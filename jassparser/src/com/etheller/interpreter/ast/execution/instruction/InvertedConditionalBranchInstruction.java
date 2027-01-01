package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;

public class InvertedConditionalBranchInstruction implements JassInstruction {
	private final int jumpDistance;
	private final int opCost;
	private final int takenOpCost;

	/**
	 * @param jumpDistance as of {@link JumpInstruction}
	 * @param takenOpCost operations counted on top of opCost when the branch is taken
	 */
	public InvertedConditionalBranchInstruction(final int jumpDistance, final int opCost,
			final int takenOpCost) {
		this.jumpDistance = jumpDistance;
		this.opCost = opCost;
		this.takenOpCost = takenOpCost;
	}

	int getJumpDistance() {
		return this.jumpDistance;
	}

	int getTakenOpCost() {
		return this.takenOpCost;
	}

	@Override
	public void run(final JassThread thread) {
		final JassValue topStackValue = thread.stackFrame.pop();
		if (!((topStackValue instanceof BooleanJassValue) ? ((BooleanJassValue) topStackValue).getValue()
				: topStackValue.visit(BooleanJassValueVisitor.getInstance()))) {
			thread.instructionPtr += this.jumpDistance;
			thread.opCount += this.takenOpCost;
		}
	}

	@Override
	public int opCost() {
		return this.opCost;
	}
}

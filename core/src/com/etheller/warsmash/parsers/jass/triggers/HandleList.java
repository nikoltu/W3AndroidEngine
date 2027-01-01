package com.etheller.warsmash.parsers.jass.triggers;

import java.util.ArrayList;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;

public class HandleList extends ArrayList<JassValue> implements CHandle {
	private final int handleId;

	public HandleList(final int handleId) {
		this.handleId = handleId;
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	/** The first one that is the same thing of the game: natives wrap what they give back anew. */
	@Override
	public boolean remove(final Object handle) {
		final Object value = value((JassValue) handle);
		for (int i = 0; i < size(); i++) {
			if (value(get(i)) == value) {
				remove(i);
				return true;
			}
		}
		return false;
	}

	private static Object value(final JassValue handle) {
		return handle == null ? null : handle.visit(ObjectJassValueVisitor.getInstance());
	}

}

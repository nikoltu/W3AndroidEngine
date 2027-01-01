package com.etheller.warsmash.parsers.jass.triggers;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.value.StringJassValue;

public class StringList extends ArrayList<StringJassValue> implements CHandle {
	private final int handleId;

	public StringList(final int handleId) {
		this.handleId = handleId;
	}

	public StringList(final int handleId, final List<String> javaValueList) {
		this(handleId);
		for (final String str : javaValueList) {
			add(StringJassValue.of(str));
		}
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	/** The first one with the same text: a script can put the same text together a second time. */
	@Override
	public boolean remove(final Object text) {
		final String value = text == null ? null : ((StringJassValue) text).getValue();
		for (int i = 0; i < size(); i++) {
			final StringJassValue element = get(i);
			if (Objects.equals(element == null ? null : element.getValue(), value)) {
				remove(i);
				return true;
			}
		}
		return false;
	}

	public List<String> asJavaValue() {
		// bad for performance
		final List<String> javaList = new ArrayList<>();
		for (final StringJassValue stringJass : this) {
			javaList.add(stringJass.getValue());
		}
		return javaList;
	}

}

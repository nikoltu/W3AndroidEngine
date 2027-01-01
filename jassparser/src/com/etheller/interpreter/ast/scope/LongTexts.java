package com.etheller.interpreter.ast.scope;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Set;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;

/**
 * Stops a script that fills its arrays and tables with long texts before the memory is full. How much is held is
 * counted, and not asked of Java, so that the script stops at the same place on every machine; and only once so much was
 * stored that the count is nothing beside it.
 */
public final class LongTexts {
	/** What can hold many texts without being an array. */
	public interface Holder {
		void countTexts(LongTexts counted);
	}

	/** Shorter ones are not counted: as many as the arrays and tables of a map hold of them fit. */
	private static final int LONG = 1 << 12;
	private static final long LETTERS_BETWEEN_COUNTS = 1 << 25;
	private static final long MOST_LETTERS = 60_000_000;

	private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
	private final Deque<Holder> holders = new ArrayDeque<>();
	private long letters;

	private LongTexts() {
	}

	/**
	 * @param stored the letters of long texts stored since the last count
	 * @return the same after this value too
	 * @throws IllegalStateException when the script holds too many already; the value is then not to be stored
	 */
	static long store(final JassValue value, final long stored, final Collection<GlobalScopeAssignable> globals,
			final Collection<JassThread> threads, final JassThread current,
			final Holder holder) {
		final String text = value instanceof StringJassValue ? ((StringJassValue) value).getValue() : null;
		if ((text == null) || (text.length() < LONG)) {
			return stored;
		}
		if ((stored + text.length()) < LETTERS_BETWEEN_COUNTS) {
			return stored + text.length();
		}
		final LongTexts counted = new LongTexts();
		for (final GlobalScopeAssignable global : globals) {
			counted.count(global.getValue());
		}
		for (final JassThread thread : threads) {
			counted.count(thread);
		}
		if (current != null) {
			counted.count(current);
		}
		counted.countHandle(holder);
		while (!counted.holders.isEmpty()) {
			counted.holders.poll().countTexts(counted);
		}
		if (counted.letters >= MOST_LETTERS) {
			throw new IllegalStateException(
					"The script holds " + counted.letters + " letters in texts of more than " + LONG);
		}
		return text.length();
	}

	private void count(final JassThread thread) {
		for (JassStackFrame frame = thread.stackFrame; frame != null; frame = frame.stackBase) {
			for (final JassValue value : frame.contents) {
				count(value);
			}
		}
	}

	public void count(final JassValue value) {
		if (value instanceof StringJassValue) {
			final String text = ((StringJassValue) value).getValue();
			if ((text != null) && (text.length() >= LONG) && this.seen.add(text)) {
				this.letters += text.length();
			}
		}
		else if (value instanceof HandleJassValue) {
			countHandle(((HandleJassValue) value).getJavaValue());
		}
		else if ((value instanceof ArrayJassValue) && this.seen.add(value)) {
			final ArrayJassValue array = (ArrayJassValue) value;
			for (int i = 0; i < array.storedLength(); i++) {
				count(array.get(i));
			}
		}
	}

	public void countHandle(final Object handle) {
		if ((handle instanceof Holder) && this.seen.add(handle)) {
			this.holders.add((Holder) handle);
		}
	}
}

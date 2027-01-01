package com.etheller.interpreter.ast.execution;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Where in the scripts a thread failed: its JASS function and line, or what the traceback of another language names. */
public final class FailurePlace {
	/** The innermost function of the script itself: neither one of the engine nor a helper a transpiled script starts with. */
	private static final Pattern TRACED = Pattern.compile("\n\t([^\\[\\s][^\n]*?:\\d+): in (?!\\w+ '__)([^\n]*)");

	private final String key;
	private final String text;

	private FailurePlace(final String key, final String text) {
		this.key = key;
		this.text = text;
	}

	public static FailurePlace of(final JassThread thread, final Throwable failure) {
		final String message = String.valueOf(failure.getMessage());
		final int end = message.indexOf('\n');
		final String reason = end < 0 ? message : message.substring(0, end);
		if ((thread != null) && (thread.getRunningFunctionName() != null)) {
			final String place = thread.describeCallStack() + " at line " + thread.getRunningLine();
			return new FailurePlace(place, failure.getClass().getSimpleName() + " " + reason + " in " + place);
		}
		final Matcher traced = TRACED.matcher(message);
		if (traced.find()) {
			return new FailurePlace(traced.group(1), reason + " in " + traced.group(2) + " at " + traced.group(1));
		}
		return new FailurePlace(failure.getClass().getName(), reason);
	}

	/** The innermost function of the script in the traceback and its line, or null. */
	public static String inTraceback(final String traceback) {
		final Matcher traced = TRACED.matcher(traceback);
		return traced.find() ? traced.group(2) + " at " + traced.group(1) : null;
	}

	/** The same for each failure at one place of a script, whatever values its message names. */
	public String getKey() {
		return this.key;
	}

	@Override
	public String toString() {
		return this.text;
	}
}

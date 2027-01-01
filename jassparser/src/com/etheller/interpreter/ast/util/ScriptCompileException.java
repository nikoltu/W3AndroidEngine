package com.etheller.interpreter.ast.util;

/**
 * Why a script does not compile, with its place: "war3map.j:12: Undefined function: Foo". What was thrown is only
 * suppressed in it, not its cause, as the reason shown to the player is the message of the deepest cause.
 */
public final class ScriptCompileException extends IllegalStateException {
	private static final long serialVersionUID = 1L;
	private final int line;
	private final String reason;

	private ScriptCompileException(final String file, final int line, final String reason, final Throwable thrown) {
		super((file == null ? "" : file + ":") + (line > 0 ? line + ": " : file == null ? "" : " ") + reason);
		this.line = line;
		this.reason = reason;
		addSuppressed(thrown);
	}

	/** The error of a statement at this line; one that names a line inside of it is kept. */
	public static ScriptCompileException atLine(final int line, final RuntimeException thrown) {
		return at(null, line, thrown);
	}

	/**
	 * @param line of the whole definition, for an error that does not know its own
	 */
	public static ScriptCompileException at(final String file, final int line, final Throwable thrown) {
		if (thrown instanceof ScriptCompileException) {
			final ScriptCompileException known = (ScriptCompileException) thrown;
			return file == null ? known
					: new ScriptCompileException(file, known.line > 0 ? known.line : line, known.reason, known);
		}
		if (thrown instanceof StackOverflowError) {
			return new ScriptCompileException(file, line, "Nested too deeply", thrown);
		}
		final String message = thrown.getMessage();
		// A JassException lists the functions that run below its first line.
		return new ScriptCompileException(file, line,
				(message == null) || message.isEmpty() ? thrown.toString() : message.split("\n", 2)[0], thrown);
	}
}

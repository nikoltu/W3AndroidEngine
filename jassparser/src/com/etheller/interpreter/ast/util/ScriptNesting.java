package com.etheller.interpreter.ast.util;

/**
 * How deep ifs, loops, calls, brackets and signs may lie in one another in a script. Compiling goes down one call after
 * another with them, so without a limit of its own the depth a script may have would be what the stack of the thread
 * holds: less on a phone than on a computer.
 */
public final class ScriptNesting {
	/** Deeper scripts are refused, on every device. */
	public static final int LIMIT = 10000;
	/** What every thread has room for. */
	private static final int SHALLOW = 100;
	/** A thread's own needs, and several times what the interpreter of a Java VM was seen to take for a level. */
	private static final long STACK_BYTES = 1L << 20;
	private static final long STACK_BYTES_PER_LEVEL = 6L << 10;

	private ScriptNesting() {
	}

	/** Runs the work, on a thread with a big enough stack if it goes deeper than any thread can, and waits for it. */
	public static void run(final int depth, final Runnable work) {
		if (depth <= SHALLOW) {
			work.run();
		}
		else {
			runOnOwnStack(STACK_BYTES + (depth * STACK_BYTES_PER_LEVEL), work);
		}
	}

	private static void runOnOwnStack(final long stackBytes, final Runnable work) {
		final Throwable[] thrown = new Throwable[1];
		final Thread thread = new Thread(null, () -> {
			try {
				work.run();
			}
			catch (final RuntimeException | Error e) {
				thrown[0] = e;
			}
		}, "script", stackBytes);
		thread.start();
		boolean interrupted = false;
		while (true) {
			try {
				thread.join();
				break;
			}
			catch (final InterruptedException e) {
				interrupted = true;
			}
		}
		if (interrupted) {
			Thread.currentThread().interrupt();
		}
		if (thrown[0] instanceof Error) {
			throw (Error) thrown[0];
		}
		if (thrown[0] != null) {
			throw (RuntimeException) thrown[0];
		}
	}
}

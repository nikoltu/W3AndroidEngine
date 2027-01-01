package com.etheller.warsmash.launcher;

/**
 * The handler of the exceptions no thread caught: writes the crash log and hands the exception to the handler that was
 * there before, which ends the program as it would have.
 */
public final class CrashHandler implements Thread.UncaughtExceptionHandler {
	/** Writes the crash log of an exception; whatever it throws does not stop the handing on. */
	public interface Writer {
		void write(Thread thread, Throwable error);
	}

	private final Writer writer;
	private final Thread.UncaughtExceptionHandler next;

	public CrashHandler(final Writer writer, final Thread.UncaughtExceptionHandler next) {
		this.writer = writer;
		this.next = next;
	}

	/**
	 * One crash at a time, held while it is handed on: the handler before ends the process, and a second thread that
	 * crashed meanwhile must neither end it under the first one's half written log nor write over that log.
	 */
	@Override
	public synchronized void uncaughtException(final Thread thread, final Throwable error) {
		try {
			this.writer.write(thread, error);
		}
		finally {
			if (this.next != null) {
				this.next.uncaughtException(thread, error);
			}
		}
	}
}

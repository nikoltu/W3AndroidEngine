package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

/** The functions outside the program that its call instructions reach. */
public interface PkbCalls {
	/** Before the first instruction of every run. */
	void begin(PkbProgram program, float dt, float age);

	/**
	 * Performs a call.
	 *
	 * @param name     the symbol name of the function
	 * @param slot     the external number the call works on; may be none of the program's
	 * @param args     the arguments, of which only the first argCount belong to this call; valid during the call only
	 * @param result   zero of the return register's bank; its lanes go to that register as they are. It is marked
	 *                 unknown by the machine when an argument is
	 * @return false when the function is not supported, which ends the run
	 */
	boolean call(String name, int slot, PkbValue[] args, int argCount, PkbValue result);
}

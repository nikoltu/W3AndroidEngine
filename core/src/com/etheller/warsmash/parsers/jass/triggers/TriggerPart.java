package com.etheller.warsmash.parsers.jass.triggers;

/** What a script got from a trigger that it gave an event, an action or a condition. */
public interface TriggerPart {
	/**
	 * The trigger is destroyed and the script cannot name it any more: the part lets go of it and of what it was for. A
	 * script may still hold the part itself, whose id stays; in a script written in Lua it is then a destroyed handle.
	 */
	void triggerGone();
}

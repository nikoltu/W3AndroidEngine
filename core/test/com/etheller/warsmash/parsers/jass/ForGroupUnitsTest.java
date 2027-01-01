package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The units of a ForGroup are told one after the other; what a callback leaves to run later keeps its own unit. */
class ForGroupUnitsTest {
	private static final String[] SCRIPT = { //
			"native CreateGroup takes nothing returns group", //
			"native GroupAddUnit takes group g, unit u returns boolean", //
			"native ForGroup takes group g, code c returns nothing", //
			"native GetEnumUnit takes nothing returns unit", //
			"native SetUnitUserData takes unit u, integer i returns nothing", //
			"native GetUnitUserData takes unit u returns integer", //
			"native ExecuteFunc takes string name returns nothing", //
			"native TriggerSleepAction takes real seconds returns nothing", //
			"globals", //
			"    group all = null", //
			"    integer next = 1", //
			"endglobals", //
			"function Digit takes integer i returns string", //
			"    if i == 1 then", //
			"        return \"1\"", //
			"    elseif i == 2 then", //
			"        return \"2\"", //
			"    elseif i == 3 then", //
			"        return \"3\"", //
			"    endif", //
			"    return \"-\"", //
			"endfunction", //
			"function One takes nothing returns nothing", //
			"    call Say(Digit(GetUnitUserData(GetEnumUnit())))", //
			"endfunction", //
			"function Later takes nothing returns nothing", //
			"    if GetUnitUserData(GetEnumUnit()) == 2 then", //
			"        return", //
			"    endif", //
			"    call TriggerSleepAction(0.5)", //
			"    call Say(\" later \" + Digit(GetUnitUserData(GetEnumUnit())))", //
			"endfunction", //
			"function Each takes nothing returns nothing", //
			"    call ExecuteFunc(\"Later\")", //
			"    call Say(\"(\")", //
			"    call ForGroup(all, function One)", //
			"    call Say(\")\")", //
			"    call One()", //
			"endfunction", //
			"function Add takes nothing returns nothing", //
			"    local unit u = Soldier()", //
			"    call SetUnitUserData(u, next)", //
			"    set next = next + 1", //
			"    call GroupAddUnit(all, u)", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    set all = CreateGroup()", //
			"    call Add()", //
			"    call Add()", //
			"    call Add()", //
			"    call ForGroup(all, function Each)", //
			"    call Say(\"|\")", //
			"    call ForGroup(all, function One)", //
			"endfunction" };

	@Test
	void eachCallbackReadsItsOwnUnitAlsoAfterAWait() throws Exception {
		assertEquals("(123)1(123)2(123)3|123 later 1 later 3", new TimedScript(SCRIPT).run(1).said());
	}
}

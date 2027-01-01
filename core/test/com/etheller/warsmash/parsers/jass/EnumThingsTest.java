package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The items, trees and players of an enumeration are told one after the other; what a callback or a filter leaves to run
 * later keeps its own.
 */
class EnumThingsTest {
	private static final String[] SCRIPT = { //
			"type filterfunc extends boolexpr", //
			"native Rect takes real minx, real miny, real maxx, real maxy returns rect", //
			"native CreateItem takes integer id, real x, real y returns item", //
			"native SetItemUserData takes item i, integer data returns nothing", //
			"native GetItemUserData takes item i returns integer", //
			"native EnumItemsInRect takes rect r, boolexpr filter, code action returns nothing", //
			"native GetEnumItem takes nothing returns item", //
			"native GetFilterItem takes nothing returns item", //
			"native EnumDestructablesInRect takes rect r, boolexpr filter, code action returns nothing", //
			"native GetEnumDestructable takes nothing returns destructable", //
			"native GetFilterDestructable takes nothing returns destructable", //
			"native CreateForce takes nothing returns force", //
			"native ForceAddPlayer takes force f, player p returns nothing", //
			"native ForceRemovePlayer takes force f, player p returns nothing", //
			"native ForForce takes force f, code c returns nothing", //
			"native GetEnumPlayer takes nothing returns player", //
			"native Filter takes code c returns filterfunc", //
			"native ExecuteFunc takes string name returns nothing", //
			"native TriggerSleepAction takes real seconds returns nothing", //
			"globals", //
			"    rect all = null", //
			"    force some = null", //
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
			"function itemOne takes nothing returns nothing", //
			"    call Say(Digit(GetItemUserData(GetEnumItem())))", //
			"endfunction", //
			"function itemLater takes nothing returns nothing", //
			"    if GetItemUserData(GetEnumItem()) == 2 then", //
			"        return", //
			"    endif", //
			"    call TriggerSleepAction(0.5)", //
			"    call Say(\" item \" + Digit(GetItemUserData(GetEnumItem())))", //
			"endfunction", //
			"function treeOne takes nothing returns nothing", //
			"    call Say(Digit(TreeNumber(GetEnumDestructable())))", //
			"endfunction", //
			"function treeLater takes nothing returns nothing", //
			"    if TreeNumber(GetEnumDestructable()) == 2 then", //
			"        return", //
			"    endif", //
			"    call TriggerSleepAction(0.5)", //
			"    call Say(\" tree \" + Digit(TreeNumber(GetEnumDestructable())))", //
			"endfunction", //
			"function playerOne takes nothing returns nothing", //
			"    call Say(Digit(OwnerNumber(GetEnumPlayer())))", //
			"endfunction", //
			"function playerLater takes nothing returns nothing", //
			"    if OwnerNumber(GetEnumPlayer()) == 2 then", //
			"        return", //
			"    endif", //
			"    call TriggerSleepAction(0.5)", //
			"    call Say(\" player \" + Digit(OwnerNumber(GetEnumPlayer())))", //
			"endfunction", //
			"function itemEach takes nothing returns nothing", //
			"    call ExecuteFunc(\"itemLater\")", //
			"    call Say(\"(\")", //
			"    call EnumItemsInRect(all, null, function itemOne)", //
			"    call Say(\")\")", //
			"    call itemOne()", //
			"endfunction", //
			"function treeEach takes nothing returns nothing", //
			"    call ExecuteFunc(\"treeLater\")", //
			"    call Say(\"(\")", //
			"    call EnumDestructablesInRect(all, null, function treeOne)", //
			"    call Say(\")\")", //
			"    call treeOne()", //
			"endfunction", //
			"function playerEach takes nothing returns nothing", //
			"    call ExecuteFunc(\"playerLater\")", //
			"    call Say(\"(\")", //
			"    call ForForce(some, function playerOne)", //
			"    call Say(\")\")", //
			"    call playerOne()", //
			"endfunction", //
			"function LaterFiltered takes nothing returns nothing", //
			"    local integer i = GetItemUserData(GetFilterItem()) + TreeNumber(GetFilterDestructable())", //
			"    call TriggerSleepAction(0.5)", //
			"    call Say(\" \" + Digit(i) + Digit(GetItemUserData(GetFilterItem())) + Digit(TreeNumber(GetFilterDestructable())))", //
			"endfunction", //
			"function NotTheSecondItem takes nothing returns boolean", //
			"    call ExecuteFunc(\"LaterFiltered\")", //
			"    return GetItemUserData(GetFilterItem()) != 2", //
			"endfunction", //
			"function NotTheSecondTree takes nothing returns boolean", //
			"    call ExecuteFunc(\"LaterFiltered\")", //
			"    return TreeNumber(GetFilterDestructable()) != 2", //
			"endfunction", //
			"function treeBoth takes nothing returns nothing", //
			"    call treeOne()", //
			"    call Say(Digit(TreeNumber(GetFilterDestructable())))", //
			"endfunction", //
			"function playerChange takes nothing returns nothing", //
			"    call playerOne()", //
			"    call ForceRemovePlayer(some, Owner(3))", //
			"    call ForceAddPlayer(some, Owner(4))", //
			"endfunction", //
			"function Make takes integer i returns nothing", //
			"    local item thing = CreateItem('xi02', 600.0 + 30.0 * i, 700.0)", //
			"    local destructable tree = Tree(i)", //
			"    call SetItemUserData(thing, i)", //
			"    call ForceAddPlayer(some, Owner(i))", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    set all = Rect(0.0, 0.0, 2000.0, 2000.0)", //
			"    set some = CreateForce()", //
			"    call Make(1)", //
			"    call Make(2)", //
			"    call Make(3)", //
			"    call What()", //
			"endfunction" };

	private static String said(final String call) throws Exception {
		final String[] script = SCRIPT.clone();
		for (int i = 0; i < script.length; i++) {
			script[i] = script[i].replace("What()", call);
		}
		return new TimedScript(script).run(1).said();
	}

	@Test
	void eachItemIsItsOwn() throws Exception {
		assertEquals("(132)1(132)3(132)2 item 1 item 3", said("EnumItemsInRect(all, null, function itemEach)"));
	}

	@Test
	void eachTreeIsItsOwn() throws Exception {
		assertEquals("(321)3(321)2(321)1 tree 3 tree 1", said("EnumDestructablesInRect(all, null, function treeEach)"));
	}

	@Test
	void eachPlayerIsItsOwn() throws Exception {
		assertEquals("(123)1(123)2(123)3 player 1 player 3", said("ForForce(some, function playerEach)"));
	}

	@Test
	void theFilterOfItemsAndWhatItLeavesToRunHaveTheirOwnItem() throws Exception {
		assertEquals("13 11- 33- 22-", said("EnumItemsInRect(all, Filter(function NotTheSecondItem), function itemOne)"));
	}

	@Test
	void theFilterOfTreesAndWhatItLeavesToRunHaveTheirOwnTree() throws Exception {
		assertEquals("3311 3-3 2-2 1-1", said("EnumDestructablesInRect(all, Filter(function NotTheSecondTree), function treeBoth)"));
	}

	@Test
	void aForceChangedByTheCallbackIsGoneThroughAsItWas() throws Exception {
		assertEquals("123", said("ForForce(some, function playerChange)"));
	}
}

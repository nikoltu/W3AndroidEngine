package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Orders a script gives a hero it removed: none is carried out or tells its event, in the same step or later. */
class RemovedHeroOrdersTest {
	private static final String HERO = "[Xh01]\nHP=300\nSTR=20\nAGI=15\nINT=18\nPrimary=STR\nrace=orc\nspd=300\n"
			+ "turnRate=0.5\npropWin=45\nmovetp=foot\ncollision=16\nweapsOn=1\nabilList=AInv\n";
	private static final String[] ORDERS = { "IssueImmediateOrder(hero, \"stop\") = false",
			"IssueImmediateOrder(hero, \"holdposition\") = false", "IssueImmediateOrderById(hero, 851972) = false",
			"IssuePointOrder(hero, \"move\", 1500.0, 1500.0) = false",
			"IssuePointOrderById(hero, 851986, 1500.0, 1500.0) = false",
			"IssueTargetOrder(hero, \"smart\", other) = false", "IssueTargetOrderById(hero, 851971, other) = false",
			"BlzQueueImmediateOrderById(hero, 851993) = false",
			"BlzQueuePointOrderById(hero, 851986, 1500.0, 1500.0) = false",
			"BlzQueueTargetOrderById(hero, 851971, other) = false", "UnitUseItem(hero, i) = false",
			"UnitUseItemTarget(hero, i, other) = false", "UnitUseItemPoint(hero, i, 1500.0, 1500.0) = false",
			"UnitDropItemPoint(hero, i, 1500.0, 1500.0) = false", "UnitDropItemTarget(hero, i, other) = false",
			"n == 0 = true" };

	private static ScriptAnswers script() {
		return new ScriptAnswers("unit hero, unit other, item i, trigger t, integer n").units(HERO)
				.function("Ordered", "set n = n + 1");
	}

	private static List<String> begin() {
		return new ArrayList<>(Arrays.asList("set hero = CreateUnit(Player(0), 'Xh01', 900.0, 900.0, 0.0)",
				"set other = CreateUnit(Player(0), 'x001', 1200.0, 900.0, 0.0)",
				"set i = CreateItem('xi01', 900.0, 900.0)", "UnitAddItem(hero, i) = true", "set n = 0", "set t = CreateTrigger()",
				"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(38), null)",
				"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(39), null)",
				"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(40), null)",
				"call TriggerAddAction(t, function Ordered)"));
	}

	@Test
	void inTheStepOfItsRemoval() throws IOException {
		final List<String> lines = begin();
		lines.addAll(Arrays.asList("IssueImmediateOrder(hero, \"stop\") = true", "n == 1 = true", "set n = 0",
				"call RemoveUnit(hero)"));
		lines.addAll(Arrays.asList(ORDERS));
		script().assertAnswers(lines.toArray(new String[0]));
	}

	@Test
	void afterTheStepOfItsRemoval() throws IOException {
		final List<String> lines = begin();
		lines.addAll(Arrays.asList("call RemoveUnit(hero)", "==="));
		lines.addAll(Arrays.asList(ORDERS));
		script().assertAnswers(lines.toArray(new String[0]));
	}

	@Test
	void asOneOfAGroup() throws IOException {
		final List<String> lines = begin();
		lines.addAll(Arrays.asList("set g = CreateGroup()", "call GroupAddUnit(g, hero)", "call RemoveUnit(hero)",
				"GroupImmediateOrder(g, \"stop\") = false", "GroupPointOrder(g, \"move\", 1500.0, 1500.0) = false",
				"GroupTargetOrder(g, \"smart\", other) = false", "n == 0 = true"));
		new ScriptAnswers("unit hero, unit other, item i, trigger t, integer n, group g").units(HERO)
				.function("Ordered", "set n = n + 1").assertAnswers(lines.toArray(new String[0]));
	}
}

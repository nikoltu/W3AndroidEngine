package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** What the natives do that act on units, items, abilities and the ground, asked back by the script. */
class UnitActionAnswersTest {
	private static final String[] SCENE = { "set p = Player(0)", "set u = CreateUnit(p, 'x003', 900.0, 900.0, 0.0)",
			"set v = CreateUnit(p, 'x001', 1500.0, 900.0, 0.0)", "set enemy = CreateUnit(Player(1), 'x005', 900.0, 1500.0, 0.0)",
			"set gone = CreateUnit(p, 'x001', 1300.0, 1300.0, 0.0)", "call RemoveUnit(gone)" };

	private static void assertAnswers(final String variables, final String giving, final String... lines) throws IOException {
		final List<String> all = new ArrayList<>(Arrays.asList(SCENE));
		all.addAll(Arrays.asList(lines));
		new ScriptAnswers("player p, unit u, unit v, unit enemy, unit gone, unit none" + variables)
				.units(OldSaveWorld.UNITS.substring(OldSaveWorld.UNITS.indexOf("[x002]")))
				.items("[xi02]\nHP=75\nclass=Charged\nuses=3\nabilList=AIat\n")
				.abilities("[Agld]\ncode=Agld\nlevels=1\nDataA1=100\nDataB1=1\nDataC1=5\n")
				.giving("ability: BlzGetUnitAbility BlzGetUnitAbilityByIndex GetUnitAbility GetUnitAbilityByIndex",
						"boolean: IssueTargetOrderById BlzQueueTargetOrderById", "player: GetOwningPlayer", "item: UnitItemInSlot GetAbilityItem", "terraintype: none")
				.giving(giving.split(";")).assertAnswers(all.toArray(new String[0]));
	}

	@Test
	void abilitiesOfAUnit() throws IOException {
		assertAnswers(", ability a, ability noAbility", "ability: BlzGetUnitAbility", "set a = BlzGetUnitAbility(u, 'Ablo')",
				"call BlzSetUnitAbilityManaCost(u, 'Ablo', 1, 11)",
				"call BlzSetUnitAbilityCooldown(u, 'Ablo', 1, 7.5)", "call BlzSetUnitAbilityManaCost(u, 'Ablo', 9, 99)",
				"call BlzSetUnitAbilityManaCost(none, 'Ablo', 1, 99)", "call StartUnitAbilityCooldown(u, 'Aslo', 8.0)",
				"BlzGetUnitAbilityCooldownRemaining(u, 'Aslo') = 8.000", "call EndUnitAbilityCooldown(u, 'Aslo')",
				"SetUnitAbilityLevel(u, 'Ablo', 1) = 1", "DecUnitAbilityLevel(u, 'none') = 0", "DecUnitAbilityLevel(none, 'Ablo') = 0",
				"IsAbilityPermanent(a) = false", "call SetAbilityPermanent(a, true)", "call SetAbilityPermanent(noAbility, true)",
				"---", "BlzGetUnitAbilityManaCost(u, 'Ablo', 1) = 11", "BlzGetUnitAbilityManaCost(v, 'Ablo', 1) = 0",
				"BlzGetUnitAbilityManaCost(none, 'Ablo', 1) = 0", "BlzGetUnitAbilityCooldown(u, 'Ablo', 1) = 7.500",
				"BlzGetUnitAbilityCooldown(gone, 'Ablo', 1) = 0.000", 
				"BlzGetUnitAbilityCooldownRemaining(u, 'Aslo') = 0.000", "IsAbilityPermanent(a) = true",
				"IsAbilityPermanent(noAbility) = false", "GetAbilityLevel(a) = 1", "GetAbilityLevel(noAbility) = 0",
				"GetAbilityItem(a) == null = true", "GetUnitAbility(u, 'Ablo') == a = true", "GetUnitAbility(none, 'Ablo') == null = true",
				"GetUnitAbilityByIndex(none, 0) == null = true", "GetUnitAbilityByIndex(u, 999) == null = true",
				"GetUnitAbilityByIndex(u, -1) == null = true");
	}

	@Test
	void ordersThatCannotBe() throws IOException {
		assertAnswers("", "ability: none", "IssueInstantPointOrder(u, \"attack\", 900.0, 900.0, v) = false",
				"IssueInstantTargetOrder(u, \"attack\", enemy, v) = false",
				"IssueInstantPointOrderById(u, 851983, 900.0, 900.0, v) = false",
				"IssueInstantTargetOrderById(u, 851983, enemy, v) = false",
				"IssueBuildOrder(u, \"nothing\", 900.0, 900.0) = false", "IssueNeutralImmediateOrder(p, none, \"stop\") = false",
				"IssueNeutralPointOrder(null, u, \"move\", 1.0, 1.0) = false", "IssueNeutralPointOrderById(p, none, 851986, 1.0, 1.0) = false",
				"IssueNeutralTargetOrder(p, none, \"attack\", u) = false", "BlzQueueTargetOrderById(none, 851983, enemy) = false",
				"BlzQueueImmediateOrderById(none, 851972) = false", "BlzQueueBuildOrderById(none, 'x0b1', 1.0, 1.0) = false",
				"BlzQueueNeutralImmediateOrderById(p, none, 851972) = false",
				"BlzQueueNeutralPointOrderById(p, none, 851986, 1.0, 1.0) = false",
				"BlzQueueNeutralTargetOrderById(p, none, 851983, u) = false",
				"BlzQueueInstantPointOrderById(u, 851983, 900.0, 900.0, v) = true",
				"BlzQueueInstantTargetOrderById(u, 851983, enemy, v) = true",
				"BlzQueueInstantPointOrderById(none, 851983, 900.0, 900.0, v) = false",
				"BlzQueueInstantTargetOrderById(u, 851983, none, v) = false", "BlzGetUnitOrderCount(none) = 0",
				"BlzGetUnitOrderCount(gone) = 0", "BlzQueueTargetOrderById(u, 851971, gone) = false",
				"IssueTargetOrderById(gone, 851983, enemy) == BlzQueueTargetOrderById(gone, 851983, enemy) = true");
	}

	@Test
	void ordersInARow() throws IOException {
		assertAnswers("", "ability: none", "IssuePointOrder(v, \"move\", 1500.0, 1500.0) = true",
				"BlzQueueTargetOrderById(v, 851971, u) = true", "BlzQueuePointOrderById(v, 851986, 900.0, 1200.0) = true", "---",
				"BlzGetUnitOrderCount(v) = 3", "GetUnitCurrentOrder(v) = 851986");
		assertAnswers("", "ability: none", "IssuePointOrder(v, \"move\", 1500.0, 1500.0) = true",
				"BlzQueueTargetOrderById(v, 851971, u) = true", "call BlzUnitClearOrders(v, true)", "call BlzUnitClearOrders(none, true)",
				"---", "BlzGetUnitOrderCount(v) = 1", "GetUnitCurrentOrder(v) = 851986");
		assertAnswers("", "ability: none", "IssuePointOrder(v, \"move\", 1500.0, 1500.0) = true",
				"call BlzUnitForceStopOrder(v, true)", "call BlzUnitForceStopOrder(none, true)", "---", "GetUnitCurrentOrder(v) = 0", "BlzGetUnitOrderCount(v) = 0");
		assertAnswers("", "ability: none", "IssuePointOrder(v, \"move\", 1500.0, 1500.0) = true",
				"call BlzUnitClearOrders(v, false)", "---", "GetUnitCurrentOrder(v) = 0", "BlzGetUnitOrderCount(v) = 0");
		assertAnswers("", "ability: none", "IssuePointOrder(v, \"move\", 1500.0, 1500.0) = true",
				"BlzQueuePointOrderById(v, 851983, 1500.0, 1200.0) = true", "call BlzUnitForceStopOrder(v, false)", "===",
				"GetUnitCurrentOrder(v) = 851983");
	}

	@Test
	void lifeOfAUnit() throws IOException {
		assertAnswers("", "ability: none", "call SetWidgetLife(v, 100.0)", "call HealUnit(v, 50.0)", "call HealUnit(none, 50.0)",
				"GetWidgetLife(v) = 150.000", "call HealUnit(v, 5000.0)", "GetWidgetLife(v) = 600.000",
				"BlzUnitHeal(none, u, 5.0, false, false) = 0.000", "call SetWidgetLife(v, 100.0)",
				"BlzUnitHeal(v, u, 5.0, false, false) = 5.000", "GetWidgetLife(v) = 105.000", "GetUnitCastPoint(u) = 0.300",
				"GetUnitCastPoint(none) = 0.000", "GetUnitCastBackswingPoint(u) = 0.500", "GetUnitCastBackswingPoint(none) = 0.000",
				"UnitDamagePoint(u, 0.0, 100.0, 900.0, 1500.0, 500.0, true, false, ConvertAttackType(0), ConvertDamageType(0), null) = true",
				"UnitDamagePoint(none, 0.0, 100.0, 900.0, 1500.0, 500.0, true, false, ConvertAttackType(0), ConvertDamageType(0), null) = false",
				"---", "BlzUnitIsAlive(enemy) = false", "BlzUnitIsAlive(v) = true");
		assertAnswers("", "ability: none", "call UnitApplyTimedLife(v, 'BTLF', 0.2)", "call UnitApplyTimedLife(enemy, 'BTLF', 0.2)",
				"call UnitPauseTimedLife(enemy, true)", "call UnitApplyTimedLife(u, 'BTLF', 0.2)", "call BlzUnitCancelTimedLife(u)",
				"call BlzUnitCancelTimedLife(none)", "===", "BlzUnitIsAlive(v) = false", "BlzUnitIsAlive(enemy) = true", "BlzUnitIsAlive(u) = false");
	}

	@Test
	void whereAUnitIs() throws IOException {
		assertAnswers("", "ability: none", "call DzSetUnitPosition(v, 1700.0, 1700.0)", "call DzSetUnitPosition(none, 1700.0, 1700.0)",
				"call EXSetUnitFacing(u, 90.0)", "call BlzSetUnitFacingEx(enemy, 180.0)", "call EXPauseUnit(u, true)",
				"call SetUnitMovementTypeNoCollision(v, true)", "call SetUnitMovementTypeNoCollision(none, true)", "---",
				"GetUnitX(v) = 1700.000", "GetUnitY(v) = 1700.000", "GetUnitFacing(enemy) = 180.000",
				"IsUnitPaused(u) = true", "IsUnitPaused(v) = false");
		assertAnswers("", "ability: none", "call EXSetUnitFacing(u, 90.0)", "===", "GetUnitFacing(u) = 90.000");
	}

	@Test
	void whatAUnitCarries() throws IOException {
		assertAnswers(", item i, item other", "item: UnitItemInSlot", "UnitAddAbility(v, 'AInv') = true",
				"UnitAddItemToSlotById(v, 'xi01', 3) = true", "UnitAddItemToSlotById(v, 'xi01', 3) = false",
				"UnitAddItemToSlotById(none, 'xi01', 3) = false", "UnitAddItemToSlotById(gone, 'xi01', 3) = false",
				"UnitAddItemToSlotById(v, 'xi01', 99) = false", "---", "UnitItemInSlot(v, 3) == null = false",
				"UnitItemInSlot(v, 0) == null = true", "UnitItemInSlot(v, -1) == null = true", "UnitItemInSlot(v, 6) == null = true",
				"GetItemDropID(UnitItemInSlot(v, 3)) = 0", "GetItemDropID(null) = 0");
	}

	@Test
	void goldInAMine() throws IOException {
		assertAnswers("", "ability: none", "UnitAddAbility(v, 'Agld') = true", "call SetResourceAmount(v, 500)", "call AddResourceAmount(v, -100)",
				"call SetResourceAmount(none, 500)", "call AddResourceAmount(none, 1)", "---", "GetResourceAmount(v) = 400",
				"GetResourceAmount(none) = 0");
	}

	@Test
	void theGameRemembersForTheMap() throws IOException {
		final List<String> lines = new ArrayList<>();
		final List<String> later = new ArrayList<>();
		for (final String of : new String[] { "JNObjectUser", "JNObjectCharacter" }) {
			lines.add("call " + of + "SetInt(\"me\", \"i\", 5)");
			lines.add("call " + of + "SetReal(\"me\", \"r\", 1.5)");
			lines.add("call " + of + "SetString(\"me\", \"s\", \"text\")");
			lines.add("call " + of + "SetBoolean(\"me\", \"b\", true)");
			later.add(of + "GetInt(\"me\", \"i\") = 5");
			later.add(of + "GetReal(\"me\", \"r\") = 1.500");
			later.add(of + "GetString(\"me\", \"s\") = \"text\"");
			later.add(of + "GetBoolean(\"me\", \"b\") = true");
			later.add(of + "GetInt(\"me\", \"none\") = 0");
			later.add(of + "GetInt(\"other\", \"i\") = 0");
			later.add(of + "GetString(\"me\", \"none\") = \"\"");
		}
		lines.add("DzGetColor(255, 1, 2, 3) = -16711165");
		lines.add("JNStringRegex(\"ab12\", \"[0-9]+\", 0) = \"12\"");
		lines.add("JNStringRegex(\"ab12\", \"([a-z])([0-9])\", 2) = \"1\"");
		lines.add("JNStringRegex(\"ab12\", \"(\", 0) = \"\"");
		lines.add("Rawcode2String('hfoo') = \"hfoo\"");
		lines.add("String2Rawcode(\"hfoo\") == 'hfoo' = true");
		lines.add("WarsmashGetRawcode2String('hfoo') = \"hfoo\"");
		lines.add("GetSimulationStepTime() = 0.050");
		lines.add("---");
		lines.addAll(later);
		assertAnswers("", "integer: String2Rawcode", lines.toArray(new String[0]));
	}
}

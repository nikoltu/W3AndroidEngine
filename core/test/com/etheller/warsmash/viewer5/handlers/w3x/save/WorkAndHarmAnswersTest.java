package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** What the natives answer and do that hurt, heal and move units, change what they are and hold data of a user. */
class WorkAndHarmAnswersTest {
	private static final String LIFE = "GetUnitState(u, ConvertUnitState(0))";

	@Test
	void harmAtAPoint() throws IOException {
		new ScriptAnswers("unit u, unit foe, unit none, boolean hurt").giving("real: GetUnitState BlzUnitHeal", "boolean: UnitDamagePoint")
				.assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
						"set foe = CreateUnit(Player(1), 'x001', 3000.0, 3000.0, 0.0)", "call PauseUnit(u, true)",
						"UnitDamagePoint(foe, 0.0, 200.0, 900.0, 900.0, 100.0, true, false, ConvertAttackType(0), ConvertDamageType(26), null) = true",
						"UnitDamagePoint(none, 0.0, 200.0, 900.0, 900.0, 100.0, true, false, ConvertAttackType(0), ConvertDamageType(26), null) = false",
						"UnitDamagePoint(foe, 0.0, 200.0, 900.0, 900.0, 100.0, true, false, ConvertAttackType(99), ConvertDamageType(26), null) = false",
						"BlzUnitHeal(none, foe, 40.0) = 0.000", "===", "set hurt = 600.0 - " + LIFE + " > 40.0", "hurt == true = true");
	}

	@Test
	void heroesAndDecay() throws IOException {
		new ScriptAnswers("unit u, unit none, unit h").giving("integer: GetUnitTypeId").assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
				"set h = CreateUnit(Player(0), 'x001', 1500.0, 1500.0, 0.0)", "call BlzSetHeroPrimaryStat(u, 30)",
				"call BlzSetHeroPrimaryStat(none, 30)", "BlzGetHeroPrimaryStat(u) = 0", "BlzGetHeroPrimaryStat(none) = 0",
				"UnitCanReach(u, u, 10.0) = true", "UnitCanReach(u, h, 10.0) = false", "UnitCanReach(u, h, 1000.0) = true",
				"UnitCanReach(none, h, 1000.0) = false", "UnitCanReach(u, none, 1000.0) = false",
				"call SetUnitMovementTypeNoCollision(u, true)", "call SetUnitMovementTypeNoCollision(none, true)",
				"call UnitSuspendDecay(none, true)", "call KillUnit(u)", "call UnitSuspendDecay(u, true)", "---",
				"GetUnitTypeId(u) == 'x001' = true", "IsUnitType(u, ConvertUnitType(1)) = true");
	}

	@Test
	void unitsAroundAUnit() throws IOException {
		new ScriptAnswers("unit u, unit near, unit far, unit none, group g").condition("Always").assertAnswers(
				"set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
				"set near = CreateUnit(Player(0), 'x001', 1050.0, 900.0, 0.0)",
				"set far = CreateUnit(Player(0), 'x001', 2050.0, 900.0, 0.0)", "set g = CreateGroup()",
				"call GroupEnumUnitsInRangeOfUnit(g, u, 300.0, Condition(function Always))", "BlzGroupGetSize(g) = 2",
				"IsUnitInGroup(near, g) = true", "IsUnitInGroup(far, g) = false", "call GroupClear(g)",
				"call GroupEnumUnitsInRangeOfUnit(g, none, 300.0, null)", "BlzGroupGetSize(g) = 0",
				"call GroupEnumUnitsInRangeOfUnitCounted(g, u, 300.0, null, 1)", "BlzGroupGetSize(g) = 1", "call GroupClear(g)",
				"call GroupEnumUnitsInRangeOfUnitCounted(g, u, 5000.0, null, 2)", "BlzGroupGetSize(g) = 2",
				"call GroupEnumUnitsInRangeOfUnit(null, u, 300.0, null)");
	}

	@Test
	void stringsAndTheUsersData() throws IOException {
		new ScriptAnswers("").notSaved().assertAnswers("JNStringRegex(\"unit 42 left\", \"([0-9]+) (\\\\w+)\", 0) = \"42 left\"",
				"JNStringRegex(\"unit 42 left\", \"([0-9]+) (\\\\w+)\", 2) = \"left\"",
				"JNStringRegex(\"unit 42 left\", \"([0-9]+)\", 5) = \"\"", "JNStringRegex(\"unit\", \"(\", 0) = \"\"",
				"JNStringRegex(\"unit\", \"[0-9]\", 0) = \"\"", "JNStringRegex(null, null, 0) = \"\"");
	}

	@Test
	void randomPicksOfNothing() throws IOException {
		new ScriptAnswers("").giving("integer: GetTerrainVariance").assertAnswers("ChooseRandomCreep(99) = 0", "ChooseRandomNPBuilding() = 0",
				"GetTerrainVariance(900.0, 900.0) == GetTerrainVariance(900.0, 900.0) = true");
	}

	/** As the ability scripts of the engine do it: no group, the condition does what is to be done to each unit. */
	@Test
	void aConditionIsAskedForTheUnitsAroundWithoutAGroup() throws IOException {
		new ScriptAnswers("unit u, unit near, integer asked").function("Ask", "set asked = asked + 1").assertAnswers(
				"set asked = 0", "set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
				"set near = CreateUnit(Player(0), 'x001', 1050.0, 900.0, 0.0)",
				"call GroupEnumUnitsInRangeOfUnit(null, u, 300.0, Condition(function Ask))", "asked == 2 = true",
				"call GroupEnumUnitsInRangeOfUnitCounted(null, u, 300.0, Condition(function Ask), 1)", "asked > 2 = true",
				"call GroupEnumUnitsInRangeOfUnit(null, null, 300.0, Condition(function Ask))");
	}
}

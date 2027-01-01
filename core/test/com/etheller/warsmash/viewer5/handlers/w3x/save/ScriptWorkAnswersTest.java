package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** What more natives of the ability scripts and of newer maps answer: targets, code in a store, training, cooldowns. */
class ScriptWorkAnswersTest {
	private static final String TYPES = "[x001]\nName=Man\n" + OldSaveWorld.FIGHTER + "\n[x0h1]\nHP=900\nisbldg=1\nrace=human\n"
			+ "pathTex=own4\nTrains=x001\ntype=townhall\n";

	@Test
	void whoCanBeATarget() throws IOException {
		new ScriptAnswers("unit u, unit foe, unit none").units(TYPES).giving("string: GetUnitTargetError GetTargetError",
				"targettypes: ParseTargetTypes").assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
						"set foe = CreateUnit(Player(1), 'x001', 1000.0, 900.0, 0.0)",
						"GetUnitTargetError(foe, u, null, false) == null = true", "GetUnitTargetError(none, u, null, false) == null = true",
						"GetTargetError(none, u, null) == null = true", "GetTargetError(foe, u, null) == null = true");
	}

	@Test
	void codeInAStore() throws IOException {
		new ScriptAnswers("localstore s, localstore none, integer ran, trigger t").giving("localstore: CreateLocalStore", "code: GetLocalStoreCode")
				.function("Ran", "set ran = ran + 1").assertAnswers("set s = CreateLocalStore()", "set ran = 0",
						"set t = CreateTrigger()", "SetLocalStoreCode(s, \"c\", function Ran) = false",
						"SetLocalStoreCode(none, \"c\", function Ran) = false",
						"call TriggerAddAction(t, GetLocalStoreCode(s, \"c\"))", "call TriggerExecute(t)", "ran == 1 = true",
						"SetLocalStoreCode(s, \"c\", function Ran) = true", "call DestroyLocalStore(s)",
						"call DestroyLocalStore(none)");
	}

	@Test
	void whatAHallTrains() throws IOException {
		new ScriptAnswers("unit hall, unit none, unit u").units(TYPES).giving("integer: GetResourceAmount BlzGetPlayerTownHallCount",
				"string: UnitId2String ParseTags", "damagetype: String2DamageType ConvertDamageType", "aidifficulty: GetAIDifficulty ConvertAIDifficulty")
				.assertAnswers("set hall = CreateUnit(Player(0), 'x0h1', 1700.0, 1700.0, 0.0)",
						"set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)", "call StartTrainingUnit(none, 'x001')",
						"call StartTrainingUnit(hall, 'x001')", "call UnitSetConstructionProgress(hall, 50)",
						"call UnitSetConstructionProgress(none, 50)", "call UnitInstantReturnResources(u)",
						"call UnitInstantReturnResources(none)", "call BlzUnitInterruptAttack(u)", "call BlzUnitInterruptAttack(none)",
						"call BlzResetUnitAttack(u, 0)", "call BlzResetUnitAttack(none, 0)", "call BlzUnitEnableAuras(u, false, true)",
						"call BlzUnitEnableAuras(none, false, true)", "call BlzDeleteHeroAbility(none, 'Ablo')",
						"call SetUnitExplodeOnDeathBuffId(none, 'Bfro')", "call UnsetUnitExplodeOnDeathBuffId(none)",
						"BlzGetPlayerTownHallCount(Player(0)) = 1", "BlzGetPlayerTownHallCount(Player(1)) = 0",
						"BlzGetPlayerTownHallCount(null) = 0", "UnitId2String('zzzz') == null = true",
						"ParseTags(\"plain\") = \"plain\"", "ParseTags(null) = \"\"",
						"String2DamageType(\"FIRE\") == ConvertDamageType(8) = true", "String2DamageType(\"none\") == null = true",
						"GetAIDifficulty(Player(0)) == ConvertAIDifficulty(1) = true", "---",
						"BlzGetPlayerTownHallCount(Player(0)) = 1");
	}

	@Test
	void coolingDown() throws IOException {
		new ScriptAnswers("unit u, unit none").units(TYPES)
				.giving("real: BlzGetUnitAbilityCooldownPercent BlzGetUnitAbilityCooldownRemaining")
				.assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)", "call UnitAddAbility(u, 'Ablo')",
						"call BlzSetUnitAbilityCooldown(u, 'Ablo', 1, 20.0)", "call BlzStartUnitAbilityCooldown(u, 'Ablo', 10.0)",
						"BlzGetUnitAbilityCooldownRemaining(u, 'Ablo') = 10.000",
						"BlzGetUnitAbilityCooldownPercent(none, 'Ablo') = 0.000",
						"BlzGetUnitAbilityCooldownPercent(u, 'zzzz') = 0.000",
						"call BlzAdjustUnitAbilityCooldownRemaining(u, 'Ablo', 5.0)",
						"BlzGetUnitAbilityCooldownRemaining(u, 'Ablo') = 15.000",
						"call BlzAdjustUnitAbilityCooldownRemaining(none, 'Ablo', 5.0)",
						"call BlzSetUnitAbilityCooldownPercent(u, 'Ablo', 50.0)",
						"BlzGetUnitAbilityCooldownPercent(u, 'Ablo') = 50.000",
						"BlzGetUnitAbilityCooldownRemaining(u, 'Ablo') = 7.500",
						"call BlzAdjustUnitAbilityCooldownPercent(u, 'Ablo', 20.0)",
						"BlzGetUnitAbilityCooldownPercent(u, 'Ablo') = 70.000",
						"call BlzSetUnitAbilityCooldownPercent(u, 'Ablo', 200.0)",
						"BlzGetUnitAbilityCooldownRemaining(u, 'Ablo') = 30.000",
						"call BlzSetUnitAbilityCooldownPercent(u, 'Ablo', 0.0)",
						"BlzGetUnitAbilityCooldownRemaining(u, 'Ablo') = 0.000",
						"call BlzSetUnitAbilityCooldownPercent(none, 'Ablo', 0.0)");
	}
}

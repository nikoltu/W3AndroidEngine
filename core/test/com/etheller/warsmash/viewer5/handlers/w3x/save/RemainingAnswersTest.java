package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

/** What small natives answer that nothing else asks: numbers made to constants, accounts, abilities, missiles, items. */
class RemainingAnswersTest {
	private static final String[] SCENE = { "set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
			"set v = CreateUnit(Player(0), 'x001', 1200.0, 900.0, 0.0)" };

	private static String[] scene(final String... lines) {
		final List<String> all = new ArrayList<>(Arrays.asList(SCENE));
		all.addAll(Arrays.asList(lines));
		return all.toArray(new String[0]);
	}

	@Test
	void aNumberIsAlwaysTheSameConstant() throws IOException {
		final ScriptAnswers answers = new ScriptAnswers("");
		final List<String> lines = new ArrayList<>();
		lines.add("---");
		for (final String kind : new String[] { "AbilityCategory", "AbilityDisableType", "AutocastType", "BehaviorCategory",
				"BlendMode", "DataFieldLetter", "DialogEvent", "EffectType", "GameType", "MapControl", "MapSetting",
				"MapVisibility", "NonStackingStatBonusType", "PlayerSlotState", "ResourceType", "SoundType", "StateModType",
				"TexMapFlags", "TextTagConfigType", "VolumeGroup", "WidgetEvent", "WorldEditorDataType" }) {
			answers.giving(kind.toLowerCase(Locale.ROOT) + ": Convert" + kind);
			lines.add("Convert" + kind + "(1) == Convert" + kind + "(1) = true");
			lines.add("Convert" + kind + "(1) == Convert" + kind + "(2) = false");
			lines.add("Convert" + kind + "(1) == null = false");
		}
		answers.assertAnswers(lines.toArray(new String[0]));
	}

	@Test
	void theAccountsOfAMap() throws IOException {
		final List<String> lines = new ArrayList<>();
		final List<String> later = new ArrayList<>();
		later.add("---");
		for (final String family : new String[] { "JNObjectUser", "JNObjectCharacter" }) {
			for (final String[] kind : new String[][] { { "Int", "6", "0" }, { "Real", "1.500", "0.000" },
					{ "String", "\"text\"", "\"\"" }, { "Boolean", "true", "false" } }) {
				for (final String name : new String[] { "kept", "gone" }) {
					lines.add("call " + family + "Set" + kind[0] + "(\"a\", \"" + name + kind[0] + "\", " + kind[1] + ")");
				}
				lines.add("call " + family + "Set" + kind[0] + "(\"b\", \"kept" + kind[0] + "\", " + kind[1] + ")");
				lines.add("call " + family + "RemoveField(\"a\", \"gone" + kind[0] + "\")");
				later.add(family + "Get" + kind[0] + "(\"a\", \"kept" + kind[0] + "\") = " + kind[1]);
				later.add(family + "Get" + kind[0] + "(\"a\", \"gone" + kind[0] + "\") = " + kind[2]);
				later.add(family + "Get" + kind[0] + "(\"b\", \"kept" + kind[0] + "\") = " + kind[2]);
			}
			lines.add("call " + family + "ClearField(\"b\")");
		}
		lines.add("call JNObjectScoreSet(\"a\", \"s\", 5)");
		lines.add("call JNObjectScoreAdd(\"a\", \"s\", 4)");
		later.add("JNObjectScoreGet(\"a\", \"s\") = 9");
		later.add("JNObjectScoreGet(\"b\", \"s\") = 0");
		lines.addAll(later);
		new ScriptAnswers("").assertAnswers(lines.toArray(new String[0]));
	}

	@Test
	void theSwitchesOfAnAbilityOfAScript() throws IOException {
		new ScriptAnswers("unit u, unit v, ability j").giving("ability: CreateJassAbility")
				.assertAnswers(scene("set j = CreateJassAbility('AB03')",
				"IsAbilityPhysical(j) = false", "IsAbilityUniversal(j) = false", "call SetAbilityPhysical(j, true)",
				"call SetAbilityUniversal(j, true)", 
				"call SetAbilityEnabledWhileUpgrading(j, true)", "call SetAbilityEnabledWhileUnderConstruction(j, true)", "---",
				"IsAbilityPhysical(j) = true", "IsAbilityUniversal(j) = true",
				"WarsmashGetAbilityClassName(j) = \"CAbilityJass\""));
	}

	@Test
	void thingsAUnitIsGiven() throws IOException {
		new ScriptAnswers("unit u, unit v, statemod m").giving("statemodtype: String2StateModType", "integer: GetTerrainType")
				.assertAnswers(scene("call UnitAddAbility(u, 'ANms')", "call BlzSetUnitAbilityCooldownRemaining(u, 'ANms', 40.0)",
						"BlzGetUnitAbilityCooldownRemaining(u, 'ANms') = 40.000",
						"call BlzSetUnitAbilityCooldownRemaining(u, 'ANms', 0.0)",
						"set m = CreateStateMod(String2StateModType(\"SNARED\"), 0)", "call AddUnitStateMod(u, m)",
						"call RecomputeStateModsOnUnit(u, String2StateModType(\"SNARED\"))", "IsUnitMovementDisabled(u) = false",
						"call UpdateStateMod(m, 1)", "call UpdateStateMod(null, 1)",
						"call RecomputeStateModsOnUnit(u, String2StateModType(\"SNARED\"))",
						"IssuePointOrder(v, \"move\", 1500.0, 900.0) = true", "GetUnitCurrentOrder(v) = 851986",
						"call DoStopOrder(null)", "call RemoveAllGuardPositions(Player(0))",
						"call RemoveAllGuardPositions(null)", "IsPointBlighted(600.0, 600.0) = false",
						"call SetBlightPoint(Player(0), 600.0, 600.0, true)", "---", "BlzGetUnitAbilityCooldownRemaining(u, 'ANms') = 0.000",
						"IsUnitMovementDisabled(u) = true", "IsPointBlighted(600.0, 600.0) = true",
						"AbilityId(\"AHbz\") = 0", "GetTerrainType(0.0, 0.0) == GetTerrainType(0.0, 0.0) = true"));
	}

	@Test
	void missilesOfAScript() throws IOException {
		new ScriptAnswers("unit u, unit v, projectile p, projectile stopped, location from, location to, localstore s, integer hits, integer launched")
				.function("Launch", "set launched = launched + 1").function("Hit", "set hits = hits + 1").giving("unit: GetProjectileSource", "projectile: CreateLocationTargetedProjectile").notSaved()
				.assertAnswers(scene("set from = Location(900.0, 900.0)", "set to = Location(1000.0, 900.0)",
						"set s = CreateLocalStore()",
						"set p = CreateLocationTargetedProjectile(u, s, 1, u, from, to, 'AHtb', 900.0, false, function Launch, function Hit)",
						"set stopped = CreateLocationTargetedProjectile(u, s, 1, v, from, to, 'AHtb', 900.0, false, function Launch, function Hit)",
						"CreateLocationTargetedProjectile(u, s, 1, null, from, to, 'AHtb', 900.0, false, null, null) == null = true",
						"GetProjectileSource(p) == u = true", "GetProjectileSource(stopped) == v = true", "GetProjectileX(p) = 900.000",
						"GetProjectileY(p) = 900.000", "GetProjectileSource(null) == null = true", "GetProjectileX(null) = 0.000",
						"GetProjectileY(null) = 0.000", "IsProjectileReflected(p) = false", "call SetProjectileReflected(p, true)",
						"IsProjectileReflected(p) = true", "IsProjectileReflected(null) = false", "call SetProjectileDone(stopped, true)",
						"call SetProjectileDone(null, true)", "call SetProjectileTargetUnit(null, u)", "===", "launched == 2 = true",
						"hits == 1 = true", "GetProjectileX(p) == 900.0 = false"));
	}

	@Test
	void whatAHeroWears() throws IOException {
		new ScriptAnswers("unit h, unit u, item ring, item second").units("[Xh01]\n" + OldSaveWorld.FIGHTER
				+ "\nSTR=22\nAGI=13\nINT=17\nPrimary=AGI\nmanaN=100\nPropernames=First\nnameCount=1\nabilList=AInx\n")
				.giving("item: UnitUnequipItemFromSlot", "equipmentType: ConvertEquipmentType GetItemEquipmentType",
						"loadoutslot: ConvertLoadoutSlot", "itemTag: ConvertItemTag GetItemTag BlzGetItemTag")
				.assertAnswers("set h = CreateUnit(Player(0), 'Xh01', 900.0, 900.0, 0.0)",
						"set u = CreateUnit(Player(0), 'x001', 1200.0, 900.0, 0.0)", "UnitHasAnyItemEquiped(u) = false",
						"UnitHasItemEquipped(u, null) = false", "UnitCanEquipItemOfEquipmentType(u, ConvertEquipmentType(5)) = false",
						"UnitHasItemEquipmentOfType(u, ConvertEquipmentType(5)) = false",
						"UnitUnequipItemFromSlot(u, ConvertLoadoutSlot(4)) == null = true", "call UnitUnequipItem(u, null)",
						"set ring = CreateItem('xi01', 900.0, 900.0)", "---",
						"GetItemEquipmentType(ring) == ConvertEquipmentType(0) = true", "GetItemTag(ring) == ConvertItemTag(0) = true",
						"BlzGetItemTag(ring) == ConvertItemTag(0) = true", "GetItemTag(null) == ConvertItemTag(0) = true",
						"IsItemEquipped(ring) = false");
	}
}

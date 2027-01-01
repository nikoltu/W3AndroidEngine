package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** What the natives for abilities written in scripts answer: their stores, lists, sets, buttons, bonuses and timers. */
class AbilityScriptAnswersTest {
	private static final String[] SCENE = { "set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
			"set v = CreateUnit(Player(0), 'x001', 1200.0, 900.0, 0.0)", "call UnitAddAbility(u, 'ANms')",
			"set a = BlzGetUnitAbility(u, 'ANms')" };

	private static String[] scene(final String... lines) {
		final List<String> all = new ArrayList<>(java.util.Arrays.asList(SCENE));
		all.addAll(java.util.Arrays.asList(lines));
		return all.toArray(new String[0]);
	}

	@Test
	void aStoreOfNamedValues() throws IOException {
		final List<String> lines = new ArrayList<>();
		final List<String> later = new ArrayList<>();
		final String[][] kinds = { { "UnitHandle", "u", "null" }, { "DestructableHandle", "d", "null" },
				{ "TimerHandle", "t", "null" }, { "AbilityHandle", "a", "null" },
				{ "LocalStoreHandle", "inner", "null" } };
		lines.add("set s = CreateLocalStore()");
		lines.add("set inner = CreateLocalStore()");
		lines.add("set d = CreateDestructable('xt01', 600.0, 600.0, 0.0, 1.0, 0)");
		lines.add("set t = CreateTimer()");
		lines.add("set l = Location(1.0, 2.0)");
		later.add("---");
		for (final String[] kind : kinds) {
			lines.add("SetLocalStore" + kind[0] + "(s, \"" + kind[0] + "\", " + kind[1] + ") = false");
			lines.add("SetLocalStore" + kind[0] + "(null, \"k\", " + kind[1] + ") = false");
			later.add("GetLocalStore" + kind[0] + "(s, \"" + kind[0] + "\") == " + kind[1] + " = true");
			later.add("GetLocalStore" + kind[0] + "(s, \"none\") == null = true");
			later.add("GetLocalStore" + kind[0] + "(null, \"k\") == null = true");
		}
		lines.add("SetLocalStoreInteger(s, \"i\", 6) = false");
		lines.add("SetLocalStoreInteger(s, \"i\", 7) = true");
		lines.add("SetLocalStoreReal(s, \"r\", 1.5) = false");
		lines.add("SetLocalStoreBoolean(s, \"b\", true) = false");
		lines.add("SetLocalStoreString(s, \"s\", \"text\") = false");
		lines.add("SetLocalStoreInteger(s, \"gone\", 7) = false");
		lines.add("FlushChildLocalStore(s, \"gone\") = true");
		lines.add("FlushChildLocalStore(s, \"gone\") = false");
		lines.add("SetLocalStoreInteger(s, \"mine#4\", 7) = false");
		lines.add("SetLocalStoreInteger(s, \"mine#5\", 7) = false");
		lines.add("call LocalStoreCleanUpCastInstance(s, 4)");
		lines.add("SetLocalStoreInteger(inner, \"i\", 7) = false");
		lines.add("call FlushParentLocalStore(inner)");
		lines.add("SetLocalStoreLocationHandle(s, \"l\", l) = false");
		later.add("GetLocationX(GetLocalStoreLocationHandle(s, \"l\")) = 1.000");
		later.add("GetLocationY(GetLocalStoreLocationHandle(s, \"l\")) = 2.000");
		later.add("GetLocalStoreLocationHandle(s, \"none\") == null = true");
		later.add("GetLocalStoreInteger(s, \"i\") = 7");
		later.add("GetLocalStoreInteger(s, \"none\") = 0");
		later.add("GetLocalStoreInteger(null, \"i\") = 0");
		later.add("GetLocalStoreReal(s, \"r\") = 1.500");
		later.add("GetLocalStoreReal(s, \"none\") = 0.000");
		later.add("GetLocalStoreBoolean(s, \"b\") = true");
		later.add("GetLocalStoreBoolean(s, \"none\") = false");
		later.add("GetLocalStoreString(s, \"s\") = \"text\"");
		later.add("LocalStoreContainsKey(s, \"i\") = true");
		later.add("LocalStoreContainsKey(s, \"gone\") = false");
		later.add("LocalStoreContainsKey(null, \"i\") = false");
		later.add("LocalStoreContainsKey(s, \"mine#4\") = false");
		later.add("LocalStoreContainsKey(s, \"mine#5\") = true");
		later.add("LocalStoreContainsKey(inner, \"i\") = false");
		lines.addAll(later);
		new ScriptAnswers("localstore s, localstore inner, unit u, unit v, ability a, destructable d, timer t, location l")
				.giving("unit: GetLocalStoreUnitHandle", "destructable: GetLocalStoreDestructableHandle",
						"timer: GetLocalStoreTimerHandle", "location: GetLocalStoreLocationHandle",
						"ability: GetLocalStoreAbilityHandle", "localstore: GetLocalStoreLocalStoreHandle")
				.assertAnswers(scene(lines.toArray(new String[0])));
	}

	@Test
	void lists() throws IOException {
		new ScriptAnswers("handlelist h, stringlist s, handlelist none, stringlist noStrings, unit u, unit v, ability a, group g, group other")
				.giving("string: SubString", "ability: BlzGetUnitAbility", "handle: HandleListGet", "unit: GroupUnitAt").assertAnswers(scene("set h = CreateHandleList()",
						"set s = CreateStringList()", "call HandleListAdd(h, u)", "call HandleListAdd(h, v)",
						"call HandleListAdd(h, a)", "HandleListRemove(h, a) = true", "HandleListRemove(h, a) = false",
						
						"call HandleListAdd(none, u)", "HandleListRemove(none, u) = false",
						"call StringListAdd(s, \"one\")", "call StringListAdd(s, \"two\")", "call StringListAdd(s, \"three\")",
						"StringListRemove(s, SubString(\"a two\", 2, 5)) = true", "StringListRemove(s, \"four\") = false",
						"set g = CreateGroup()", "set other = CreateGroup()", "GroupAddUnit(g, u) = true", "GroupAddUnit(g, u) = false",
						"GroupAddUnit(g, v) = true", "GroupAddUnit(null, v) = false", "GroupAddUnit(g, null) = false",
						"GroupRemoveUnit(g, v) = true", "GroupRemoveUnit(g, v) = false", "GroupRemoveUnit(null, v) = false",
						"GroupAddUnit(g, v) = true", "GroupAddGroupFast(null, g) = 0", "GroupRemoveGroupFast(g, null) = 0",
						"BlzGroupAddGroupFast(other, g) = 2", "BlzGroupRemoveGroupFast(other, g) = 2",
						"GroupAddGroupFast(other, g) = 2", "GroupAddGroupFast(other, g) = 0", "GroupRemoveGroupFast(other, g) = 2",
						"call HandleListAdd(h, a)", "HandleListRemove(h, BlzGetUnitAbility(u, 'ANms')) = true",
						"---", "HandleListSize(h) = 2", "HandleListGet(h, 0) == u = true", "HandleListGet(h, 1) == v = true",
						"HandleListGet(h, 2) == null = true", "HandleListGet(h, -1) == null = true",
						"HandleListSize(none) = 0", "HandleListGet(none, 0) == null = true", "StringListSize(s) = 2",
						"StringListGet(s, 0) = \"one\"", "StringListGet(s, 1) = \"three\"", "StringListSize(noStrings) = 0",
						"GroupGetSize(g) = 2", "GroupGetSize(other) = 0", "GroupGetSize(null) = 0", "GroupUnitAt(g, 1) == v = true",
						"GroupUnitAt(g, 2) == null = true", "GroupUnitAt(g, -1) == null = true"));
	}

	@Test
	void setsOfTargetsAndTags() throws IOException {
		new ScriptAnswers("targettypes t, targettypes parsed, stringlist names, primarytags p, secondarytags s")
				.giving("primarytag: PrimaryTagsAny", "secondarytag: SecondaryTagsAny", "targettype: ParseTargetType")
				.assertAnswers("set t = CreateTargetTypes()", "TargetTypesAdd(t, ConvertTargetType(3)) = true",
						"TargetTypesAdd(t, ConvertTargetType(3)) = false", "TargetTypesAdd(t, ConvertTargetType(4)) = true",
						"TargetTypesRemove(t, ConvertTargetType(4)) = true", "TargetTypesRemove(t, ConvertTargetType(4)) = false",
						"TargetTypesAdd(null, ConvertTargetType(3)) = false", "set names = CreateStringList()",
						"call StringListAdd(names, \"ground\")", "call StringListAdd(names, \"air\")",
						"set parsed = ParseTargetTypes(names)", "set p = CreatePrimaryTags()", "set s = CreateSecondaryTags()",
						"PrimaryTagsAdd(p, ConvertPrimaryTag(2)) = true", "PrimaryTagsAdd(p, ConvertPrimaryTag(2)) = false",
						"PrimaryTagsAdd(p, ConvertPrimaryTag(3)) = true", "PrimaryTagsRemove(p, ConvertPrimaryTag(3)) = true",
						"SecondaryTagsAdd(s, ConvertSecondaryTag(5)) = true", "SecondaryTagsAdd(s, ConvertSecondaryTag(6)) = true",
						"SecondaryTagsRemove(s, ConvertSecondaryTag(6)) = true", "---", "TargetTypesContains(t, ConvertTargetType(3)) = true",
						"TargetTypesContains(t, ConvertTargetType(4)) = false", "TargetTypesContains(null, ConvertTargetType(3)) = false",
						"TargetTypesContains(parsed, ParseTargetType(\"ground\")) = true",
						"TargetTypesContains(parsed, ParseTargetType(\"air\")) = true",
						"TargetTypesContains(parsed, ParseTargetType(\"tree\")) = false", "ParseTargetType(\"nothing\") == null = true",
						"PrimaryTagsSize(p) = 1", "PrimaryTagsSize(null) = 0", "PrimaryTagsContains(p, ConvertPrimaryTag(2)) = true",
						"PrimaryTagsContains(p, ConvertPrimaryTag(3)) = false", "PrimaryTagsAny(p) == ConvertPrimaryTag(2) = true",
						"PrimaryTagsAny(null) == null = true", "SecondaryTagsSize(s) = 1",
						"SecondaryTagsContains(s, ConvertSecondaryTag(5)) = true",
						"SecondaryTagsContains(s, ConvertSecondaryTag(6)) = false", "SecondaryTagsAny(s) == ConvertSecondaryTag(5) = true",
						"SecondaryTagsAny(null) == null = true", "ConvertPrimaryTag(-1) == null = false",
						"ConvertPrimaryTag(9999) == null = false", "ConvertTargetType(9999) == null = false");
		new ScriptAnswers("primarytags p, secondarytags s").assertAnswers("set p = CreatePrimaryTags()",
				"set s = CreateSecondaryTags()", "call PopulateTags(p, s, \"attack slam gold\")",
				"call PopulateTags(null, s, \"stand\")", "---", "PrimaryTagsSize(p) = 1", "SecondaryTagsSize(s) = 2");
	}

	@Test
	void anOrderButton() throws IOException {
		final List<String> lines = new ArrayList<>();
		final List<String> later = new ArrayList<>();
		lines.add("set b = CreateOrderButton(ConvertOrderButtonType(1), 851971)");
		later.add("---");
		later.add("GetOrderButtonOrderId(b) = 851971");
		later.add("GetOrderButtonOrderId(null) = 0");
		int number = 1;
		for (final String kind : new String[] { "AutoCastOrderId", "UnAutoCastOrderId", "ButtonPositionX", "ButtonPositionY",
				"Charges", "ContainerMenuOrderId", "FoodCost", "GoldCost", "LumberCost", "ManaCost", "PreviewBuildUnitId" }) {
			lines.add("call SetOrderButton" + kind + "(b, " + number + ")");
			lines.add("call SetOrderButton" + kind + "(null, " + number + ")");
			later.add("GetOrderButton" + kind + "(b) = " + number++);
			later.add("GetOrderButton" + kind + "(null) = 0");
		}
		lines.add("call SetOrderButtonAOE(b, 150.0)");
		later.add("GetOrderButtonAOE(b) = 150.000");
		later.add("GetOrderButtonAOE(null) = 0.000");
		lines.add("call SetOrderButtonUberTip(b, \"words\")");
		later.add("GetOrderButtonUberTip(b) = \"words\"");
		for (final String kind : new String[] { "AutoCastActive", "Disabled", "Hidden" }) {
			lines.add("IsOrderButton" + kind + "(b) = false");
			lines.add("call SetOrderButton" + kind + "(b, true)");
			lines.add("call SetOrderButton" + kind + "(null, true)");
			later.add("IsOrderButton" + kind + "(b) = true");
			later.add("IsOrderButton" + kind + "(null) = false");
		}
		lines.addAll(later);
		new ScriptAnswers("orderbutton b").assertAnswers(lines.toArray(new String[0]));
	}

	@Test
	void bonusesOfAUnit() throws IOException {
		new ScriptAnswers("unit u, unit v, ability a, nonstackingstatbonus small, nonstackingstatbonus big, nonstackingstatbonus none, statemod m")
				.giving("nonstackingstatbonustype: GetNonStackingStatBonusType String2NonStackingStatBonusType",
						"statemodtype: String2StateModType")
				.assertAnswers(scene("GetUnitDefense(u) = 2.000", "call UnitAddDefenseBonus(u, 3.0)", "GetUnitDefense(u) = 5.000",
						"call UnitAddDefenseBonus(null, 3.0)",
						"set small = CreateNonStackingStatBonus(String2NonStackingStatBonusType(\"DEF\"), \"key\", 1.0)",
						"set big = CreateNonStackingStatBonus(String2NonStackingStatBonusType(\"DEF\"), \"key\", 4.0)",
						"call AddUnitNonStackingStatBonus(u, small)", "call AddUnitNonStackingStatBonus(u, big)",
						"GetUnitDefense(u) = 9.000", "call RemoveUnitNonStackingStatBonus(u, big)", "GetUnitDefense(u) = 6.000",
						"call UpdateNonStackingStatBonus(small, 2.0)",
						"call RecomputeStatBonusesOnUnit(u, GetNonStackingStatBonusType(small))",
						"CreateNonStackingStatBonus(null, \"key\", 1.0) == null = true",
						"set m = CreateStateMod(String2StateModType(\"SNARED\"), 1)", "call AddUnitStateMod(u, m)",
						"call RecomputeStateModsOnUnit(u, String2StateModType(\"SNARED\"))", "call AddUnitStateMod(null, m)", "call AddUnitStateMod(v, m)", "call RemoveUnitStateMod(v, m)", "---",
						"GetUnitDefense(u) = 7.000", "GetUnitDefense(v) = 2.000", "GetUnitDefense(null) = 0.000",
						"GetNonStackingStatBonusType(small) == String2NonStackingStatBonusType(\"DEF\") = true",
						"GetNonStackingStatBonusType(none) == null = true", "IsUnitMovementDisabled(u) = true",
						"IsUnitMovementDisabled(v) = false", "IsUnitMovementDisabled(null) = false"));
	}

	@Test
	void timersAndThreads() throws IOException {
		new ScriptAnswers("abtimer t, abtimer quick, unit u, unit v, ability a, localstore s, integer rings, integer threads, abtimeofdayevent day")
				.function("Ring", "set rings = rings + GetTriggerCastId()").function("Thread", "set threads = threads + GetTriggerCastId()")
				.giving("integer: GetTriggerCastId").notSaved()
				.assertAnswers(scene("set s = CreateLocalStore()", "set t = CreateABTimer(u, s, 3, function Ring)",
						"call ABTimerSetTimeoutTime(t, 0.05)", "call ABTimerSetRepeats(t, true)", "call ABTimerStart(t)",
						"call ABTimerStart(null)", "call StartAbilityBuilderThread(function Thread, u, s, 5)", "set quick = CreateABTimer(u, s, 3, function Ring)", "===", "threads == 5 = true",
						"rings == 39 = true"));
	}

	/** What does not exist gives back nothing of the declared type, which the script can go on with. */
	@Test
	void nothingIsGivenBackAsNothing() throws IOException {
		new ScriptAnswers("unit none, ability noAbility, unit u, unit v, ability a, behavior b, location l")
				.giving("behavior: GetUnitMoveFollowBehavior GetUnitMovePointBehavior GetUnitAttackMovePointBehavior "
						+ "GetUnitAttackWidgetBehavior GetUnitAttackGroundBehavior GetUnitMovePointBehaviorLoc "
						+ "GetUnitAttackMovePointBehaviorLoc GetUnitAttackGroundBehaviorLoc UnitPollNextOrderBehavior")
				.assertAnswers(scene("AbilityActivate(u, noAbility) = false", "AbilityDeactivate(u, noAbility) = false",
						"set l = Location(900.0, 900.0)", "set b = GetUnitMoveFollowBehavior(none, 0, u)", "b == null = true",
						"GetUnitMovePointBehavior(none, 0, 1.0, 1.0) == null = true",
						"GetUnitMovePointBehaviorLoc(none, 0, l) == null = true",
						"GetUnitAttackMovePointBehavior(none, 1.0, 1.0) == null = true",
						"GetUnitAttackMovePointBehaviorLoc(none, l) == null = true",
						"GetUnitAttackWidgetBehavior(none, 0, 0, u) == null = true",
						"GetUnitAttackGroundBehavior(none, 0, 0, 1.0, 1.0) == null = true",
						"GetUnitAttackGroundBehaviorLoc(none, 0, 0, l) == null = true",
						"UnitPollNextOrderBehavior(none) == null = true", "GetUnitMoveFollowBehavior(u, 0, v) == null = false",
						"GetUnitMovePointBehavior(u, 0, 1.0, 1.0) == null = false",
						"GetUnitAttackWidgetBehavior(u, 0, 0, v) == null = false",
						"GetUnitAttackWidgetBehavior(u, 0, 9, v) == null = true"));
	}

	/** An ability a script puts together: its actions, its store and its state. */
	@Test
	void anAbilityOfAScript() throws IOException {
		final List<String> lines = new ArrayList<>(java.util.Arrays.asList("set conf = CreateAbilityBuilderConfiguration()",
				"call SetABConfCastId(conf, \"channel\")", "call SetABConfUncastId(conf, \"unchannel\")",
				"call SetABConfType(conf, ConvertABConfType(5))", "call AddABConfAddAbilityAction(conf, function Added)",
				"call AddABConfRemoveAbilityAction(conf, function Removed)", "call AddABConfActivateAction(conf, function On)",
				"call AddABConfDeactivateAction(conf, function Off)", "call AddABConfActivateAction(null, function On)",
				"call SetABConfToggleable(conf, Condition(function Always))", "call RegisterABConf('AB01', conf)", "call RegisterABConf('AB01', null)", "call UnitAddAbility(u, 'AB02')",
				"call UnitAddAbility(v, 'AB02')", "call UnitRemoveAbility(v, 'AB02')", "added == 2 = true",
				"removed == 1 = true", "set made = BlzGetUnitAbility(u, 'AB02')", "IsToggleAbilityActive(made) = false",
				"AbilityActivate(u, made) = true", "IsToggleAbilityActive(made) = true", "AbilityDeactivate(u, made) = true",
				"IsToggleAbilityActive(made) = false", "AbilityActivate(u, made) = true", "AbilityActivate(null, made) = false",
				"HasAbilityUserData(made, \"i\") = false", "set d = CreateDestructable('xt01', 600.0, 600.0, 0.0, 1.0, 0)"));
		final List<String> later = new ArrayList<>(java.util.Arrays.asList("---", "activated == 2 = true", "deactivated == 1 = true",
				"IsToggleAbilityActive(made) = true", "IsToggleAbilityActive(null) = false"));
		final String[][] kinds = { { "Integer", "6", "0" }, { "Boolean", "true", "false" }, { "String", "\"text\"", "\"\"" },
				{ "UnitHandle", "v", "null" }, { "DestructableHandle", "d", "null" }, { "AbilityHandle", "a", "null" } };
		for (final String[] kind : kinds) {
			final boolean handle = kind[2].equals("null");
			lines.add("SetAbilityUserData" + kind[0] + "(made, \"" + kind[0] + "\", " + kind[1] + ") = false");
			lines.add("SetAbilityUserData" + kind[0] + "(null, \"k\", " + kind[1] + ") = false");
			lines.add("SetAbilityUserData" + kind[0] + "(a, \"k\", " + kind[1] + ") = false");
			final String get = "GetAbilityUserData" + kind[0];
			later.add(get + "(made, \"" + kind[0] + "\")" + (handle ? " == " + kind[1] + " = true" : " = " + kind[1]));
			later.add(get + "(made, \"none\")" + (handle ? " == null = true" : " = " + kind[2]));
			later.add(get + "(null, \"k\")" + (handle ? " == null = true" : " = " + kind[2]));
		}
		lines.add("SetAbilityUserDataInteger(made, \"gone\", 1) = false");
		lines.add("FlushChildAbilityUserData(made, \"gone\") = true");
		lines.add("FlushChildAbilityUserData(null, \"gone\") = false");
		later.add("HasAbilityUserData(made, \"gone\") = false");
		later.add("HasAbilityUserData(made, \"Integer\") = true");
		later.add("HasAbilityUserData(a, \"Integer\") = false");
		later.add("GetLocalStoreInteger(GetAbilityLocalStore(made), \"Integer\") = 6");
		later.add("GetAbilityLocalStore(a) == null = true");
		lines.addAll(later);
		new ScriptAnswers("unit u, unit v, ability a, ability made, abilitybuilderconfiguration conf, destructable d, integer added, "
				+ "integer removed, integer activated, integer deactivated").condition("Always").function("Added", "set added = added + 1")
						.function("Removed", "set removed = removed + 1").function("On", "set activated = activated + 1")
						.function("Off", "set deactivated = deactivated + 1").abilities("[AB02]\ncode=AB01\nlevels=1\n")
						.giving("boolexpr: Condition", "ability: GetAbilityUserDataAbilityHandle", "unit: GetAbilityUserDataUnitHandle",
								"destructable: GetAbilityUserDataDestructableHandle", "localstore: GetAbilityLocalStore")
						.assertAnswers(scene(lines.toArray(new String[0])));
	}
}

package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** What the natives of the picture, the sound and the interface answer after a script set something with them. */
class PictureAnswersTest {
	@Test
	void switches() throws IOException {
		new ScriptAnswers("").notSaved().assertAnswers("BlzIsSelectionEnabled() = true", "BlzIsSelectionCircleEnabled() = true",
				"BlzIsTargetIndicatorEnabled() = true", "call BlzEnableSelections(false, true)",
				"call BlzEnableTargetIndicator(false)", "call BlzSetCameraAllowsHotkeyTargetLock(false)",
				"call BlzSetMinShadowCastingPointLightCount(3)", "---", "BlzIsSelectionEnabled() = false",
				"BlzIsSelectionCircleEnabled() = true", "BlzIsTargetIndicatorEnabled() = false",
				"BlzGetCameraAllowsHotkeyTargetLock() = false", "BlzGetMinShadowCastingPointLightCount() = 3");
	}

	@Test
	void lightningAndEffects() throws IOException {
		new ScriptAnswers("lightning l, effect e, effect none, location p").assertAnswers(
				"set l = AddLightningEx(\"CLPB\", true, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0)",
				"SetLightningColor(l, 0.25, 0.5, 0.75, 0.125) = true", "set p = Location(700.0, 800.0)",
				"set e = AddSpecialEffect(\"own.mdl\", 100.0, 200.0)", "call BlzSetSpecialEffectScale(e, 2.0)",
				"call BlzSetSpecialEffectPositionLoc(e, p)", "call BlzSetSpecialEffectPositionLoc(none, p)",
				"call BlzSetSpecialEffectPositionLoc(e, null)", "call BlzSetSpecialEffectAlpha(e, 10)",
				"call BlzSetSpecialEffectColor(e, 1, 2, 3)", "call BlzSetSpecialEffectColorByPlayer(e, Player(1))",
				"call BlzSetSpecialEffectOrientation(e, 1.0, 2.0, 3.0)", "call BlzSetSpecialEffectYaw(e, 1.0)",
				"call BlzSetSpecialEffectPitch(e, 1.0)", "call BlzSetSpecialEffectRoll(e, 1.0)",
				"call BlzSetSpecialEffectTime(e, 1.0)", "call BlzSetSpecialEffectTimeScale(e, 1.0)", "---",
				"GetLightningColorR(l) = 0.247", "GetLightningColorG(l) = 0.498", "GetLightningColorB(l) = 0.749",
				"GetLightningColorA(l) = 0.122", "GetLightningColorG(null) = 0.000", "BlzGetSpecialEffectScale(e) = 2.000",
				"BlzGetSpecialEffectScale(none) = 0.000", "BlzGetLocalSpecialEffectX(e) = 700.000",
				"BlzGetLocalSpecialEffectY(e) = 800.000");
	}

	@Test
	void cameraSetups() throws IOException {
		new ScriptAnswers("camerasetup c, location p").giving("location: CameraSetupGetDestPositionLoc").assertAnswers(
				"set c = CreateCameraSetup()", "call CameraSetupSetDestPosition(c, 700.0, 800.0, 0.0)",
				"call CameraSetupSetField(c, ConvertCameraField(0), 1650.0, 0.0)", "call BlzCameraSetupSetLabel(c, \"name\")",
				"call BlzCameraSetupSetCameraType(c, 1)", "---", "CameraSetupGetDestPositionX(c) = 700.000",
				"CameraSetupGetDestPositionY(c) = 800.000", "CameraSetupGetDestPositionY(null) = 0.000",
				"GetLocationY(CameraSetupGetDestPositionLoc(c)) = 800.000", "CameraSetupGetField(c, ConvertCameraField(0)) = 1650.000",
				"BlzCameraSetupGetLabel(c) = \"name\"", "BlzCameraSetupGetCameraType(c) = 1", "BlzCameraSetupGetCameraType(null) = 0");
	}

	@Test
	void sounds() throws IOException {
		new ScriptAnswers("sound s, sound none").giving("sound: NewSound").assertAnswers(
				"set s = NewSound()", "SetDialogueSpeakerNameKey(s, \"who\") = true",
				"SetDialogueTextKey(s, \"what\") = true", "SetDialogueTextKey(none, \"what\") = false",
				"SetSoundFacialAnimationLabel(s, \"a\") = true", "SetSoundFacialAnimationGroupLabel(s, \"a\") = true",
				"SetSoundFacialAnimationSetFilepath(s, \"a\") = true", "SetSoundFacialAnimationLabel(none, \"a\") = false",
				"---", "GetDialogueSpeakerNameKey(s) = \"who\"", "GetDialogueTextKey(s) = \"what\"",
				"GetDialogueTextKey(none) = \"\"", "GetSoundIsLoading(s) = false", "GetSoundIsLoading(none) = false",
				"GetSoundDuration(s) = 1500", "GetSoundDuration(none) = 0");
	}

	@Test
	void doodads() throws IOException {
		new ScriptAnswers("").assertAnswers("---", "BlzGetNumDoodads() = 1", "BlzGetDoodadId(0) == 'LTlt' = true", "BlzGetDoodadId(1) = 0", "BlzGetDoodadX(-1) = 0.000",
				"BlzGetDoodadY(0) = 400.000", "BlzGetDoodadY(1) = 0.000", "BlzGetDoodadZ(0) = 50.000", "BlzGetDoodadZ(1) = 0.000", "BlzGetDoodadYaw(0) = 2.000", "BlzGetDoodadYaw(1) = 0.000", "BlzGetDoodadPitch(0) = 0.000", "BlzGetDoodadPitch(1) = 0.000",
				"BlzGetDoodadRoll(0) = 0.000", "BlzGetDoodadRoll(1) = 0.000", "BlzGetDoodadScaleX(0) = 1.500", "BlzGetDoodadScaleX(1) = 0.000", "BlzGetDoodadScaleY(0) = 2.000", "BlzGetDoodadScaleY(1) = 0.000",
				"BlzGetDoodadScaleZ(0) = 2.500", "BlzGetDoodadScaleZ(1) = 0.000", "BlzGetDoodadVariation(0) = 3", "BlzGetDoodadVariation(1) = 0", "BlzGetDoodadX(0) = 300.000", "BlzGetDoodadIsUsingModelAxes(0) = false");
	}

	@Test
	void glowAndTriggers() throws IOException {
		new ScriptAnswers("unit u, trigger t, trigger none").function("Sleeper", "call TriggerSleepAction(100.0)").giving("triggeraction: TriggerAddAction")
				.assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)", "HeroGlowIsAllowedOnUnit(u) = true",
						"call DisallowHeroGlowOnUnit(u)", "call DisallowHeroGlowOnUnit(null)", "set t = CreateTrigger()",
						"call TriggerAddAction(t, function Sleeper)", "BlzTriggerIsRunning(t) = false", "call TriggerExecute(t)", "---",
						"HeroGlowIsAllowedOnUnit(u) = false", "HeroGlowIsAllowedOnUnit(null) = false", "BlzTriggerIsRunning(t) = true",
						"BlzTriggerIsRunning(none) = false");
		new ScriptAnswers("trigger t").function("Sleeper", "call TriggerSleepAction(100.0)").giving("triggeraction: TriggerAddAction")
				.assertAnswers("set t = CreateTrigger()", "call TriggerAddAction(t, function Sleeper)", "call TriggerExecute(t)",
						"call BlzTriggerInterrupt(t)", "call BlzTriggerInterrupt(null)", "---", "BlzTriggerIsRunning(t) = false");
	}

	@Test
	void equipment() throws IOException {
		new ScriptAnswers("unit u, item i, item none").items("[xi02]\nHP=75\nclass=Permanent\nequipmentType=1\n")
				.giving("item: UnitItemInEquipmentSlot BlzUnitItemInEquipmentSlot").assertAnswers(
						"set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)", "call UnitAddAbility(u, 'AInv')",
						"set i = CreateItem('xi01', 900.0, 900.0)", "UnitEquipItem(u, none) = false", "UnitEquipItem(null, i) = false",
						"---", "UnitHasItemEquipped(u, i) = false", "UnitHasItemEquipped(null, i) = false",
						"UnitHasAnyItemEquiped(u) = false", "UnitHasAnyItemEquiped(null) = false", "IsItemEquipped(i) = false",
						"IsItemEquipped(none) = false", "BlzUnitHasItemBagged(u, i) = false", "BlzUnitHasItemBagged(null, none) = false");
	}
}

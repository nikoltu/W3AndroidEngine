package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** What the natives of the shops, the start places, the campaign and the terrain answer and do. */
class FieldAndStockAnswersTest {
	private static final String ARCHER = OldSaveWorld.FIGHTER + "\nrangeN1=500\nweapTp1=missile\nMissilespeed=900\n";

	@Test
	void whatAShopSells() throws IOException {
		new ScriptAnswers("unit shop, unit other").units("[x0b1]\nHP=900\nisbldg=1\nrace=human\npathTex=own4\nabilList=Asid,Asud\n").assertAnswers(
				"set shop = CreateUnit(Player(0), 'x0b1', 1700.0, 1700.0, 0.0)", "call SetItemTypeSlots(shop, 3)",
				"call SetUnitTypeSlots(shop, 2)", "call SetItemTypeSlots(null, 3)", "call SetUnitTypeSlots(null, 3)",
				"call AddItemToStock(shop, 'xi01', 1, 1)", "call RemoveItemFromStock(shop, 'xi01')",
				"call AddUnitToStock(shop, 'x001', 1, 1)", "call RemoveUnitFromStock(shop, 'x001')",
				"call RemoveUnitFromStock(shop, 'zzzz')", "call RemoveUnitFromStock(null, 'x001')",
				"call RemoveItemFromAllStock('xi01')", "call RemoveUnitFromAllStock('x001')", "---",
				"BlzUnitIsAlive(shop) = true");
	}

	@Test
	void theSameNumbersAfterTheSameSeed() throws IOException {
		new ScriptAnswers("integer first, integer second, real part").assertAnswers("call SetRandomSeed(77)",
				"set first = GetRandomInt(0, 1000000)", "set part = GetRandomReal(0.0, 1.0)", "call SetRandomSeed(77)",
				"set second = GetRandomInt(0, 1000000)", "---", "first == second = true", "GetRandomInt(5, 5) = 5");
	}

	@Test
	void terrain() throws IOException {
		new ScriptAnswers("").giving("integer: GetTerrainCliffLevel", "boolean: BlzIsTerrainPathableEx IsTerrainPathable").assertAnswers("call SetTerrainType(900.0, 900.0, 'Ldrt', 2, 1, 0)", "---",
				"GetTerrainCliffLevel(900.0, 900.0) == GetTerrainCliffLevel(1000.0, 900.0) = true",
				"BlzIsTerrainPathableEx(900.0, 900.0, ConvertPathingType(1)) == IsTerrainPathable(900.0, 900.0, ConvertPathingType(1)) = true");
	}

	@Test
	void fields() throws IOException {
		new ScriptAnswers("unit u, unit none, item i, item noItem").units("[x0b2]\n" + ARCHER)
				.assertAnswers("set u = CreateUnit(Player(0), 'x0b2', 900.0, 900.0, 0.0)",
						"set i = CreateItem('xi01', 900.0, 900.0)",
						"BlzSetItemRealField(i, ConvertItemRealField('isca'), 2.0) = true",
						"BlzSetItemRealField(noItem, ConvertItemRealField('isca'), 2.0) = false",
						"BlzSetUnitWeaponBooleanField(u, ConvertUnitWeaponBooleanField('uaen'), 0, false) = true",
						"BlzSetUnitWeaponBooleanField(none, ConvertUnitWeaponBooleanField('uaen'), 0, false) = false",
						"BlzSetUnitWeaponStringField(u, ConvertUnitWeaponStringField('ua1m'), 0, \"own.mdl\") = true",
						"BlzSetUnitWeaponStringField(u, ConvertUnitWeaponStringField('ua1m'), 9, \"own.mdl\") = false", "---",
						"BlzGetItemRealField(i, ConvertItemRealField('isca')) = 2.000",
						"BlzGetItemRealField(noItem, ConvertItemRealField('isca')) = 0.000",
						"BlzGetUnitWeaponBooleanField(u, ConvertUnitWeaponBooleanField('uaen'), 0) = false",
						"BlzGetUnitWeaponBooleanField(none, ConvertUnitWeaponBooleanField('uaen'), 0) = false",
						"BlzGetUnitWeaponStringField(u, ConvertUnitWeaponStringField('ua1m'), 0) = \"own.mdl\"",
						"BlzGetUnitWeaponStringField(u, ConvertUnitWeaponStringField('ua1m'), 9) = \"\"");
	}

	private static final String MOVE_TYPE = "ConvertUnitIntegerField('umvt')";
	private static final String TARGETS = "ConvertUnitWeaponIntegerField('ua1g')";

	@Test
	void theWayAUnitMoves() throws IOException {
		new ScriptAnswers("unit walker, unit flyer, unit odd, unit none").units("[x0f1]\n"
				+ OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly") + "\n").assertAnswers(
						"set walker = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
						"set odd = CreateUnit(Player(0), 'x001', 1100.0, 900.0, 0.0)",
						"set flyer = CreateUnit(Player(0), 'x0f1', 1300.0, 900.0, 0.0)",
						"BlzGetUnitIntegerField(walker, " + MOVE_TYPE + ") = 1",
						"BlzGetUnitIntegerField(flyer, " + MOVE_TYPE + ") = 2",
						"BlzSetUnitIntegerField(walker, " + MOVE_TYPE + ", 2) = true",
						"BlzSetUnitIntegerField(odd, " + MOVE_TYPE + ", 3) = true",
						"BlzSetUnitIntegerField(none, " + MOVE_TYPE + ", 2) = false", "---",
						"BlzGetUnitIntegerField(walker, " + MOVE_TYPE + ") = 2",
						"BlzGetUnitIntegerField(odd, " + MOVE_TYPE + ") = 3",
						"BlzGetUnitIntegerField(none, " + MOVE_TYPE + ") = 0");
	}

	private static final String GROUND_WEAPON = "[x0b2]\n"
			+ ARCHER.replace("targs1=ground,structure,item", "targs1=ground,structure,debris,item,ward,enemies")
			+ "acquire=0\n";

	@Test
	void theTargetsOfAWeapon() throws IOException {
		new ScriptAnswers("unit u, unit same, unit none").units(GROUND_WEAPON).assertAnswers(
				"set u = CreateUnit(Player(0), 'x0b2', 900.0, 900.0, 0.0)",
				"set same = CreateUnit(Player(0), 'x0b2', 900.0, 1100.0, 0.0)",
				"BlzGetUnitWeaponIntegerField(u, " + TARGETS + ", 0) = 314",
				"BlzSetUnitWeaponIntegerField(u, " + TARGETS + ", 0, 4) = true",
				"BlzSetUnitWeaponIntegerField(u, " + TARGETS + ", 5, 4) = false",
				"BlzSetUnitWeaponIntegerField(none, " + TARGETS + ", 0, 4) = false", "---",
				"BlzGetUnitWeaponIntegerField(u, " + TARGETS + ", 0) = 4",
				"BlzGetUnitWeaponIntegerField(u, " + TARGETS + ", 5) = 0",
				"BlzGetUnitWeaponIntegerField(same, " + TARGETS + ", 0) = 314");
	}

	private static final String ENABLED = "ConvertUnitWeaponBooleanField('uaen')";

	/** A weapon a script switched off hits nobody, stays off beside an effect on the unit, and hits again once it is on. */
	@Test
	void aWeaponIsSwitchedOffAndOn() throws IOException {
		new ScriptAnswers("unit u, unit foe").giving("real: GetUnitState").units("[x0b2]\n" + ARCHER)
				.assertAnswers("set u = CreateUnit(Player(0), 'x0b2', 900.0, 900.0, 0.0)",
						"set foe = CreateUnit(Player(1), 'x001', 1000.0, 900.0, 0.0)",
						"BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 0) = true",
						"BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 1) = false",
						"BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 5) = false",
						"BlzSetUnitWeaponBooleanField(u, " + ENABLED + ", 5, true) = false",
						"BlzSetUnitWeaponBooleanField(u, " + ENABLED + ", 0, false) = true",
						"BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 0) = false", "call PauseUnit(u, true)",
						"call PauseUnit(u, false)", "BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 0) = false",
						"call IssueTargetOrder(u, \"attack\", foe)", "---",
						"BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 0) = false",
						"GetUnitState(foe, ConvertUnitState(0)) = 600.000");
	}

	@Test
	void aWeaponSwitchedOnAgainHits() throws IOException {
		new ScriptAnswers("unit u, unit foe, boolean hit").units("[x0b2]\n" + ARCHER).assertAnswers(
				"set u = CreateUnit(Player(0), 'x0b2', 900.0, 900.0, 0.0)",
				"set foe = CreateUnit(Player(1), 'x001', 1000.0, 900.0, 180.0)",
				"BlzSetUnitWeaponBooleanField(u, " + ENABLED + ", 0, false) = true",
				"BlzSetUnitWeaponBooleanField(u, " + ENABLED + ", 0, true) = true",
				"IssueTargetOrder(u, \"attack\", foe) = true", "===",
				"BlzGetUnitWeaponBooleanField(u, " + ENABLED + ", 0) = true",
				"set hit = GetUnitState(foe, ConvertUnitState(0)) < 600.0", "hit == true = true");
	}
}

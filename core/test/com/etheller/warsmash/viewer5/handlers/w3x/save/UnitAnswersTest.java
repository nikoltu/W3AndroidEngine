package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** What the natives of units, items and players answer and do: for one in the game, a removed one and none. */
class UnitAnswersTest {
	private static final String HERO = "[Xh01]\nHP=300\nSTR=20\nAGI=15\nINT=18\nSTRplus=2\nAGIplus=1\nINTplus=2\n"
			+ "Primary=STR\nrace=orc\nspd=300\nturnRate=0.5\npropWin=45\nlevel=0\nmovetp=foot\ncollision=16\n"
			+ "defType=hero\nfused=5\npoints=400\n[x0b1]\nHP=900\nisbldg=1\nrace=human\nfmade=10\ndefType=fort\npathTex=own4\n";
	private static final String SCENE = "unit u, unit hero, unit gone, unit none, unit enemy, unit house, player p, location l";

	private static String[] with(final String... lines) {
		final String[] made = { "set p = Player(0)", "set u = CreateUnit(p, 'x001', 900.0, 900.0, 0.0)",
				"set hero = CreateUnit(p, 'Xh01', 1300.0, 900.0, 0.0)", "set enemy = CreateUnit(Player(1), 'x001', 900.0, 1500.0, 0.0)",
				"set house = CreateUnit(p, 'x0b1', 1700.0, 1700.0, 0.0)",
				"set gone = CreateUnit(p, 'x001', 1300.0, 1300.0, 0.0)", "call RemoveUnit(gone)" };
		final String[] all = new String[made.length + lines.length];
		System.arraycopy(made, 0, all, 0, made.length);
		System.arraycopy(lines, 0, all, made.length, lines.length);
		return all;
	}

	private static ScriptAnswers scene() {
		return new ScriptAnswers(SCENE).units(HERO).giving("race: GetUnitRace", "unittype: ConvertUnitType",
				"playercolor: GetPlayerColor", "player: GetOwningPlayer", "integer: BlzGetUnitSkin");
	}

	@Test
	void whatAUnitIs() throws IOException {
		scene().assertAnswers(with("---", "GetUnitLevel(u) = 2", "GetUnitLevel(hero) = 1", "GetUnitLevel(none) = 0",
				"GetUnitRace(u) == ConvertRace(1) = true", "GetUnitRace(hero) == ConvertRace(2) = true",
				"GetUnitRace(house) == ConvertRace(1) = true", "IsUnitRace(u, ConvertRace(1)) = true",
				"IsUnitRace(u, ConvertRace(2)) = false", "IsUnitRace(none, ConvertRace(1)) = false",
				"IsUnitType(hero, ConvertUnitType(0)) = true", "IsUnitType(u, ConvertUnitType(0)) = false",
				"IsUnitType(house, ConvertUnitType(2)) = true", "IsUnitIdType('Xh01', ConvertUnitType(0)) = true",
				"IsUnitIdType('x001', ConvertUnitType(0)) = false", "IsUnitIdType('zzzz', ConvertUnitType(0)) = false",
				"IsHeroUnitId('Xh01') = true", "IsHeroUnitId('x001') = false", "GetUnitDefaultMoveSpeed(u) = 270.000",
				"GetUnitDefaultMoveSpeed(none) = 0.000", "GetUnitDefaultTurnSpeed(u) = 0.600",
				"GetUnitDefaultFlyHeight(u) = 0.000", "GetUnitDefaultPropWindow(u) = 60.000", "GetUnitFoodUsed(u) = 2",
				"GetUnitFoodMade(house) = 10", "GetUnitFoodMade(u) = 0", "GetFoodUsed('x001') = 2",
				"GetFoodMade('x0b1') = 10", "GetFoodUsed('zzzz') = 0", "GetUnitPointValueByType('Xh01') = 400",
				"GetUnitPointValueByType('zzzz') = 0", "GetUnitPointValue(hero) = 400",
				"BlzGetUnitCollisionSize(u) = 16.000", "BlzGetUnitCollisionSize(none) = 0.000", "GetWidgetY(u) = 900.000",
				"GetWidgetY(null) = 0.000", "IsUnit(u, u) = true", "IsUnit(u, hero) = false", "IsUnit(none, none) = true",
				"IsUnitIllusion(u) = false", "IsUnitIllusion(none) = false", "GetUnitTypeId(gone) = 0", "GetUnitLevel(gone) = 0",
				"IsUnitOwnedByPlayer(u, p) = true", "IsUnitOwnedByPlayer(u, Player(1)) = false",
				"IsUnitOwnedByPlayer(none, p) = false", "IsUnitAlly(u, p) = true", "IsUnitEnemy(enemy, p) = true",
				"IsUnitAlly(enemy, p) = false", "IsUnitAlly(none, p) = false", "IsUnitInTransport(u, hero) = false",
				"IsUnitLoaded(u) = false", "IsUnitHidden(u) = false", "BlzGetHeroPrimaryStat(hero) = 1",
				"BlzGetHeroPrimaryStatById('Xh01') = 1", "BlzGetHeroStat(hero, 1, false) = 20",
				"BlzGetUnitSkin(u) == 'x001' = true", "BlzUnitIsAlive(u) = true", "BlzUnitIsAlive(none) = false",
				"BlzUnitIsAlive(gone) = false", "WidgetAlive(u) = true"));
	}

	@Test
	void distances() throws IOException {
		scene().assertAnswers(with("set l = Location(900.0, 1000.0)", "---", "IsUnitInRange(u, hero, 400.0) = true",
				"IsUnitInRange(u, hero, 300.0) = false", "IsUnitInRange(u, none, 400.0) = false",
				"IsUnitInRange(none, u, 400.0) = false", "IsUnitInRange(u, gone, 9000.0) = false",
				"IsUnitInRangeXY(u, 900.0, 1000.0, 100.0) = true", "IsUnitInRangeXY(u, 900.0, 1200.0, 100.0) = false",
				"IsUnitInRangeLoc(u, l, 100.0) = true", "IsUnitInRangeLoc(u, null, 100.0) = false"));
	}

	@Test
	void whatAUnitIsSetTo() throws IOException {
		scene().assertAnswers(with("IsUnitType(u, ConvertUnitType(4)) = true", "UnitAddType(u, ConvertUnitType(19)) = true",
				"UnitAddType(none, ConvertUnitType(19)) = false", "UnitCanSleep(u) = false", "UnitCanSleep(none) = false",
				"call UnitAddSleep(u, true)", "UnitCanSleep(u) = true", "call UnitAddSleepPerm(u, true)",
				"UnitCanSleepPerm(u) = false", "UnitIsSleeping(u) = false", "UnitIgnoreAlarm(u, true) = false",
				"call ShowUnit(enemy, false)", "call SetUnitExploded(enemy, true)", "call SetUnitInvulnerable(hero, true)",
				"call SetUnitRescueRange(u, 100.0)", "call BlzSetHeroStatEx(hero, 1, 33, true)",
				"call SetUnitPropWindow(u, 0.5)", "---", "IsUnitType(u, ConvertUnitType(19)) = true",
				"UnitIgnoreAlarmToggled(u) = false", "UnitIgnoreAlarmToggled(hero) = false",
				"UnitIgnoreAlarmToggled(none) = false", "IsUnitHidden(enemy) = true", "BlzIsUnitInvulnerable(hero) = true",
				"BlzIsUnitInvulnerable(u) = false", "BlzIsUnitInvulnerable(none) = false", "UnitCanSleepPerm(u) = false",
				"UnitCanSleepPerm(none) = false", "BlzGetHeroStat(hero, 1, false) = 33", "GetUnitPropWindow(u) = 0.500",
				"GetUnitDefaultPropWindow(u) = 60.000", "UnitIsSleeping(none) = false", "GetHeroStr(hero, false) = 33",
				"BlzIsUnitSelectable(u) = true", "BlzIsUnitSelectable(none) = false"));
		scene().assertAnswers(with("UnitAddType(u, ConvertUnitType(19)) = true", "UnitRemoveType(u, ConvertUnitType(19)) = true",
				"UnitRemoveType(none, ConvertUnitType(19)) = false", "call SetUnitOwner(enemy, p, true)",
				"call SetPlayerUnitsOwner(Player(1), 0)", "call UnitWakeUp(u)", "call UnitWakeUp(none)", "---",
				"IsUnitType(u, ConvertUnitType(19)) = false", "GetOwningPlayer(enemy) == p = true"));
	}

	@Test
	void whereAUnitRalliesTo() throws IOException {
		new ScriptAnswers(SCENE + ", destructable tree").units(HERO).giving("location: GetUnitRallyPoint",
				"unit: GetUnitRallyUnit", "destructable: GetUnitRallyDestructable").assertAnswers(with("---",
						"GetUnitRallyUnit(none) == null = true",
						"GetUnitRallyDestructable(none) == null = true", "GetUnitRallyUnit(u) == null = true",
						"GetUnitRallyDestructable(house) == null = true"));
	}

	@Test
	void items() throws IOException {
		new ScriptAnswers("item i, item none, item gone, player p, unit u").items("Name=Sword\n[xi02]\nHP=75\nclass=Charged\n"
				+ "powerup=1\nperishable=1\nsellable=1\npawnable=1\n").giving("itemtype: GetItemType ConvertItemType", "integer: BlzGetItemSkin").assertAnswers("set i = CreateItem('xi01', 900.0, 900.0)",
						"set gone = CreateItem('xi02', 900.0, 1200.0)", "call RemoveItem(gone)",
						"call BlzSetItemTooltip(i, \"tip\")", "call BlzSetItemExtendedTooltip(i, \"long\")",
						"call BlzSetItemDescription(i, \"words\")", "call BlzSetItemSkin(i, 'xi02')",
						"call BlzSetItemSkin(gone, 'xi01')", "call BlzSetItemSkin(none, 'xi01')",
						"call BlzSetItemSkin(i, 'zzzz')", "---", "GetItemType(i) == ConvertItemType(0) = true",
						"IsItemIdPowerup('xi02') = true", "IsItemIdPowerup('xi01') = false", "IsItemIdSellable('xi02') = true",
						"IsItemIdPawnable('xi02') = true", "IsItemIdPerishable('xi02') = true",
						"IsItemIdPowerup('zzzz') = false",
						"BlzGetItemSkin(i) == 'xi02' = true", "BlzGetItemSkin(none) = 0", "BlzGetItemSkin(gone) = 0",
						"GetWidgetY(i) = 900.000");
	}

	@Test
	void players() throws IOException {
		new ScriptAnswers("player p").giving("playerslotstate: GetPlayerSlotState", "race: GetPlayerRace", "startlocprio: GetStartLocPrio")
				.assertAnswers("set p = Player(0)", "call SetPlayerTeam(p, 1)", "call SetPlayerStartLocation(p, 2)",
						"call SetPlayerRaceSelectable(p, false)", "call SetPlayerRacePreference(p, ConvertRacePref(2))",
						"call DefineStartLocation(2, 700.0, 800.0)", "call SetStartLocPrioCount(2, 1)",
						"call SetStartLocPrio(2, 0, 3, ConvertStartLocPrio(1))", "call SetTeams(3)", "call SetPlayers(4)", "---",
						"GetPlayerTeam(p) = 1", "GetPlayerTeam(null) = 0", "GetPlayerStartLocation(p) = 2",
						"GetPlayerSelectable(p) = false", "IsPlayerRacePrefSet(p, ConvertRacePref(2)) = true",
						"IsPlayerRacePrefSet(p, ConvertRacePref(1)) = false", "GetStartLocationX(2) = 700.000",
						"GetStartLocationY(2) = 800.000", "GetStartLocationX(99) = 0.000", "GetStartLocPrioSlot(2, 0) = 3",
						"GetStartLocPrio(2, 0) == ConvertStartLocPrio(1) = true", "GetTeams() = 3", "GetPlayers() = 4",
						"IsPlayerAlly(p, p) = true", "IsPlayerEnemy(p, Player(1)) = true", "IsPlayerAlly(p, Player(1)) = false",
						"IsPlayerAlly(null, p) = false", "IsPlayerEnemy(p, null) = false", "IsPlayerObserver(p) = false",
						"IsPlayerObserver(null) = false", "GetPlayerStructureCount(p, true) = 0",
						"GetPlayerStructureCount(null, true) = 0", "GetPlayerNeutralPassive() = 27",
						"GetPlayerNeutralAggressive() = 24", "GetBJMaxPlayers() = 24", "GetBJMaxPlayerSlots() = 28",
						"GetBJPlayerNeutralVictim() = 25", "GetBJPlayerNeutralExtra() = 26", "GetPlayerScore(p, ConvertPlayerScore(0)) = 0");
	}

	@Test
	void theGameItself() throws IOException {
		new ScriptAnswers("").giving("gamedifficulty: GetGameDifficulty GetDefaultDifficulty", "gametype: GetGameTypeSelected",
				"placement: GetGamePlacement", "mapdensity: GetResourceDensity GetCreatureDensity").assertAnswers(
						"call SetGameDifficulty(ConvertGameDifficulty(2))", "call SetGamePlacement(ConvertPlacement(1))",
						"call SetResourceDensity(ConvertMapDensity(1))", "call SetCreatureDensity(ConvertMapDensity(3))",
						"call SetMapFlag(ConvertMapFlag(8), true)", "call SetIntegerGameState(ConvertIGameState(1), 1)",
						"call FogEnable(false)", "call FogMaskEnable(false)", "---",
						"GetGameDifficulty() == ConvertGameDifficulty(2) = true", "GetGamePlacement() == ConvertPlacement(1) = true",
						"GetResourceDensity() == ConvertMapDensity(1) = true", "GetCreatureDensity() == ConvertMapDensity(3) = true",
						"IsMapFlagSet(ConvertMapFlag(8)) = true", "IsMapFlagSet(ConvertMapFlag(16)) = false",
						"IsFogEnabled() = false", "IsFogMaskEnabled() = false", "IsNoVictoryCheat() = false",
						"IsNoDefeatCheat() = false", "GetIntegerGameState(ConvertIGameState(1)) = 1",
						"GetTournamentFinishNowRule() = 0", "GetTournamentFinishSoonTimeRemaining() = 0.000",
						"GetTournamentScore(Player(0)) = 0", "VersionSupported(ConvertVersion(0)) = true",
						"VersionCompatible(ConvertVersion(0)) = true");
	}
}

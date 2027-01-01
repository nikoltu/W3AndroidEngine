package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * A script that changes the world round its units at random: trees and blocks made, hurt, raised, killed and removed, also
 * in their own death triggers, ground closed, blighted, painted and pushed in, regions and fog modifiers made and taken
 * away. Each game is the same in both languages and when it is saved at any moment. -Dplaces.seeds= plays more.
 */
class PlacesChangedByChanceTest {
	private static final int END = 160;

	private static final String[] NATIVES = { 
			"type region extends agent", "type rect extends agent", "type location extends agent", "type event extends agent",
			"type triggeraction extends handle", "type destructable extends widget", "type fogmodifier extends agent",
			"type fogstate extends handle", "type pathingtype extends handle", "type terraindeformation extends handle",
			"native SetRandomSeed takes integer i returns nothing",
			"native GetRandomInt takes integer a, integer b returns integer", "native I2R takes integer i returns real",
			"native R2S takes real r returns string", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native CreateRegion takes nothing returns region", "native RemoveRegion takes region r returns nothing",
			"native RegionAddRect takes region r, rect q returns nothing",
			"native RegionClearRect takes region r, rect q returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect", "native RemoveRect takes rect r returns nothing",
			"native MoveRectTo takes rect r, real x, real y returns nothing",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterDeathEvent takes trigger t, widget w returns event",
			"native GetTriggeringRegion takes nothing returns region", "native GetTriggerUnit takes nothing returns unit",
			"native GetTriggerDestructable takes nothing returns destructable", "native GetHandleId takes handle h returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitPosition takes unit u, real x, real y returns nothing", "native GetUnitX takes unit u returns real",
			"native GetUnitY takes unit u returns real", "native KillUnit takes unit u returns nothing",
			"native RemoveUnit takes unit u returns nothing",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native CreateDestructable takes integer i, real x, real y, real f, real s, integer v returns destructable",
			"native CreateDeadDestructable takes integer i, real x, real y, real f, real s, integer v returns destructable",
			"native KillDestructable takes destructable d returns nothing",
			"native RemoveDestructable takes destructable d returns nothing",
			"native GetDestructableLife takes destructable d returns real",
			"native GetDestructableMaxLife takes destructable d returns real",
			"native SetDestructableLife takes destructable d, real r returns nothing",
			"native SetDestructableMaxLife takes destructable d, real r returns nothing",
			"native DestructableRestoreLife takes destructable d, real r, boolean b returns nothing",
			"native SetDestructableInvulnerable takes destructable d, boolean b returns nothing",
			"native SetDestructableOccluderHeight takes destructable d, real r returns nothing",
			"native ConvertFogState takes integer i returns fogstate",
			"native ConvertPathingType takes integer i returns pathingtype",
			"native CreateFogModifierRect takes player p, fogstate s, rect r, boolean v, boolean a returns fogmodifier",
			"native CreateFogModifierRadius takes player p, fogstate s, real x, real y, real r, boolean v, boolean a returns fogmodifier",
			"native FogModifierStart takes fogmodifier f returns nothing",
			"native FogModifierStop takes fogmodifier f returns nothing",
			"native DestroyFogModifier takes fogmodifier f returns nothing",
			"native IsVisibleToPlayer takes real x, real y, player p returns boolean",
			"native IsMaskedToPlayer takes real x, real y, player p returns boolean",
			"native SetTerrainPathable takes real x, real y, pathingtype t, boolean b returns nothing",
			"native IsTerrainPathable takes real x, real y, pathingtype t returns boolean",
			"native SetTerrainType takes real x, real y, integer t, integer v, integer a, integer s returns nothing",
			"native GetTerrainType takes real x, real y returns integer",
			"native SetBlight takes player p, real x, real y, real r, boolean b returns nothing",
			"native IsPointBlighted takes real x, real y returns boolean",
			"native TerrainDeformCrater takes real x, real y, real r, real d, integer ms, boolean p returns terraindeformation",
			"native TerrainDeformStop takes terraindeformation t, integer ms returns nothing",
			"native Location takes real x, real y returns location", "native RemoveLocation takes location l returns nothing",
			"native GetLocationZ takes location l returns real" };

	private static final String[] BODY = { 
			"globals", "unit array who", "destructable array thing", "region array area", "rect array place",
			"fogmodifier array fog", "terraindeformation array pit", "trigger fallen", "integer deep = 0", "endglobals",
			"function X takes nothing returns real", "return I2R(GetRandomInt(600, 1800))", "endfunction",
			"function N takes integer most returns integer", "return GetRandomInt(0, most - 1)", "endfunction",
			"function Yes takes nothing returns boolean", "return GetRandomInt(0, 1) == 0", "endfunction",
			"function B takes boolean b returns string", "if b then", "return \"+\"", "endif", "return \"-\"", "endfunction",
			"function NewThing takes integer i returns nothing", "if GetRandomInt(0, 3) == 0 then",
			"set thing[i] = CreateDeadDestructable('xt01', X(), X(), 0, 1, 0)", "else",
			"set thing[i] = CreateDestructable('xt01', X(), X(), 0, 1, 0)", "endif",
			"call TriggerRegisterDeathEvent(fallen, thing[i])", "endfunction", "function DoThing takes integer i returns nothing",
			"local integer what = GetRandomInt(0, 9)", "if thing[i] == null or GetDestructableMaxLife(thing[i]) == 0 then",
			"call NewThing(i)", "elseif what < 2 then", "call KillDestructable(thing[i])", "elseif what == 2 then",
			"call RemoveDestructable(thing[i])", "elseif what == 3 then",
			"call SetDestructableLife(thing[i], I2R(GetRandomInt(0, 70)))", "elseif what == 4 then",
			"call SetDestructableMaxLife(thing[i], I2R(GetRandomInt(1, 90)))", "elseif what < 8 then",
			"call DestructableRestoreLife(thing[i], I2R(GetRandomInt(0, 60)), Yes())", "elseif what == 8 then",
			"call SetDestructableInvulnerable(thing[i], Yes())", "else",
			"call SetDestructableOccluderHeight(thing[i], I2R(GetRandomInt(0, 3) * 128))", "endif", "endfunction",
			"function Fallen takes nothing returns nothing",
			"call Say(\"falls \" + I2S(GetHandleId(GetTriggerDestructable())) + \" \" + R2S(GetDestructableLife(GetTriggerDestructable())))",
			"if deep < 3 then", "set deep = deep + 1", "if GetRandomInt(0, 2) == 0 then", "call DoThing(N(12))", "endif",
			"if GetRandomInt(0, 4) == 0 then", "call DestructableRestoreLife(GetTriggerDestructable(), 0, true)", "endif",
			"if GetRandomInt(0, 6) == 0 then", "call RemoveDestructable(GetTriggerDestructable())", "endif", "set deep = deep - 1",
			"endif", "endfunction", "function DoUnit takes integer i returns nothing", "local integer what = GetRandomInt(0, 9)",
			"if who[i] == null or GetUnitX(who[i]) == 0 then", "set who[i] = CreateUnit(Player(N(2)), 'x001', X(), X(), 0)",
			"elseif what < 6 then", "call IssuePointOrder(who[i], \"move\", X(), X())", "elseif what < 8 then",
			"call SetUnitPosition(who[i], X(), X())", "elseif what == 8 then", "call KillUnit(who[i])", "else",
			"call RemoveUnit(who[i])", "endif", "endfunction", "function In takes nothing returns nothing",
			"call Say(\"in \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetTriggeringRegion())))",
			"if GetRandomInt(0, 3) == 0 then", "call DoUnit(N(6))", "endif", "endfunction",
			"function Out takes nothing returns nothing",
			"call Say(\"out \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetTriggeringRegion())))",
			"if GetRandomInt(0, 3) == 0 then", "call DoThing(N(12))", "endif", "endfunction",
			"function NewArea takes integer i returns nothing", "local trigger t = CreateTrigger()", "set area[i] = CreateRegion()",
			"call TriggerRegisterEnterRegion(t, area[i], null)", "call TriggerAddAction(t, function In)", "set t = CreateTrigger()",
			"call TriggerRegisterLeaveRegion(t, area[i], null)", "call TriggerAddAction(t, function Out)", "endfunction",
			"function DoArea takes integer i returns nothing", "local integer what = GetRandomInt(0, 7)",
			"local rect r = Rect(X(), X(), X() + 300, X() + 300)", "if area[i] == null then", "call NewArea(i)", "endif",
			"if what < 4 then", "call RegionAddRect(area[i], r)", "elseif what < 6 then", "call RegionClearRect(area[i], r)",
			"elseif what == 6 then", "call RegionAddRect(area[i], place[N(3)])", "else", "call RemoveRegion(area[i])",
			"set area[i] = null", "endif", "call RemoveRect(r)", "set r = null", "endfunction",
			"function DoFog takes integer i returns nothing", "local integer what = GetRandomInt(0, 6)", "if fog[i] == null then",
			"if Yes() then",
			"set fog[i] = CreateFogModifierRect(Player(N(2)), ConvertFogState(GetRandomInt(1, 2) * 2), place[N(3)], Yes(), Yes())",
			"else",
			"set fog[i] = CreateFogModifierRadius(Player(N(2)), ConvertFogState(GetRandomInt(1, 2) * 2), X(), X(), 500, Yes(), Yes())",
			"endif", "elseif what < 3 then", "call FogModifierStart(fog[i])", "elseif what < 5 then",
			"call FogModifierStop(fog[i])", "elseif what == 5 then", "call DestroyFogModifier(fog[i])", "set fog[i] = null", "else",
			"call MoveRectTo(place[N(3)], X(), X())", "endif", "endfunction", "function DoGround takes nothing returns nothing",
			"local integer what = GetRandomInt(0, 9)", "local integer i = 0", "local real x = X()", "local real y = X()",
			"if what < 4 then", "loop", "exitwhen i >= 6",
			"call SetTerrainPathable(x + i * 32, y, ConvertPathingType(GetRandomInt(0, 7)), what < 2)", "set i = i + 1", "endloop",
			"elseif what < 6 then", "call SetBlight(Player(0), x, y, I2R(GetRandomInt(0, 500)), Yes())", "elseif what == 6 then",
			"call SetTerrainType(x, y, GetTerrainType(X(), X()), -1, GetRandomInt(1, 3), 0)", "elseif what < 9 then",
			"set pit[N(3)] = TerrainDeformCrater(x, y, I2R(GetRandomInt(100, 500)), 90, GetRandomInt(0, 900), Yes())", "else",
			"call TerrainDeformStop(pit[N(3)], GetRandomInt(0, 300))", "endif", "endfunction",
			"function Look takes nothing returns nothing", "local integer i = 0", "local string s = \"\"", "local real x",
			"local real y", "local location l", "loop", "exitwhen i >= 12", "set x = X()", "set y = X()", "set l = Location(x, y)",
			"set s = s + R2S(GetLocationZ(l)) + B(IsVisibleToPlayer(x, y, Player(0))) + B(IsMaskedToPlayer(x, y, Player(1)))",
			"set s = s + B(IsPointBlighted(x, y)) + B(IsTerrainPathable(x, y, ConvertPathingType(1))) + B(IsTerrainPathable(x, y, ConvertPathingType(3)))",
			"set s = s + I2S(GetTerrainType(x, y)) + \" \" + R2S(GetDestructableLife(thing[i])) + \"/\" + R2S(GetDestructableMaxLife(thing[i])) + \" \"",
			"call RemoveLocation(l)", "set i = i + 1", "endloop", "set l = null", "call Say(s)", "endfunction",
			"function Tick takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i >= 4", "if Yes() then",
			"call DoThing(N(12))", "endif", "if Yes() then", "call DoUnit(N(6))", "endif", "if GetRandomInt(0, 4) == 0 then",
			"call DoArea(N(4))", "endif", "if GetRandomInt(0, 4) == 0 then", "call DoFog(N(5))", "endif",
			"if GetRandomInt(0, 4) == 0 then", "call DoGround()", "endif", "set i = i + 1", "endloop", "call Look()", "endfunction",
			"function main takes nothing returns nothing", "local integer i = 0", "call SetRandomSeed(7000 + SEED)",
			"set fallen = CreateTrigger()", "call TriggerAddAction(fallen, function Fallen)", "loop", "exitwhen i >= 3",
			"set place[i] = Rect(X(), X(), X() + 400, X() + 400)", "set i = i + 1", "endloop",
			"call TimerStart(CreateTimer(), 0.1, true, function Tick)", "endfunction" };

	static IntStream seeds() {
		return IntStream.range(0, Integer.getInteger("places.seeds", 4));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void theSameInBothLanguagesAndAfterASave(final int seed) throws IOException {
		final String script = String.join("\n", NATIVES) + "\n" + String.join("\n", BODY).replace("SEED", String.valueOf(seed))
				+ "\n";
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), END, 13 + (seed % 7), 71 + (seed % 11),
				122 + (seed % 13));
	}
}

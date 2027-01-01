package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * What four players see of a place where a script changes at random what there is to see and to see with: units that
 * walk, fly, hide, board, fight and turn invisible, what detects and shows them, trees, fog modifiers and fog states,
 * vision shared and taken back, the time of day, the fog itself. Each game is the same in both languages and when it is
 * saved at any moment, so nothing kept from one update of the fog to the next goes stale. -Dsight.seeds= plays more.
 */
class SightByChanceTest {
	private static final int END = 240;

	private static final String[] NATIVES = { 
			"type event extends agent", "type triggeraction extends handle", "type eventid extends handle",
			"type playerunitevent extends eventid", "type alliancetype extends handle", "type fogstate extends handle",
			"type gamestate extends handle", "type fgamestate extends gamestate",
			"native SetRandomSeed takes integer i returns nothing",
			"native GetRandomInt takes integer a, integer b returns integer", "native I2R takes integer i returns real",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native GetHandleId takes handle h returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitPosition takes unit u, real x, real y returns nothing", "native KillUnit takes unit u returns nothing",
			"native RemoveUnit takes unit u returns nothing", "native ShowUnit takes unit u, boolean b returns nothing",
			"native PauseUnit takes unit u, boolean b returns nothing",
			"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
			"native GetUnitTypeId takes unit u returns integer",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native IssueTargetOrder takes unit u, string o, widget w returns boolean",
			"native IssueImmediateOrder takes unit u, string o returns boolean",
			"native GetUnitCurrentOrder takes unit u returns integer",
			"native UnitAddAbility takes unit u, integer a returns boolean",
			"native UnitRemoveAbility takes unit u, integer a returns boolean",
			"native UnitShareVision takes unit u, player p, boolean b returns nothing",
			"native ConvertAllianceType takes integer i returns alliancetype",
			"native SetPlayerAlliance takes player p, player q, alliancetype a, boolean b returns nothing",
			"native ConvertFogState takes integer i returns fogstate",
			"native CreateFogModifierRadius takes player p, fogstate s, real x, real y, real r, boolean shared, boolean after returns fogmodifier",
			"native CreateFogModifierRect takes player p, fogstate s, rect r, boolean shared, boolean after returns fogmodifier",
			"native FogModifierStart takes fogmodifier f returns nothing",
			"native FogModifierStop takes fogmodifier f returns nothing",
			"native DestroyFogModifier takes fogmodifier f returns nothing",
			"native SetFogStateRadius takes player p, fogstate s, real x, real y, real r, boolean shared returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect", "native FogEnable takes boolean b returns nothing",
			"native FogMaskEnable takes boolean b returns nothing", "native ConvertFGameState takes integer i returns fgamestate",
			"native SetFloatGameState takes fgamestate s, real r returns nothing",
			"native IsVisibleToPlayer takes real x, real y, player p returns boolean",
			"native IsFoggedToPlayer takes real x, real y, player p returns boolean",
			"native IsUnitVisible takes unit u, player p returns boolean",
			"native IsUnitDetected takes unit u, player p returns boolean",
			"native CreateDestructable takes integer i, real x, real y, real f, real s, integer v returns destructable",
			"native KillDestructable takes destructable d returns nothing",
			"native RemoveDestructable takes destructable d returns nothing",
			"native DestructableRestoreLife takes destructable d, real l, boolean b returns nothing",
			"native GetTriggerEventId takes nothing returns eventid", "native GetTriggerUnit takes nothing returns unit",
			"native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr b returns event" };

	private static final String[] BODY = { 
			"globals", "unit array who", "destructable array wood", "fogmodifier array shown", "endglobals",
			"function X takes nothing returns real", "return I2R(GetRandomInt(500, 2600))", "endfunction",
			"function N takes integer most returns integer", "return GetRandomInt(0, most - 1)", "endfunction",
			"function Yes takes nothing returns boolean", "return GetRandomInt(0, 1) == 0", "endfunction",
			"function State takes nothing returns fogstate", "local integer i = N(3)", "if i == 0 then",
			"return ConvertFogState(1)", "elseif i == 1 then", "return ConvertFogState(2)", "endif", "return ConvertFogState(4)",
			"endfunction", "function Kind takes integer i returns integer", "if i < 3 then", "return 'x001'", "elseif i < 6 then",
			"return 'x002'", "elseif i < 8 then", "return 'x003'", "elseif i < 10 then", "return 'x004'", "elseif i < 11 then",
			"return 'x0z1'", "elseif i < 13 then", "return 'x006'", "endif", "return 'x0h1'", "endfunction",
			"function Spell takes nothing returns integer", "local integer i = N(4)", "if i == 0 then", "return 'Apiv'",
			"elseif i == 1 then", "return 'Adet'", "elseif i == 2 then", "return 'Agho'", "endif", "return 'Atru'", "endfunction",
			"function DoUnit takes integer i returns nothing", "local integer what = GetRandomInt(0, 25)", "local unit u = who[i]",
			"if u == null or GetUnitTypeId(u) == 0 then", "set who[i] = CreateUnit(Player(N(4)), Kind(i), X(), X(), 0)",
			"elseif what < 6 then", "if i >= 3 and i < 6 then", "set what = N(5)", "if what == 0 then",
			"call IssueTargetOrder(u, \"faeriefire\", who[N(14)])", "elseif what == 1 then",
			"call IssueTargetOrder(u, \"invisibility\", who[N(14)])", "elseif what == 2 then",
			"call IssuePointOrder(u, \"farsight\", X(), X())", "elseif what == 3 then",
			"call IssuePointOrder(u, \"flare\", X(), X())", "else", "call IssueImmediateOrder(u, \"itemdustofappearance\")",
			"endif", "elseif i == 10 then", "if Yes() then", "call IssueTargetOrder(u, \"load\", who[N(8)])", "else",
			"call IssuePointOrder(u, \"unloadall\", X(), X())", "endif", "elseif i == 11 or i == 12 then",
			"call IssueImmediateOrder(u, \"ambush\")", "else", "call IssueTargetOrder(u, \"attack\", who[N(14)])", "endif",
			"elseif what < 9 then", "call IssueTargetOrder(u, \"attack\", who[N(14)])", "elseif what < 12 then",
			"call IssuePointOrder(u, \"move\", X(), X())", "elseif what < 14 then",
			"call IssueTargetOrder(u, \"move\", who[N(14)])", "elseif what == 14 then", "call KillUnit(u)",
			"elseif what == 15 then", "call RemoveUnit(u)", "elseif what == 16 then", "call SetUnitOwner(u, Player(N(4)), Yes())",
			"elseif what == 17 then", "call ShowUnit(u, Yes())", "elseif what == 18 then", "call PauseUnit(u, N(3) == 0)",
			"elseif what == 19 then", "call SetUnitPosition(u, X(), X())", "elseif what == 20 then",
			"call UnitAddAbility(u, Spell())", "elseif what == 21 then", "call UnitRemoveAbility(u, Spell())",
			"elseif what < 24 then", "call UnitShareVision(u, Player(N(4)), Yes())", "else",
			"call IssueImmediateOrder(u, \"stop\")", "endif", "set u = null", "endfunction",
			"function DoTree takes integer i returns nothing", "local integer what = N(4)", "if wood[i] == null then",
			"set wood[i] = CreateDestructable('xt01', X(), X(), 0, 1, 0)", "elseif what < 2 then", "call KillDestructable(wood[i])",
			"elseif what == 2 then", "call DestructableRestoreLife(wood[i], 50, false)", "else", "call RemoveDestructable(wood[i])",
			"set wood[i] = null", "endif", "endfunction", "function DoFog takes integer i returns nothing",
			"local integer what = N(9)", "local real x = X()", "local real y = X()", "if what == 0 then",
			"call SetFogStateRadius(Player(N(4)), State(), X(), X(), X() / 3, Yes())", "elseif what == 1 then",
			"call SetPlayerAlliance(Player(N(4)), Player(N(4)), ConvertAllianceType(5), Yes())",
			"elseif what == 2 and N(4) == 0 then", "call FogEnable(Yes())", "elseif what == 3 and N(4) == 0 then",
			"call FogMaskEnable(Yes())", "elseif what == 4 then", "call SetFloatGameState(ConvertFGameState(2), I2R(N(24)))",
			"elseif shown[i] == null then", "if Yes() then",
			"set shown[i] = CreateFogModifierRadius(Player(N(4)), State(), x, y, X() / 3, Yes(), Yes())", "else",
			"set shown[i] = CreateFogModifierRect(Player(N(4)), State(), Rect(x, y, x + 600, y + 400), Yes(), Yes())", "endif",
			"elseif what < 7 then", "call FogModifierStart(shown[i])", "elseif what == 7 then", "call FogModifierStop(shown[i])",
			"else", "call DestroyFogModifier(shown[i])", "set shown[i] = null", "endif", "endfunction",
			"function Heard takes nothing returns nothing",
			"call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())) + \" \" + I2S(GetHandleId(GetTriggerUnit())))",
			"if N(4) == 0 then", "call DoUnit(N(15))", "endif", "endfunction", "function Look takes nothing returns nothing",
			"local integer p = 0", "local integer i", "local string s", "loop", "exitwhen p >= 4", "set i = 0", "set s = \"\"",
			"loop", "exitwhen i >= 15", "if IsUnitVisible(who[i], Player(p)) then", "set s = s + \"v\"",
			"elseif IsUnitDetected(who[i], Player(p)) then", "set s = s + \"d\"", "else", "set s = s + \".\"", "endif",
			"set i = i + 1", "endloop", "set i = 0", "loop", "exitwhen i >= 100",
			"if IsVisibleToPlayer(400 + 256 * I2R(i - (i / 10) * 10), 400 + 256 * I2R(i / 10), Player(p)) then",
			"set s = s + \"v\"",
			"elseif IsFoggedToPlayer(400 + 256 * I2R(i - (i / 10) * 10), 400 + 256 * I2R(i / 10), Player(p)) then",
			"set s = s + \"f\"", "else", "set s = s + \".\"", "endif", "set i = i + 1", "endloop", "call Say(s)", "set p = p + 1",
			"endloop", "set i = 0", "set s = \"\"", "loop", "exitwhen i >= 15",
			"set s = s + I2S(GetUnitCurrentOrder(who[i])) + \" \"", "set i = i + 1", "endloop", "call Say(s)", "endfunction",
			"function Tick takes nothing returns nothing", "call DoUnit(N(15))", "call DoUnit(N(15))", "if Yes() then",
			"call DoTree(N(8))", "endif", "if N(3) == 0 then", "call DoFog(N(5))", "endif", "call Look()", "endfunction",
			"function main takes nothing returns nothing", "local integer i = 0", "local trigger t = CreateTrigger()",
			"call SetRandomSeed(3000 + SEED)", "call TriggerAddAction(t, function Heard)", "loop", "exitwhen i > 3",
			"call TriggerRegisterPlayerUnitEvent(t, Player(i), ConvertPlayerUnitEvent(18), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(i), ConvertPlayerUnitEvent(20), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(i), ConvertPlayerUnitEvent(270), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(i), ConvertPlayerUnitEvent(274), null)", "set i = i + 1", "endloop",
			"set i = 0", "loop", "exitwhen i >= 15", "call DoUnit(i)", "if i < 8 then", "call DoTree(i)", "endif", "set i = i + 1",
			"endloop", "call TimerStart(CreateTimer(), 0.15, true, function Tick)", "endfunction" };

	private static final class World extends SameScriptBothWays.Told {
		World(final String script) {
			super(script);
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String fighter = "\n" + OldSaveWorld.FIGHTER + "\nmanaN=2000\nmana0=2000\ncargoSize=1\nsight=900\nnsight=500\n";
			return "[x001]" + fighter + "abilList=Apiv\n[x002]" + fighter + "acquire=0\nabilList=Afae,AItb,Aivs,AOfs,Afla\n[x003]"
					+ fighter + "abilList=Adet\n[x004]" + fighter + "movetp=fly\nmoveHeight=200\nabilList=Atru,Agho\n[x0z1]" + fighter
					+ "acquire=0\nabilList=Acar,Aloa,Adro\n[x006]" + fighter + "rangeN1=600\nweapTp1=missile\nMissilespeed=400\n"
					+ "abilList=Ashm\n[x0h1]" + fighter + "isbldg=1\ndefType=fort\ncollision=72\ntargType=structure\nmovetp=\nspd=0\n"
					+ "pathTex=own4\nbldtm=1\nweapsOn=0\nabilList=\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\noccH=230\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : new String[] { "Afae", "AItb", "Aivs", "AOfs", "Afla", "Adet", "Atru", "Apiv", "Agho",
					"Ashm", "Acar", "Aloa", "Adro" }) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=3\nHeroDur1=3\nArea1=500\nBuffID1=B"
						+ id.substring(1) + "\nDataA1=" + (id.equals("Ashm") || id.equals("Aivs") ? "0.5" : "3")
						+ "\nDataB1=" + (id.equals("Ashm") ? "1" : "0") + "\nDataC1=1\n"
						+ "targs1=ground,air,enemy,friend,self,mechanical,player\n");
			}
			return text.toString();
		}

		@Override
		String misc() {
			return SightLifeTest.REVEALS;
		}
	}

	static IntStream seeds() {
		return IntStream.range(0, Integer.getInteger("sight.seeds", 4));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void theSameInBothLanguagesAndAfterASave(final int seed) throws IOException {
		final String script = String.join("\n", NATIVES) + "\n" + String.join("\n", BODY).replace("SEED", String.valueOf(seed))
				+ "\n";
		SameScriptBothWays.assertAlike(() -> new World(script), END, 21 + (seed % 9), 97 + (seed % 11), 170 + (seed % 13));
	}
}

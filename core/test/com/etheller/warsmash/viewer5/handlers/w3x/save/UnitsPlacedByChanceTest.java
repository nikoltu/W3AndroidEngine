package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * A script that places units of every kind and changes them at random: mines that run dry with workers inside, way gates
 * opened and turned, transports, heroes with items, sleepers, bounty and its collectors, also in the middle of the events
 * of a death, a pickup, a change of owner and a unit that comes near. Each game is the same in both languages and when it
 * is saved at any moment. -Dunits.seeds= plays more.
 */
class UnitsPlacedByChanceTest {
	private static final int END = 200;

	private static final String[] NATIVES = { 
			"type event extends agent", "type triggeraction extends handle", "type unitstate extends handle",
			"type playerstate extends handle", "type eventid extends handle", "type playerunitevent extends eventid",
			"type unitevent extends eventid", "native SetRandomSeed takes integer i returns nothing",
			"native GetRandomInt takes integer a, integer b returns integer", "native I2R takes integer i returns real",
			"native R2S takes real r returns string", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native GetHandleId takes handle h returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native CreateCorpse takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitPosition takes unit u, real x, real y returns nothing", "native GetUnitX takes unit u returns real",
			"native GetUnitY takes unit u returns real", "native KillUnit takes unit u returns nothing",
			"native RemoveUnit takes unit u returns nothing", "native ShowUnit takes unit u, boolean b returns nothing",
			"native PauseUnit takes unit u, boolean b returns nothing",
			"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
			"native GetOwningPlayer takes unit u returns player", "native GetPlayerId takes player p returns integer",
			"native GetUnitTypeId takes unit u returns integer",
			"native SetUnitState takes unit u, unitstate s, real r returns nothing",
			"native GetUnitState takes unit u, unitstate s returns real",
			"native ConvertUnitState takes integer i returns unitstate",
			"native ConvertPlayerState takes integer i returns playerstate",
			"native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
			"native GetPlayerState takes player p, playerstate s returns integer",
			"native SetPlayerState takes player p, playerstate s, integer i returns nothing",
			"native SetPlayerTaxRate takes player p, player q, playerstate s, integer i returns nothing",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native IssueTargetOrder takes unit u, string o, widget w returns boolean",
			"native IssueImmediateOrder takes unit u, string o returns boolean",
			"native GetUnitCurrentOrder takes unit u returns integer",
			"native SetResourceAmount takes unit u, integer i returns nothing",
			"native AddResourceAmount takes unit u, integer i returns nothing",
			"native GetResourceAmount takes unit u returns integer",
			"native WaygateSetDestination takes unit u, real x, real y returns nothing",
			"native WaygateActivate takes unit u, boolean b returns nothing", "native WaygateIsActive takes unit u returns boolean",
			"native WaygateGetDestinationX takes unit u returns real",
			"native SetHeroLevel takes unit u, integer i, boolean b returns nothing",
			"native GetHeroXP takes unit u returns integer", "native AddHeroXP takes unit u, integer i, boolean b returns nothing",
			"native CreateItem takes integer i, real x, real y returns item", "native RemoveItem takes item i returns nothing",
			"native SetItemPosition takes item i, real x, real y returns nothing", "native GetItemX takes item i returns real",
			"native SetItemCharges takes item i, integer c returns nothing", "native GetItemCharges takes item i returns integer",
			"native SetItemDropOnDeath takes item i, boolean b returns nothing",
			"native UnitAddItem takes unit u, item i returns boolean", "native UnitRemoveItem takes unit u, item i returns nothing",
			"native UnitItemInSlot takes unit u, integer i returns item",
			"native UnitDamageTarget takes unit u, widget w, real r, boolean a, boolean b, attacktype t, damagetype d, weapontype e returns boolean",
			"native ConvertAttackType takes integer i returns attacktype",
			"native ConvertDamageType takes integer i returns damagetype",
			"native ConvertWeaponType takes integer i returns weapontype",
			"native UnitAddSleep takes unit u, boolean b returns nothing", "native UnitIsSleeping takes unit u returns boolean",
			"native UnitWakeUp takes unit u returns nothing", "native SetUnitInvulnerable takes unit u, boolean b returns nothing",
			"native SetUnitUseFood takes unit u, boolean b returns nothing",
			"native SetUnitPathing takes unit u, boolean b returns nothing", "native IsUnitLoaded takes unit u returns boolean",
			"native IsUnitHidden takes unit u returns boolean",
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr b returns event",
			"native TriggerRegisterUnitInRange takes trigger t, unit u, real r, boolexpr b returns event",
			"native GetTriggerUnit takes nothing returns unit", "native GetKillingUnit takes nothing returns unit",
			"native GetTriggerEventId takes nothing returns eventid",
			"native CreateDestructable takes integer i, real x, real y, real f, real s, integer v returns destructable" };

	private static final String[] BODY = { 
			"globals", "unit array who", "item array thing", "destructable tree", "trigger near", "integer deep = 0", "endglobals",
			"function X takes nothing returns real", "return I2R(GetRandomInt(600, 2200))", "endfunction",
			"function N takes integer most returns integer", "return GetRandomInt(0, most - 1)", "endfunction",
			"function Yes takes nothing returns boolean", "return GetRandomInt(0, 1) == 0", "endfunction",
			"function B takes boolean b returns string", "if b then", "return \"+\"", "endif", "return \"-\"", "endfunction",
			"function Owner takes nothing returns player", "local integer i = GetRandomInt(0, 4)", "if i == 4 then",
			"return Player(12)", "endif", "return Player(i / 2)", "endfunction", "function Kind takes integer i returns integer",
			"if i < 4 then", "return 'x001'", "elseif i < 8 then", "return 'x002'", "elseif i < 10 then", "return 'x0z1'",
			"elseif i < 12 then", "return 'Xh01'", "elseif i < 14 then", "return 'x0m1'", "elseif i < 16 then", "return 'x0g1'",
			"endif", "return 'x0h1'", "endfunction", "function NewUnit takes integer i returns nothing", "if i == 0 and Yes() then",
			"set who[i] = CreateCorpse(Owner(), Kind(i), X(), X(), 0)", "elseif i == 12 or i == 13 then",
			"set who[i] = CreateUnit(Player(15), Kind(i), X(), X(), 0)", "call SetResourceAmount(who[i], GetRandomInt(0, 70))",
			"else", "set who[i] = CreateUnit(Owner(), Kind(i), X(), X(), 0)", "endif", "if GetRandomInt(0, 3) == 0 then",
			"call SetUnitState(who[i], ConvertUnitState(0), I2R(GetRandomInt(0, 700)))", "endif", "if GetRandomInt(0, 2) == 0 then",
			"call TriggerRegisterUnitInRange(near, who[i], 300, null)", "endif", "endfunction",
			"function DoItem takes integer i returns nothing", "local integer what = GetRandomInt(0, 7)",
			"if thing[i] == null then", "if Yes() then", "set thing[i] = CreateItem('xi01', X(), X())", "else",
			"set thing[i] = CreateItem('xi02', X(), X())", "endif", "elseif what < 3 then",
			"call UnitAddItem(who[GetRandomInt(10, 11)], thing[i])", "elseif what == 3 then",
			"call UnitRemoveItem(who[GetRandomInt(10, 11)], thing[i])", "elseif what == 4 then",
			"call SetItemPosition(thing[i], X(), X())", "elseif what == 5 then", "call SetItemDropOnDeath(thing[i], Yes())",
			"elseif what == 6 then", "call SetItemCharges(thing[i], GetRandomInt(0, 3))", "else", "call RemoveItem(thing[i])",
			"set thing[i] = null", "endif", "endfunction", "function DoUnit takes integer i returns nothing",
			"local integer what = GetRandomInt(0, 27)", "if who[i] == null or GetUnitTypeId(who[i]) == 0 then", "call NewUnit(i)",
			"elseif what < 6 then", "if i >= 4 and i < 8 then",
			"call IssueTargetOrder(who[i], \"harvest\", who[GetRandomInt(12, 13)])", "elseif i == 8 or i == 9 then",
			"if Yes() then", "call IssueTargetOrder(who[i], \"load\", who[N(8)])", "else",
			"call IssuePointOrder(who[i], \"unloadall\", X(), X())", "endif", "elseif i == 12 or i == 13 then",
			"call AddResourceAmount(who[i], GetRandomInt(-30, 30))", "elseif i == 14 or i == 15 then",
			"call WaygateSetDestination(who[i], X(), X())", "call WaygateActivate(who[i], Yes())", "elseif i == 10 or i == 11 then",
			"call AddHeroXP(who[i], GetRandomInt(0, 300), Yes())", "else", "call IssueTargetOrder(who[i], \"attack\", who[N(17)])",
			"endif", "elseif what < 10 then", "call IssuePointOrder(who[i], \"move\", X(), X())", "elseif what < 12 then",
			"call IssueTargetOrder(who[i], \"smart\", who[N(17)])", "elseif what == 12 then", "call KillUnit(who[i])",
			"elseif what == 13 then", "call RemoveUnit(who[i])", "elseif what == 14 then",
			"call SetUnitOwner(who[i], Owner(), Yes())", "elseif what == 15 then", "call ShowUnit(who[i], Yes())",
			"elseif what == 16 then", "call PauseUnit(who[i], GetRandomInt(0, 2) == 0)", "elseif what == 17 then",
			"call SetUnitPosition(who[i], X(), X())", "elseif what == 18 then",
			"call SetUnitState(who[i], ConvertUnitState(0), I2R(GetRandomInt(0, 300)))", "elseif what < 22 then",
			"call UnitDamageTarget(who[i], who[N(17)], I2R(GetRandomInt(50, 700)), true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))",
			"elseif what == 22 then", "call UnitAddSleep(who[i], Yes())", "elseif what == 23 then", "call UnitWakeUp(who[i])",
			"elseif what == 24 then", "call SetUnitInvulnerable(who[i], GetRandomInt(0, 2) == 0)", "elseif what == 25 then",
			"call SetUnitUseFood(who[i], Yes())", "elseif what == 26 then", "call SetUnitPathing(who[i], Yes())", "else",
			"call IssueImmediateOrder(who[i], \"stop\")", "endif", "endfunction", "function Heard takes nothing returns nothing",
			"call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())) + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetKillingUnit())))",
			"if deep < 3 then", "set deep = deep + 1", "if GetRandomInt(0, 2) == 0 then", "call DoUnit(N(17))", "endif",
			"if GetRandomInt(0, 4) == 0 then", "call DoItem(N(6))", "endif", "set deep = deep - 1", "endif", "endfunction",
			"function Look takes nothing returns nothing", "local integer i = 0", "local string s = \"\"", "local unit u", "loop",
			"exitwhen i >= 17", "set u = who[i]",
			"set s = s + I2S(GetHandleId(u)) + B(IsUnitHidden(u)) + B(IsUnitLoaded(u)) + B(UnitIsSleeping(u)) + I2S(GetPlayerId(GetOwningPlayer(u))) + \" \"",
			"set s = s + R2S(GetUnitX(u)) + \" \" + R2S(GetUnitState(u, ConvertUnitState(0))) + \" \" + I2S(GetUnitCurrentOrder(u)) + \" \" + I2S(GetResourceAmount(u)) + \" \"",
			"set s = s + B(WaygateIsActive(u)) + R2S(WaygateGetDestinationX(u)) + \" \" + I2S(GetHeroXP(u)) + \" \" + I2S(GetHandleId(UnitItemInSlot(u, 0))) + \"|\"",
			"set i = i + 1", "endloop", "set i = 0", "loop", "exitwhen i >= 6",
			"set s = s + R2S(GetItemX(thing[i])) + \" \" + I2S(GetItemCharges(thing[i])) + \"|\"", "set i = i + 1", "endloop",
			"set i = 0", "loop", "exitwhen i >= 2",
			"set s = s + I2S(GetPlayerState(Player(i), ConvertPlayerState(1))) + \" \" + I2S(GetPlayerState(Player(i), ConvertPlayerState(5))) + \"|\"",
			"set i = i + 1", "endloop", "call Say(s)", "set u = null", "endfunction", "function Tick takes nothing returns nothing",
			"local integer i = 0", "loop", "exitwhen i >= 3", "call DoUnit(N(17))", "if GetRandomInt(0, 2) == 0 then",
			"call DoItem(N(6))", "endif", "set i = i + 1", "endloop", "if GetRandomInt(0, 9) == 0 then",
			"call SetPlayerTaxRate(Player(N(2)), Player(N(2)), ConvertPlayerState(1), GetRandomInt(0, 100))",
			"call SetPlayerState(Player(N(2)), ConvertPlayerState(7), N(2))", "endif", "call Look()", "endfunction",
			"function main takes nothing returns nothing", "local integer i = 0", "local integer p = 0",
			"local trigger t = CreateTrigger()", "call SetRandomSeed(900 + SEED)", "set near = CreateTrigger()",
			"call TriggerAddAction(near, function Heard)", "call TriggerAddAction(t, function Heard)", "loop", "exitwhen p > 12",
			"if p < 2 or p == 12 then", "call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(20), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(48), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(49), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(51), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(270), null)",
			"call SetPlayerState(Player(p), ConvertPlayerState(7), 1)", "endif", "set p = p + 1", "endloop", "loop",
			"exitwhen i >= 17", "call NewUnit(i)", "set i = i + 1", "endloop",
			"call TimerStart(CreateTimer(), 0.1, true, function Tick)", "endfunction" };

	private static final class World extends SameScriptBothWays.Told {
		World(final String script) {
			super(script);
		}

		@Override
		String units() {
			final String fighter = "\n" + OldSaveWorld.FIGHTER + "\nbountyplus=10\nbountydice=2\nbountysides=6\nfused=1\ncargoSize=1\n";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=900\ntargType=structure\nmovetp="
					+ "\nspd=0\ntype=mechanical\npathTex=own4\nHP=300\nrace=human\ndeath=1\nbldtm=1\nabilList=";
			return "[x001]" + fighter + "[x002]" + fighter + "acquire=0\nabilList=Ahar\n[x0z1]" + fighter
					+ "acquire=0\nabilList=Acar,Aloa,Adro\n[Xh01]" + fighter
					+ "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nabilList=AInv\n[x0m1]" + building
					+ "Agld\n[x0g1]" + building + "Awrp\n[x0h1]" + building + "Artn\nfmade=8\n";
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\nclass=Permanent\n[xi02]\nHP=75\nclass=Charged\nuses=2\ndroppable=1\n";
		}

		@Override
		String abilities() {
			return "[Acar]\ncode=Acar\nlevels=1\nDataA1=3\nDur1=0.1\nRng1=150\ntargs1=ground,friend,player\n"
					+ "[Aloa]\ncode=Aloa\nlevels=1\nRng1=500\ntargs1=ground,friend,player\n"
					+ "[Adro]\ncode=Adro\nlevels=1\nRng1=500\n[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\n"
					+ "DataD1=1\nDataE1=1\n[Agld]\ncode=Agld\nlevels=1\nDataA1=60\nDataB1=0.6\nDataC1=1\n"
					+ "[Awrp]\ncode=Awrp\nlevels=1\nDataA1=300\nDataB1=300\n[Artn]\ncode=Artn\nlevels=1\nDataA1=1\nDataB1=1\n"
					+ "[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=10\nCool1=1\nDur1=1\nRng1=116\n"
					+ "targs1=ground,tree,structure\n";
		}
	}

	static IntStream seeds() {
		return IntStream.range(0, Integer.getInteger("units.seeds", 4));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void theSameInBothLanguagesAndAfterASave(final int seed) throws IOException {
		final String script = String.join("\n", NATIVES) + "\n" + String.join("\n", BODY).replace("SEED", String.valueOf(seed))
				+ "\n";
		SameScriptBothWays.assertAlike(() -> new World(script), END, 13 + (seed % 7), 71 + (seed % 11), 152 + (seed % 13));
	}
}

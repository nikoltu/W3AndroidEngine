package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.StringReader;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.management.ObjectName;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.ScriptWatch;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.execution.instruction.NativeInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * What the scripts of large custom maps cost a step of the game: units moved by a timer of 0.03 seconds, groups counted
 * again and again, hashtables, texts, many triggers on one event and damage events. The bytes of a step are held to a
 * limit in a small game; the environment variable SCRIPT_COST=full plays a thousand units for 3000 steps and prints
 * times, the functions that cost most and where the time and the bytes go. Two more scripts draw and store what the one
 * of a large hero map does, and what they leave in memory is counted: with SCRIPT_COST=full over half an hour.
 */
class ScriptCostTest {
	private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory
			.getThreadMXBean();
	private static final boolean FULL = "full".equals(System.getenv("SCRIPT_COST"));
	private static final int UNITS = FULL ? 1000 : 120;
	private static final int STEPS = FULL ? 3000 : 200;
	private static final int PARTS = 20;
	private static final int DRAWING_UNITS = 120;
	private static final int STEPS_A_MINUTE = 1200;
	private static final int WARM_UP = FULL ? 1000 : 100;

	static final String DECLARED = String.join("\n", //
			"native Mage takes integer owner, integer place returns unit", //
			"native Tell takes integer value returns nothing", //
			"native CreateTimer takes nothing returns timer", //
			"native TimerStart takes timer whichTimer, real timeout, boolean periodic, code handlerFunc returns nothing", //
			"native GetExpiredTimer takes nothing returns timer", //
			"native GetHandleId takes handle h returns integer", //
			"native GetUnitX takes unit whichUnit returns real", //
			"native GetUnitY takes unit whichUnit returns real", //
			"native SetUnitX takes unit whichUnit, real newX returns nothing", //
			"native SetUnitY takes unit whichUnit, real newY returns nothing", //
			"native SetUnitFacing takes unit whichUnit, real facingAngle returns nothing", //
			"native GetUnitFacing takes unit whichUnit returns real", //
			"native Cos takes real radians returns real", //
			"native Sin takes real radians returns real", //
			"native SquareRoot takes real x returns real", //
			"native I2S takes integer i returns string", //
			"native R2S takes real r returns string", //
			"native R2I takes real r returns integer", //
			"native StringHash takes string s returns integer", //
			"native StringLength takes string s returns integer", //
			"native SubString takes string source, integer start, integer end returns string", //
			"native CreateGroup takes nothing returns group", //
			"native DestroyGroup takes group whichGroup returns nothing", //
			"native GroupClear takes group whichGroup returns nothing", //
			"native GroupAddUnit takes group whichGroup, unit whichUnit returns boolean", //
			"native GroupRemoveUnit takes group whichGroup, unit whichUnit returns boolean", //
			"native FirstOfGroup takes group whichGroup returns unit", //
			"native IsUnitInGroup takes unit whichUnit, group whichGroup returns boolean", //
			"native ForGroup takes group whichGroup, code callback returns nothing", //
			"native GetEnumUnit takes nothing returns unit", //
			"native GetFilterUnit takes nothing returns unit", //
			"native GroupEnumUnitsInRange takes group whichGroup, real x, real y, real radius, filterfunc filter returns nothing", //
			"native GroupEnumUnitsOfPlayer takes group whichGroup, player whichPlayer, filterfunc filter returns nothing", //
			"native Condition takes code func returns conditionfunc", //
			"native Filter takes code func returns filterfunc", //
			"native Player takes integer number returns player", //
			"native GetOwningPlayer takes unit whichUnit returns player", //
			"native GetPlayerId takes player whichPlayer returns integer", //
			"native IsUnitEnemy takes unit whichUnit, player whichPlayer returns boolean", //
			"native ConvertUnitState takes integer i returns unitstate", //
			"native ConvertPlayerUnitEvent takes integer i returns playerunitevent", //
			"native ConvertUnitEvent takes integer i returns unitevent", //
			"native ConvertAttackType takes integer i returns attacktype", //
			"native ConvertDamageType takes integer i returns damagetype", //
			"native ConvertWeaponType takes integer i returns weapontype", //
			"native GetUnitState takes unit whichUnit, unitstate whichUnitState returns real", //
			"native SetUnitState takes unit whichUnit, unitstate whichUnitState, real newVal returns nothing", //
			"native GetUnitTypeId takes unit whichUnit returns integer", //
			"native GetUnitUserData takes unit whichUnit returns integer", //
			"native SetUnitUserData takes unit whichUnit, integer data returns nothing", //
			"native UnitDamageTarget takes unit whichUnit, unit target, real amount, boolean attack, boolean ranged,"
					+ " attacktype attackType, damagetype damageType, weapontype weaponType returns boolean", //
			"native CreateTrigger takes nothing returns trigger", //
			"native TriggerAddAction takes trigger whichTrigger, code actionFunc returns triggeraction", //
			"native TriggerAddCondition takes trigger whichTrigger, conditionfunc condition returns triggercondition", //
			"native DisableTrigger takes trigger whichTrigger returns nothing", //
			"native TriggerEvaluate takes trigger whichTrigger returns boolean", //
			"native TriggerExecute takes trigger whichTrigger returns nothing", //
			"native TriggerRegisterPlayerUnitEvent takes trigger whichTrigger, player whichPlayer,"
					+ " playerunitevent whichPlayerUnitEvent, filterfunc filter returns event", //
			"native TriggerRegisterUnitEvent takes trigger whichTrigger, unit whichUnit, unitevent whichEvent returns event", //
			"native GetTriggerUnit takes nothing returns unit", //
			"native GetEventDamage takes nothing returns real", //
			"native GetEventDamageSource takes nothing returns unit", //
			"native IssueImmediateOrder takes unit whichUnit, string order returns boolean", //
			"native GetIssuedOrderId takes nothing returns integer", //
			"native InitHashtable takes nothing returns hashtable", //
			"native SaveInteger takes hashtable table, integer parentKey, integer childKey, integer value returns nothing", //
			"native SaveReal takes hashtable table, integer parentKey, integer childKey, real value returns nothing", //
			"native SaveUnitHandle takes hashtable table, integer parentKey, integer childKey, unit whichUnit returns boolean", //
			"native LoadInteger takes hashtable table, integer parentKey, integer childKey returns integer", //
			"native LoadReal takes hashtable table, integer parentKey, integer childKey returns real", //
			"native LoadUnitHandle takes hashtable table, integer parentKey, integer childKey returns unit", //
			"native HaveSavedInteger takes hashtable table, integer parentKey, integer childKey returns boolean", //
			"");

	/** As the systems of a map in vJass are after their compiler: arrays, functions and conditions as functions. */
	private static final String MOVING = String.join("\n", //
			"globals", //
			"    integer count = 0", //
			"    integer found = 0", //
			"    integer round = 0", //
			"    unit array who", //
			"    real array angle", //
			"    real array speed", //
			"    real array homeX", //
			"    real array homeY", //
			"    group near = null", //
			"    filterfunc living = null", //
			"    trigger step = null", //
			"    integer stepped = 0", //
			"    unit seeker = null", //
			"    unitstate life = null", //
			"endglobals", //
			"function Distance takes real ax, real ay, real bx, real by returns real", //
			"    local real dx = ax - bx", //
			"    local real dy = ay - by", //
			"    return SquareRoot(dx * dx + dy * dy)", //
			"endfunction", //
			"function IsLiving takes nothing returns boolean", //
			"    return GetUnitState(GetFilterUnit(), life) > 0.405 and GetFilterUnit() != seeker"
					+ " and IsUnitEnemy(GetFilterUnit(), GetOwningPlayer(seeker))", //
			"endfunction", //
			"function OnStep takes nothing returns boolean", //
			"    set stepped = stepped + 1", //
			"    return false", //
			"endfunction", //
			"function Move takes integer i returns nothing", //
			"    local unit u = who[i]", //
			"    local real x = GetUnitX(u) + speed[i] * Cos(angle[i])", //
			"    local real y = GetUnitY(u) + speed[i] * Sin(angle[i])", //
			"    if Distance(x, y, homeX[i], homeY[i]) > 90.0 then", //
			"        set angle[i] = angle[i] + 3.14159 / 2.0", //
			"        set angle[i] = angle[i] - R2I(angle[i] / 6.28318) * 6.28318", //
			"    else", //
			"        call SetUnitX(u, x)", //
			"        call SetUnitY(u, y)", //
			"    endif", //
			"    set u = null", //
			"endfunction", //
			"function Seek takes integer i returns nothing", //
			"    local unit u", //
			"    set seeker = who[i]", //
			"    call GroupEnumUnitsInRange(near, GetUnitX(seeker), GetUnitY(seeker), 400.0, living)", //
			"    loop", //
			"        set u = FirstOfGroup(near)", //
			"        exitwhen u == null", //
			"        call GroupRemoveUnit(near, u)", //
			"        set found = found + GetUnitUserData(u)", //
			"    endloop", //
			"    call TriggerEvaluate(step)", //
			"    set u = null", //
			"endfunction", //
			"function Tick takes nothing returns nothing", //
			"    local integer i = 0", //
			"    set round = round + 1", //
			"    loop", //
			"        exitwhen i >= count", //
			"        if i < 200 then", //
			"            call Move(i)", //
			"        endif", //
			"        if i - (i / 32) * 32 == round - (round / 32) * 32 then", //
			"            call Seek(i)", //
			"        endif", //
			"        set i = i + 1", //
			"    endloop", //
			"    if found > 1000000 then", //
			"        set found = found - 1000000", //
			"    endif", //
			"    call Tell(found + stepped)", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local integer i = 0", //
			"    set near = CreateGroup()", //
			"    set life = ConvertUnitState(0)", //
			"    set living = Filter(function IsLiving)", //
			"    set step = CreateTrigger()", //
			"    call TriggerAddCondition(step, Condition(function OnStep))", //
			"    set count = " + UNITS, //
			"    loop", //
			"        exitwhen i >= count", //
			"        set who[i] = Mage(i - (i / 2) * 2, i)", //
			"        call SetUnitUserData(who[i], i)", //
			"        set angle[i] = i * 0.37", //
			"        set speed[i] = 3.0 + (i - (i / 7) * 7)", //
			"        set homeX[i] = GetUnitX(who[i])", //
			"        set homeY[i] = GetUnitY(who[i])", //
			"        set i = i + 1", //
			"    endloop", //
			"    call TimerStart(CreateTimer(), 0.03, true, function Tick)", //
			"endfunction", //
			"");

	/** As the editor makes them: actions, conditions as functions, groups made and counted, and a hashtable for all. */
	private static final String COUNTING = String.join("\n", //
			"globals", //
			"    hashtable data = null", //
			"    integer counted = 0", //
			"    integer total = 0", //
			"    integer round = 0", //
			"    integer orders = 0", //
			"    group all = null", //
			"    unit array who", //
			"    unitstate life = null", //
			"    attacktype attack = null", //
			"    damagetype magic = null", //
			"    weapontype silent = null", //
			"    string text = \"\"", //
			"endglobals", //
			"function CountOne takes nothing returns nothing", //
			"    set counted = counted + 1", //
			"endfunction", //
			"function CountUnitsInGroup takes group g returns integer", //
			"    set counted = 0", //
			"    call ForGroup(g, function CountOne)", //
			"    return counted", //
			"endfunction", //
			"function HasLife takes nothing returns boolean", //
			"    return GetUnitState(GetFilterUnit(), life) > 0.0", //
			"endfunction", //
			"function CountOfPlayer takes integer number returns integer", //
			"    local group g = CreateGroup()", //
			"    local integer size", //
			"    call GroupEnumUnitsOfPlayer(g, Player(number), Filter(function HasLife))", //
			"    set size = CountUnitsInGroup(g)", //
			"    call DestroyGroup(g)", //
			"    set g = null", //
			"    return size", //
			"endfunction", //
			"function EachUnit takes nothing returns nothing", //
			"    local unit u = GetEnumUnit()", //
			"    local integer id = GetHandleId(u)", //
			"    local integer times = LoadInteger(data, id, 1) + 1", //
			"    call SaveInteger(data, id, 1, times)", //
			"    call SaveReal(data, id, 2, LoadReal(data, id, 2) + 0.5)", //
			"    if HaveSavedInteger(data, id, 3) then", //
			"        set total = total + LoadInteger(data, id, 3)", //
			"    endif", //
			"    if LoadUnitHandle(data, id, 4) == null then", //
			"        call SaveUnitHandle(data, id, 4, u)", //
			"    endif", //
			"    set u = null", //
			"endfunction", //
			"function Texts takes nothing returns nothing", //
			"    local integer i = 0", //
			"    set text = \"\"", //
			"    loop", //
			"        exitwhen i == 12", //
			"        set text = text + \"|cffffcc00\" + I2S(i * round) + \"|r \" + R2S(GetUnitState(who[i], life))", //
			"        set i = i + 1", //
			"    endloop", //
			"    set total = total + StringLength(text) + StringHash(SubString(text, 3, 9)) / 65536", //
			"endfunction", //
			"function Hits takes nothing returns nothing", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == 40", //
			"        call UnitDamageTarget(who[i], who[i + 41], 5.0 + i, true, false, attack, magic, silent)", //
			"        call SetUnitState(who[i + 41], life, 600.0)", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function Tick takes nothing returns nothing", //
			"    set round = round + 1", //
			"    call ForGroup(all, function EachUnit)", //
			"    set total = total + CountOfPlayer(0) - CountOfPlayer(1)", //
			"    call Texts()", //
			"    call Hits()", //
			"    call IssueImmediateOrder(who[round - (round / 90) * 90], \"stop\")", //
			"    if total > 1000000 then", //
			"        set total = total - 1000000", //
			"    endif", //
			"    call Tell(total + orders)", //
			"endfunction", //
			"function DamageConditions takes nothing returns boolean", //
			"    if not (GetEventDamage() > 0.0) then", //
			"        return false", //
			"    endif", //
			"    return true", //
			"endfunction", //
			"function DamageActions takes nothing returns nothing", //
			"    local unit source = GetEventDamageSource()", //
			"    local integer id = GetHandleId(GetTriggerUnit())", //
			"    call SaveInteger(data, id, 3, GetUnitUserData(source))", //
			"    set total = total + R2I(GetEventDamage())", //
			"    set source = null", //
			"endfunction", //
			"function OrderConditions takes nothing returns boolean", //
			"    if not (GetIssuedOrderId() == 1) then", //
			"        return false", //
			"    endif", //
			"    return true", //
			"endfunction", //
			"function OrderActions takes nothing returns nothing", //
			"    set orders = orders + 1", //
			"endfunction", //
			"function RarelyConditions takes nothing returns boolean", //
			"    return GetUnitTypeId(GetTriggerUnit()) == 17", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local integer i = 0", //
			"    local trigger hit = CreateTrigger()", //
			"    local trigger t", //
			"    set data = InitHashtable()", //
			"    set all = CreateGroup()", //
			"    set life = ConvertUnitState(0)", //
			"    set attack = ConvertAttackType(0)", //
			"    set magic = ConvertDamageType(4)", //
			"    set silent = ConvertWeaponType(0)", //
			"    loop", //
			"        exitwhen i >= " + UNITS, //
			"        set who[i] = Mage(i - (i / 2) * 2, i)", //
			"        call SetUnitUserData(who[i], i)", //
			"        call GroupAddUnit(all, who[i])", //
			"        call TriggerRegisterUnitEvent(hit, who[i], ConvertUnitEvent(52))", //
			"        set i = i + 1", //
			"    endloop", //
			"    call TriggerAddCondition(hit, Condition(function DamageConditions))", //
			"    call TriggerAddAction(hit, function DamageActions)", //
			"    set i = 0", //
			"    loop", //
			"        exitwhen i == 60", //
			"        set t = CreateTrigger()", //
			"        call TriggerRegisterPlayerUnitEvent(t, Player(i - (i / 2) * 2), ConvertPlayerUnitEvent(38), null)", //
			"        call TriggerRegisterPlayerUnitEvent(t, Player(i - (i / 2) * 2), ConvertPlayerUnitEvent(308), null)", //
			"        if i < 6 then", //
			"            call TriggerAddCondition(t, Condition(function OrderConditions))", //
			"        else", //
			"            call TriggerAddCondition(t, Condition(function RarelyConditions))", //
			"        endif", //
			"        call TriggerAddAction(t, function OrderActions)", //
			"        if i - (i / 3) * 3 == 2 then", //
			"            call DisableTrigger(t)", //
			"        endif", //
			"        set i = i + 1", //
			"    endloop", //
			"    call TimerStart(CreateTimer(), 0.05, true, function Tick)", //
			"endfunction", //
			"");

	private static final String LUA = String.join("\n", //
			"local who, angle, speed, homeX, homeY = {}, {}, {}, {}, {}", //
			"local round, found, orders = 0, 0, 0", //
			"local near = CreateGroup()", //
			"local life = ConvertUnitState(0)", //
			"local seeker, owner", //
			"local living = Filter(function()", //
			"  local u = GetFilterUnit()", //
			"  return GetUnitState(u, life) > 0.405 and u ~= seeker and IsUnitEnemy(u, owner)", //
			"end)", //
			"local data = {}", //
			"local hit = CreateTrigger()", //
			"for i = 0, " + (UNITS - 1) + " do", //
			"  local u = Mage(i % 2, i)", //
			"  who[i] = u", //
			"  SetUnitUserData(u, i)", //
			"  angle[i], speed[i], homeX[i], homeY[i] = i * 0.37, 3.0 + i % 7, GetUnitX(u), GetUnitY(u)", //
			"  data[u] = { times = 0, last = 0 }", //
			"  TriggerRegisterUnitEvent(hit, u, ConvertUnitEvent(52))", //
			"end", //
			"TriggerAddCondition(hit, Condition(function() return GetEventDamage() > 0.0 end))", //
			"TriggerAddAction(hit, function()", //
			"  local d = data[GetTriggerUnit()]", //
			"  d.times = d.times + 1", //
			"  d.last = GetUnitUserData(GetEventDamageSource())", //
			"end)", //
			"for i = 0, 59 do", //
			"  local t = CreateTrigger()", //
			"  TriggerRegisterPlayerUnitEvent(t, Player(i % 2), ConvertPlayerUnitEvent(38), nil)", //
			"  TriggerRegisterPlayerUnitEvent(t, Player(i % 2), ConvertPlayerUnitEvent(308), nil)", //
			"  TriggerAddCondition(t, Condition(function() return GetUnitTypeId(GetTriggerUnit()) == i end))", //
			"  TriggerAddAction(t, function() orders = orders + 1 end)", //
			"  if i % 3 == 2 then DisableTrigger(t) end", //
			"end", //
			"local attack, magic, silent = ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0)", //
			"TimerStart(CreateTimer(), 0.03, true, function()", //
			"  round = round + 1", //
			"  for i = 0, math.min(" + UNITS + ", 200) - 1 do", //
			"    local u = who[i]", //
			"    local x, y = GetUnitX(u) + speed[i] * Cos(angle[i]), GetUnitY(u) + speed[i] * Sin(angle[i])", //
			"    local dx, dy = x - homeX[i], y - homeY[i]", //
			"    if SquareRoot(dx * dx + dy * dy) > 90.0 then", //
			"      angle[i] = (angle[i] + 1.570795) % 6.28318", //
			"    else", //
			"      SetUnitX(u, x)", //
			"      SetUnitY(u, y)", //
			"    end", //
			"  end", //
			"  for i = round % 32, " + (UNITS - 1) + ", 32 do", //
			"    seeker = who[i]", //
			"    owner = GetOwningPlayer(seeker)", //
			"    GroupEnumUnitsInRange(near, GetUnitX(seeker), GetUnitY(seeker), 400.0, living)", //
			"    ForGroup(near, function() found = found + GetUnitUserData(GetEnumUnit()) end)", //
			"  end", //
			"  for i = 0, 19 do", //
			"    local target = who[i + 41]", //
			"    UnitDamageTarget(who[i], target, 5.0 + i, true, false, attack, magic, silent)", //
			"    SetUnitState(target, life, 600.0)", //
			"    found = found + data[target].last", //
			"  end", //
			"  local text = ''", //
			"  for i = 0, 11 do", //
			"    text = text .. '|cffffcc00' .. I2S(i * round) .. '|r ' .. R2S(GetUnitState(who[i], life))", //
			"  end", //
			"  found = (found + #text) % 1000000", //
			"  IssueImmediateOrder(who[round % 90], 'stop')", //
			"  Tell(found + orders)", //
			"end)", //
			"");

	/** The number of calls, the time and the bytes of each function, without those of the functions it runs. */
	static final class FunctionCosts implements ScriptWatch {
		private final Map<String, long[]> costs = new HashMap<>();
		/** Of each call that runs: the time and the bytes of what it called, its bytes and its time at the start. */
		private final long[][] open = new long[64][4];
		private int depth;

		@Override
		public void run(final JassInstruction instruction, final JassThread thread) {
			if (!(instruction instanceof NativeInstruction)) {
				instruction.run(thread);
				return;
			}
			final String name = thread.globalScope.getNativeById(((NativeInstruction) instruction).getNativeId())
					.getName();
			beforeNative();
			instruction.run(thread);
			afterNative(null, name, 0);
		}

		@Override
		public long beforeNative() {
			final long[] call = this.open[this.depth++];
			call[0] = 0;
			call[1] = 0;
			call[2] = allocatedBytes();
			call[3] = System.nanoTime();
			return 0;
		}

		@Override
		public void afterNative(final String function, final String nativeName, final long before) {
			final long now = System.nanoTime();
			final long bytes = allocatedBytes();
			final long[] call = this.open[--this.depth];
			final long[] cost = this.costs.computeIfAbsent(nativeName, name -> new long[3]);
			cost[0]++;
			cost[1] += now - call[3] - call[0];
			cost[2] += bytes - call[2] - call[1];
			if (this.depth > 0) {
				this.open[this.depth - 1][0] += System.nanoTime() - call[3];
				this.open[this.depth - 1][1] += allocatedBytes() - call[2];
			}
		}

		String top(final int count, final int steps) {
			final StringBuilder text = new StringBuilder();
			final List<Map.Entry<String, long[]>> sorted = new ArrayList<>(this.costs.entrySet());
			sorted.sort((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]));
			for (final Map.Entry<String, long[]> entry : sorted.subList(0, Math.min(count, sorted.size()))) {
				final long[] cost = entry.getValue();
				text.append(String.format("  %-28s %8.1f calls %8.1f us %9.0f bytes a step, %6.0f ns %5.0f bytes a call%n",
						entry.getKey(), cost[0] / (double) steps, cost[1] / 1e3 / steps, cost[2] / (double) steps,
						cost[1] / (double) cost[0], cost[2] / (double) cost[0]));
			}
			return text.toString();
		}
	}

	static long allocatedBytes() {
		return THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	/** A game that runs one of the scripts. */
	static final class Played implements AutoCloseable {
		private final NativeTestWorld world = new NativeTestWorld(true);
		private final List<CUnit> units = new ArrayList<>();
		private final LuaEnvironment lua;
		private final LocalUiLink link = (LocalUiLink) TestObjects.get(TestObjects.get(this.world.viewer, "simThread"),
				"localUi");
		private final Collection<?> calls = (Collection<?>) TestObjects.get(this.link, "waiting");
		private final Collection<?> commands = (Collection<?>) TestObjects.get(this.link.commands(), "waiting");
		private long told;
		private int tellings;

		Played(final String jass, final String luaText) throws Exception {
			this(jass, luaText, false);
		}

		Played(final String jass, final String luaText, final boolean draws) throws Exception {
			this(jass, luaText, draws, draws ? DRAWING_UNITS : UNITS);
		}

		Played(final String jass, final String luaText, final boolean draws, final int unitCount) throws Exception {
			if (draws) {
				drawnThings();
			}
			this.world.program.getJassNativeManager().createNative("Mage", (arguments, globals, scope) -> {
				final int place = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
				final CUnit unit = this.world.game.createUnit(War3ID.fromString("x006"),
						arguments.get(0).visit(IntegerJassValueVisitor.getInstance()), 200 + ((place % 32) * 112),
						200 + ((place / 32) * 112), 270);
				this.units.add(unit);
				return new HandleJassValue(globals.getHandleType("unit"), unit);
			});
			final HandleJassValue[] players = new HandleJassValue[10];
			for (int i = 0; i < players.length; i++) {
				players[i] = new HandleJassValue(this.world.program.getGlobalScope().getHandleType("player"),
						this.world.game.getPlayer(i));
			}
			this.world.program.getJassNativeManager().createNative("Player", (arguments, globals,
					scope) -> players[arguments.get(0).visit(IntegerJassValueVisitor.getInstance())]);
			this.world.program.getJassNativeManager().createNative("GetPlayerId", (arguments, globals,
					scope) -> IntegerJassValue.of(arguments.get(0).visit(ObjectJassValueVisitor.<CPlayer>getInstance()).getId()));
			this.world.program.getJassNativeManager().createNative("Tree", (arguments, globals, scope) -> {
				final CDestructable tree = this.world.tree();
				TestObjects.set(tree, "x", arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue());
				TestObjects.set(tree, "y", arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue());
				this.world.game.getWorldCollision().addDestructable(tree);
				return new HandleJassValue(globals.getHandleType("destructable"), tree);
			});
			this.world.program.getJassNativeManager().createNative("Tell", (arguments, globals, scope) -> {
				this.told = (this.told * 31) + arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
				this.tellings++;
				return null;
			});
			registerConversions(this.world);
			new SmashJassParser(new StringReader(DECLARED + jass)).scanAndParse("cost.j", this.world.program);
			this.world.program.initialize();
			final GlobalScope globals = this.world.program.getGlobalScope();
			if (luaText == null) {
				this.lua = null;
				globals.runThreadUntilSleep(
						globals.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
			}
			else {
				final Method host = Jass2.class.getDeclaredMethod("luaHost", War3MapViewer.class, CSimulation.class,
						WarsmashUI.class);
				host.setAccessible(true);
				this.lua = new LuaEnvironment(globals,
						(LuaEnvironment.Host) host.invoke(null, this.world.viewer, this.world.game, null));
				this.lua.runNow(this.lua.loadChunk(luaText.getBytes(StandardCharsets.UTF_8), "cost.lua"));
			}
			assertEquals(unitCount, this.units.size());
		}

		private void drawnThings() {
			final GlobalScope types = this.world.program.getGlobalScope();
			types.getHandleType("unit").setSuperType(types.getHandleType("widget"));
			final Object draws = TestObjects.get(this.world.game, "simulationRenderController");
			TestObjects.set(this.world.game, "simulationRenderController",
					Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
							(proxy, method, args) -> method.getName().equals("createTextTag")
									? new TextTag(new Vector3(), new Vector2(), "", new Color(), 100, 0, 20, -1)
									: method.invoke(draws, args)));
			// no sound file is there
			final War3Map map = TestObjects.allocate(War3Map.class);
			final DataSource nothing = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { DataSource.class }, (proxy, method, args) -> method.getReturnType() == boolean.class
							? false : method.getReturnType() == DataSource.class ? proxy : null);
			TestObjects.set(map, "dataSource", nothing);
			TestObjects.set(this.world.viewer, "mapMpq", map);
			this.world.interfaceAnswers.put("createScriptDialog",
					args -> new CScriptDialog((GlobalScope) args[0], null, null));
			this.world.interfaceAnswers.put("createScriptDialogButton",
					args -> new CScriptDialogButton(null, null, (String) args[1], (Character) args[2]));
			for (int i = 0; i < 40; i++) {
				this.world.game.createItem(War3ID.fromString("xi02"), 300 + (i * 40), 1500);
				final CDestructable tree = this.world.tree();
				this.world.game.getWorldCollision().addDestructable(tree);
			}
		}

		static void registerConversions(final NativeTestWorld world) throws Exception {
			final JassProgram program = world.program;
			final GlobalScope globals = program.getGlobalScope();
			final List<Object> values = new ArrayList<>();
			values.add(program);
			for (final String type : ScriptBenchWorld.VALUE_TYPES) {
				values.add(globals.getTypes().containsKey(type) ? globals.getHandleType(type)
						: globals.registerHandleType(type));
			}
			values.add(world.viewer.getGameData().getRaceManager());
			for (final Method method : ConversionNatives.class.getDeclaredMethods()) {
				if (method.getName().equals("registerTypingNatives")) {
					method.invoke(null, values.toArray());
				}
			}
			ConversionNatives.registerConversionAndStringNatives(program, world.viewer.getGameUI());
		}

		void run(final int steps) {
			for (int i = 0; i < steps; i++) {
				this.world.game.update();
				// a frame carries out what the step told it, which takes much more than the test world has
				this.calls.clear();
				this.commands.clear();
			}
		}

		/** What the handles and Lua hold. */
		String held() {
			return "next handle " + this.world.game.getHandleIdAllocator().getNextHandleId()
					+ (this.lua == null ? "" : ", Lua " + this.lua.statistics());
		}

		void watch(final ScriptWatch watch) {
			this.world.program.getGlobalScope().setScriptWatch(watch);
		}

		/** What the script told, where the units are and which handle numbers were given. */
		String outcome() {
			long places = 0;
			for (final CUnit unit : this.units) {
				places = (places * 31) + Float.floatToIntBits(unit.getX());
				places = (places * 31) + Float.floatToIntBits(unit.getY());
				places = (places * 31) + Float.floatToIntBits(unit.getLife());
			}
			return this.tellings + " " + this.told + " " + places + " "
					+ this.world.game.getHandleIdAllocator().getNextHandleId();
		}

		@Override
		public void close() {
			if (this.lua != null) {
				this.lua.close();
			}
		}
	}

	private static void measure(final String name, final String jass, final String lua, final int byteLimit)
			throws Exception {
		measure(name, jass, lua, false, byteLimit);
	}

	private static void measure(final String name, final String jass, final String lua, final boolean draws,
			final int byteLimit) throws Exception {
		final String outcome;
		final long bytes;
		try (Played game = new Played(jass, lua, draws)) {
			game.run(WARM_UP + (draws ? ScriptCostDrawing.FILLING_STEPS : 0));
			final long bytesBefore = allocatedBytes();
			long time = 0;
			long quietest = Long.MAX_VALUE;
			for (int part = 0; part < PARTS; part++) {
				final long start = System.nanoTime();
				game.run(STEPS / PARTS);
				final long partTime = System.nanoTime() - start;
				time += partTime;
				quietest = Math.min(quietest, partTime);
			}
			bytes = (allocatedBytes() - bytesBefore) / STEPS;
			outcome = game.outcome();
			assertTrue(game.tellings > (STEPS / 4), outcome);
			System.out.printf("%s: %.1f us (%.1f in the quietest part), %d bytes a step; %s%n", name, time / 1e3 / STEPS,
					(quietest * PARTS) / 1e3 / STEPS, bytes, outcome);
			if (FULL) {
				System.out.print(ScriptCostSamples.of(() -> game.run(STEPS)));
			}
		}
		try (Played game = new Played(jass, lua, draws)) {
			final FunctionCosts costs = new FunctionCosts();
			game.run(WARM_UP + (draws ? ScriptCostDrawing.FILLING_STEPS : 0));
			game.world.program.getGlobalScope().setScriptWatch(costs);
			game.run(STEPS);
			assertEquals(outcome, game.outcome(), "the same game when it is watched");
			if (FULL) {
				System.out.print(costs.top(20, STEPS));
			}
		}
		if (!FULL) {
			assertTrue(bytes <= byteLimit, name + " takes " + bytes + " bytes a step, more than " + byteLimit);
		}
	}

	@Test
	void unitsMovedByATimer() throws Exception {
		measure("moving", MOVING, null, 125000);
	}

	@Test
	void groupsCountedTablesTextsAndDamage() throws Exception {
		measure("counting", COUNTING, null, 230000);
	}

	@Test
	void theSameInLua() throws Exception {
		measure("lua", "", LUA, 390000);
	}

	@Test
	void boardsTextsTimersDummiesAndEffects() throws Exception {
		measure("drawing", ScriptCostDrawing.DECLARED + ScriptCostDrawing.JASS, null, true, 290000);
	}

	@Test
	void boardsTextsTimersDummiesAndEffectsInLua() throws Exception {
		measure("luadrawing", ScriptCostDrawing.DECLARED, ScriptCostDrawing.LUA, true, 290000);
	}

	/** What a script that draws and stores leaves in memory: as much after a while as before it. */
	private static void stays(final String name, final String jass, final String lua, final long mostBytes)
			throws Exception {
		try (Played game = new Played(jass, lua, true)) {
			game.run(ScriptCostDrawing.FILLING_STEPS + (FULL ? 5 * STEPS_A_MINUTE : 500));
			// in files, for a table of all classes is a megabyte that would count itself
			final Path before = Files.createTempFile("held", ".txt");
			final Path after = Files.createTempFile("held", ".txt");
			try {
				// what Java keeps for good to read and print a table is not the game's
				writeHeld(before);
				String.format("%+d%s", new Growth(before, before).bytes, name);
				writeHeld(before);
				Growth last = null;
				for (int part = 0; part < (FULL ? 5 : 2); part++) {
					final int handles = game.world.game.getHandleIdAllocator().getNextHandleId();
					game.run(FULL ? 5 * STEPS_A_MINUTE : 1000);
					writeHeld(after);
					last = new Growth(before, after);
					System.out.printf("%s: %+d bytes stay, %+d handle numbers, texts %d%n%s%n", name, last.bytes,
							game.world.game.getHandleIdAllocator().getNextHandleId() - handles,
							game.world.game.getScriptTextTags().size(), last.dearest);
					Files.copy(after, before, StandardCopyOption.REPLACE_EXISTING);
				}
				if (!FULL) {
					assertTrue(last.bytes <= mostBytes,
							name + " keeps " + last.bytes + " bytes, more than " + mostBytes + ":\n" + last.dearest);
				}
			}
			finally {
				Files.delete(before);
				Files.delete(after);
			}
		}
	}

	/** What more there is in the second of two tables of {@link #writeHeld}. */
	private static final class Growth {
		private final long bytes;
		/** The ten classes that grew most. */
		private final String dearest;

		private Growth(final Path before, final Path after) throws Exception {
			final Map<String, long[]> had = held(before);
			final List<Map.Entry<String, long[]>> grown = new ArrayList<>();
			long more = 0;
			for (final Map.Entry<String, long[]> entry : held(after).entrySet()) {
				if (entry.getKey().contains("FillerElement")) {
					continue;
				}
				final long[] was = had.getOrDefault(entry.getKey(), new long[2]);
				entry.getValue()[0] -= was[0];
				entry.getValue()[1] -= was[1];
				more += entry.getValue()[1];
				grown.add(entry);
			}
			grown.sort((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]));
			final StringBuilder text = new StringBuilder();
			for (final Map.Entry<String, long[]> entry : grown.subList(0, Math.min(10, grown.size()))) {
				text.append(String.format("  %+d %s, %+d bytes%n", entry.getValue()[0], entry.getKey(), entry.getValue()[1]));
			}
			this.bytes = more;
			this.dearest = text.toString();
		}
	}

	/** Writes down the objects in memory after a collection: by class, how many and their bytes. */
	private static void writeHeld(final Path file) throws Exception {
		Files.write(file, ((String) ManagementFactory.getPlatformMBeanServer().invoke(
				new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
				new Object[] { new String[0] }, new String[] { String[].class.getName() }))
						.getBytes(StandardCharsets.UTF_8));
	}

	private static Map<String, long[]> held(final Path file) throws Exception {
		final Map<String, long[]> held = new HashMap<>();
		for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
			final String[] parts = line.trim().split("\\s+");
			if ((parts.length >= 4) && parts[0].endsWith(":")) {
				final long[] counts = held.computeIfAbsent(parts[3], type -> new long[2]);
				counts[0] += Long.parseLong(parts[1]);
				counts[1] += Long.parseLong(parts[2]);
			}
		}
		return held;
	}

	/**
	 * Arguments: the case and the most bytes. The count of what is in memory knows no threads, so what the threads of
	 * other tests hold would count too: the case has a Java machine of its own.
	 */
	public static void main(final String[] args) throws Exception {
		final NoSurvivedErrors errors = new NoSurvivedErrors();
		final ExtensionContext context = (ExtensionContext) Proxy.newProxyInstance(ScriptCostTest.class.getClassLoader(),
				new Class<?>[] { ExtensionContext.class }, (proxy, method, given) -> {
					switch (method.getName()) {
					case "getRequiredTestClass":
						return ScriptCostTest.class;
					case "getRequiredTestMethod":
						return ScriptCostTest.class.getDeclaredMethod("main", String[].class);
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
		errors.beforeEach(context);
		final long mostBytes = Long.parseLong(args[1]);
		switch (args[0]) {
		case "drawing":
			stays(args[0], ScriptCostDrawing.DECLARED + ScriptCostDrawing.JASS, null, mostBytes);
			break;
		case "luadrawing":
			stays(args[0], ScriptCostDrawing.DECLARED, ScriptCostDrawing.LUA, mostBytes);
			break;
		case "leaving":
			stays(args[0], ScriptCostDrawing.DECLARED + ScriptCostDrawing.LEAVING, null, mostBytes);
			break;
		case "lualeaving":
			stays(args[0], ScriptCostDrawing.DECLARED, ScriptCostDrawing.LEAVING_IN_LUA, mostBytes);
			break;
		default:
			throw new IllegalArgumentException(args[0]);
		}
		errors.afterEach(context);
		System.out.println(DONE);
		System.exit(0);
	}

	private static final String DONE = "nothing more than that stays";

	@TempDir
	private Path folder;

	private void staysInItsOwnMachine(final String name, final long mostBytes) throws Exception {
		final File out = this.folder.resolve("out.txt").toFile();
		final List<String> command = new ArrayList<>();
		command.add(new File(System.getProperty("java.home"), "bin/java").getPath());
		// Three of four collections leave gaps of dead objects, which Java 17 counts as int arrays: 1.3 MB of them here.
		command.addAll(Arrays.asList("-Xmx1g", "-XX:+UseSerialGC", "-XX:MarkSweepAlwaysCompactCount=1", "-cp",
				System.getProperty("java.class.path")));
		final String lua = System.getProperty("warsmash.lua.native");
		if (lua != null) {
			command.add("-Dwarsmash.lua.native=" + lua);
		}
		command.addAll(Arrays.asList(ScriptCostTest.class.getName(), name, Long.toString(mostBytes)));
		final Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(out).start();
		try {
			assertTrue(process.waitFor(FULL ? 60 : 5, TimeUnit.MINUTES), name + " takes too long");
		}
		finally {
			process.destroyForcibly();
		}
		final String text = new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8);
		System.out.println(text);
		assertEquals(0, process.exitValue(), text);
		assertTrue(text.contains(DONE), text);
	}

	@Test
	void nothingOfTheDrawnThingsStays() throws Exception {
		staysInItsOwnMachine("drawing", 600000);
	}

	/** A few thousand notes of destroyed things wait to be cleaned out together; over a long game they do not grow. */
	@Test
	void nothingOfTheDrawnThingsStaysInLua() throws Exception {
		staysInItsOwnMachine("luadrawing", 2000000);
	}

	/** Groups and points the script forgot are the memory's again; their handle numbers stay taken, as in the game. */
	@Test
	void whatAScriptForgotDoesNotStay() throws Exception {
		staysInItsOwnMachine("leaving", 600000);
	}

	/** A Lua script holds them for good; the texts it made go. */
	@Test
	void onlyTheThingsAScriptForgotStayInLua() throws Exception {
		staysInItsOwnMachine("lualeaving", 4000000);
	}
}

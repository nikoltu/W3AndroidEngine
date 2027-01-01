// Six hundred casters a minute, each made for one spell whose level and damage are set for this cast alone.
globals
hashtable table = null
group near = null
timer clock = null
integer made = 0
integer refused = 0
integer casts = 0
integer hits = 0
integer killed = 0
integer way = 0
integer array castsOf
integer array hitsOf
endglobals
function IsTarget takes nothing returns boolean
return GetWidgetLife(GetFilterUnit()) > 0.405
endfunction
function Fresh takes nothing returns nothing
local integer have = 0
call GroupEnumUnitsOfPlayer(near, Player(1), Filter(function IsTarget))
loop
exitwhen FirstOfGroup(near) == null
call GroupRemoveUnit(near, FirstOfGroup(near))
set have = have + 1
endloop
loop
exitwhen have >= 10
call CreateUnit(Player(1), 'x001', GetRandomReal(1500.0, 2500.0), GetRandomReal(1500.0, 2500.0), 0.0)
set have = have + 1
endloop
endfunction
function Cast takes nothing returns nothing
local unit target = null
local unit d = null
local integer id = 0
local integer level = GetRandomInt(1, 3)
local real amount = I2R(GetRandomInt(10, 90))
local ability a = null
local boolean ok = false
set way = way + 1
if way > 5 then
set way = 0
endif
call GroupEnumUnitsInRange(near, GetRandomReal(1500.0, 2500.0), GetRandomReal(1500.0, 2500.0), 500.0, Filter(function IsTarget))
set target = FirstOfGroup(near)
if target != null then
set made = made + 1
set d = CreateUnit(Player(0), 'x0d1', GetUnitX(target), GetUnitY(target), 0.0)
set id = GetHandleId(d)
if HaveSavedInteger(table, id, 0) then
call Say("WRONG the id of a caster that is gone")
endif
if way == 2 then
call ShowUnit(d, false)
endif
if way != 5 then
call SaveInteger(table, id, 0, way)
call SaveReal(table, id, 1, amount)
endif
if way == 1 or way == 4 then
call UnitAddAbility(d, 'AHtc')
call SetUnitAbilityLevel(d, 'AHtc', level)
set a = BlzGetUnitAbility(d, 'AHtc')
call BlzSetAbilityRealLevelField(a, ConvertAbilityRealLevelField('Htc1'), level - 1, amount)
set ok = IssueImmediateOrder(d, "thunderclap")
else
call UnitAddAbility(d, 'AHtb')
call SetUnitAbilityLevel(d, 'AHtb', level)
if GetUnitAbilityLevel(d, 'AHtb') != level then
call Say("WRONG level " + I2S(GetUnitAbilityLevel(d, 'AHtb')) + " for " + I2S(level))
endif
set a = BlzGetUnitAbility(d, 'AHtb')
call BlzSetAbilityRealLevelField(a, ConvertAbilityRealLevelField('Htb1'), level - 1, amount)
if BlzGetAbilityRealLevelField(a, ConvertAbilityRealLevelField('Htb1'), level - 1) != amount then
call Say("WRONG field")
endif
set ok = IssueTargetOrder(d, "thunderbolt", target)
endif
if not ok then
set refused = refused + 1
endif
if way == 5 then
call RemoveUnit(d)
else
call UnitApplyTimedLife(d, 'BTLF', 1.0)
endif
endif
set a = null
set d = null
set target = null
endfunction
function OnCast takes nothing returns nothing
local integer w = LoadInteger(table, GetHandleId(GetTriggerUnit()), 0)
set casts = casts + 1
set castsOf[w] = castsOf[w] + 1
endfunction
function OnDamage takes nothing returns nothing
local integer id = GetHandleId(GetEventDamageSource())
local real wanted = 0.0
if GetUnitTypeId(GetEventDamageSource()) == 'x0d1' then
if not HaveSavedInteger(table, id, 0) then
set hitsOf[5] = hitsOf[5] + 1
return
endif
set wanted = LoadReal(table, id, 1)
if GetEventDamage() - wanted > 0.01 or wanted - GetEventDamage() > 0.01 then
call Say("WRONG damage " + R2S(GetEventDamage()) + " for " + R2S(wanted))
endif
set hits = hits + 1
set hitsOf[LoadInteger(table, id, 0)] = hitsOf[LoadInteger(table, id, 0)] + 1
endif
endfunction
function Bury takes nothing returns nothing
local unit u = GetTriggerUnit()
local integer id = GetHandleId(u)
if GetUnitTypeId(u) == 'x0d1' then
call TriggerSleepAction(3.0)
call FlushChildHashtable(table, id)
call RemoveUnit(u)
else
set killed = killed + 1
endif
set u = null
endfunction
function Report takes nothing returns nothing
local integer i = 0
call Say("made " + I2S(made) + " refused " + I2S(refused) + " casts " + I2S(casts) + " hits " + I2S(hits) + " killed " + I2S(killed))
loop
exitwhen i > 5
call Say("way " + I2S(i) + " casts " + I2S(castsOf[i]) + " hits " + I2S(hitsOf[i]))
set i = i + 1
endloop
endfunction
function OnEvent takes integer p, integer number, code c returns nothing
local trigger t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(number), null)
call TriggerAddAction(t, c)
set t = null
endfunction
function main takes nothing returns nothing
set table = InitHashtable()
set near = CreateGroup()
call OnEvent(0, 274, function OnCast)
call OnEvent(1, 315, function OnDamage)
call OnEvent(0, 20, function Bury)
call OnEvent(1, 20, function Bury)
call Fresh()
call TimerStart(CreateTimer(), 0.1, true, function Cast)
call TimerStart(CreateTimer(), 1.0, true, function Fresh)
call TimerStart(CreateTimer(), 10.0, true, function Report)
endfunction

// The damage engine: every hit goes through both events, which change, block, multiply, return and prevent it.
globals
integer depth = 0
integer hits = 0
integer crits = 0
integer blocked = 0
integer returned = 0
integer prevented = 0
integer stolen = 0
integer slain = 0
integer died = 0
integer expected = 0
unit pole = null
unit burner = null
real poleTook = 0.0
group burning = null
endglobals
function Hit takes unit source, unit target, real amount returns nothing
call UnitDamageTarget(source, target, amount, true, false, ConvertAttackType(5), ConvertDamageType(26), null)
endfunction
function Damaging takes nothing returns nothing
local real amount = GetEventDamage()
local integer mark = GetUnitUserData(BlzGetEventDamageTarget())
local integer dice = GetRandomInt(1, 12)
if mark == 7 and dice < 9 then
call BlzSetEventDamage(0.0)
set blocked = blocked + 1
if GetEventDamage() != 0.0 then
call Say("WRONG blocked")
endif
elseif dice == 1 then
call BlzSetEventDamage(amount * 2.5)
set crits = crits + 1
elseif dice == 2 then
call BlzSetEventAttackType(ConvertAttackType(5))
call BlzSetEventDamageType(ConvertDamageType(26))
if BlzGetEventDamageType() != ConvertDamageType(26) then
call Say("WRONG type")
endif
endif
endfunction
function Damaged takes nothing returns nothing
local real amount = GetEventDamage()
local unit source = GetEventDamageSource()
local unit target = GetTriggerUnit()
local integer mark = GetUnitUserData(target)
set hits = hits + 1
if target == burner then
call SetWidgetLife(burner, 50000.0)
elseif target == pole then
set poleTook = poleTook + amount
elseif amount > 0.0 then
if BlzGetEventIsAttack() and GetWidgetLife(source) > 0.405 then
call SetWidgetLife(source, GetWidgetLife(source) + amount * 0.2)
set stolen = stolen + 1
endif
if mark == 3 and depth < 4 and source != null then
set depth = depth + 1
call Hit(target, source, amount * 0.5)
set depth = depth - 1
set returned = returned + 1
if GetEventDamage() != amount or GetTriggerUnit() != target or GetEventDamageSource() != source then
call Say("WRONG the event after the one inside it")
endif
endif
if amount >= GetWidgetLife(target) - 0.405 and mark == 5 then
call BlzSetEventDamage(0.0)
call SetUnitUserData(target, 0)
call SetWidgetLife(target, 300.0)
set prevented = prevented + 1
elseif GetRandomInt(1, 150) == 1 then
call KillUnit(target)
set slain = slain + 1
endif
endif
set source = null
set target = null
endfunction
function Place takes integer side returns nothing
local integer kind = 'x001'
local unit u
if GetRandomInt(1, 3) == 1 then
set kind = 'x004'
endif
set u = CreateUnit(Player(side), kind, 1800.0 + 400.0 * side, GetRandomReal(1600.0, 2400.0), 0.0)
call SetUnitUserData(u, GetRandomInt(1, 7))
call IssuePointOrder(u, "attack", 2200.0 - 400.0 * side, 2000.0)
set u = null
endfunction
function Died takes nothing returns nothing
local integer side = GetPlayerId(GetOwningPlayer(GetTriggerUnit()))
if GetWidgetLife(GetTriggerUnit()) > 0.405 then
call Say("WRONG dead with life")
endif
set died = died + 1
call TriggerSleepAction(1.0)
call Place(side)
endfunction
function ManyHits takes nothing returns nothing
local real before = 0.0
local real lost = 0.0
local integer i = 0
call SetWidgetLife(pole, 50000.0)
set before = GetWidgetLife(pole)
set poleTook = 0.0
loop
exitwhen i == 40
call Hit(burner, pole, GetRandomReal(1.0, 30.0))
set i = i + 1
endloop
set lost = before - GetWidgetLife(pole)
if lost - poleTook > 0.5 or poleTook - lost > 0.5 or lost < 40.0 then
call Say("WRONG lost " + R2S(lost) + " told " + R2S(poleTook))
endif
endfunction
function BurnOne takes nothing returns nothing
call Hit(burner, GetEnumUnit(), 4.0)
endfunction
function IsFighter takes nothing returns boolean
return GetFilterUnit() != pole and GetFilterUnit() != burner and GetWidgetLife(GetFilterUnit()) > 0.405
endfunction
function Burn takes nothing returns nothing
call GroupEnumUnitsInRange(burning, 2000.0, 2000.0, 500.0, Filter(function IsFighter))
call ForGroup(burning, function BurnOne)
call GroupClear(burning)
endfunction
function Report takes nothing returns nothing
call Say("hits " + I2S(hits) + " crits " + I2S(crits) + " blocked " + I2S(blocked) + " returned " + I2S(returned) + " stolen " + I2S(stolen))
call Say("prevented " + I2S(prevented) + " slain " + I2S(slain) + " died " + I2S(died) + " depth " + I2S(depth))
endfunction
function OnEvent takes integer number, code c returns nothing
local trigger t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(number), null)
call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(number), null)
call TriggerAddAction(t, c)
set t = null
endfunction
function main takes nothing returns nothing
local integer i = 0
set burning = CreateGroup()
set pole = CreateUnit(Player(1), 'x0p1', 3500.0, 3500.0, 0.0)
set burner = CreateUnit(Player(0), 'x0p1', 3500.0, 500.0, 0.0)
call OnEvent(315, function Damaging)
call OnEvent(308, function Damaged)
call OnEvent(20, function Died)
loop
exitwhen i == 10
call Place(0)
call Place(1)
set i = i + 1
endloop
call TimerStart(CreateTimer(), 1.0, true, function ManyHits)
call TimerStart(CreateTimer(), 0.5, true, function Burn)
call TimerStart(CreateTimer(), 10.0, true, function Report)
endfunction

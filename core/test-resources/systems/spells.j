// Spells of a script's own: a channelled one, buffs that are hidden auras, one inside a switched off book, and jumps.
globals
hashtable table = null
group near = null
group marked = null
unit array casters
integer array wavesLeft
timer array clocks
boolean array channels
integer effects = 0
integer finished = 0
integer endings = 0
integer broken = 0
integer pulses = 0
integer struck = 0
integer marks = 0
integer renewed = 0
integer faded = 0
integer seen = 0
integer booked = 0
integer jumps = 0
integer landed = 0
integer killed = 0
unit array jumper
integer array high
integer jumpers = 0
endglobals
function IsAlive takes nothing returns boolean
return GetWidgetLife(GetFilterUnit()) > 0.405 and GetUnitAbilityLevel(GetFilterUnit(), 'Aloc') == 0
endfunction
function NumberOf takes unit u returns integer
if u == casters[0] then
return 0
elseif u == casters[1] then
return 1
endif
return -1
endfunction
function Fade takes unit u returns nothing
local integer id = GetHandleId(u)
if not IsUnitInGroup(u, marked) then
call Say("WRONG a buff ends twice")
endif
call UnitRemoveAbility(u, 'Axau')
call UnitRemoveAbility(u, 'Bxau')
if GetUnitAbilityLevel(u, 'Axau') > 0 or GetUnitAbilityLevel(u, 'Bxau') > 0 then
call Say("WRONG a buff taken away is there")
endif
call GroupRemoveUnit(marked, u)
call FlushChildHashtable(table, id)
set faded = faded + 1
endfunction
function Mark takes unit u, integer ticks returns nothing
local integer id = GetHandleId(u)
if IsUnitInGroup(u, marked) then
set renewed = renewed + 1
else
if HaveSavedInteger(table, id, 0) then
call Say("WRONG the time of a unit that is gone")
endif
call UnitAddAbility(u, 'Axau')
call UnitMakeAbilityPermanent(u, true, 'Axau')
call GroupAddUnit(marked, u)
call SaveInteger(table, id, 1, 0)
set marks = marks + 1
endif
call SaveInteger(table, id, 0, ticks)
endfunction
function Tick takes nothing returns nothing
local unit u = GetEnumUnit()
local integer id = GetHandleId(u)
local integer ticks = LoadInteger(table, id, 0) - 1
local integer old = LoadInteger(table, id, 1) + 1
call SaveInteger(table, id, 0, ticks)
call SaveInteger(table, id, 1, old)
if GetWidgetLife(u) < 0.405 or ticks <= 0 then
call Fade(u)
elseif old > 8 then
if GetUnitAbilityLevel(u, 'Bxau') == 0 then
call Say("WRONG a hidden aura without its buff")
else
set seen = seen + 1
endif
endif
set u = null
endfunction
function Ticks takes nothing returns nothing
call ForGroup(marked, function Tick)
endfunction
function Pulse takes nothing returns nothing
local timer t = GetExpiredTimer()
local integer n = 0
local unit u = null
if t == clocks[1] then
set n = 1
endif
set pulses = pulses + 1
if not channels[n] then
call Say("WRONG a wave after the end")
endif
call GroupEnumUnitsInRange(near, GetUnitX(casters[n]), GetUnitY(casters[n]), 500.0, Filter(function IsAlive))
loop
set u = FirstOfGroup(near)
exitwhen u == null
call GroupRemoveUnit(near, u)
if IsUnitEnemy(u, Player(n)) then
set struck = struck + 1
call UnitDamageTarget(casters[n], u, 15.0, false, true, ConvertAttackType(0), ConvertDamageType(4), null)
if GetWidgetLife(u) > 0.405 then
call Mark(u, GetRandomInt(10, 40))
endif
endif
endloop
set wavesLeft[n] = wavesLeft[n] - 1
if wavesLeft[n] == 0 then
call PauseTimer(t)
endif
set t = null
endfunction
function Effect takes nothing returns nothing
local integer n = NumberOf(GetTriggerUnit())
if GetSpellAbilityId() == 'Axch' then
if channels[n] then
call Say("WRONG two at once")
endif
set channels[n] = true
set effects = effects + 1
set wavesLeft[n] = 5
call TimerStart(clocks[n], 0.5, true, function Pulse)
endif
endfunction
function Finishes takes nothing returns nothing
if GetSpellAbilityId() == 'Axch' then
set finished = finished + 1
if not channels[NumberOf(GetTriggerUnit())] then
call Say("WRONG finished after its end")
endif
endif
endfunction
function Ends takes nothing returns nothing
local integer n = NumberOf(GetTriggerUnit())
if GetSpellAbilityId() == 'Axch' then
if channels[n] then
set endings = endings + 1
if wavesLeft[n] > 0 then
set broken = broken + 1
endif
endif
set channels[n] = false
call PauseTimer(clocks[n])
endif
endfunction
function Fresh takes integer p returns nothing
local integer have = 0
call GroupEnumUnitsOfPlayer(near, Player(p), Filter(function IsAlive))
loop
exitwhen FirstOfGroup(near) == null
call GroupRemoveUnit(near, FirstOfGroup(near))
set have = have + 1
endloop
loop
exitwhen have >= 7
call CreateUnit(Player(p), 'x001', GetRandomReal(1500.0, 2500.0), GetRandomReal(1500.0, 2500.0), 0.0)
set have = have + 1
endloop
endfunction
function Cast takes nothing returns nothing
local integer n = 0
local integer dice = 0
call Fresh(0)
call Fresh(1)
loop
exitwhen n == 2
set dice = GetRandomInt(1, 6)
call SetWidgetLife(casters[n], 100000.0)
if dice == 1 then
call IssuePointOrder(casters[n], "move", GetRandomReal(1600.0, 2400.0), GetRandomReal(1600.0, 2400.0))
elseif dice == 2 then
call PauseUnit(casters[n], true)
call PauseUnit(casters[n], false)
elseif dice == 3 and channels[n] then
call IssueImmediateOrder(casters[n], "stop")
if channels[n] then
call Say("WRONG a stopped channel goes on")
endif
elseif not channels[n] then
if not IssueImmediateOrder(casters[n], "channel") then
call Say("WRONG the channel is refused")
endif
endif
set n = n + 1
endloop
endfunction
function Book takes nothing returns nothing
local unit u = CreateUnit(Player(0), 'x0c1', 300.0, 300.0, 0.0)
call UnitAddAbility(u, 'Axbk')
if GetUnitAbilityLevel(u, 'Axbk') != 1 or GetUnitAbilityLevel(u, 'Axau') != 1 then
call Say("WRONG a book without its spell")
endif
call TriggerSleepAction(3.0)
if GetUnitAbilityLevel(u, 'Bxau') > 0 then
set booked = booked + 1
endif
call UnitRemoveAbility(u, 'Axbk')
if GetUnitAbilityLevel(u, 'Axau') > 0 then
call Say("WRONG the spell of a book that is gone")
endif
call RemoveUnit(u)
set u = null
endfunction
function Books takes nothing returns nothing
call ExecuteFunc("Book")
endfunction
function Leap takes nothing returns nothing
local integer i = 0
local real h = 0.0
loop
exitwhen i >= jumpers
set high[i] = high[i] + 1
set h = 20.0 * high[i] * (1.0 - high[i] / 32.0)
if high[i] >= 32 or GetUnitTypeId(jumper[i]) == 0 then
call SetUnitFlyHeight(jumper[i], 0.0, 0.0)
call SetUnitPathing(jumper[i], true)
if GetUnitFlyHeight(jumper[i]) > 0.02 then
call Say("WRONG a landed unit flies")
endif
set landed = landed + 1
set jumpers = jumpers - 1
set jumper[i] = jumper[jumpers]
set high[i] = high[jumpers]
set jumper[jumpers] = null
else
call SetUnitFlyHeight(jumper[i], h, 0.0)
call SetUnitX(jumper[i], GetUnitX(jumper[i]) + 4.0)
if GetWidgetLife(jumper[i]) > 0.405 and (GetUnitFlyHeight(jumper[i]) - h > 0.1 or h - GetUnitFlyHeight(jumper[i]) > 0.1) then
call Say("WRONG height " + R2S(GetUnitFlyHeight(jumper[i])) + " for " + R2S(h))
endif
set i = i + 1
endif
endloop
endfunction
function Jump takes nothing returns nothing
local unit u = null
call GroupEnumUnitsInRange(near, 2000.0, 2000.0, 800.0, Filter(function IsAlive))
set u = FirstOfGroup(near)
if u != null and jumpers < 20 then
set jumps = jumps + 1
call UnitAddAbility(u, 'Amrf')
call UnitRemoveAbility(u, 'Amrf')
call SetUnitPathing(u, false)
set jumper[jumpers] = u
set high[jumpers] = 0
set jumpers = jumpers + 1
endif
set u = null
endfunction
function Dies takes nothing returns nothing
set killed = killed + 1
if IsUnitInGroup(GetTriggerUnit(), marked) then
call Fade(GetTriggerUnit())
endif
endfunction
function Report takes nothing returns nothing
if effects != endings and not channels[0] and not channels[1] then
call Say("WRONG a channel without its end")
endif
call Say("effects " + I2S(effects) + " finished " + I2S(finished) + " endings " + I2S(endings) + " broken " + I2S(broken) + " pulses " + I2S(pulses) + " struck " + I2S(struck))
call Say("marks " + I2S(marks) + " renewed " + I2S(renewed) + " faded " + I2S(faded) + " seen " + I2S(seen) + " booked " + I2S(booked))
call Say("jumps " + I2S(jumps) + " landed " + I2S(landed) + " killed " + I2S(killed))
endfunction
function OnEvent takes integer number, code c returns nothing
local trigger t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(number), null)
call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(number), null)
call TriggerAddAction(t, c)
set t = null
endfunction
function main takes nothing returns nothing
local integer n = 0
set table = InitHashtable()
set near = CreateGroup()
set marked = CreateGroup()
call SetPlayerAbilityAvailable(Player(0), 'Axbk', false)
call OnEvent(274, function Effect)
call OnEvent(275, function Finishes)
call OnEvent(276, function Ends)
call OnEvent(20, function Dies)
loop
exitwhen n == 2
set casters[n] = CreateUnit(Player(n), 'x0h1', 1800.0 + 400.0 * n, 2000.0, 0.0)
set clocks[n] = CreateTimer()
set n = n + 1
endloop
call TimerStart(CreateTimer(), 1.3, true, function Cast)
call TimerStart(CreateTimer(), 0.1, true, function Ticks)
call TimerStart(CreateTimer(), 0.03125, true, function Leap)
call TimerStart(CreateTimer(), 0.7, true, function Jump)
call TimerStart(CreateTimer(), 4.0, true, function Books)
call TimerStart(CreateTimer(), 10.0, true, function Report)
endfunction

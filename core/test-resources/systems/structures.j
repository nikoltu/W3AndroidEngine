// What other systems stand on: numbers for units that come back when they leave, lists in arrays, timers used again.
globals
hashtable table = null
integer array nextFree
integer firstFree = 0
integer highest = 0
integer inUse = 0
unit array unitOf
integer born = 0
integer gone = 0
integer deaths = 0
timer array pool
integer pooled = 0
integer timersMade = 0
integer fired = 0
integer array freeNode
integer nodes = 0
integer nodesFree = 0
integer array nodeNext
integer array nodeValue
integer head = 0
integer refusedNodes = 0
integer rounds = 0
integer listed = 0
endglobals
function NewIndex takes nothing returns integer
local integer i = firstFree
if i != 0 then
set firstFree = nextFree[i]
else
set highest = highest + 1
set i = highest
endif
if nextFree[i] == -1 then
call Say("WRONG number given twice " + I2S(i))
endif
set nextFree[i] = -1
set inUse = inUse + 1
return i
endfunction
function FreeIndex takes integer i returns nothing
if nextFree[i] != -1 then
call Say("WRONG number freed twice " + I2S(i))
return
endif
set nextFree[i] = firstFree
set firstFree = i
set inUse = inUse - 1
endfunction
function Enters takes nothing returns boolean
local unit u = GetFilterUnit()
local integer i = 0
if GetUnitAbilityLevel(u, 'Adef') == 0 then
set i = NewIndex()
call SetUnitUserData(u, i)
set unitOf[i] = u
set born = born + 1
call UnitAddAbility(u, 'Adef')
call UnitMakeAbilityPermanent(u, true, 'Adef')
endif
set u = null
return false
endfunction
function Undefends takes nothing returns boolean
local unit u = GetFilterUnit()
local integer i = 0
if GetIssuedOrderId() == 852056 then
set i = GetUnitUserData(u)
if GetUnitAbilityLevel(u, 'Adef') == 0 and i != 0 then
if unitOf[i] != u then
call Say("WRONG unit of " + I2S(i))
endif
set unitOf[i] = null
call SetUnitUserData(u, 0)
call FreeIndex(i)
set gone = gone + 1
elseif GetWidgetLife(u) <= 0.405 then
set deaths = deaths + 1
endif
endif
set u = null
return false
endfunction
function NewTimer takes nothing returns timer
if pooled == 0 then
set timersMade = timersMade + 1
return CreateTimer()
endif
set pooled = pooled - 1
return pool[pooled]
endfunction
function ReleaseTimer takes timer t returns nothing
call PauseTimer(t)
call FlushChildHashtable(table, GetHandleId(t))
set pool[pooled] = t
set pooled = pooled + 1
endfunction
function Late takes nothing returns nothing
local timer t = GetExpiredTimer()
local integer id = GetHandleId(t)
local unit u = LoadUnitHandle(table, id, 0)
local integer what = LoadInteger(table, id, 1)
set fired = fired + 1
if not HaveSavedHandle(table, id, 0) then
call Say("WRONG timer without its unit")
endif
if GetUnitUserData(u) == 0 or unitOf[GetUnitUserData(u)] != u then
call Say("WRONG no number")
endif
if what == 1 then
call KillUnit(u)
elseif what == 2 then
call RemoveUnit(u)
elseif what == 3 then
call ShowUnit(u, false)
call ShowUnit(u, true)
call KillUnit(u)
else
call KillUnit(u)
call RemoveUnit(u)
endif
call ReleaseTimer(t)
set t = null
set u = null
endfunction
function Bear takes nothing returns nothing
local integer i = 0
local timer t = null
local unit u = null
loop
exitwhen i == 4
set u = CreateUnit(Player(GetRandomInt(0, 1)), 'x001', GetRandomReal(300.0, 3800.0), GetRandomReal(300.0, 3800.0), 0.0)
set t = NewTimer()
call SaveUnitHandle(table, GetHandleId(t), 0, u)
call SaveInteger(table, GetHandleId(t), 1, GetRandomInt(1, 4))
call TimerStart(t, GetRandomReal(0.1, 6.0), false, function Late)
set i = i + 1
endloop
set t = null
set u = null
endfunction
function NewNode takes nothing returns integer
if nodesFree > 0 then
set nodesFree = nodesFree - 1
return freeNode[nodesFree]
endif
if nodes >= 8190 then
return 0
endif
set nodes = nodes + 1
return nodes
endfunction
function AddNodes takes nothing returns nothing
local integer i = 0
local integer n = 0
loop
exitwhen i == 1000
set n = NewNode()
if n == 0 then
set refusedNodes = refusedNodes + 1
else
set nodeValue[n] = n * 3
set nodeNext[n] = head
set head = n
set listed = listed + 1
endif
set i = i + 1
endloop
endfunction
function DropNodes takes nothing returns nothing
local integer i = 0
local integer n = 0
loop
exitwhen i == 1000 or head == 0
set n = head
set head = nodeNext[n]
if nodeValue[n] != n * 3 then
call Say("WRONG node " + I2S(n))
endif
set nodeValue[n] = 0
set freeNode[nodesFree] = n
set nodesFree = nodesFree + 1
set listed = listed - 1
set i = i + 1
endloop
endfunction
function Lists takes nothing returns nothing
local integer i = 0
loop
exitwhen i == 9
call ExecuteFunc("AddNodes")
set i = i + 1
endloop
if listed != 8190 then
call Say("WRONG nodes " + I2S(listed))
endif
loop
exitwhen i == 0
call ExecuteFunc("DropNodes")
set i = i - 1
endloop
if listed != 0 or head != 0 or nodesFree != 8190 then
call Say("WRONG nodes left " + I2S(listed))
endif
set rounds = rounds + 1
endfunction
function Report takes nothing returns nothing
if born - gone != inUse then
call Say("WRONG count of numbers")
endif
call Say("born " + I2S(born) + " gone " + I2S(gone) + " deaths " + I2S(deaths) + " in use " + I2S(inUse) + " highest " + I2S(highest))
call Say("timers " + I2S(timersMade) + " fired " + I2S(fired) + " rounds " + I2S(rounds) + " refused " + I2S(refusedNodes))
endfunction
function main takes nothing returns nothing
local trigger t = CreateTrigger()
local region r = CreateRegion()
set table = InitHashtable()
call RegionAddRect(r, Rect(0.0, 0.0, 4096.0, 4096.0))
call TriggerRegisterEnterRegion(t, r, Filter(function Enters))
set t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(38), Filter(function Undefends))
call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(38), Filter(function Undefends))
call TriggerRegisterPlayerUnitEvent(t, Player(12), ConvertPlayerUnitEvent(38), Filter(function Undefends))
call TimerStart(CreateTimer(), 0.25, true, function Bear)
call TimerStart(CreateTimer(), 15.0, true, function Lists)
call TimerStart(CreateTimer(), 10.0, true, function Report)
set t = null
set r = null
endfunction

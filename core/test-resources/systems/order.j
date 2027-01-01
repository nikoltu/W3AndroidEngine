// What systems lean on: which event comes before which, when timers of no time and waits end, and what is gone reads as.
globals
string log = ""
unit subject = null
unit hitter = null
group crowd = null
region gate = null
timer later = null
integer stage = 0
integer entered = 0
integer echoes = 0
integer depth = 0
integer runs = 0
integer wakes = 0
integer texts = 0
integer ghosts = 0
integer deadInHit = 0
integer array asleep
integer counted = 0
endglobals
function Note takes string s returns nothing
set log = log + "" + s + " "
endfunction
function Expect takes string s returns nothing
if log != s then
call Say("WRONG " + log + "for " + s)
endif
set log = ""
endfunction
function Truth takes boolean b returns string
if b then
return "true"
endif
return "false"
endfunction
function Damaging takes nothing returns nothing
if BlzGetEventDamageTarget() == subject then
call Note("damaging")
endif
endfunction
function Damaged takes nothing returns nothing
if GetTriggerUnit() == subject then
call Note("damaged")
if GetWidgetLife(subject) < 0.405 then
call Say("WRONG dead before its damage event")
endif
if stage == 1 then
set stage = 0
set deadInHit = deadInHit + 1
call KillUnit(subject)
call Note("killed")
elseif stage == 2 then
set stage = 0
call RemoveUnit(subject)
call Note("removed")
endif
endif
endfunction
function Died takes nothing returns nothing
if GetTriggerUnit() == subject then
call Note("death")
if GetWidgetLife(subject) > 0.405 then
call Say("WRONG alive in its death event")
endif
endif
endfunction
function Fresh takes nothing returns nothing
set subject = CreateUnit(Player(1), 'x0c1', 3000.0, 3000.0, 0.0)
call GroupAddUnit(crowd, subject)
endfunction
function Strike takes nothing returns nothing
call UnitDamageTarget(hitter, subject, 1000.0, true, false, ConvertAttackType(5), ConvertDamageType(26), null)
call Note("after")
endfunction
function Hits takes nothing returns nothing
call Fresh()
set stage = 0
call Strike()
call Expect("damaging damaged death after ")
call Strike()
call Expect("after ")
call Fresh()
set stage = 1
call Strike()
call Expect("damaging damaged death killed after ")
call Fresh()
set stage = 2
call Strike()
call Say("removed in its hit: " + log)
set log = ""
set subject = null
endfunction
function CountOne takes nothing returns nothing
set counted = counted + 1
if GetUnitTypeId(GetEnumUnit()) == 0 then
set ghosts = ghosts + 1
endif
endfunction
function Crowds takes nothing returns nothing
local group g = CreateGroup()
local unit a = CreateUnit(Player(1), 'x0c1', 3100.0, 3000.0, 0.0)
local unit b = CreateUnit(Player(1), 'x0c1', 3200.0, 3000.0, 0.0)
local unit c = CreateUnit(Player(1), 'x0c1', 3300.0, 3000.0, 0.0)
call GroupAddUnit(g, a)
call GroupAddUnit(g, b)
call GroupAddUnit(g, c)
call RemoveUnit(a)
call KillUnit(c)
set counted = 0
call ForGroup(g, function CountOne)
call Say("at once " + I2S(counted) + " first " + Truth(IsUnitInGroup(FirstOfGroup(g), g)) + " in " + Truth(IsUnitInGroup(a, g)))
call TriggerSleepAction(0.5)
set counted = 0
call ForGroup(g, function CountOne)
call Say("later " + I2S(counted) + " first " + Truth(FirstOfGroup(g) == null) + " " + Truth(FirstOfGroup(g) == b or FirstOfGroup(g) == c) + " in " + Truth(IsUnitInGroup(a, g)))
call Say("gone at " + R2S(GetUnitX(a)) + " " + R2S(GetUnitY(a)) + " type " + I2S(GetUnitTypeId(a)) + " life " + R2S(GetWidgetLife(a)) + " order " + I2S(GetUnitUserData(a)))
call GroupClear(g)
if FirstOfGroup(g) != null then
call Say("WRONG a cleared group")
endif
call DestroyGroup(g)
call RemoveUnit(b)
set a = null
set b = null
set c = null
set g = null
endfunction
function Places takes nothing returns nothing
local unit u = CreateUnit(Player(1), 'x0c1', 3100.0, 3100.0, 0.0)
local location l = GetUnitLoc(u)
call Say("here " + R2S(GetLocationX(l)) + " " + R2S(GetLocationY(l)))
call RemoveLocation(l)
call RemoveUnit(u)
set l = GetUnitLoc(u)
call Say("removed " + Truth(l == null) + " " + R2S(GetLocationX(l)) + " " + R2S(GetLocationY(l)))
call RemoveLocation(l)
call TriggerSleepAction(0.3)
set l = GetUnitLoc(u)
call Say("gone " + Truth(l == null) + " " + R2S(GetLocationX(l)) + " " + R2S(GetLocationY(l)))
call RemoveLocation(l)
set l = null
set u = null
endfunction
function Enters takes nothing returns nothing
local unit u = GetTriggerUnit()
local unit inside = CreateUnit(Player(1), 'x0c1', 3600.0, 3600.0, 0.0)
set entered = entered + 1
if inside == u or GetTriggerUnit() != u then
call Say("WRONG unit of an enter event")
endif
call UnitApplyTimedLife(u, 'BTLF', 0.5)
call UnitApplyTimedLife(inside, 'BTLF', 0.5)
set u = null
set inside = null
endfunction
function Ordered takes nothing returns nothing
if GetTriggerUnit() == hitter and depth < 4 then
set depth = depth + 1
call Note(I2S(GetIssuedOrderId()))
if GetIssuedOrderId() == 851972 then
call IssuePointOrder(hitter, "move", 3000.0, 3200.0)
elseif GetIssuedOrderId() == 851986 then
call IssueImmediateOrder(hitter, "holdposition")
endif
set echoes = echoes + 1
set depth = depth - 1
call Note("end")
endif
endfunction
function Orders takes nothing returns nothing
set log = ""
call IssueImmediateOrder(hitter, "stop")
call Say("orders " + log + "now " + I2S(GetUnitCurrentOrder(hitter)))
set log = ""
endfunction
function Zero takes nothing returns nothing
call Note("zero")
call DestroyTimer(GetExpiredTimer())
endfunction
function ZeroToo takes nothing returns nothing
call Note("second")
call DestroyTimer(GetExpiredTimer())
endfunction
function Sleeper takes nothing returns nothing
set asleep[runs] = 1
call Note("sleeps")
call TriggerSleepAction(0.0)
call Note("woke")
set wakes = wakes + 1
endfunction
function Report takes nothing returns nothing
call GroupClear(crowd)
call Say("entered " + I2S(entered) + " echoes " + I2S(echoes) + " wakes " + I2S(wakes) + " texts " + I2S(texts) + " ghosts " + I2S(ghosts) + " killed " + I2S(deadInHit))
endfunction
function Part takes integer a, integer b returns integer
return a / b
endfunction
function Times takes nothing returns nothing
set log = ""
set runs = runs + 1
call TimerStart(CreateTimer(), 0.0, false, function Zero)
call TimerStart(CreateTimer(), 0.0, false, function ZeroToo)
call ExecuteFunc("Sleeper")
call Note("caller")
call TriggerSleepAction(1.0)
call Expect("sleeps caller zero second woke ")
if runs == 3 * Part(runs, 3) then
call Report()
endif
endfunction
function Hash takes string s returns nothing
call Say("hash " + I2S(StringHash(s)) + " length " + I2S(StringLength(s)) + " part " + SubString(s, 1, 3) + "|" + SubString(s, 2, 1) + "|" + SubString(s, 0, 99))
set texts = texts + 1
endfunction
function Texts takes nothing returns nothing
call Hash("a")
call Hash("Abc/DEF")
call Hash("aBC\\def")
call Hash("longer than twelve letters, and then some")
call Hash("zażółć")
call Hash("日本語")
call Hash("tab	and % and |cffff0000red|r")
if StringHash("Abc/DEF") != StringHash("aBC\\def") then
call Say("WRONG letters of a hash")
endif
call Say("ints " + I2S(-2147483647 - 1) + " " + I2S(2147483647) + " " + I2S(S2I("12abc")) + " " + I2S(S2I("-0")) + " " + I2S(R2I(-0.9)) + " " + I2S(R2I(1.9)))
call Say("reals " + R2S(-0.0004) + " " + R2S(0.0005) + " " + R2S(1234567.0) + " " + R2SW(3.14159, 8, 2) + " " + R2SW(-3.14159, 1, 0) + " " + R2SW(2.5, 0, 0) + " " + R2S(I2R(16777217)))
endfunction
function Waits takes nothing returns nothing
call ExecuteFunc("Times")
endfunction
function Round takes nothing returns nothing
call Hits()
call Orders()
call ExecuteFunc("Crowds")
call ExecuteFunc("Places")
call CreateUnit(Player(1), 'x0c1', 3600.0, 3600.0, 0.0)
call Texts()
call TimerStart(later, 2.0, false, function Waits)
endfunction
function OnEvent takes integer number, code c returns nothing
local trigger t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(number), null)
call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(number), null)
call TriggerAddAction(t, c)
set t = null
endfunction
function main takes nothing returns nothing
local trigger t = CreateTrigger()
set crowd = CreateGroup()
set gate = CreateRegion()
call RegionAddRect(gate, Rect(3500.0, 3500.0, 3700.0, 3700.0))
call TriggerRegisterEnterRegion(t, gate, null)
call TriggerAddAction(t, function Enters)
set hitter = CreateUnit(Player(0), 'x0h1', 2900.0, 3200.0, 0.0)
call OnEvent(315, function Damaging)
call OnEvent(308, function Damaged)
call OnEvent(20, function Died)
call OnEvent(38, function Ordered)
call OnEvent(39, function Ordered)
call TimerStart(CreateTimer(), 4.0, true, function Round)
set later = CreateTimer()
set t = null
endfunction
